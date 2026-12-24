package com.giuliohome.voltapagina.page

/** Divide un testo in frasi. Ogni capoverso ne chiude una, anche senza punto: un titolo, un verso, una voce di un elenco. */
internal fun sentencesIn(text: CharSequence): List<IntRange> {
    val sentences = ArrayList<IntRange>()
    var start = 0
    fun close(end: Int) {
        var from = start
        var to = end
        while (from < to && text[from].isWhitespace()) from++
        while (to > from && text[to - 1].isWhitespace()) to--
        if ((from..<to).any { text[it].isLetterOrDigit() }) sentences += from..<to
        start = end
    }
    var at = 0
    while (at < text.length) {
        val letter = text[at]
        when {
            letter == '\n' -> close(at)
            letter in ENDS && isEnd(text, start, at) -> {
                at = afterSigns(text, at) - 1
                close(at + 1)
            }
            letter == ' ' && at - start > roomBefore(text[at - 1]) -> close(at)
        }
        at++
    }
    close(text.length)
    return sentences
}

/**
 * Quante lettere può essere lunga una frase prima di interrompersi dopo [sign]. Conviene farlo dove si riprende fiato: così si
 * può anche tornare indietro di poco. E i motori vocali non accettano testi senza fine.
 */
private fun roomBefore(sign: Char) = when (sign) {
    ';', ':' -> 220
    ',' -> 440
    else -> 880
}

/** Se il segno in [at] chiude la frase cominciata in [start]: dopo deve cominciarne un'altra, e prima non deve esserci un'abbreviazione. */
private fun isEnd(text: CharSequence, start: Int, at: Int): Boolean {
    var next = afterSigns(text, at)
    if (next >= text.length) return true
    if (!text[next].isWhitespace()) return false
    while (next < text.length && text[next].isWhitespace() && text[next] != '\n') next++
    if (next >= text.length || text[next] == '\n') return true
    if (text[next].isLowerCase()) return false
    // «– Perché no? – disse»: dopo il trattino continua la stessa frase.
    if (text[next] in DASHES && text.drop(next + 1).firstOrNull { !it.isWhitespace() }?.isLowerCase() == true) return false
    if (text[at] != '.') return true
    val before = text.subSequence(start, at)
    if (GermanDate.containsMatchIn(before)) return false
    val word = before.takeLastWhile { it.isLetter() || it == '.' }.toString()
    val isInitial = word.length == 1 && word[0].isUpperCase() || Initials.matches(word)
    // «al n. 12», «No. 5».
    val isNumbering = word.length in 1..2 && text[next].isDigit()
    return !isInitial && !isNumbering && word.lowercase() !in Abbreviations
}

/** Dove finiscono i segni che cominciano in [at]: «?!», «.»». In francese prima di «»» c'è anche uno spazio. */
private fun afterSigns(text: CharSequence, at: Int): Int {
    var next = at
    while (next < text.length && (text[next] in ENDS || text[next] in CLOSERS || FrenchClose.matchesAt(text, next))) next++
    return next
}

private const val ENDS = ".!?…"
private const val CLOSERS = "»«”“\"’')]"
private const val DASHES = "–—-"

/** «am 3. Mai», «im 19. Jahrhundert»: in tedesco il punto dopo un numero vuol dire «terzo». */
private val GermanDate = Regex("""\b(am|im|vom|zum|seit|bis|und|de[mnrs]|die|das) \d{1,2}$""", RegexOption.IGNORE_CASE)

private val FrenchClose = Regex(""" »(?![\p{L}\d])""")
private val Initials = Regex("""(\p{Lu}\.)+\p{Lu}""")

/** Quelle che si trovano spesso prima di una maiuscola, nelle lingue che l'app riconosce. */
private val Abbreviations = setOf(
    "sig", "sigg", "dott", "prof", "avv", "ing", "arch", "geom", "rag", "cav", "comm", "on", "mons", "ss",
    "pag", "pagg", "cfr", "vol", "cap", "art", "fig", "es", "sec", "a.c", "d.c",
    "mr", "mrs", "ms", "dr", "st", "vs", "jr", "sr", "gen", "col", "capt", "rev", "hon",
    "m", "mm", "mme", "mlle", "p", "pp", "ch", "éd",
    "hr", "fr", "nr", "bd", "bzw", "z.b", "d.h", "u.a",
    "d", "dª", "sra", "srta", "ud", "uds", "pág", "núm", "exmo",
)
