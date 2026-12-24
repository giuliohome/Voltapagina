package com.giuliohome.voltapagina.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Chi aggiorna l'app deve ritrovare le sue scelte: i nomi nel file non possono più cambiare. */
class SettingsTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `le scelte salvate dalla prima versione si ritrovano tutte`() = runTest {
        val file = """
            {"tone":{"voices":{"it":"paola"},"rate":1.5,"pitch":0.5},
            "language":"it","readsNotes":true,"givesHints":false,"showsText":true}
        """
        val tone = Tone(voices = mapOf("it" to "paola"), rate = 1.5f, pitch = 0.5f)

        assertEquals(Settings(tone, language = "it", readsNotes = true, givesHints = false, showsText = true), read(file))
    }

    @Test
    fun `quello che manca è come la prima volta, e quello che non conosce lo salta`() = runTest {
        assertEquals(Settings(language = "fr"), read("""{"language":"fr","theme":"dark"}"""))
    }

    private suspend fun read(json: String) =
        JsonFile(folder.newFile().apply { writeText(json) }, Settings.serializer(), Dispatchers.Unconfined).read()
}
