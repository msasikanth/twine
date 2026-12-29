//
//  AppDelegate.swift
//  iosApp
//
//  Created by Sasikanth Miriyampalli on 22/05/23.
//  Copyright © 2023 orgName. All rights reserved.
//

import UIKit
import shared
import BackgroundTasks
import Bugsnag
import WidgetKit
import UserNotifications

class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {

    static let unreadWidgetKind = "TwineUnreadWidget"

    lazy var applicationComponent: InjectApplicationComponent = InjectApplicationComponent(
        uiViewControllerProvider: { UIApplication.topViewController() ?? UIViewController() }
    )

    lazy var homeViewControllerComponent: InjectHomeViewControllerComponent = InjectHomeViewControllerComponent(
        applicationComponent: applicationComponent
    )

    private static let backgroundTaskUnwindTimeoutSeconds: TimeInterval = 2.0

    private let feedsRefreshTaskIdentifier = "dev.sasikanth.reader.feeds_refresh"
    private let postsCleanupTaskIdentifier = "dev.sasikanth.reader.posts_cleanup"
    private let cloudSyncTaskIdentifier = "dev.sasikanth.reader.cloud_sync"
    private let backgroundTaskQueue = DispatchQueue(
        label: "dev.sasikanth.reader.background_tasks",
        qos: .utility,
        attributes: .concurrent
    )
    private var backgroundObserver: NSObjectProtocol?
    private var activeObserver: NSObjectProtocol?

    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey : Any]? = nil) -> Bool {
        BGTaskScheduler.shared.register(forTaskWithIdentifier: feedsRefreshTaskIdentifier, using: backgroundTaskQueue) { (task) in
            self.handleRefreshFeeds(task: task)
        }

        BGTaskScheduler.shared.register(forTaskWithIdentifier: postsCleanupTaskIdentifier, using: backgroundTaskQueue) { (task) in
            self.handlePostsCleanup(task: task as! BGProcessingTask)
        }

        BGTaskScheduler.shared.register(forTaskWithIdentifier: cloudSyncTaskIdentifier, using: backgroundTaskQueue) { (task) in
            self.handleCloudSync(task: task as! BGProcessingTask)
        }

        backgroundObserver = NotificationCenter.default.addObserver(
            forName: UIApplication.didEnterBackgroundNotification,
            object: nil,
            queue: nil
        ) { [weak self] _ in
            guard let self else { return }
            self.handleDidEnterBackground(application)
        }

        activeObserver = NotificationCenter.default.addObserver(
            forName: UIApplication.didBecomeActiveNotification,
            object: nil,
            queue: nil
        ) { [weak self] _ in
            guard let self else { return }
            self.applicationComponent.iosUnreadBadgeInitializer.onAppEnteredForeground()
        }

        #if !DEBUG
        Bugsnag.start()
        let config = BugsnagConfiguration.loadConfig()
        BugsnagConfigKt.startBugsnag(config: config)
        #endif

        UNUserNotificationCenter.current().delegate = self

        IosWidgetUpdateBridge.shared.register { [weak self] in
            guard let self else {
                WidgetCenter.shared.reloadAllTimelines()
                return
            }
            Task.detached(priority: .utility) {
                await self.writeWidgetUnreadSnapshot()
                WidgetCenter.shared.reloadAllTimelines()
            }
        }

        IosSherpaTtsBridge.shared.register(engine: IosSherpaTtsEngine())

        applicationComponent.initializers
            .compactMap { ($0 as! any Initializer) }
            .forEach { initializer in
                initializer.initialize()
            }

        return true
    }

    private func handleDidEnterBackground(_ application: UIApplication) {
        let lock = NSLock()
        var bgTaskId = UIBackgroundTaskIdentifier.invalid
        let endOnce: () -> Void = {
            lock.lock()
            let currentId = bgTaskId
            bgTaskId = .invalid
            lock.unlock()
            if currentId != .invalid {
                application.endBackgroundTask(currentId)
            }
        }

        var transitionTask: Task<Void, Never>?
        let identifier = application.beginBackgroundTask(withName: "TwineBackgroundTransition") {
            transitionTask?.cancel()
            endOnce()
        }
        guard identifier != .invalid else { return }
        lock.lock()
        bgTaskId = identifier
        lock.unlock()

        transitionTask = Task.detached(priority: .utility) { [weak self] in
            defer { endOnce() }
            guard let self else { return }

            let pendingTasks = await BGTaskScheduler.shared.pendingTaskRequests()
            let pendingIds = Set(pendingTasks.map(\.identifier))
            let hasPendingRefresh = pendingTasks.contains {
                $0.identifier == self.feedsRefreshTaskIdentifier && $0 is BGAppRefreshTaskRequest
            }

            if !hasPendingRefresh {
                self.scheduledRefreshFeeds()
            }
            if !pendingIds.contains(self.postsCleanupTaskIdentifier) {
                self.scheduleCleanUpPosts()
            }
            if !pendingIds.contains(self.cloudSyncTaskIdentifier) {
                self.scheduleCloudSync()
            }

            try? await self.applicationComponent.iosUnreadBadgeInitializer.refreshBadgeNow()
            if (try? await self.applicationComponent.settingsRepository.enableAutoSyncImmediate().boolValue) == true {
                try? await self.applicationComponent.syncCoordinator.pushOnBackground()
            }
            await self.writeWidgetUnreadSnapshot()
            try? await self.applicationComponent.checkpointWalPassive()
        }
    }

private actor WidgetSnapshotWriter {
    private var isWriting = false
    private var pendingWaiters: [CheckedContinuation<Void, Never>] = []

    func write(using component: InjectApplicationComponent) async {
        if isWriting {
            await withCheckedContinuation { continuation in
                pendingWaiters.append(continuation)
            }
            return
        }
        isWriting = true
        defer { isWriting = false }

        await performWrite(using: component)

        while !pendingWaiters.isEmpty {
            let batchWaiters = pendingWaiters
            pendingWaiters.removeAll()
            await performWrite(using: component)
            batchWaiters.forEach { $0.resume() }
        }
    }

    private func performWrite(using component: InjectApplicationComponent) async {
        struct SnapshotPost: Codable {
            let id: String
            let title: String?
            let image: String?
            let feedName: String?
            let feedIcon: String?
            let postedOnEpochSeconds: Int64
            let readingTimeEstimate: Int32
        }
        struct SnapshotPayload: Codable {
            let unreadCount: Int
            let isSubscribed: Bool
            let posts: [SnapshotPost]
            let generatedAtEpochSeconds: Double
        }

        do {
            let repository = component.widgetDataRepository
            let unreadCount = Int(truncating: try await repository.unreadPostsCountBlocking())
            let unreadPosts = try await repository.unreadPostsBlocking(numberOfPosts: 5)
            let isSubscribed = (try? await component.billingHandler.customerResult()) is SubscriptionResultSubscribed
            let payload = SnapshotPayload(
                unreadCount: unreadCount,
                isSubscribed: isSubscribed,
                posts: unreadPosts.map {
                    SnapshotPost(
                        id: $0.id,
                        title: $0.title,
                        image: $0.image,
                        feedName: $0.feedName,
                        feedIcon: $0.feedIcon,
                        postedOnEpochSeconds: $0.postedOn.epochSeconds,
                        readingTimeEstimate: $0.readingTimeEstimate
                    )
                },
                generatedAtEpochSeconds: Date().timeIntervalSince1970
            )
            let data = try JSONEncoder().encode(payload)
            guard let containerUrl = FileManager.default.containerURL(
                forSecurityApplicationGroupIdentifier: "group.dev.sasikanth.rss.reader"
            ) else { return }
            let dirUrl = containerUrl.appendingPathComponent("databases", isDirectory: true)
            try FileManager.default.createDirectory(at: dirUrl, withIntermediateDirectories: true)
            let fileUrl = dirUrl.appendingPathComponent("widget_unread_snapshot.json")
            try data.write(to: fileUrl, options: .atomic)
        } catch {
            // Snapshot write is best-effort; widgets fall back to SQLite when missing.
        }
    }
}

    private let widgetSnapshotWriter = WidgetSnapshotWriter()

    private func writeWidgetUnreadSnapshot() async {
        await widgetSnapshotWriter.write(using: applicationComponent)
    }

    func scheduledRefreshFeeds() {
        let request = BGAppRefreshTaskRequest(identifier: feedsRefreshTaskIdentifier)
        request.earliestBeginDate = Date(timeIntervalSinceNow: 30 * 60)

        do {
            try BGTaskScheduler.shared.submit(request)
        } catch {
            print("Could not schedule app refresh: \(error)")
        }
    }

    func scheduleCleanUpPosts() {
        let request = BGProcessingTaskRequest(identifier: postsCleanupTaskIdentifier)
        request.earliestBeginDate = Date(timeIntervalSinceNow: 60 * 60 * 24)

        do {
            try BGTaskScheduler.shared.submit(request)
        } catch {
            print("Could not schedule posts cleanup \(error)")
        }
    }

    func scheduleCloudSync() {
        let request = BGProcessingTaskRequest(identifier: cloudSyncTaskIdentifier)
        request.earliestBeginDate = Date(timeIntervalSinceNow: 30 * 60)
        request.requiresNetworkConnectivity = true

        do {
            try BGTaskScheduler.shared.submit(request)
        } catch {
            print("Could not schedule cloud sync \(error)")
        }
    }

    func handleRefreshFeeds(task: BGTask) {
        Bugsnag.leaveBreadcrumb(withMessage: "Background App Refresh")
        scheduledRefreshFeeds()

        runBackgroundTask(task) { [applicationComponent] in
            let succeeded = try await applicationComponent.backgroundFeedsRefreshRunner.refresh(
                title: { count in
                    return String.localizedStringWithFormat(
                        NSLocalizedString("notification_new_articles_title", comment: ""),
                        Int(truncating: count)
                    )
                },
                content: {
                    return NSLocalizedString("notification_new_articles_content", comment: "")
                },
                perFeedTitle: { feedName, count in
                    return String.localizedStringWithFormat(
                        NSLocalizedString("notification_new_articles_per_feed_title", comment: ""),
                        feedName,
                        Int(truncating: count)
                    )
                }
            ).boolValue

            try? await applicationComponent.iosUnreadBadgeInitializer.refreshBadgeNow()
            await self.writeWidgetUnreadSnapshot()
            WidgetCenter.shared.reloadAllTimelines()

            return succeeded
        }
    }

    func handlePostsCleanup(task: BGProcessingTask) {
        Bugsnag.leaveBreadcrumb(withMessage: "Background Processing")
        scheduleCleanUpPosts()

        runBackgroundTask(task) { [applicationComponent] in
            let postsDeletionPeriod = try await applicationComponent.settingsRepository.postsDeletionPeriodImmediate()
            let before = postsDeletionPeriod.calculateInstantBeforePeriod()

            try Task.checkCancellation()
            let feedsDeletedFrom = try await applicationComponent.databaseMaintenanceRepository.deleteReadPosts(before: before)
            if !feedsDeletedFrom.isEmpty {
                try Task.checkCancellation()
                try await applicationComponent.feedRepository.updateFeedsLastCleanUpAt(
                    feedIds: feedsDeletedFrom,
                    lastCleanUpAt: KotlinInstant.companion.currentMoment()
                )
                try? await applicationComponent.audioDownloadManager.pruneOrphanFiles()
                WidgetCenter.shared.reloadAllTimelines()
            }
            return true
        }
    }

    func handleCloudSync(task: BGProcessingTask) {
        Bugsnag.leaveBreadcrumb(withMessage: "Background Processing")
        scheduleCloudSync()

        runBackgroundTask(task) { [applicationComponent] in
            let isAutoSyncEnabled = try await applicationComponent.settingsRepository.enableAutoSyncImmediate().boolValue
            if !isAutoSyncEnabled {
                return true
            }
            try await applicationComponent.syncCoordinator.push()
            return true
        }
    }

    private func runBackgroundTask(
        _ task: BGTask,
        operation: @escaping () async throws -> Bool
    ) {
        let lock = NSLock()
        var isCompleted = false
        let workFinishedSemaphore = DispatchSemaphore(value: 0)
        let completeOnce: (Bool) -> Void = { success in
            lock.lock()
            defer { lock.unlock() }
            guard !isCompleted else { return }
            isCompleted = true
            task.setTaskCompleted(success: success)
        }

        let workTask = Task(priority: .background) {
            defer { workFinishedSemaphore.signal() }
            do {
                let success = try await operation()
                completeOnce(success)
            } catch is CancellationError {
                completeOnce(false)
            } catch let error as NSError where error.domain == NSCocoaErrorDomain && error.code == NSUserCancelledError {
                completeOnce(false)
            } catch {
                if !Task.isCancelled {
                    Bugsnag.notifyError(error)
                }
                completeOnce(false)
            }
        }

        task.expirationHandler = { [backgroundTaskQueue] in
            workTask.cancel()
            let deadline = DispatchTime.now() + Self.backgroundTaskUnwindTimeoutSeconds
            if Thread.isMainThread {
                backgroundTaskQueue.async {
                    _ = workFinishedSemaphore.wait(timeout: deadline)
                    completeOnce(false)
                }
            } else {
                _ = workFinishedSemaphore.wait(timeout: deadline)
                completeOnce(false)
            }
        }
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification, withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void) {
        if notification.request.identifier == IosNotifier.companion.TEST_NOTIFICATION_IDENTIFIER {
            completionHandler([.banner, .list, .sound])
        } else {
            completionHandler([])
        }
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse, withCompletionHandler completionHandler: @escaping () -> Void) {
        completionHandler()
    }
}

extension UIApplication {

    private class func keyWindowCompat() -> UIWindow? {
         return UIApplication
             .shared
             .connectedScenes
             .flatMap { ($0 as? UIWindowScene)?.windows ?? [] }
             .last { $0.isKeyWindow }
     }

    class func topViewController(
        base: UIViewController? = UIApplication.keyWindowCompat()?.rootViewController
    ) -> UIViewController? {
        if let nav = base as? UINavigationController {
            return topViewController(base: nav.visibleViewController)
        }

        if let tab = base as? UITabBarController {
            let moreNavigationController = tab.moreNavigationController

            if let top = moreNavigationController.topViewController, top.view.window != nil {
                return topViewController(base: top)
            } else if let selected = tab.selectedViewController {
                return topViewController(base: selected)
            }
        }

        if let presented = base?.presentedViewController {
            return topViewController(base: presented)
        }

        return base
    }
}
