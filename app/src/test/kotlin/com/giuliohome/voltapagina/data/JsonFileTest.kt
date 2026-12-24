package com.giuliohome.voltapagina.data

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class JsonFileTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "tone.json") }
    private val saved by lazy { JsonFile(file, Tone.serializer(), Dispatchers.Unconfined) }

    @Test
    fun `un file rovinato è come se non ci fosse`() = runTest {
        assertNull("Non c'è", saved.read())
        for (text in listOf("", """{"rate":1""", """{"rate":"forte"}""")) {
            file.writeText(text)
            assertNull(text, saved.read())
        }
    }

    @Test
    fun `una scrittura che fallisce lascia il file di prima`() = runTest {
        saved.write(Tone(rate = 1.5f))
        // Dove va la bozza c'è una cartella: è come se non ci fosse più spazio.
        File("$file.tmp").mkdir()
        saved.write(Tone(rate = 2f))

        assertEquals(Tone(rate = 1.5f), saved.read())
    }
}
