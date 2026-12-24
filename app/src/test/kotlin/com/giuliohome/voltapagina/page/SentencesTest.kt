package com.giuliohome.voltapagina.page

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SentencesTest {

    private fun String.sentences() = sentencesIn(this).map { substring(it) }

    /** In [marked] una barra divide una frase dall'altra. */
    private fun check(marked: String) = assertEquals(marked, marked.replace(" | ", " ").sentences().joinToString(" | "))

    // ── Dove finisce una frase ──

    @Test
    fun `una frase finisce con il suo segno`() = check("Pioveva. | Che fare? | Niente! | Aspettare… | Poi smise.")

    @Test
    fun `un capoverso chiude la frase anche senza punto`() =
        assertEquals(listOf("Capitolo II", "Il ritorno", "Pioveva."), "Capitolo II\nIl ritorno\nPioveva.".sentences())

    @Test
    fun `le virgolette e le parentesi chiuse restano con la loro frase`() =
        check("«Andiamo.» | Uscì. | (Era tardi.) | “Dove?” | Pioveva. | „Wer?“ | Niemand.")

    @Test
    fun `nei dialoghi «disse» resta con la battuta`() {
        check("– Perché no? – disse. | – Andiamo!")
        check("«Perché no?» disse. | «Andiamo!» | Carlo sorrise.")
        check("—¿Por qué no? —dijo Juan. | —¡Vamos!")
    }

    @Test
    fun `in francese prima delle virgolette chiuse c'è uno spazio`() = check("« Viens ! » dit-il. | « Il pleut. » | Elle sortit.")

    @Test
    fun `dopo i puntini la frase può continuare`() = check("Era… strano, molto... strano. | Nessuno parlò... | Poi smise.")

    @Test
    fun `una riga di soli segni non è una frase`() =
        assertEquals(listOf("Pioveva.", "Poi smise."), "Pioveva.\n* * *\nPoi smise.".sentences())

    // ── Le abbreviazioni e i numeri ──

    @Test
    fun `le abbreviazioni e le iniziali non chiudono la frase`() {
        check("Il sig. Rossi e l'ing. Bianchi uscirono. | Pioveva.")
        check("Parlavano di J.R.R. Tolkien e di M. C. Escher. | Pioveva.")
        check("Vedi cap. XII, pag. 30. | Pioveva.")
        check("Mr. Darcy bowed. | Dr. Jekyll did not.")
    }

    @Test
    fun `davanti a un numero «n» è un'abbreviazione`() = check("Abitava al n. 12 di via Roma. | Era vecchio.")

    @Test
    fun `«no» e «me» non sono abbreviazioni`() {
        check("– No. | Non ci vengo.")
        check("Dillo a me. | Subito.")
    }

    @Test
    fun `in tedesco il punto dopo un numero non chiude la frase`() = check("Es war am 3. Mai 1840. | Es regnete.")

    @Test
    fun `un numero con il punto resta intero`() = check("Costava 3.500 lire. | Partì alle 10.30 del 1945. | Pioveva.")

    // ── Le frasi lunghissime ──

    /** Più o meno [letters] lettere senza neanche un segno. */
    private fun walk(letters: Int) = "cammina e ".repeat(letters / 10)

    @Test
    fun `una frase lunghissima si divide dove si riprende fiato`() {
        check("${walk(250)}si ferma; | poi riparte.")
        check("${walk(250)}si ferma, poi riparte.")
        check("${walk(450)}si ferma, | poi riparte.")
    }

    @Test
    fun `senza neanche una virgola si divide fra due parole`() {
        val pieces = walk(3000).sentences()

        assertTrue(pieces.all { it.length < 1000 })
        assertEquals(walk(3000).trim(), pieces.joinToString(" "))
    }

    @Test
    fun `la virgola di un numero non divide una frase lunghissima`() = check("${walk(450)}fa 3,5 chilometri.")

    // ── Una pagina intera ──

    @Test
    fun `le frasi coprono tutta la pagina, in ordine e senza ripetere niente`() {
        for (page in allPages()) {
            val text = page.read().text
            assertEquals(text.filterNot { it.isWhitespace() }, text.sentences().joinToString("").filterNot { it.isWhitespace() })
        }
    }
}
