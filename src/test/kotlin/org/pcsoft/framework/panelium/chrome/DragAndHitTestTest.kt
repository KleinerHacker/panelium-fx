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

import javafx.scene.control.Button
import javafx.scene.control.ContextMenu
import javafx.scene.input.MouseButton
import javafx.scene.input.MouseEvent
import javafx.scene.input.PickResult
import javafx.scene.layout.Pane
import javafx.scene.layout.Region
import javafx.stage.Window
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.pcsoft.framework.panelium.chrome.internal.CaptionHitTest
import org.pcsoft.framework.panelium.chrome.internal.WindowMenu
import org.pcsoft.framework.panelium.chrome.support.AbstractChromeUiTest

/**
 * Covers the caption drag / hit-test model: a plain caption background is a drag zone while an
 * interactive control passes through, the explicit `dragRegion` override wins over the heuristic,
 * a primary double-click on the caption maximizes the window, dragging it restores a maximized window
 * and a secondary click opens the window system menu.
 */
class DragAndHitTestTest : AbstractChromeUiTest() {

    /**
     * Use case: pressing empty caption background drags the window, but pressing a button in the
     * caption must reach the button instead of starting a window move.
     */
    @Test
    fun `plain background is a drag zone and an interactive control passes through`() {
        val captionBar = Pane()
        val background = Region()
        captionBar.children.add(background)
        val button = Button("Action")
        captionBar.children.add(button)

        assertTrue(CaptionHitTest.isDragZone(background, captionBar))
        assertFalse(CaptionHitTest.isDragZone(button, captionBar))
    }

    /**
     * Use case: a filled, interactive strip is forced to drag the window with
     * `setDragRegion(node, true)`, and an otherwise inert node is opted out with `false`.
     */
    @Test
    fun `explicit drag-region override wins over the interactivity heuristic`() {
        val captionBar = Pane()
        val interactive = Button("Draggable")
        val inert = Region()
        captionBar.children.addAll(interactive, inert)

        ChromeCaptionBar.setDragRegion(interactive, true)
        ChromeCaptionBar.setDragRegion(inert, false)

        assertTrue(CaptionHitTest.isDragZone(interactive, captionBar))
        assertFalse(CaptionHitTest.isDragZone(inert, captionBar))

        ChromeCaptionBar.setDragRegion(interactive, null)
        assertFalse(CaptionHitTest.isDragZone(interactive, captionBar))
    }

    /**
     * Use case: double-clicking the caption background maximizes a resizable window and toggles it
     * back to the previous bounds on the next double-click.
     */
    @Test
    fun `primary double-click on the caption toggles maximize`() {
        val (pane, stage) = showChromeStage()
        val captionBar = pane.captionBar

        onFx { fireCaptionClick(captionBar, MouseButton.PRIMARY, clickCount = 2) }
        pumpFx()
        assertTrue(onFx { stage.isMaximized }, "the first double-click must maximize")

        onFx { fireCaptionClick(captionBar, MouseButton.PRIMARY, clickCount = 2) }
        pumpFx()
        assertFalse(onFx { stage.isMaximized }, "the second double-click must restore")
    }

    /**
     * Use case: a double-click on a non-resizable window's caption must not maximize it.
     */
    @Test
    fun `double-click does not maximize a non-resizable window`() {
        val (pane, stage) = showChromeStage()
        onFx { stage.isResizable = false }

        onFx { fireCaptionClick(pane.captionBar, MouseButton.PRIMARY, clickCount = 2) }
        pumpFx()

        assertFalse(onFx { stage.isMaximized })
    }

    /**
     * Use case: the window system menu is rebuilt on every open so its entries reflect the current
     * state - it is not showing before [WindowMenu.show] and is showing afterwards.
     */
    @Test
    fun `window menu opens on demand`() {
        val (pane, stage) = showChromeStage()
        val menu = WindowMenu(pane.windowOps!!, stage)

        assertFalse(menu.isShowing)
        onFx { menu.show(pane.captionBar, 150.0, 120.0) }
        pumpFx()
        assertTrue(menu.isShowing)

        onFx { menu.hide() }
        pumpFx()
        assertFalse(menu.isShowing)
    }

    /** Use case: a resizable window that must not be maximized ignores a double click on its caption. */
    @Test
    fun `double-click does not maximize a window that is not maximizable`() {
        val (pane, stage) = showChromeStage()
        onFx { pane.isMaximizable = false }

        onFx { fireCaptionClick(pane.captionBar, MouseButton.PRIMARY, clickCount = 2) }
        pumpFx()

        assertFalse(onFx { stage.isMaximized })
    }

    /** Use case: the window menu offers no locked action; "close" stays. */
    @Test
    fun `window menu disables the locked entries`() {
        val (pane, stage) = showChromeStage()
        onFx {
            pane.isMinimizable = false
            pane.isMaximizable = false
        }
        val menu = WindowMenu(pane.windowOps!!, stage)

        onFx { menu.show(pane.captionBar, 150.0, 120.0) }
        pumpFx()
        val items = onFx { Window.getWindows().filterIsInstance<ContextMenu>().single { it.isShowing }.items }

        // Order of the entries: restore, move, size, minimize, maximize, separator, close.
        assertTrue(items[3].isDisable)
        assertTrue(items[4].isDisable)
        assertFalse(items[6].isDisable)

        onFx { menu.hide() }
    }

    /**
     * Use case: the user grabs the title bar of a maximized window and pulls. The window is restored with its normal
     * size, hangs below the pointer and moves on with it.
     */
    @Test
    fun `dragging the caption of a maximized window restores and moves it`() {
        val (pane, stage) = showChromeStage()
        val captionBar = pane.captionBar
        val width = onFx { stage.width }
        onFx { pane.windowOps!!.maximize() }
        pumpFx()
        val pressX = onFx { stage.x + stage.width / 2 }
        val pressY = onFx { stage.y + 12.0 }

        onFx {
            fireCaptionMouse(captionBar, MouseEvent.MOUSE_PRESSED, pressX, pressY, still = true)
            fireCaptionMouse(captionBar, MouseEvent.MOUSE_DRAGGED, pressX, pressY + 40.0, still = false)
        }
        pumpFx()

        assertFalse(onFx { stage.isMaximized })
        assertEquals(width, onFx { stage.width }, 0.5)
        // Grabbed in the middle, so the middle of the window stays below the pointer.
        assertEquals(pressX - width / 2, onFx { stage.x }, 0.5)
        val top = onFx { stage.y }
        assertTrue(top <= pressY + 40.0 - 12.0 && top > pressY - 40.0, "the caption stays at the pointer: $top")

        onFx { fireCaptionMouse(captionBar, MouseEvent.MOUSE_DRAGGED, pressX + 25.0, pressY + 55.0, still = false) }
        assertEquals(pressX + 25.0 - width / 2, onFx { stage.x }, 0.5)
        assertEquals(top + 15.0, onFx { stage.y }, 0.5)
    }

    /**
     * Use case: the pointer trembles while the caption of a maximized window is clicked. That is no drag, so the
     * window stays maximized.
     */
    @Test
    fun `a trembling click does not restore a maximized window`() {
        val (pane, stage) = showChromeStage()
        onFx { pane.windowOps!!.maximize() }
        pumpFx()

        onFx {
            fireCaptionMouse(pane.captionBar, MouseEvent.MOUSE_PRESSED, 200.0, 12.0, still = true)
            fireCaptionMouse(pane.captionBar, MouseEvent.MOUSE_DRAGGED, 201.0, 12.0, still = true)
        }
        pumpFx()

        assertTrue(onFx { stage.isMaximized })
    }

    private fun fireCaptionMouse(
        captionBar: javafx.scene.Node,
        type: javafx.event.EventType<MouseEvent>,
        screenX: Double,
        screenY: Double,
        still: Boolean,
    ) {
        val event = MouseEvent(
            type,
            12.0, 8.0, screenX, screenY,
            MouseButton.PRIMARY, 1,
            false, false, false, false,
            true, false, false,
            false, false, still,
            PickResult(captionBar, 12.0, 8.0),
        )
        captionBar.fireEvent(event)
    }

    private fun fireCaptionClick(captionBar: javafx.scene.Node, button: MouseButton, clickCount: Int) {
        val pick = PickResult(captionBar, 12.0, 8.0)
        val event = MouseEvent(
            MouseEvent.MOUSE_PRESSED,
            12.0, 8.0, 12.0, 8.0,
            button, clickCount,
            false, false, false, false,
            button == MouseButton.PRIMARY, false, button == MouseButton.SECONDARY,
            false, false, true,
            pick,
        )
        captionBar.fireEvent(event)
    }
}
