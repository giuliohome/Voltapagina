package com.giuliohome.voltapagina.ui

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {

    @Test
    fun `la barra va dalla metà al doppio, con il normale in mezzo`() {
        assertEquals(0.5f, ratioAt(-1f), 0f)
        assertEquals(1f, ratioAt(0f), 0f)
        assertEquals(2f, ratioAt(1f), 0f)
        assertEquals(-1f, barOf(0.5f), 0.001f)
    }

    @Test
    fun `vicino al centro si torna al normale, e ogni valore si ritrova dov'era`() {
        assertEquals(1f, ratioAt(0.05f), 0f)
        for (step in 10..40) assertEquals(step / 20f, ratioAt(barOf(step / 20f)), 0.001f)
    }

    @Test
    fun `una lingua si chiama con il suo nome, nella lingua dell'app`() {
        assertEquals("Francese", languageName("fr", Locale.ITALIAN).asTitle(Locale.ITALIAN))
        assertEquals("Italian", languageName("it", Locale.ENGLISH).asTitle(Locale.ENGLISH))
    }

    @Test
    fun `una licenza andata a capo a ottanta colonne torna un testo che si legge`() {
        val license = "  MIT License\n \n   Permission is hereby\n   granted, free of charge.\n"

        assertEquals("MIT License\n\nPermission is hereby granted, free of charge.", license.rewrapped())
        assertEquals("Con le fini riga di Windows", license.rewrapped(), license.replace("\n", "\r\n").rewrapped())
    }
}
