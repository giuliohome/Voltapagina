package com.giuliohome.voltapagina.eye

import androidx.test.platform.app.InstrumentationRegistry
import com.giuliohome.voltapagina.page.Page
import com.giuliohome.voltapagina.page.PageBuilder
import com.giuliohome.voltapagina.page.contain
import com.giuliohome.voltapagina.page.languageOf
import java.util.Locale
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Per provare su foto proprie, che non vanno nel repository. Se nella cartella dell'app ci sono delle foto dentro `photos`,
 * scrive accanto a ognuna quello che leggerebbe, come se fossero le pagine di un libro una dopo l'altra. Scrive anche i tratti
 * trovati, nella forma che usano le prove di `page`.
 */
class OwnPhotosTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun scriveAccantoAOgniFotoQuelloCheLegge() {
        val photos = context.getExternalFilesDir("photos")!!.listFiles { file -> file.extension == "jpg" }.orEmpty().sorted()
        assumeTrue(photos.isNotEmpty())
        val eye = openEye(context)
        var book = ""
        val before = ArrayList<Page>()
        for (file in photos) {
            // «libro-1», «libro-2»: pagine dello stesso libro.
            val itsBook = file.nameWithoutExtension.substringBefore('-')
            if (itsBook != book) before.clear()
            book = itsBook

            val frame = Frame(photoFrom(file.readBytes())!!)
            val started = System.nanoTime()
            val glance = eye.glance(frame)
            val glanced = System.nanoTime()
            val isKnown = before.contain(glance.lines)
            val language = languageOf(glance.lines.joinToString(" "))
            val builder = PageBuilder(language ?: "it", before = before.toList(), usualWidth = glance.letterWidth)
            for (row in glance.layout.rows) builder.add(row, eye.read(glance.photo, row, language ?: "it"))
            val finished = System.nanoTime()
            val page = builder.page(isComplete = true)
            before += page
            val report = buildString {
                appendLine("foto ${frame.photo.width}×${frame.photo.height}, ${glance.layout.framing}, chiarezza ${"%.2f".format(glance.clarity)}, righe ${glance.layout.rows.size}, lettere alte ${"%.0f".format(glance.letterHeight)}")
                appendLine("sguardo ${(glanced - started) / 1_000_000} ms, lettura ${(finished - glanced) / 1_000_000} ms, lingua $language")
                appendLine("numero ${page.number}, resto «${page.leftover}», titoli ${page.heads}, già letta $isKnown, si riconosce ${listOf(page).contain(glance.lines)}")
                appendLine("----")
                page.sentences.forEach { appendLine(page.text.substring(it)) }
                appendLine("----")
                append(page.text)
            }
            file.resolveSibling("${file.nameWithoutExtension}.txt").writeText(report)
            file.resolveSibling("${file.nameWithoutExtension}.strokes").writeText(eye.strokesOf(glance))
        }
    }

    /** Un tratto per riga. Quelli delle lettere grandi sono in fondo, e cominciano con un asterisco. */
    private fun Eye.strokesOf(glance: Glance): String = buildString {
        val photo = glance.photo
        appendLine("${photo.width} ${photo.height}")
        val initials = glance.layout.rows.flatMap { it.strokes }.filter { it.isInitial }
        for (stroke in finder.find(photo).strokes + initials) {
            val reading = letters.read(photo, stroke)
            val middles = (0..8).joinToString(" ") { "%.1f".format(Locale.ROOT, stroke.middleAt(stroke.left + stroke.width * it / 8)) }
            val edges = reading.edges.joinToString(" ") { "%.0f".format(Locale.ROOT, it) }
            if (stroke.isInitial) append('*')
            appendLine("%.1f\t%.1f\t%.2f\t%s\t%.2f\t%s\t%s".format(Locale.ROOT, stroke.left, stroke.right, stroke.thickness, middles, reading.trust, edges, reading.text))
        }
    }
}
