package com.giuliohome.voltapagina

import java.io.File
import java.util.Properties
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * La promessa sulla privacy, messa alla prova: si guarda il manifesto finito, con dentro anche quello che ci mettono le
 * librerie. Se un aggiornamento ne porta una che vuole internet, qui ci si ferma.
 */
class ManifestTest {

    private val manifest: String = Properties()
        .apply { load(ManifestTest::class.java.getResourceAsStream("/com/android/tools/test_config.properties")) }
        .let { File(it.getProperty("android_merged_manifest")).readText() }

    @Test
    fun `chiede la fotocamera e nient'altro`() {
        val asked = Regex("""<uses-permission[^>]*?android:name="([^"]+)"""").findAll(manifest).map { it.groupValues[1] }
        // Questo lo aggiunge AndroidX: è un permesso dell'app verso sé stessa.
        assertEquals(listOf("android.permission.CAMERA"), asked.filterNot { it.endsWith(".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION") }.toList())
    }

    @Test
    fun `nessuna libreria parte da sola per contare chi usa l'app`() {
        for (word in listOf("telemetry", "analytics", "firebase", "measurement", "crashlytics", "com.google.android.gms", "EmojiCompatInitializer")) {
            assertFalse(word, manifest.contains(word, ignoreCase = true))
        }
    }
}
