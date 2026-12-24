package com.giuliohome.voltapagina.data

import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "settings.json") }

    /** Come riaprire l'app. */
    private fun TestScope.opened() =
        SettingsStore(JsonFile(file, Settings.serializer(), StandardTestDispatcher(testScheduler)), backgroundScope)

    @Test
    fun `una scelta si ritrova alla prossima apertura`() = runTest {
        opened().change { copy(language = "fr", tone = Tone(rate = 1.5f)) }
        runCurrent()

        assertEquals(Settings(language = "fr", tone = Tone(rate = 1.5f)), opened().read())
    }

    @Test
    fun `cambiare idea si salva, anche tornando a com'era all'apertura`() = runTest {
        val store = opened()
        for (language in listOf("fr", null)) {
            store.change { copy(language = language) }
            runCurrent()
        }

        assertEquals(null, opened().read().language)
    }

    @Test
    fun `una scelta fatta prima di aver letto il file non cancella le altre`() = runTest {
        file.writeText("""{"language":"fr"}""")
        opened().change { copy(readsNotes = true) }
        runCurrent()

        assertEquals(Settings(language = "fr", readsNotes = true), opened().read())
    }

    @Test
    fun `un file rovinato non ferma l'app, e la scelta dopo si salva`() = runTest {
        file.writeText("""{"language":"f""")
        val store = opened()
        assertEquals(Settings(), store.read())

        store.change { copy(language = "fr") }
        runCurrent()
        assertEquals(Settings(language = "fr"), opened().read())
    }
}
