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

package org.pcsoft.framework.panelium.chrome

import javafx.geometry.Rectangle2D
import javafx.scene.Scene
import javafx.scene.control.Button
import javafx.scene.layout.Region
import javafx.stage.Stage
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.pcsoft.framework.panelium.chrome.internal.ResizeEdge
import org.pcsoft.framework.panelium.chrome.internal.indexOfLargestOverlap
import org.pcsoft.framework.panelium.chrome.support.AbstractChromeUiTest

/**
 * Covers the window operations that [org.pcsoft.framework.panelium.chrome.internal.WindowOps]
 * performs for a framed stage: move, edge and corner resize inside the size constraints, the
 * `resizable = false` lock, minimize, maximize onto the work area, restore and the full-screen
 * caption toggle.
 */
class WindowOperationsTest : AbstractChromeUiTest() {

    /**
     * Use case: the user drags the caption, so the window origin follows the pointer delta while
     * width and height stay untouched.
     */
    @Test
    fun `move shifts the window origin by the pointer delta`() {
        val (pane, stage) = showChromeStage()
        val ops = pane.windowOps!!

        val startX = onFx { stage.x }
        val startY = onFx { stage.y }
        val width = onFx { stage.width }

        onFx {
            ops.startMove(500.0, 500.0)
            ops.moveTo(560.0, 540.0)
        }

        assertEquals(startX + 60.0, onFx { stage.x }, 0.5)
        assertEquals(startY + 40.0, onFx { stage.y }, 0.5)
        assertEquals(width, onFx { stage.width }, 0.5)
    }

    /**
     * Use case: the user drags the caption of a maximized window. It gets its normal size back below the pointer,
     * which keeps its relative place in the caption, and follows the pointer from there.
     */
    @Test
    fun `dragging a maximized window restores it below the pointer`() {
        val (pane, stage) = showChromeStage()
        val ops = pane.windowOps!!
        val width = onFx { stage.width }
        val height = onFx { stage.height }
        onFx { ops.maximize() }
        pumpFx()
        val pressX = onFx { stage.x + stage.width * 0.25 }
        val pressY = onFx { stage.y + 10.0 }

        onFx {
            ops.startMove(pressX, pressY)
            ops.restoreForMove(pressX + 40.0, pressY + 30.0)
        }

        assertFalse(onFx { stage.isMaximized })
        assertEquals(width, onFx { stage.width }, 0.5)
        assertEquals(height, onFx { stage.height }, 0.5)
        assertEquals(pressX + 40.0 - width * 0.25, onFx { stage.x }, 0.5)
        assertEquals(pressY + 30.0 - 10.0, onFx { stage.y }, 0.5)

        val x = onFx { stage.x }
        val y = onFx { stage.y }
        onFx { ops.moveTo(pressX + 60.0, pressY + 45.0) }
        assertEquals(x + 20.0, onFx { stage.x }, 0.5)
        assertEquals(y + 15.0, onFx { stage.y }, 0.5)
    }

    /**
     * Use case: a maximized window whose user must not maximize or restore it stays where it is when it is dragged.
     */
    @Test
    fun `dragging does not restore a window that is not maximizable`() {
        val (pane, stage) = showChromeStage()
        val ops = pane.windowOps!!
        onFx {
            ops.maximize()
            pane.isMaximizable = false
        }
        pumpFx()
        val width = onFx { stage.width }

        onFx {
            ops.startMove(200.0, 10.0)
            ops.restoreForMove(240.0, 60.0)
        }

        assertTrue(onFx { stage.isMaximized })
        assertEquals(width, onFx { stage.width }, 0.5)
    }

    /**
     * Use case: dragging the east edge widens the window; dragging past the minimum width clamps
     * the width at `Stage.minWidth` instead of collapsing the window.
     */
    @Test
    fun `east edge resize grows the window and honours the minimum width`() {
        val (pane, stage) = showChromeStage()
        val ops = pane.windowOps!!
        onFx { stage.minWidth = 300.0 }

        onFx {
            ops.startResize(400.0, 400.0)
            ops.resize(ResizeEdge.E, 520.0, 400.0)
        }
        assertEquals(600.0, onFx { stage.width }, 0.5)

        onFx {
            ops.startResize(400.0, 400.0)
            ops.resize(ResizeEdge.E, 0.0, 400.0)
        }
        assertEquals(300.0, onFx { stage.width }, 0.5)
    }

    /**
     * Use case: dragging the north-west corner moves the top-left corner while keeping the
     * bottom-right corner of the window anchored.
     */
    @Test
    fun `north-west corner resize keeps the opposite corner anchored`() {
        val (pane, stage) = showChromeStage()
        val ops = pane.windowOps!!
        onFx {
            stage.minWidth = 100.0
            stage.minHeight = 100.0
        }

        val right = onFx { stage.x + stage.width }
        val bottom = onFx { stage.y + stage.height }

        onFx {
            ops.startResize(stage.x, stage.y)
            ops.resize(ResizeEdge.NW, stage.x - 40.0, stage.y - 20.0)
        }

        assertEquals(right, onFx { stage.x + stage.width }, 0.5)
        assertEquals(bottom, onFx { stage.y + stage.height }, 0.5)
    }

    /**
     * Use case: a non-resizable window ignores every resize drag, so its bounds stay exactly as
     * they were.
     */
    @Test
    fun `resize is a no-op while the stage is not resizable`() {
        val (pane, stage) = showChromeStage()
        val ops = pane.windowOps!!
        onFx { stage.isResizable = false }

        val width = onFx { stage.width }
        val height = onFx { stage.height }

        onFx {
            ops.startResize(400.0, 400.0)
            ops.resize(ResizeEdge.SE, 480.0, 470.0)
        }

        assertEquals(width, onFx { stage.width }, 0.5)
        assertEquals(height, onFx { stage.height }, 0.5)
    }

    /**
     * Use case: pressing the minimize button iconifies the stage.
     */
    @Test
    fun `minimize iconifies the stage`() {
        val (pane, stage) = showChromeStage()
        onFx { pane.windowOps!!.minimize() }
        assertTrue(onFx { stage.isIconified })
    }

    /**
     * Use case: maximize expands the window onto the current screen's visual bounds (the work
     * area, excluding the task bar) and restore returns it to the previous rectangle.
     */
    @Test
    fun `maximize fills the work area and restore returns the previous bounds`() {
        val (pane, stage) = showChromeStage()
        val ops = pane.windowOps!!

        val originX = onFx { stage.x }
        val originWidth = onFx { stage.width }
        val visual = onFx { javafx.stage.Screen.getPrimary().visualBounds }

        onFx { ops.maximize() }
        assertTrue(onFx { stage.isMaximized })
        assertTrue(ops.isMaximized)
        assertEquals(visual.width, onFx { stage.width }, 1.0)
        assertEquals(visual.height, onFx { stage.height }, 1.0)

        onFx { ops.restore() }
        assertFalse(onFx { stage.isMaximized })
        assertFalse(ops.isMaximized)
        assertEquals(originX, onFx { stage.x }, 0.5)
        assertEquals(originWidth, onFx { stage.width }, 0.5)
    }

    /**
     * Use case: an application that remembers the bounds of the normal state follows the stage and skips the changes of a
     * maximized one, so the stage has to be marked as maximized before its bounds change.
     */
    @Test
    fun `maximize marks the stage as maximized before its bounds change`() {
        val (pane, stage) = showChromeStage()
        val changesWhileNormal = mutableListOf<String>()

        onFx {
            listOf(stage.xProperty(), stage.yProperty(), stage.widthProperty(), stage.heightProperty())
                .forEach { property ->
                    property.addListener { _, _, value ->
                        if (!stage.isMaximized) changesWhileNormal += "${property.name}=$value"
                    }
                }
            pane.windowOps!!.maximize()
        }
        pumpFx()

        assertEquals(emptyList<String>(), changesWhileNormal)
    }

    /**
     * Use case: a window is maximized on the stage itself, for instance restored that way at the start of an
     * application; the frame knows it is maximized, and toggling brings it back to normal.
     */
    @Test
    fun `a maximized state set on the stage counts as maximized and can be toggled back`() {
        val (pane, stage) = showChromeStage()
        val ops = pane.windowOps!!

        onFx { stage.isMaximized = true }
        pumpFx()

        assertTrue(onFx { ops.isMaximized })

        onFx { ops.toggleMaximize() }
        pumpFx()

        assertFalse(onFx { stage.isMaximized })
        assertFalse(onFx { ops.isMaximized })
    }

    /**
     * Use case: an application was closed maximized and starts that way again: it gives the window its normal bounds
     * and the maximized state before showing it. "Restore" of the caption bar brings the window back to these bounds.
     */
    @Test
    fun `a window shown maximized is restored to the bounds it was given before`() {
        val (pane, stage) = showMaximizedStage {
            x = 120.0
            y = 90.0
            width = 480.0
            height = 320.0
        }

        onFx { (pane.lookup(".chrome-button.max-restore") as Button).fire() }
        pumpFx()

        assertFalse(onFx { stage.isMaximized })
        assertBounds(stage, 120.0, 90.0, 480.0, 320.0)
    }

    /**
     * Use case: the window is shown maximized with a remembered size but no position, as after a screen was removed;
     * restoring it brings back the size.
     */
    @Test
    fun `a window shown maximized without a position is restored to its size`() {
        val (pane, stage) = showMaximizedStage {
            width = 480.0
            height = 320.0
        }

        onFx { pane.windowOps!!.restore() }
        pumpFx()

        assertEquals(480.0, onFx { stage.width }, 0.5)
        assertEquals(320.0, onFx { stage.height }, 0.5)
    }

    /**
     * Use case: the window system maximizes a shown window, for instance with a key of the system, and reports the new
     * bounds before the maximized state; restoring returns to the bounds from before.
     */
    @Test
    fun `bounds reported before the maximized state do not replace the normal ones`() {
        val (pane, stage) = showChromeStage()

        onFx {
            stage.x = 0.0
            stage.y = 0.0
            stage.width = 900.0
            stage.height = 700.0
            stage.isMaximized = true
        }
        pumpFx()
        onFx { pane.windowOps!!.restore() }
        pumpFx()

        assertBounds(stage, 120.0, 90.0, 480.0, 320.0)
    }

    /**
     * Use case: the window was maximized by the frame, restored by the window system, moved and resized, and then
     * maximized by the window system; restoring returns to where it was last, not to where it was first.
     */
    @Test
    fun `restore returns to the latest bounds after a later maximize from outside`() {
        val (pane, stage) = showChromeStage()
        val ops = pane.windowOps!!

        onFx { ops.maximize() }
        pumpFx()
        onFx { stage.isMaximized = false }
        pumpFx()
        onFx {
            stage.x = 200.0
            stage.y = 150.0
            stage.width = 500.0
            stage.height = 300.0
        }
        pumpFx()
        onFx { stage.isMaximized = true }
        pumpFx()
        onFx { ops.restore() }
        pumpFx()

        assertBounds(stage, 200.0, 150.0, 500.0, 300.0)
    }

    /**
     * Use case: a window spanning two screens is maximized onto the one that shows most of it.
     */
    @Test
    fun `the screen showing most of the window wins`() {
        val screens = listOf(Rectangle2D(0.0, 0.0, 1000.0, 800.0), Rectangle2D(1000.0, 0.0, 1000.0, 800.0))

        assertEquals(1, indexOfLargestOverlap(Rectangle2D(900.0, 100.0, 500.0, 300.0), screens))
        assertEquals(0, indexOfLargestOverlap(Rectangle2D(600.0, 100.0, 500.0, 300.0), screens))
    }

    /**
     * Use case: a window that is on no screen at all has no screen of its own, so the primary one is used.
     */
    @Test
    fun `a window outside of every screen overlaps none`() {
        val screens = listOf(Rectangle2D(0.0, 0.0, 1000.0, 800.0))

        assertEquals(-1, indexOfLargestOverlap(Rectangle2D(5000.0, 5000.0, 500.0, 300.0), screens))
        assertEquals(-1, indexOfLargestOverlap(Rectangle2D(100.0, 100.0, 500.0, 300.0), emptyList()))
    }

    /** Shows a framed stage that gets its bounds from [place] and the maximized state before it is shown. */
    private fun showMaximizedStage(place: Stage.() -> Unit): ChromeStage {
        val shown = onFx {
            val pane = ChromePane(Region())
            val stage = Stage()
            stage.scene = Scene(pane)
            pane.attachStage(stage)
            stage.place()
            stage.isMaximized = true
            stage.show()
            ChromeStage(pane, stage)
        }
        trackStage(shown.stage)
        pumpFx()
        return shown
    }

    private fun assertBounds(stage: Stage, x: Double, y: Double, width: Double, height: Double) {
        assertEquals(x, onFx { stage.x }, 0.5, "x")
        assertEquals(y, onFx { stage.y }, 0.5, "y")
        assertEquals(width, onFx { stage.width }, 0.5, "width")
        assertEquals(height, onFx { stage.height }, 0.5, "height")
    }

    /**
     * Use case: entering full screen hides the caption bar entirely; leaving it brings the caption
     * back and shows it again.
     */
    @Test
    fun `full screen hides the caption bar and leaving it shows the caption again`() {
        val (pane, stage) = showChromeStage()

        onFx { stage.isFullScreen = true }
        pumpFx()
        assertFalse(onFx { pane.captionBar.isVisible }, "caption must be hidden in full screen")
        assertFalse(onFx { pane.captionBar.isManaged })

        onFx { stage.isFullScreen = false }
        pumpFx()
        assertTrue(onFx { pane.captionBar.isVisible }, "caption must return after full screen")
        assertTrue(onFx { pane.captionBar.isManaged })
    }
}
