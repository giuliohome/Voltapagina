package com.giuliohome.voltapagina.ui

import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StageTest {

    private val edges = Edges(top = 32.dp, bottom = 24.dp)

    /** Dal telefono più piccolo a un tablet, in piedi e di traverso, e la metà di uno schermo diviso. */
    private val screens = listOf(320 to 569, 360 to 800, 411 to 914, 600 to 960, 673 to 841, 800 to 1280, 411 to 480)
        .flatMap { (short, long) -> listOf(DpSize(short.dp, long.dp), DpSize(long.dp, short.dp)) }

    @Test
    fun `tutto sta nello schermo, su qualunque telefono`() = onEveryScreen { size, stage ->
        for (part in listOf(stage.window, stage.corner, stage.words, stage.page, stage.number, stage.controls)) {
            assertTrue("$part esce da $size", part.left >= 0.dp && part.top >= edges.top && part.right <= size.width && part.bottom <= size.height - edges.bottom)
            assertTrue("$part è vuoto in $size", part.width > 0.dp && part.height > 0.dp)
        }
    }

    @Test
    fun `la finestra ha la forma della foto, e niente le sta sopra`() = onEveryScreen { size, stage ->
        assertEquals("$size", if (stage.isWide) 4f / 3 else 3f / 4, stage.window.width / stage.window.height, 0.001f)
        assertApart(stage.window, stage.words)
        assertApart(stage.sheet, stage.controls)
        assertApart(stage.corner, stage.controls)
    }

    @Test
    fun `per le parole resta sempre un bello spazio`() = onEveryScreen { size, stage ->
        assertTrue("${stage.words} in $size", stage.words.width >= 160.dp && stage.words.height >= 160.dp)
    }

    @Test
    fun `con i tasti di Android di lato non ci finisce sotto niente`() {
        val stage = stageFor(DpSize(914.dp, 411.dp), Edges(left = 40.dp, right = 48.dp))
        assertTrue(stage.window.left >= 40.dp && stage.page.left >= 40.dp)
        assertTrue(stage.controls.right <= 866.dp && stage.words.right <= 866.dp)
    }

    private fun onEveryScreen(check: (DpSize, Stage) -> Unit) = screens.forEach { check(it, stageFor(it, edges)) }

    private fun assertApart(one: DpRect, other: DpRect) =
        assertTrue("$one e $other", one.right <= other.left || other.right <= one.left || one.bottom <= other.top || other.bottom <= one.top)
}
