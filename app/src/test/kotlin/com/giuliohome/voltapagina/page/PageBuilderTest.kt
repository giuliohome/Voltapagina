package com.giuliohome.voltapagina.page

import com.giuliohome.voltapagina.eye.Reading
import com.giuliohome.voltapagina.eye.Stroke
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class PageBuilderTest {

    /** Una pagina letta prima ancora di quella di prima: non c'entra più. */
    private val older = pageOf(head("La torre"), Line("Era tar-"))

    // ── Fra una riga e l'altra ──

    @Test
    fun `una parola spezzata si ricuce`() =
        assertEquals("un pendio lento e continuo; poi", pageOf("un pendio lento e conti-", "nuo; poi").text)

    @Test
    fun `un nome doppio tiene il suo trattino`() = assertEquals("in Emilia-Romagna", pageOf("in Emilia-", "Romagna").text)

    @Test
    fun `dopo un'elisione la parola si attacca`() {
        for (end in listOf("l'", "dell’", "quest'", "un'", "c'", "«L'", "non v'")) assertEquals("e ${end}era", pageOf("e $end", "era").text)
    }

    @Test
    fun `dopo una parola troncata c'è uno spazio`() {
        for (words in listOf("a' contadini", "un po' di pane", "de’ monti", "un po' alla volta")) {
            assertEquals(words, pageOf(*words.split(' ').toTypedArray()).text)
            assertEquals(words, pageOf(words).text)
        }
    }

    @Test
    fun `in inglese dopo un apostrofo lo spazio resta`() {
        for (words in listOf("the boys' attic", "goin' away", "an' I")) {
            assertEquals(words, pageOf(*words.split(' ').toTypedArray(), language = "en").text)
            assertEquals(words, pageOf(words, language = "en").text)
        }
    }

    // ── Dentro una riga ──

    @Test
    fun `lo spazio che manca dopo un apostrofo si aggiunge`() {
        assertEquals("dalle foci de' torrenti", pageOf("dalle foci de'torrenti").text)
        assertEquals("un po' di tempo", pageOf("un po'di tempo").text)
    }

    @Test
    fun `lo spazio di troppo dopo un'elisione si toglie`() =
        assertEquals("Mastr'Antonio bevve l'acqua, com’era d'uso", pageOf("Mastr' Antonio bevve l' acqua, com’ era d' uso").text)

    @Test
    fun `lo spazio che manca dopo un segno si aggiunge, ma non nelle sigle e nei numeri`() {
        assertEquals("Non vide nessuno! Guardò sotto il banco, e poi fuori. Niente.", pageOf("Non vide nessuno!Guardò sotto il banco,e poi fuori.Niente.").text)
        assertEquals("Alle 10:30 la S.p.A. pagò 1,5 lire", pageOf("Alle 10:30 la S.p.A. pagò 1,5 lire").text)
    }

    @Test
    fun `una virgoletta sta attaccata a quello che chiude`() {
        assertEquals("he said \"yes\" and left", pageOf("he said \" yes\" and left", language = "en").text)
        assertEquals("in it, \"and what is it?\" thought Alice", pageOf("in it, \" and what is it? \" thought Alice", language = "en").text)
        assertEquals("Si era aperta una riga prima", "\"Come in,\" she said", pageOf("\"Come", "in, \" she said", language = "en").text)
        assertEquals("thought Alice “without", pageOf("thought Alice“without", language = "en").text)
    }

    @Test
    fun `lo spazio che manca dopo il trattino di chi parla si aggiunge, ma non in spagnolo`() {
        assertEquals("– No, ragazzi, avete sbagliato.", pageOf("–No, ragazzi, avete sbagliato.").text)
        assertEquals("—No, muchachos.", pageOf("—No, muchachos.").text)
    }

    @Test
    fun `i segni che la rete non conosce tornano al loro posto`() {
        val spanish = pageOf("—iVálgame Dios! ;Ay! jNo le dije yo que", "iqué tarde es, y jno llueve! En las islas,", "jamás; ya veo el iPhone.", language = "es")
        assertEquals("—¡Válgame Dios! ¡Ay! ¡No le dije yo que ¡qué tarde es, y ¡no llueve! En las islas, jamás; ya veo el iPhone.", spanish.text)

        assertEquals("„Guten Tag“, sagte er, „und du?“", pageOf(",,Guten Tag“, sagte er, ,und du?“", language = "de").text)
        assertEquals("i ragazzi", pageOf("i ragazzi").text)
    }

    @Test
    fun `i segni a margine e i numerini delle note spariscono`() {
        assertEquals("la costiera e i monti, dice. Poi", pageOf("| la costiera¹ e i monti2, dice.³ Poi ~").text)
        assertEquals("«Andiamo.» Poi uscì", pageOf("«Andiamo.»2 Poi uscì").text)
    }

    @Test
    fun `i numeri che non sono note restano`() {
        for (text in listOf("l'art.18 dello Statuto", "un terreno di 90 m²")) assertEquals(text, pageOf(text).text)
    }

    @Test
    fun `una riga letta male si salta`() =
        assertEquals("Uscì di casa. Pioveva.", pageOf(Line("Uscì di casa."), Line("rn lcl ì", trust = 0.3f), Line("Pioveva.")).text)

    @Test
    fun `due lettere incerte sono sporco, ma non se fanno un numero romano`() {
        assertEquals("Pioveva.", pageOf(Line("rn", scale = 2f, trust = 0.5f), Line("Pioveva.")).text)
        assertEquals("II\nPioveva.", pageOf(Line("II", scale = 2f, trust = 0.5f), Line("Pioveva.")).text)
    }

    // ── I capoversi ──

    @Test
    fun `un rientro, uno spazio o una riga corta aprono un capoverso`() {
        assertEquals("Uscì di casa. Pioveva.", pageOf("Uscì di casa.", "Pioveva.").text)
        assertEquals("Uscì di casa.\nPioveva.", pageOf(Line("Uscì di casa."), Line("Pioveva.", indent = 1f)).text)
        assertEquals("Uscì di casa.\nPioveva.", pageOf(Line("Uscì di casa."), Line("Pioveva.", gap = 2f)).text)
        assertEquals("Uscì di casa.\nPioveva.", pageOf(Line("Uscì di casa.", shortfall = 10f), Line("Pioveva.")).text)
    }

    @Test
    fun `a metà di una frase non si va a capo`() =
        assertEquals("Uscì senza ombrello.", pageOf(Line("Uscì", shortfall = 10f), Line("senza ombrello.", indent = 1f)).text)

    @Test
    fun `da una colonna all'altra il discorso continua`() =
        assertEquals("Uscì di casa. Pioveva.", pageOf(Line("Uscì di casa."), Line("Pioveva.", gap = null)).text)

    @Test
    fun `se il testo non arriva al margine, una riga un po' corta non chiude il capoverso`() =
        assertEquals("Uscì di casa. Pioveva.", pageOf(Line("Uscì di casa.", shortfall = 5f), Line("Pioveva."), isJustified = false).text)

    @Test
    fun `dopo una riga di asterischi comincia un capoverso`() {
        val stars = Line("* * *", indent = 5f, shortfall = 5f)

        assertEquals("Uscì di casa.\nIl giorno dopo pioveva.", pageOf(Line("Uscì di casa."), stars, Line("Il giorno dopo pioveva.")).text)
    }

    @Test
    fun `un titolo finisce lì, anche se il testo comincia senza rientro`() =
        assertEquals("Il ritorno\nPioveva.", pageOf(head("Il ritorno", scale = 1.4f), Line("Pioveva.")).text)

    @Test
    fun `in una pagina di battute brevi ognuna è un capoverso`() {
        val lines = listOf("– Vieni?", "– No.", "– Perché no?", "– Perché piove.", "– E allora?", "– Allora resto a casa.")
        val found = FoundPage(1000, 1000, lines.mapIndexed { index, text -> strokeOf(text, index) to readingOf(text) })

        assertEquals(lines.joinToString("\n"), found.read().text)
    }

    // ── La lettera grande di un capitolo ──

    /**
     * Come si legge un capitolo che comincia con la lettera grande [letter] e poi [line]. [space] è quanto la prima riga le sta
     * più lontana delle altre, [trust] quanto la rete è sicura della lettera.
     */
    private fun chapter(letter: String, line: String, space: Float = 0f, language: String = "it", trust: Float = 1f) =
        pageOf(Line(line, indent = space, initial = Reading(letter, floatArrayOf(40f, 90f), trust)), language = language).text

    @Test
    fun `la lettera grande è l'inizio della prima parola`() {
        assertEquals("Quel ramo del lago", chapter("Q", "uel ramo del lago"))
        assertEquals("L'anno dopo", chapter("L", "'anno dopo"))
        assertEquals("ALICE WAS beginning", chapter("A", "LICE WAS beginning", language = "en"))
        assertEquals("Egli venne", chapter("E", "gli venne"))
        assertEquals("After dinner", chapter("A", "fter dinner", language = "en"))
    }

    @Test
    fun `se è una parola da sola resta da sola`() {
        assertEquals("A un tratto", chapter("A", "un tratto"))
        assertEquals("E venne il giorno", chapter("E", "venne il giorno"))
        assertEquals("I promessi sposi", chapter("I", "promessi sposi"))
        assertEquals("È notte", chapter("È", "notte"))
        assertEquals("A Renzo non piaceva", chapter("A", "Renzo non piaceva"))
        assertEquals("I saw him", chapter("I", "saw him", language = "en"))
        assertEquals("Lo spazio si vede", "E sasso dopo sasso", chapter("E", "sasso dopo sasso", space = 0.3f))
    }

    @Test
    fun `dopo la lettera grande una «l» può sembrare una «I»`() {
        assertEquals("Alla fine", chapter("A", "Ila fine"))
        assertEquals("Il giorno dopo", chapter("I", "I giorno dopo"))
        assertEquals("Ma in maiuscolo è proprio una I", "DI NOTTE", chapter("D", "I NOTTE"))
    }

    @Test
    fun `un ornamento non è una lettera, ma una lettera chiara non si salta mai`() {
        assertEquals("Renzo non rispose", chapter("S", "Renzo non rispose", trust = 0.65f))
        assertEquals("B Banana", chapter("B", "Banana"))
    }

    @Test
    fun `la lettera grande non è il numero della pagina, e apre un capoverso`() {
        val first = Line("a notte era", initial = Reading("L", floatArrayOf(40f, 90f), 1f))
        assertEquals("La notte era fredda." to null, pageOf(first, Line("fredda.")).let { it.text to it.number })

        val second = Line("un tratto si alzò.", initial = Reading("A", floatArrayOf(40f, 90f), 1f))
        assertEquals("Uscì di casa\nA un tratto si alzò.", pageOf(Line("Uscì di casa"), second).text)
    }

    @Test
    fun `nel maiuscoletto certe lettere sembrano piccole`() {
        assertEquals("ALICE WAS", pageOf("ALICE WAs", language = "en").text)
        assertEquals("ERANO SOTTO LA CASA DELL'UOMO", pageOf("ERANo sOTTO LA CAsA DELL'UoMO").text)
        for (text in listOf("i vecchi CDs di Ivo", "Io e McCoy", "L'uomo e Oz")) assertEquals(text, pageOf(text).text)
    }

    @Test
    fun `in una parola uno zero è una «o»`() {
        val right = mapOf("il pozz0." to "il pozzo.", "un p0ZZ0 e" to "un pozzo e", "a pOZZO," to "a pozzo,", "R0MA" to "ROMA")
        for ((seen, printed) in right) assertEquals(printed, pageOf(seen).text)
        for (text in listOf("il gas CO2", "nel 1900", "la B10", "quota 0")) assertEquals(text, pageOf(text).text)
    }

    // ── In cima e in fondo ──

    @Test
    fun `il numero della pagina non si legge, ma si ricorda`() {
        for ((printed, number) in listOf("25" to 25, "– 25 –" to 25, "xii" to 12, "XIV" to 14)) checkNumber(printed, number)
    }

    @Test
    fun `il numero della pagina può essere vicino al testo`() = assertEquals(25, pageOf("Pioveva.", "25").number)

    @Test
    fun `accanto al numero può esserci il titolo, in cima come in fondo`() = checkNumber("Il castello              89", number = 89)

    private fun checkNumber(printed: String, number: Int) {
        for (page in listOf(pageOf(head(printed), Line("Pioveva.")), pageOf(Line("Pioveva."), foot(printed)))) {
            assertEquals("Pioveva.", page.text)
            assertEquals(number, page.number)
        }
    }

    @Test
    fun `il numero di un capitolo si legge, e non è quello della pagina`() {
        val page = pageOf(head("II", scale = 2f), Line("Pioveva.", indent = 1f), foot("25"))

        assertEquals("II\nPioveva.", page.text)
        assertEquals(25, page.number)
    }

    @Test
    fun `«vi» attaccato al testo non è un numero romano`() = assertEquals("Venne a salutarvi.", pageOf("Venne a salutar-", "vi.").text)

    @Test
    fun `i numeri dei versi, a margine, non si leggono`() {
        val numbers = arrayOf(Line("3", gap = null), Line("6"), Line("9"))

        assertEquals("mi ritrovai per una selva oscura", pageOf(Line("mi ritrovai per una selva oscura"), *numbers).text)
    }

    @Test
    fun `un titolo corrente si legge solo la prima volta`() {
        val first = pageOf(head("Il castello"), Line("Pioveva.", indent = 1f))
        assertEquals("Il castello\nPioveva.", first.text)

        assertEquals("Poi smise.", pageOf(head("Il castello"), Line("Poi smise."), before = listOf(older, first)).text)
    }

    @Test
    fun `un titolo più piccolo del testo non si legge mai`() {
        assertEquals("Pioveva.", pageOf(head("Il castello", scale = 0.8f), Line("Pioveva.")).text)
        assertEquals("Le maiuscole sono più alte", "Pioveva.", pageOf(head("IL CASTELLO"), Line("Pioveva.")).text)
    }

    @Test
    fun `il titolo di un capitolo si legge anche se è tutto maiuscolo`() =
        assertEquals("PARTE PRIMA\nPioveva.", pageOf(head("PARTE PRIMA", scale = 1.25f), Line("Pioveva.", indent = 1f)).text)

    @Test
    fun `il numero può stare accanto all'ultima riga del testo`() {
        val page = pageOf(Line("i passi"), Line("sulla ghiaia.", beside = "12"))
        assertEquals("i passi sulla ghiaia.", page.text)
        assertEquals(12, page.number)
        // In fondo, ma staccato: è il titolo corrente.
        assertEquals("i passi", pageOf(Line("i passi"), Line("Il ritorno", gap = 2f, beside = "12")).text)
    }

    @Test
    fun `una pagina con solo un titolo si legge`() = assertEquals("PARTE PRIMA", pageOf(head("PARTE PRIMA")).text)

    @Test
    fun `dopo «Capitolo 1» si legge anche «Capitolo 2»`() {
        val first = pageOf(head("Capitolo 1", scale = 1.4f), Line("Pioveva.", indent = 1f))

        val second = pageOf(head("Capitolo 2", scale = 1.4f), Line("Poi smise.", indent = 1f), before = listOf(first))
        assertEquals("Capitolo 2\nPoi smise.", second.text)
    }

    @Test
    fun `una riga piena in cima è già il testo, anche se sembra piccola`() =
        assertEquals("Pioveva.\nPoi smise.", pageOf(Line("Pioveva.", scale = 0.9f), Line("Poi smise.", gap = 2f)).text)

    @Test
    fun `una battuta in cima alla pagina non è un titolo corrente`() {
        for (reply in listOf("– No.", "– Perché?")) {
            // Di sbieco può sembrare un po' staccata dal testo.
            val first = pageOf(Line(reply, shortfall = 10f), Line("Pioveva.", gap = 1.3f))
            assertEquals("$reply\nPioveva.", first.text)

            val second = pageOf(Line(reply, shortfall = 10f), Line("Poi smise.", gap = 1.3f), before = listOf(first))
            assertEquals("$reply\nPoi smise.", second.text)
        }
    }

    // ── Le note ──

    @Test
    fun `le note si leggono solo se si vuole`() {
        val lines = arrayOf(Line("Pioveva."), note("¹Dalla parte di Lecco,"), note("dice il Rossi."))

        assertEquals("Pioveva.", pageOf(*lines).text)
        assertEquals("Pioveva.\nDalla parte di Lecco, dice il Rossi.", pageOf(*lines, readsNotes = true).text)
    }

    @Test
    fun `il numerino di una nota può sembrare un'altra cosa`() {
        for (note in listOf("IVedi più avanti.", "'Così nella prima edizione.", "iMoneta d'argento.")) {
            assertEquals("il testo", pageOf(Line("il testo"), note(note)).text)
        }
        assertEquals("il testo\nIl nome", pageOf(Line("il testo"), note("Il nome")).text)
    }

    @Test
    fun `le note si saltano anche se si è visto solo il numerino nel testo`() =
        assertEquals("Pioveva da tre giorni.", pageOf(Line("Pioveva¹ da tre giorni."), note("Dalla parte di Lecco.")).text)

    @Test
    fun `dopo le note della pagina a sinistra si legge quella a destra`() =
        assertEquals("Pioveva. Poi smise.", pageOf(Line("Pioveva."), note("¹Dalla parte di Lecco."), Line("Poi smise.", gap = null)).text)

    // ── Da una pagina all'altra ──

    @Test
    fun `una parola lasciata a metà si completa nella pagina dopo`() {
        val first = pageOf("un pendio lento e conti-")
        assertEquals("un pendio lento e", first.text)

        assertEquals("continuo; poi", pageOf("nuo; poi", before = listOf(older, first)).text)
    }

    @Test
    fun `una parola lasciata a metà si completa anche se sotto ci sono le note`() {
        val first = pageOf(Line("un pendio lento e conti-"), note("¹Dalla parte di Lecco."), readsNotes = true)
        assertEquals("un pendio lento e\nDalla parte di Lecco.", first.text)

        assertEquals("continuo; poi", pageOf("nuo; poi", before = listOf(first)).text)
    }

    private val left = arrayOf(
        Line("Quel ramo del lago di Como, che volge a"),
        Line("mezzogiorno, tra due catene non interrotte"),
        Line("di monti, tutto a seni e a golfi, vien a"),
    )

    @Test
    fun `la pagina di prima, se si vede ancora, non si rilegge`() {
        assertEquals("Poi smise.", pageOf(*left, Line("Poi smise.", gap = null), before = listOf(pageOf(*left))).text)

        val dedication = arrayOf(Line("A mia madre, che leggeva"), Line("sempre ad alta voce."))
        assertEquals("Anche se è di poche righe", "Poi smise.", pageOf(*dedication, Line("Poi smise.", gap = null), before = listOf(pageOf(*dedication))).text)
    }

    @Test
    fun `di una pagina già letta non si rileggono nemmeno le righe corte`() {
        for (found in allPages()) assertEquals("", found.read(before = listOf(found.read())).text)

        // La seconda volta la rete può leggere una lettera diversa.
        assertEquals("", pageOf(*left, Line("pozz0."), before = listOf(pageOf(*left, Line("pozzo.")))).text)
        assertEquals("", pageOf(Line("pozz0."), *left, before = listOf(pageOf(Line("pozzo."), *left))).text)
    }

    @Test
    fun `di una pagina già letta non si rileggono nemmeno le note`() {
        val page = arrayOf(*left, Line("Così¹."), note("1 Nella prima edizione."))
        assertEquals("", pageOf(*page, before = listOf(pageOf(*page, readsNotes = true)), readsNotes = true).text)
    }

    @Test
    fun `se era tagliata, si legge solo quello che mancava`() {
        val rest = Line("La costiera, formata dal deposito di tre")
        val cut = pageOf(*left, isCut = true)

        assertEquals(rest.text, pageOf(*left, rest, before = listOf(cut)).text)
        assertEquals("Mancava anche in cima", "${rest.text} Poi", pageOf(rest, *left, Line("Poi"), before = listOf(cut)).text)
        assertEquals("Il fondo si vedeva già", "${left.joinToString(" ") { it.text }} ${rest.text}", pageOf(*left, rest, before = listOf(pageOf(*left))).text)
    }

    @Test
    fun `un ritornello si legge ogni volta`() {
        val refrain = arrayOf(Line("O che bel castello,"), Line("marcondirondirondello,"), Line("o che bel castello,"), Line("marcondirondirondà."))
        val (first, second) = listOf("Il nostro è ancor più bello", "E noi lo ruberemo").map { Line("$it, marcondirondirondello") }
        fun textOf(vararg lines: Line) = lines.joinToString(" ") { it.text }

        val before = listOf(pageOf(first, *refrain))
        for (page in listOf(arrayOf(second, *refrain), arrayOf(*refrain, second), arrayOf(*refrain, second, *refrain))) {
            assertEquals(textOf(*page), pageOf(*page, before = before).text)
        }
    }

    @Test
    fun `una battuta si legge anche se ce n'è una uguale nella pagina di prima`() {
        val first = pageOf(*left, Line("– No."))

        assertEquals("– No. Poi smise.", pageOf(*left, Line("– No.", gap = null), Line("Poi smise."), before = listOf(first)).text)
    }

    @Test
    fun `le battute brevi si ripetono da una pagina all'altra, e si leggono`() {
        val replies = arrayOf(Line("– Sì."), Line("– No."), Line("– Perché?"))
        val before = pageOf(*replies, *left)
        assertEquals("– Sì.\n– No.\n– Perché? Lecco, la principale", pageOf(*replies, Line("Lecco, la principale"), before = listOf(before)).text)
    }

    @Test
    fun `una riga sola già letta può essere un caso, e si legge`() =
        assertEquals("Poi smise. ${left[1].text}", pageOf(Line("Poi smise."), left[1], before = listOf(pageOf(*left))).text)

    // ── Mentre si legge ──

    @Test
    fun `una frase si può dire quando comincia quella dopo`() {
        assertEquals(0, pageOf("Pioveva da", "tre giorni.", isComplete = false).sentences.size)
        assertEquals(1, pageOf("Pioveva da", "tre giorni. Poi", isComplete = false).sentences.size)
        assertEquals(2, pageOf("Pioveva da", "tre giorni. Poi", isComplete = true).sentences.size)
    }

    @Test
    fun `mentre la pagina si allunga, le frasi già date non cambiano più`() {
        for (found in allPages()) {
            val builder = PageBuilder("it")
            val pages = found.layout.rows.map { row ->
                builder.add(row, found.readingsOf(row))
                builder.page(isComplete = false)
            } + builder.page(isComplete = true)

            for ((page, longer) in pages.zipWithNext()) assertEquals(page.given(), longer.given().take(page.sentences.size))
        }
    }

    /** Ogni frase, con il suo posto nel testo. */
    private fun Page.given() = sentences.map { it to text.substring(it) }
}

// ── Pagine finte ──

/** Una riga di una pagina. Se non si dice altro è piena, e segue quella che ha sopra. */
internal class Line(
    val text: String,
    /** In interlinee. Null se comincia un'altra colonna. */
    val gap: Float? = 1f,
    val indent: Float = 0f,
    val shortfall: Float = 0f,
    val scale: Float = 1f,
    val trust: Float = 1f,
    /** Sta in cima, staccata dal testo. */
    val isHead: Boolean = false,
    val isFinePrint: Boolean = false,
    /** La lettera grande con cui comincia un capitolo. */
    val initial: Reading? = null,
    /** Un altro pezzo, più a destra. */
    val beside: String? = null,
)

private fun head(text: String, scale: Float = 1f) = Line(text, indent = 5f, shortfall = 5f, scale = scale, isHead = true)

private fun foot(text: String) = Line(text, gap = 2f, indent = 5f, shortfall = 5f)

private fun note(text: String) = Line(text, scale = 0.8f, isFinePrint = true)

/** Le righe [lines], una sotto l'altra, come le vede `layoutOf`. */
internal fun pageOf(
    vararg lines: Line,
    before: List<Page> = emptyList(),
    language: String = "it",
    readsNotes: Boolean = false,
    isJustified: Boolean = true,
    isCut: Boolean = false,
    isComplete: Boolean = true,
): Page {
    val builder = PageBuilder(language, readsNotes, before, isCut = isCut)
    fun gapAbove(index: Int) = lines.getOrNull(index)?.gap?.takeIf { index > 0 && !lines[index - 1].isHead }
    for ((index, line) in lines.withIndex()) {
        val initial = line.initial?.let { Stroke(it.edges.first(), it.edges.last(), 60f, doubleArrayOf(40.0 * index), blackLetter(50, 110)) }
        val row = Row(
            listOfNotNull(initial, strokeOf(line.text, index), line.beside?.let { strokeOf(it, index) }),
            line.scale,
            isTop = index == 0 || line.gap == null,
            isBottom = lines.getOrNull(index + 1)?.gap == null,
            gapAbove(index),
            gapBelow = gapAbove(index + 1),
            line.indent,
            line.shortfall,
            isJustified,
            line.isFinePrint,
        )
        builder.add(row, listOfNotNull(line.initial, readingOf(line.text, line.trust), line.beside?.let(::readingOf)))
    }
    return builder.page(isComplete)
}

internal fun pageOf(vararg lines: String, before: List<Page> = emptyList(), language: String = "it", isComplete: Boolean = true) =
    pageOf(*lines.map { Line(it) }.toTypedArray(), before = before, language = language, isComplete = isComplete)

/** Nella foto le righe cominciano a 100 e stanno a 40 una dall'altra. Ogni lettera è larga 10. */
private fun strokeOf(text: String, index: Int) = Stroke(100f, 100f + 10 * text.length, 14f, doubleArrayOf(40.0 * index))

/** Più spazi di fila sono uno spazio solo, ma largo. */
private fun readingOf(text: String, trust: Float = 1f) =
    Reading(text, FloatArray(text.length + 1) { 100f + 10 * it }, trust).filtered { text[it] != ' ' || text[it - 1] != ' ' }

/** Tutte le pagine di `resources/pages`. */
internal fun allPages(): List<FoundPage> = File(FoundPage::class.java.getResource("/pages")!!.toURI()).listFiles()!!
    .filter { it.extension == "strokes" }
    .map { foundIn(it.nameWithoutExtension) }
