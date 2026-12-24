package com.giuliohome.voltapagina.page

/**
 * Come va detto un pezzo di testo. È lungo uguale, lettera per lettera: così la parola che si sente si ritrova nella pagina.
 *
 * I motori vocali leggono «trattino» o tirano dritto dove un libro ha « – »: una virgola fa la pausa giusta. Le virgolette
 * non si dicono, e le parole tutte maiuscole a volte verrebbero dette una lettera alla volta.
 */
fun CharSequence.asSpoken(): String {
    val spoken = StringBuilder(this)
    var isQuoted = false
    for (at in indices) {
        val before = getOrNull(at - 1)
        val after = getOrNull(at + 1)
        val letter = this[at]
        spoken[at] = when (letter) {
            // «1914–1918», «a -5 gradi», «Friuli-Venezia»: qui non è una pausa. In cima a una battuta invece è il trattino di chi parla.
            '–', '—', '-' -> when {
                before != null && after?.isDigit() == true || letter == '-' && before.isInWord && after.isInWord -> '-'
                else -> pauseAfter(spoken, at)
            }
            '‘', '\'', '’' -> when {
                !before.isInWord && after.isInWord && letter != '’' -> ' '.also { isQuoted = true }
                isQuoted && before != null && !after.isInWord -> ' '.also { isQuoted = false }
                else -> '\''
            }
            '«', '»', '“', '”', '„', '"', '‹', '›', '*', '_', '~', '^', '|', '<', '>', '•', '·', '[', ']', '\n' -> ' '
            else -> letter
        }
    }
    val words = Word.findAll(spoken.toString()).toList()
    fun isCapital(index: Int) = words.getOrNull(index)?.value.orEmpty().let { word -> word.length > 1 && word.all { it.isUpperCase() } }
    for ((index, word) in words.withIndex()) {
        val isWord = when (word.value.length) {
            // «la serie A» resta com'è, ma in «ONCE UPON A TIME» è un articolo.
            1 -> word.value != "I" && isCapital(index - 1) && isCapital(index + 1)
            // «la BBC» è una sigla. In mezzo ad altre maiuscole invece sono parole anche quelle corte.
            2, 3 -> isCapital(index) && (isCapital(index - 1) || isCapital(index + 1))
            else -> isCapital(index)
        }
        if (isWord && word.value.isPronounced()) spoken.replace(word.range.first, word.range.last + 1, word.value.lowercase())
    }
    return spoken.toString()
}

/** Falso per «CCCP» e per «XVI». La «İ» minuscola è lunga due: allora la parola resta com'è. */
private fun String.isPronounced(): Boolean {
    val lower = lowercase()
    return lower.length == length && lower.any { it in VOWELS } && (this in PlainWords || !Roman.matches(this))
}

private val Char?.isInWord get() = this != null && isLetterOrDigit()

/** All'inizio o dopo un altro segno la pausa c'è già. */
private fun pauseAfter(spoken: CharSequence, at: Int): Char {
    val last = (at - 1 downTo 0).firstOrNull { !spoken[it].isWhitespace() }
    return if (last == null || !spoken[last].isLetterOrDigit() && spoken[last] !in ")'") ' ' else ','
}

private val Word = Regex("""\p{L}+""")

/** Sarebbero anche dei numeri romani, ma così grandi che non si trovano. */
private val PlainWords = setOf("CI", "DI", "LI", "MI")
private const val VOWELS = "aeiouyàèéìíòóùúäöüâêîôûáœæ"
