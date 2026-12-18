/*
 * Copyright 2026 Sasikanth Miriyampalli
 *
 * Licensed under the GPL, Version 3.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.gnu.org/licenses/gpl-3.0.en.html
 *
 */

package dev.sasikanth.rss.reader

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

/** Persists the main window's bounds and placement across launches. */
internal class WindowStateStore(private val dataStore: DataStore<Preferences>) {

  data class Snapshot(
    val placement: WindowPlacement,
    val size: DpSize,
    val position: WindowPosition,
  )

  suspend fun restore(): WindowState {
    val prefs = runCatching { dataStore.data.first() }.getOrNull()

    val placement =
      prefs?.get(KEY_PLACEMENT)?.let { saved ->
        WindowPlacement.entries.firstOrNull { it.name == saved }
      } ?: WindowPlacement.Floating

    val savedWidth = prefs?.get(KEY_WIDTH) ?: DEFAULT_WIDTH
    val savedHeight = prefs?.get(KEY_HEIGHT) ?: DEFAULT_HEIGHT
    val savedX = prefs?.get(KEY_X)
    val savedY = prefs?.get(KEY_Y)

    val savedPosition =
      if (savedX != null && savedY != null && isTitleBarOnScreen(savedX, savedY, savedWidth)) {
        savedX to savedY
      } else {
        null
      }

    val screen = savedPosition?.let { (x, y) -> screenContaining(x, y) } ?: defaultScreen()
    val maxWidth = screen?.width?.toFloat() ?: Float.MAX_VALUE
    val maxHeight = screen?.height?.toFloat() ?: Float.MAX_VALUE

    val width = savedWidth.coerceIn(MIN_WIDTH, maxOf(MIN_WIDTH, maxWidth))
    val height = savedHeight.coerceIn(MIN_HEIGHT, maxOf(MIN_HEIGHT, maxHeight))

    val position =
      savedPosition?.let { (x, y) -> WindowPosition(x.dp, y.dp) }
        ?: WindowPosition.Aligned(Alignment.Center)

    return WindowState(
      placement = placement,
      position = position,
      size = DpSize(width.dp, height.dp),
    )
  }

  fun snapshot(state: WindowState): Snapshot =
    Snapshot(placement = state.placement, size = state.size, position = state.position)

  suspend fun save(snapshot: Snapshot) {
    runCatching {
      dataStore.edit { prefs ->
        prefs[KEY_PLACEMENT] = snapshot.placement.name

        // Maximized and fullscreen bounds describe the screen, not the user's chosen size, so
        // only floating bounds are kept. Restoring from maximized then returns to the last
        // floating size.
        if (snapshot.placement == WindowPlacement.Floating) {
          if (snapshot.size.isSpecified) {
            prefs[KEY_WIDTH] = snapshot.size.width.value
            prefs[KEY_HEIGHT] = snapshot.size.height.value
          }
          if (snapshot.position.isSpecified) {
            prefs[KEY_X] = snapshot.position.x.value
            prefs[KEY_Y] = snapshot.position.y.value
          }
        }
      }
    }
  }

  private fun screenBounds(): List<Rectangle> {
    if (GraphicsEnvironment.isHeadless()) return emptyList()
    return GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map {
      it.defaultConfiguration.bounds
    }
  }

  private fun defaultScreen(): Rectangle? {
    if (GraphicsEnvironment.isHeadless()) return null
    return GraphicsEnvironment.getLocalGraphicsEnvironment()
      .defaultScreenDevice
      .defaultConfiguration
      .bounds
  }

  private fun screenContaining(x: Float, y: Float): Rectangle? =
    screenBounds().firstOrNull { it.contains(x.roundToInt(), y.roundToInt()) } ?: defaultScreen()

  private fun isTitleBarOnScreen(x: Float, y: Float, width: Float): Boolean {
    val titleBar = Rectangle(x.roundToInt(), y.roundToInt(), width.roundToInt(), TITLE_BAR_HEIGHT)
    return screenBounds().any { screen ->
      val visible = screen.intersection(titleBar)
      !visible.isEmpty && visible.width >= MIN_VISIBLE_TITLE_BAR_WIDTH
    }
  }

  companion object {
    private val KEY_X = floatPreferencesKey("desktop_window_x")
    private val KEY_Y = floatPreferencesKey("desktop_window_y")
    private val KEY_WIDTH = floatPreferencesKey("desktop_window_width")
    private val KEY_HEIGHT = floatPreferencesKey("desktop_window_height")
    private val KEY_PLACEMENT = stringPreferencesKey("desktop_window_placement")

    private const val DEFAULT_WIDTH = 1200f
    private const val DEFAULT_HEIGHT = 800f
    const val MIN_WIDTH = 480f
    const val MIN_HEIGHT = 360f

    // How much of the window's top edge must land on a screen for the saved position to be
    // reused, so the title bar stays reachable.
    private const val MIN_VISIBLE_TITLE_BAR_WIDTH = 100
    private const val TITLE_BAR_HEIGHT = 32
  }
}
