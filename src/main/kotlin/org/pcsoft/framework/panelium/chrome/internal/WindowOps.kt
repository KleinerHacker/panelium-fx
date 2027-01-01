/*
 * Copyright (c) KleinerHacker alias Pfeiffer C Soft 2026-2027.
 * This work is licensed under the Apache License, Version 2.0.
 * You may not use this file except in compliance with the License.
 * You may obtain a copy of the License at:
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, this software is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and limitations.
 */

package org.pcsoft.framework.panelium.chrome.internal

import javafx.beans.binding.BooleanBinding
import javafx.beans.binding.BooleanExpression
import javafx.beans.property.BooleanProperty
import javafx.application.Platform
import javafx.beans.property.SimpleBooleanProperty
import javafx.geometry.Rectangle2D
import javafx.stage.Screen
import javafx.stage.Stage

/**
 * The eight resize handles of the frame. Each flag marks which window edges the handle moves.
 */
internal enum class ResizeEdge(
    val north: Boolean,
    val south: Boolean,
    val east: Boolean,
    val west: Boolean,
) {
    N(north = true, south = false, east = false, west = false),
    S(north = false, south = true, east = false, west = false),
    E(north = false, south = false, east = true, west = false),
    W(north = false, south = false, east = false, west = true),
    NE(north = true, south = false, east = true, west = false),
    NW(north = true, south = false, east = false, west = true),
    SE(north = false, south = true, east = true, west = false),
    SW(north = false, south = true, east = false, west = true),
}

/**
 * The index of the area in [areas] that shows most of [window], or `-1` if none shows any of it.
 */
internal fun indexOfLargestOverlap(window: Rectangle2D, areas: List<Rectangle2D>): Int {
    fun overlap(area: Rectangle2D): Double =
        (minOf(window.maxX, area.maxX) - maxOf(window.minX, area.minX)).coerceAtLeast(0.0) *
            (minOf(window.maxY, area.maxY) - maxOf(window.minY, area.minY)).coerceAtLeast(0.0)

    val overlaps = areas.map(::overlap)
    val best = overlaps.indices.maxByOrNull { overlaps[it] } ?: return -1
    return if (overlaps[best] > 0.0) best else -1
}

/**
 * Window operation service for an undecorated [Stage]: move, edge/corner resize, minimize and
 * maximize/restore. All coordinates are screen coordinates. UI triggers (buttons, double-click)
 * are wired by later plans; this class only performs the operations and says which of them the user
 * may trigger.
 */
internal class WindowOps(
    private val stage: Stage,
    minimizable: BooleanProperty = SimpleBooleanProperty(true),
    maximizable: BooleanProperty = SimpleBooleanProperty(true),
) {

    /** Whether the user may minimize the window. */
    val minimizeAllowed: BooleanExpression = minimizable

    /** Whether the user may maximize the window; it has to be resizable as well. */
    val maximizeAllowed: BooleanBinding = maximizable.and(stage.resizableProperty())

    /** `false` if both are locked, which leaves "close" as the only window action. */
    val minimizeOrMaximizeAllowed: BooleanBinding = minimizeAllowed.or(maximizeAllowed)

    private var moveAnchorX = 0.0
    private var moveAnchorY = 0.0
    private var moveOriginX = 0.0
    private var moveOriginY = 0.0

    private var resizeAnchorX = 0.0
    private var resizeAnchorY = 0.0
    private var resizeOrigin = Rectangle2D(0.0, 0.0, 0.0, 0.0)

    // The bounds the window has in its normal state, which "restore" goes back to; `null` for a value never known.
    private var normalX: Double? = null
    private var normalY: Double? = null
    private var normalWidth: Double? = null
    private var normalHeight: Double? = null

    init {
        listOf(stage.xProperty(), stage.yProperty(), stage.widthProperty(), stage.heightProperty())
            .forEach { property -> property.addListener { _, _, _ -> followNormalBounds() } }
        // Before a stage is shown, its bounds are those of the normal state, even if it is to be shown maximized.
        if (!stage.isShowing || isNormal()) rememberNormalBounds()
    }

    /** Whether the stage is maximized, by this service or from outside. */
    val isMaximized: Boolean
        get() = stage.isMaximized

    fun startMove(screenX: Double, screenY: Double) {
        moveAnchorX = screenX
        moveAnchorY = screenY
        moveOriginX = stage.x
        moveOriginY = stage.y
    }

    fun moveTo(screenX: Double, screenY: Double) {
        if (isMaximized || stage.isFullScreen) return
        stage.x = moveOriginX + (screenX - moveAnchorX)
        stage.y = moveOriginY + (screenY - moveAnchorY)
    }

    /**
     * Turns the drag of a maximized window into a move: restores it and places it below the pointer, which keeps its
     * relative position across the width of the frame and its distance from the top of the frame; [moveTo] moves it
     * from there. The drag starts where [startMove] was called. Does nothing unless the window is maximized and the
     * user may restore it.
     *
     * @param frameInset gives the transparent margin around the visible frame; asked once the window is restored
     */
    fun restoreForMove(screenX: Double, screenY: Double, frameInset: () -> Double = { 0.0 }) {
        if (!isMaximized || stage.isFullScreen || !maximizeAllowed.get()) return
        val across = ((moveAnchorX - stage.x) / stage.width).coerceIn(0.0, 1.0)
        val below = moveAnchorY - stage.y
        restore()
        val inset = frameInset()
        stage.x = screenX - inset - across * (stage.width - 2 * inset)
        stage.y = screenY - inset - below
        startMove(screenX, screenY)
    }

    fun startResize(screenX: Double, screenY: Double) {
        resizeAnchorX = screenX
        resizeAnchorY = screenY
        resizeOrigin = Rectangle2D(stage.x, stage.y, stage.width, stage.height)
    }

    fun resize(edge: ResizeEdge, screenX: Double, screenY: Double) {
        if (!stage.isResizable || isMaximized || stage.isFullScreen) return

        val dx = screenX - resizeAnchorX
        val dy = screenY - resizeAnchorY

        val minW = stage.minWidth.coerceAtLeast(1.0)
        val minH = stage.minHeight.coerceAtLeast(1.0)
        val maxW = if (stage.maxWidth > 0.0) stage.maxWidth else Double.MAX_VALUE
        val maxH = if (stage.maxHeight > 0.0) stage.maxHeight else Double.MAX_VALUE

        var x = resizeOrigin.minX
        var y = resizeOrigin.minY
        var w = resizeOrigin.width
        var h = resizeOrigin.height

        if (edge.east) {
            w = (resizeOrigin.width + dx).coerceIn(minW, maxW)
        }
        if (edge.south) {
            h = (resizeOrigin.height + dy).coerceIn(minH, maxH)
        }
        if (edge.west) {
            val right = resizeOrigin.minX + resizeOrigin.width
            w = (resizeOrigin.width - dx).coerceIn(minW, maxW)
            x = right - w
        }
        if (edge.north) {
            val bottom = resizeOrigin.minY + resizeOrigin.height
            h = (resizeOrigin.height - dy).coerceIn(minH, maxH)
            y = bottom - h
        }

        stage.x = x
        stage.y = y
        stage.width = w
        stage.height = h
    }

    fun minimize() {
        stage.isIconified = true
    }

    fun toggleMaximize() {
        if (stage.isFullScreen) return
        if (isMaximized) restore() else maximize()
    }

    fun maximize() {
        if (isMaximized || stage.isFullScreen) return
        if (!stage.isIconified) rememberNormalBounds()
        val bounds = screenForStage().visualBounds
        // Marked first, so that whoever follows the bounds of the normal state skips the ones set below.
        stage.isMaximized = true
        stage.x = bounds.minX
        stage.y = bounds.minY
        stage.width = bounds.width
        stage.height = bounds.height
    }

    fun restore() {
        if (!isMaximized) return
        val x = normalX
        val y = normalY
        val width = normalWidth
        val height = normalHeight
        stage.isMaximized = false
        // A value the stage never had in its normal state is left to the window system.
        x?.let { stage.x = it }
        y?.let { stage.y = it }
        width?.let { stage.width = it }
        height?.let { stage.height = it }
    }

    fun close() {
        stage.close()
    }

    private fun followNormalBounds() {
        if (!stage.isShowing) {
            rememberNormalBounds()
        } else if (isNormal()) {
            // The window system may report the bounds of a window it maximizes before it says that the window is
            // maximized, so they are taken over only after the whole change has arrived.
            Platform.runLater { if (isNormal()) rememberNormalBounds() }
        }
    }

    private fun isNormal(): Boolean = !stage.isMaximized && !stage.isFullScreen && !stage.isIconified

    private fun rememberNormalBounds() {
        stage.x.takeIf { it.isFinite() }?.let { normalX = it }
        stage.y.takeIf { it.isFinite() }?.let { normalY = it }
        stage.width.takeIf { it.isFinite() }?.let { normalWidth = it }
        stage.height.takeIf { it.isFinite() }?.let { normalHeight = it }
    }

    /** The screen that shows most of the window, the primary one if none shows any of it. */
    private fun screenForStage(): Screen {
        val screens = Screen.getScreens()
        val window = Rectangle2D(
            stage.x,
            stage.y,
            stage.width.coerceAtLeast(1.0),
            stage.height.coerceAtLeast(1.0),
        )
        return screens.getOrNull(indexOfLargestOverlap(window, screens.map { it.bounds })) ?: Screen.getPrimary()
    }
}
