package com.giuliohome.voltapagina.page

import org.junit.Assert.assertEquals
import org.junit.Test

class SpokenTest {

    private fun check(written: String, spoken: String) = assertEquals(spoken, written.asSpoken())

    @Test
    fun `ogni lettera resta al suo posto`() {
        // La «İ» minuscola è lunga due.
        for (text in allPages().map { it.read().text } + "İZMİR – «l'OTTAVA città»") {
            assertEquals(text.lettersInPlace(), text.asSpoken().lettersInPlace())
        }
    }

    /** Con uno spazio per ogni segno: se una lettera si sposta, si vede. */
    private fun String.lettersInPlace() = map { if (it.isLetterOrDigit()) it.lowercaseChar() else ' ' }.joinToString("")

    // ── I trattini ──

    @Test
    fun `un trattino fra due pezzi di frase è una pausa`() {
        check("Vieni – disse lui – adesso", "Vieni , disse lui , adesso")
        check("the door—which was open", "the door,which was open")
    }

    @Test
    fun `dove la pausa c'è già il trattino sparisce`() = check("– Perché no? – disse.", "  Perché no?   disse.")

    @Test
    fun `dentro una parola il trattino resta`() = check("il Friuli-Venezia Giulia", "il Friuli-Venezia Giulia")

    @Test
    fun `accanto a un numero il trattino non è una pausa`() {
        check("la guerra del 1914–1918", "la guerra del 1914-1918")
        check("a -5 gradi", "a -5 gradi")
        check("–20 lire!", " 20 lire!")
    }

    // ── Le virgolette e gli apostrofi ──

    @Test
    fun `le virgolette non si dicono`() {
        for (quoted in listOf("«Vieni»", "“Vieni”", "„Vieni“", "\"Vieni\"", "‘Vieni’", "'Vieni'")) {
            check("$quoted, disse", " Vieni , disse")
        }
    }

    @Test
    fun `gli apostrofi restano, anche fra virgolette semplici`() {
        check("un po’ d’acqua e l'olio", "un po' d'acqua e l'olio")
        check("‘Don’t go,’ she said", " Don't go,  she said")
    }

    // ── Le maiuscole ──

    @Test
    fun `una parola tutta maiuscola si dice come le altre`() = check("L'ALBERGO DELLA CITTÀ", "L'albergo della città")

    @Test
    fun `in un titolo si dicono come le altre anche le parole corte`() {
        check("UN CASO DI COSCIENZA", "un caso di coscienza")
        check("TO BE OR NOT TO BE", "to be or not to be")
        check("ONCE UPON A TIME", "once upon a time")
        check("ALICE WAS beginning to get very tired", "alice was beginning to get very tired")
    }

    @Test
    fun `una sigla resta una sigla`() {
        for (text in listOf("la BBC e la CCCP", "in USA c'è la TV", "la serie A in TV")) check(text, text)
    }

    @Test
    fun `un numero romano resta un numero`() {
        check("Enrico VIII, nel secolo XVI", "Enrico VIII, nel secolo XVI")
        check("CAPITOLO VI", "capitolo VI")
        check("PART I", "part I")
    }
}
