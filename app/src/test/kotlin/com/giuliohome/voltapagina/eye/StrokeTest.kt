package com.giuliohome.voltapagina.eye

import org.junit.Assert.assertEquals
import org.junit.Test

class StrokeTest {

    /** Una riga ad arco: ai lati sta 20 punti più in basso che in mezzo. */
    private val arch = Stroke(left = 100f, right = 300f, thickness = 10f, curve = doubleArrayOf(50.0, 0.0, 20.0))

    @Test
    fun `la linea di mezzo segue la curva`() {
        assertEquals(70f, arch.middleAt(100f), 0f)
        assertEquals(55f, arch.middleAt(150f), 0f)
        assertEquals(50f, arch.middleAt(200f), 0f)
        assertEquals(70f, arch.middleAt(300f), 0f)
    }

    @Test
    fun `oltre la fine continua diritta`() {
        assertEquals("In fondo scende di due punti ogni cinque", 0.4f, arch.slopeAt(300f), 0.001f)

        assertEquals(74f, arch.middleAt(310f), 0.001f)
        assertEquals(78f, arch.middleAt(320f), 0.001f)
        assertEquals("Prima dell'inizio è lo stesso", 74f, arch.middleAt(90f), 0.001f)
    }

    @Test
    fun `quanto pende si misura da un capo all'altro`() {
        val leaning = Stroke(left = 100f, right = 300f, thickness = 10f, curve = doubleArrayOf(50.0, 10.0, 20.0))

        assertEquals("La curva da sola non fa pendere", 0f, arch.slope, 0f)
        assertEquals("Scende di 20 punti in 200", 0.1f, leaning.slope, 0.001f)
    }
}
