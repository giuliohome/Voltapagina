package com.giuliohome.voltapagina.page

import com.giuliohome.voltapagina.eye.Reading
import com.giuliohome.voltapagina.eye.Stroke

/**
 * Mette insieme il testo di una pagina, una riga alla volta e nell'ordine in cui si legge.
 *
 * Lascia fuori quello che chi legge ad alta voce salterebbe: il numero della pagina, il titolo corrente, le note, i segni a
 * margine. E ricuce quello che la stampa ha tagliato: le parole spezzate alla fine della riga, anche fra una pagina e l'altra.
 */
class PageBuilder(
    private val language: String,
    private val readsNotes: Boolean = false,
    /** Le pagine già lette, dalla più vecchia. */
    private val before: List<Page> = emptyList(),
    /** Quanto è larga di solito una lettera di questa pagina, in punti della foto. */
    private val usualWidth: Float = 0f,
    /** Ne è rimasto fuori un pezzo dalla foto. */
    private val isCut: Boolean = false,
) {
    private val text = StringBuilder()
    private val places = ArrayList<Page.Place>()
    private val grams = HashSet<String>()
    private val heads = HashSet(before.lastOrNull()?.heads.orEmpty())
    private var seen = ""
    private var number: Int? = null

    /** Se dopo un apostrofo la parola si attacca: «dell'acqua», ma in inglese «goin' away». */
    private val elides = language in Eliding

    /** La riga appena vista. Null se è stata saltata. */
    private var above: Row? = null

    /** Nel testo c'è un numerino: in fondo ci sono le note, anche se la rete non vede con che segno cominciano. */
    private var hasNotes = false

    /** Le note arrivano in fondo, tutte insieme: dopo la prima si salta anche il resto. */
    private var isInNotes = false

    /** L'ultima riga scritta è di una nota. */
    private var endsWithNote = false

    /** L'inizio di una parola lasciata a metà: in fondo alla pagina prima, o a questa. */
    private var leftover = before.lastOrNull()?.leftover.orEmpty()

    /** Le righe di questa colonna. Se forse sono già state lette aspettano: lo si capisce quando è finita. */
    private val column = ArrayList<Line>()

    /** Quante di queste righe sono già nel testo. */
    private var written = 0
    private val waiting get() = column.drop(written)

    private class Part(
        val reading: Reading,
        val stroke: Stroke,
        /** Va avanti la parola del pezzo prima: grande è solo la prima lettera. */
        val isAttached: Boolean = false,
    )

    private class Line(
        val text: String,
        val row: Row,
        val parts: List<Part>,
        /** La riga del testo che sta proprio sopra. Null se in mezzo ce n'è una saltata. */
        val follows: Row?,
        val isNote: Boolean,
        /** Se è di una pagina già letta. Null se non si capisce: «– Sì.» sta in tutte le pagine. */
        val isOld: Boolean?,
    )

    fun add(row: Row, readings: List<Reading>) {
        // Comincia un'altra colonna, e quella di prima è finita. Ma un numero in cima, da solo, non dice ancora niente.
        if (row.gapAbove == null && column.any { it.isOld != null }) settle()
        val parts = partsOf(row, readings).withoutPageNumber(row)
        val follows = above
        // Una riga di soli segni, come «* * *», divide due capoversi. A metà di una frase invece è solo sporco.
        above = row.takeIf { parts.isEmpty() && SentenceEnd.containsMatchIn(waiting.lastOrNull()?.text ?: text) }
        if (parts.isEmpty()) return
        val words = buildString {
            for (part in parts) {
                if (isNotEmpty() && !part.isAttached) append(' ')
                append(part.reading.text)
            }
        }
        // I numeri dei versi stanno nel margine, uno sotto l'altro.
        val isVerseNumber = row.gapAbove != null && (seen + words).all { it.isDigit() }
        keepGrams(words)
        if (isVerseNumber) return
        if (readings.any { NoteNumbers.containsMatchIn(it.text) }) hasNotes = true
        // Con una lettera grande comincia il testo: la «L» non è il numero di pagina cinquanta.
        if (!row.hasInitial && isExtra(row, parts.map { it.reading }, readings.first().text)) return
        above = row
        column += Line(words, row, parts, follows, isInNotes, before.have(words))
        // Se sono nuove non c'è da aspettare. Con una riga corta in cima alla colonna non si sa ancora.
        if (waiting.none { it.isOld == true } && (written > 0 || column.last().isOld == false)) {
            waiting.forEach(::write)
            written = column.size
        }
    }

    private fun partsOf(row: Row, readings: List<Reading>): List<Part> {
        val parts = readings.map { it.withOpeners(language).clean(elides, isQuoting()) }.zip(row.strokes, ::Part).filter { it.reading.isWords }
        if (parts.size < 2 || !parts.first().stroke.isInitial) return parts
        val letter = parts[0].reading.text.first()
        // All'inizio di una riga la rete si aspetta una maiuscola: «lla» le sembra «Ila», e «l» le sembra «I».
        val isSmall = letter in "AEIOU" || parts[1].reading.text.getOrNull(1)?.isLowerCase() == true
        val rest = parts[1].reading.let { if (isSmall) Reading(it.text.replace(FalseCapital, "l"), it.edges, it.trust) else it }
        return when {
            isWordAlone(letter, rest.text, row.indent, language) -> parts
            // La frase comincia bene anche senza: se non è proprio chiara, non è una lettera ma un ornamento.
            startsWell(rest.text) -> if (parts[0].reading.trust > 0.8f) parts else parts.drop(1)
            else -> listOf(parts[0], Part(rest, parts[1].stroke, isAttached = true)) + parts.drop(2)
        }
    }

    /** In un libro a colonne il numero può stare proprio accanto all'ultima riga del testo, che invece va letta. */
    private fun List<Part>.withoutPageNumber(row: Row): List<Part> {
        if (size < 2 || !row.isBottom || (row.gapAbove ?: 2f) > 1.2f) return this
        val (numbers, words) = partition { pageNumber(it.reading.text, isApart = false) != null }
        if (numbers.size != 1 || words.isEmpty()) return this
        number = number ?: pageNumber(numbers[0].reading.text, isApart = false)
        return words
    }

    private fun write(line: Line) {
        // Il testo finisce dove cominciano le note.
        if (line.isNote && !endsWithNote) cutLeftover()
        endsWithNote = line.isNote
        for ((index, part) in line.parts.withIndex()) {
            if (index == 0) join(line) else if (!part.isAttached) space()
            val reading = part.reading
            for (at in reading.text.indices) put(reading.text[at], part.stroke, reading.edges[at], reading.edges[at + 1])
        }
    }

    /** La pagina com'è adesso. */
    fun page(isComplete: Boolean): Page {
        if (isComplete) {
            settle()
            if (leftover.isEmpty()) cutLeftover()
        }
        val whole = text.trimEnd().toString()
        val sentences = sentencesIn(whole)
        return Page(
            whole,
            if (isComplete) sentences else sentences.dropLast(1),
            isComplete,
            number,
            leftover,
            heads.toSet(),
            places.take(whole.length),
            grams.toSet(),
            isCut,
        )
    }

    // ── Che cosa è già stato letto ──

    /** La colonna è finita: si scrivono le righe che aspettavano, tranne quelle che si rivedono. */
    private fun settle() {
        val again = seenAgain()
        waiting.filter { it !in again }.forEach(::write)
        column.clear()
        written = 0
    }

    /**
     * Le righe di una pagina già letta che si rivedono. Con un libro aperto si inquadra di nuovo anche la pagina di prima: è
     * tutta la colonna. O quella pagina era tagliata, e adesso si vede come continua. Un ritornello, una preghiera e una formula
     * invece hanno intorno righe nuove, e si leggono ogni volta.
     */
    private fun seenAgain(): List<Line> {
        val same = waiting.take(waiting.indexOfLast { it.isOld == true } + 1).map { it.text }
        val all = column.map { it.text }
        return when {
            same.size < ALREADY_READ -> if (before.any { it.isJust(all.joinToString("")) }) waiting else emptyList()
            before.contain(all) -> waiting
            before.contain(same) && before.any { it.isCut && it.endsIn(same.joinToString("")) } -> waiting.take(same.size)
            else -> emptyList()
        }
    }

    // ── Che cosa si salta ──

    /** Vero se non fa parte del testo: è un titolo corrente, il numero della pagina, una nota. */
    private fun isExtra(row: Row, words: List<Reading>, start: String) = isHead(row, words) || isFoot(row, words) || isNote(row, start) && !readsNotes

    private fun isHead(row: Row, parts: List<Reading>): Boolean {
        if (!row.isTop) return false
        // Un numero grande è quello del capitolo.
        val found = if (row.scale > 1.6f) null else numberIn(parts, row.gapBelow)
        number = number ?: found
        // Una riga piena, o una battuta, è già il testo. Se sotto non c'è niente non si sa quanto sarebbe lunga.
        if (row.gapBelow != null && row.indent + row.shortfall < 3 || parts.first().text.first() in "–—-«“") return found != null
        // Di due pagine affiancate si può vedere una riga sola con tutti e due i titoli. In un titolo grande conta anche il numero:
        // «Capitolo 2» non è «Capitolo 1».
        val names = parts.map { part -> part.text.filter { it.isLetter() || it.isDigit() && row.scale > 1.2f } }.filter { it.length > 3 }
        val isKnown = names.count { !heads.add(it.lowercase()) } > 0
        // Le maiuscole piccole sembrano grandi quasi come il testo.
        val scale = if (names.none { name -> name.any { it.isLowerCase() } }) row.scale / 1.2f else row.scale
        // L'altezza di poche parole si misura male. La larghezza dice di più.
        val isNarrow = parts.maxBy { it.text.length }.letterWidth < 0.8f * usualWidth
        val isSmall = (scale < 0.92f || scale < 1.1f && isNarrow) && (row.gapBelow ?: 2f) > 1.2f
        // Se sotto non c'è altro, è tutto quello che c'è da leggere.
        return found != null || isKnown || isSmall && !row.isBottom
    }

    private fun isFoot(row: Row, parts: List<Reading>): Boolean {
        if (!row.isBottom) return false
        val found = numberIn(parts, row.gapAbove) ?: return false
        number = number ?: found
        return true
    }

    private fun isNote(row: Row, line: String): Boolean {
        // Quando comincia un'altra colonna, le note di quella prima sono finite.
        isInNotes = row.isFinePrint && (isInNotes || hasNotes || NoteMark.containsMatchIn(line))
        return isInNotes
    }

    /** Il numero della pagina, da solo o accanto al titolo. [gap] è quanto spazio c'è fra la riga e il testo. */
    private fun numberIn(parts: List<Reading>, gap: Float?): Int? {
        val isApart = (gap ?: 2f) > 1.2f
        return parts.firstNotNullOfOrNull { pageNumber(it.text, isApart) ?: if (isApart) it.farNumber() else null }
    }

    /** Un numero staccato dal resto della riga: «Il titolo      89». */
    private fun Reading.farNumber(): Int? {
        val digits = FarNumber.find(text) ?: return null
        val range = digits.range
        val gap = if (range.first == 0) range.last + 1 else range.first - 1
        if (gap !in text.indices) return null
        val space = edges[gap + 1] - edges[gap]
        return if (space > 4 * letterWidth) digits.value.trim().toIntOrNull() else null
    }

    // ── Come si attacca ──

    private fun join(line: Line) {
        val isLowercase = line.text.first().isLowerCase()
        val isBroken = BrokenWord.containsMatchIn(text)
        when {
            text.isEmpty() -> Unit
            isBroken && isLowercase -> drop(1)
            startsParagraph(line) -> put('\n', null, 0f, 0f)
            // «dell'» e «acqua», «Emilia-» e «Romagna».
            (isBroken || elides && Elision.containsMatchIn(text)) && line.text.first().isLetter() -> Unit
            else -> space()
        }
        if (line.isNote) return
        if (isLowercase) leftover.forEach { put(it, null, 0f, 0f) }
        leftover = ""
    }

    /** La fine di una parola spezzata in fondo al testo sta nella pagina dopo. */
    private fun cutLeftover() {
        val word = BrokenWord.find(text) ?: return
        leftover = word.groupValues[1]
        drop(text.length - text.substring(0, word.range.first).trimEnd().length)
    }

    private fun startsParagraph(line: Line): Boolean {
        // Un titolo in cima, da solo, finisce lì.
        if (line.follows?.run { isTop && !isBottom && gapBelow == null } == true) return true
        if (line.row.hasInitial) return true
        // A metà di una frase non si va a capo, comunque sia messa la riga.
        if (line.text.first().isLowerCase() && !endsSentence()) return false
        // Chi comincia a parlare va a capo, anche dove il rientro non si vede.
        if (endsSentence() && Speech.containsMatchIn(line.text)) return true
        val row = line.row
        val above = line.follows
        // Fra una colonna e l'altra il discorso di solito continua.
        if (above == null || row.gapAbove == null) return row.indent > INDENT
        if (row.gapAbove > 1.5f || row.scale > 1.2f * above.scale || above.scale > 1.2f * row.scale) return true
        val isIndented = row.indent > INDENT && (above.indent <= INDENT || row.indent > above.indent + INDENT || endsSentence())
        return isIndented || above.shortfall > if (above.isJustified) 2f else 8f
    }

    private fun endsSentence() = SentenceEnd.containsMatchIn(text)

    /** Se in questo capoverso c'è una virgoletta ancora aperta. */
    private fun isQuoting() = (text.substring(text.lastIndexOf('\n') + 1) + waiting.joinToString("") { it.text }).fold(false, ::isOpenAfter)

    private fun space() {
        if (text.isNotEmpty() && !text.last().isWhitespace()) put(' ', null, 0f, 0f)
    }

    private fun put(letter: Char, stroke: Stroke?, from: Float, to: Float) {
        text.append(letter)
        places += Page.Place(stroke, from, to)
    }

    private fun drop(letters: Int) {
        text.setLength(text.length - letters)
        repeat(letters) { places.removeAt(places.lastIndex) }
    }

    private fun keepGrams(line: String) {
        // Con la coda della riga prima: le parole spezzate a fine riga devono ritrovarsi anche se si va a capo altrove.
        grams += gramsOf(seen.takeLast(12) + line)
        seen = line
    }
}

// ── Le pulizie di una riga ──────────────────────────────────────────────

private fun Reading.clean(elides: Boolean, isQuoting: Boolean): Reading = withoutMarks(elides).withSpaces().withTightQuotes(isQuoting).withEvenLetters()

/** «¡» in spagnolo e «„» in tedesco: la rete non li conosce, e al loro posto vede una «i», un punto e virgola, due virgole. */
private fun Reading.withOpeners(language: String): Reading = when (language) {
    "es" -> Reading(text.replace(FalseExclamation, "¡"), edges, trust)
    "de" -> filtered { it == 0 || text[it] != ',' || text[it - 1] != ',' }.run { Reading(text.replace(FalseQuote, "„"), edges, trust) }
    else -> this
}

private fun Reading.withoutMarks(elides: Boolean): Reading {
    val isMark = BooleanArray(text.length)
    fun mark(range: IntRange) = range.forEach { isMark[it] = true }
    MarginMarks.findAll(text).forEach { mark(it.range) }
    NoteNumbers.findAll(text).forEach { mark(it.range) }
    // Due apostrofi in mezzo a una parola: la rete ne ha visto uno due volte.
    DoubleApostrophe.findAll(text).forEach { mark(it.range) }
    // Nei libri vecchi si stampa «l' acqua». A volte invece lo spazio se lo inventa la rete.
    if (elides) ElidedSpace.findAll(text).forEach { mark(it.range) }
    val clear = filtered { !isMark[it] }
    val first = clear.text.indexOfFirst { !it.isWhitespace() }
    val last = clear.text.indexOfLast { !it.isWhitespace() }
    return clear.filtered { it in first..last && !(clear.text[it].isWhitespace() && clear.text[it - 1].isWhitespace()) }
}

/** Aggiunge gli spazi che la rete non ha visto. */
private fun Reading.withSpaces(): Reading = MissingSpace.findAll(text).map { it.range.first }.toList().foldRight(this) { at, reading ->
    val letters = reading.text
    val edges = reading.edges
    Reading(letters.substring(0, at) + ' ' + letters.substring(at), edges.copyOfRange(0, at + 1) + edges.copyOfRange(at, edges.size), trust)
}

/** «in it, " and what»: di due spazi intorno a una virgoletta uno è di troppo. Quale, dipende se si apre o si chiude. */
private fun Reading.withTightQuotes(isQuoting: Boolean): Reading {
    val isOpen = text.runningFold(isQuoting, ::isOpenAfter)
    fun isLoose(at: Int) = text.getOrNull(at) == '"' && text.getOrNull(at - 1) == ' ' && text.getOrNull(at + 1) == ' '
    return filtered { !(isLoose(it - 1) && isOpen[it]) && !(isLoose(it + 1) && isOpen[it]) }
}

/** Una virgoletta diritta può essere una che si apre o una che si chiude: dipende da quella prima. */
private fun isOpenAfter(isOpen: Boolean, letter: Char) = if (letter == '"') !isOpen else letter == '“' || isOpen && letter != '”'

/** Certe lettere hanno la stessa forma grandi e piccole, e la «o» somiglia allo zero: per capire quali sono la rete deve tirare a indovinare. */
private fun Reading.withEvenLetters(): Reading {
    val letters = text
        .replace(FalseZero) { word -> word.value.replace('0', if (word.value.any { it.isLowerCase() }) 'o' else 'O') }
        .replace(UnevenSmalls) { it.value.lowercase() }
        .replace(UnevenCapitals) { it.value.uppercase() }
    return Reading(letters, edges, trust)
}

/** Poche lettere incerte sono sporco. Ma non se fanno un numero romano: per caso non succede. */
private val Reading.isWords: Boolean
    get() = text.any { it.isLetterOrDigit() } && (trust > 0.6f || trust > 0.45f && (text.length > 12 || text.length > 1 && Roman.matches(text)))

/** Il numero di una pagina, anche romano o fra due trattini. Null se la riga è altro. */
private fun pageNumber(line: String, isApart: Boolean): Int? {
    val plain = line.trim { !it.isLetterOrDigit() }
    if (plain.length !in 1..7) return null
    if (plain.length <= 4) plain.toIntOrNull()?.let { return it }
    // «di», «vi» e «mi» sono anche numeri romani: attaccati al testo sono parole.
    val isRoman = isApart && (plain == plain.lowercase() || plain == plain.uppercase())
    return if (isRoman) romanNumber(plain.uppercase()) else null
}

private fun romanNumber(text: String): Int? {
    if (text.isEmpty() || !Roman.matches(text)) return null
    val values = text.map { "IVXLCDM".indexOf(it).let { at -> intArrayOf(1, 5, 10, 50, 100, 500, 1000)[at] } }
    return values.indices.sumOf { if (it < values.lastIndex && values[it] < values[it + 1]) -values[it] else values[it] }
}

private const val INDENT = 0.45f

/** Meno righe già lette possono essere un caso. */
private const val ALREADY_READ = 3

internal val Roman = Regex("M{0,3}(CM|CD|D?C{0,3})(XC|XL|L?X{0,3})(IX|IV|V?I{0,3})")
private val FalseCapital = Regex("""^[I1|](?=\p{Ll}| (?!\p{Lu}{2}))""")
private val FarNumber = Regex("""^\d{1,4}(?= )|(?<= )\d{1,4}$""")
private val BrokenWord = Regex("""(\p{L}+)[-\u2010\u2011\u00AD¬–]$""")

private val Eliding = setOf("it", "fr", "pt")

/** «dell'», «c'», «qu'»: la parola dopo si attacca. Non «a'» e «po'», dove l'apostrofo sta per quello che manca in fondo. */
private const val ELIDED = """(^|[\s(«“"])(\p{L}{0,15}[qQ]u|\p{L}{0,15}[^\Waeiouàèéìòù\d_])['’]"""
private val Elision = Regex("$ELIDED$")
private val ElidedSpace = Regex("(?<=$ELIDED) (?=[aeiouhàâèéêìîòôù])", RegexOption.IGNORE_CASE)

/** Il trattino di chi comincia a parlare. Dopo quello di «– disse» c'è una minuscola. */
private val Speech = Regex("""^[–—-]\s*+\P{Ll}""")
private val SentenceEnd = Regex("""[.!?…:;][»”"'’)\]]*$""")
private val MarginMarks = Regex("""^[<>|•·*_~\s]+(?=\S)|\s[<>|_~]+$|[<>|_~]+$""")

/** Il numerino di una nota, dopo una parola o dopo i segni che la seguono. «90 m²» e «art.18» restano come sono. */
private val NoteNumbers = Regex(
    """(?<!\b[kcdm]?m)[⁰¹²³⁴⁵⁶⁷⁸⁹]+|(?<=\p{Ll}{3})[1-9]\d?(?=[\s,.;:!?»”)]|$)|""" +
        """(?<=\p{Ll}{3}[.,;:!?»”]{1,2})(?<!\b(artt?|capp?|figg?|pagg?|sec|tavv?|voll?)\.)[1-9]\d?(?=\s|$)""",
)

/**
 * «un po'di»: davanti a una consonante l'apostrofo non lega. «Don't» e «o'clock» invece vanno bene così.
 * «Nessuno!Guardò»: dopo questi segni lo spazio ci vuole. Dopo il punto solo se comincia una frase.
 * «–No, ragazzi»: ci vuole anche dopo il trattino di chi parla. Dopo quello lungo no: in spagnolo si stampa così.
 * «Alice“without»: e prima di una virgoletta che si apre.
 */
private val MissingSpace = Regex(
    """(?<=(\p{L}{2}|\b[aA])['’])(?=[bcdfgjklmnpqrstvz](\p{Ll}{2}|[aiou]\b))|(?<=\p{L}[,;:!?])(?=\p{L})|(?<=\p{Ll}{2}\.)(?=\p{Lu}\p{Ll})|""" +
        """(?<=^–)(?=\p{Lu})|(?<=[\p{L},;:.!?])(?=“\p{L})""",
)

/** «pozz0», «R0MA». Dove ci sono altre cifre è una sigla: «H20». */
private val FalseZero = Regex("""(?<![\p{L}\d])(?=\p{L}[\p{L}0]{2})\p{L}+0(\p{L}+0?)?(?![\p{L}\d])""")

/** «pOZZO»: la prima lettera è piccola di sicuro. */
private val UnevenSmalls = Regex("""(?<!\p{L})[abd-hj-np-rty](?=\p{L}{2})[cosuvwxz]*[COSUVWXZ][cosuvwxzCOSUVWXZ]*(?!\p{L})""")

/** «CoSA», «sOTTO», «ANNo». Anche «WAs», ma solo accanto ad altre maiuscole: «i CDs» si scrive proprio così. */
private val UnevenCapitals = Regex(
    """(?<!\p{L})(?=\p{L}*\p{Lu}[cosuvwxz]+\p{Lu}|[cosuvwxz]\p{Lu}{2}|\p{Lu}{2,}[couvwxz])[\p{Lu}cosuvwxz]+(?!\p{L})|""" +
        """(?<=\p{Lu}{2} )\p{Lu}+s(?!\p{L})|(?<!\p{L})\p{Lu}+s(?= \p{Lu}{2})""",
)

/** «iQué», «jAy», «;Hola», e in mezzo alla frase «iqué» e «jno»: in spagnolo nessuna parola comincia così. */
private val FalseExclamation = Regex(
    """(?<![\p{L}\d])(?!i(Phone|Pad|Pod|OS)\b)([ij;](?=\p{Lu})|;(?=\p{L})|i(?=[qhe]|a[yhd]|o[hj]|v[aeiá])|""" +
        """j(?=(ay|ah|oh|eh|y)\b|[bcdfghklmnñpqrstvwxyz]\p{L}))""",
)
private val FalseQuote = Regex("""(?<![\p{L}\d]),(?=\p{L})""")
private val DoubleApostrophe = Regex("""(?<=\p{L}['’])['’](?=\p{L})""")

/** Il segno con cui comincia una nota. Un numerino può sembrare un'altra cosa: «IVedi più avanti», «'Così nella prima edizione». */
private val NoteMark = Regex("""^\W{0,2}([\d⁰¹²³⁴⁵⁶⁷⁸⁹]{1,3}|[*†‡])|^['’‘Iil|](?=\p{Lu}\p{Ll})""")
