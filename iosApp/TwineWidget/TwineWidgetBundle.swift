//
//  TwineWidgetBundle.swift
//  TwineWidget
//
//  Created by Sasikanth Miriyampalli on 30/06/25.
//  Copyright © 2025 orgName. All rights reserved.
//

import UIKit
import WidgetKit
import SwiftUI
import shared

struct WidgetUnreadSnapshotPost: Codable {
    let id: String
    let title: String?
    let image: String?
    let feedName: String?
    let feedIcon: String?
    let postedOnEpochSeconds: Int64
    let readingTimeEstimate: Int32
}

struct WidgetUnreadSnapshot: Codable {
    let unreadCount: Int
    let isSubscribed: Bool
    let posts: [WidgetUnreadSnapshotPost]
    let generatedAtEpochSeconds: Double

    static let snapshotURL: URL? = {
        FileManager.default.containerURL(
            forSecurityApplicationGroupIdentifier: "group.dev.sasikanth.rss.reader"
        )?.appendingPathComponent("databases/widget_unread_snapshot.json")
    }()

    static func load() -> WidgetUnreadSnapshot? {
        guard let url = snapshotURL,
              let data = try? Data(contentsOf: url)
        else { return nil }
        return try? JSONDecoder().decode(WidgetUnreadSnapshot.self, from: data)
    }

    static func save(component: InjectApplicationComponent) async {
        do {
            let repository = component.widgetDataRepository
            let unreadCount = Int(truncating: try await repository.unreadPostsCountBlocking())
            let unreadPosts = try await repository.unreadPostsBlocking(numberOfPosts: 5)
            let isSubscribed = (try? await component.billingHandler.customerResult()) is SubscriptionResultSubscribed
            let payload = WidgetUnreadSnapshot(
                unreadCount: unreadCount,
                isSubscribed: isSubscribed,
                posts: unreadPosts.map {
                    WidgetUnreadSnapshotPost(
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
            guard let url = snapshotURL else { return }
            try FileManager.default.createDirectory(
                at: url.deletingLastPathComponent(),
                withIntermediateDirectories: true
            )
            try data.write(to: url, options: .atomic)
        } catch {
            // Best-effort snapshot refresh.
        }
    }
}

enum SharedWidgetComponent {
    static let instance: InjectApplicationComponent = {
        let component = InjectApplicationComponent(uiViewControllerProvider: {
            UIViewController()
        })
        component.initializers
            .compactMap { $0 as? any Initializer }
            .filter { !($0 is PostSyncProcessorInitializer) }
            .forEach { initializer in
                initializer.initialize()
            }
        return component
    }()
}

@main
struct TwineWidgetBundle: WidgetBundle {
    var body: some Widget {
        TwineUnreadSmallWidget()
        TwineUnreadMediumWidget()
        TwineUnreadLargeWidget()
    }
}
