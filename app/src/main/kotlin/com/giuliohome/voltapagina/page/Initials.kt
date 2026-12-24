package com.giuliohome.voltapagina.page

/**
 * Vero se la lettera grande [letter] è una parola da sola, come in «A un tratto» o «I promessi sposi». Falso se la parola va
 * avanti in [rest], come in «Q» e «uel ramo». [space] è quanto la prima riga le sta più lontana delle altre, in altezze di
 * riga: a volte lì c'è uno spazio, e si vede.
 */
internal fun isWordAlone(letter: Char, rest: String, space: Float, language: String): Boolean = when {
    letter.isDigit() -> true
    letter !in LoneLetters[language].orEmpty() || !rest.first().isLetter() -> false
    space > 0.17f || startsWell(rest) || letter in "ÈÉÀÔ" -> true
    language == "en" -> !EnglishTail.containsMatchIn(rest)
    language == "it" -> ItalianWord.containsMatchIn("$letter $rest")
    // Attaccate si sentono quasi uguali, «Yentonces» e «Y entonces». Divise per sbaglio no, «A l» e «Al».
    else -> false
}

/** Vero se è l'inizio di una frase, con la sua maiuscola: «Era notte», ma non «ERA NOTTE», che può venire dopo una lettera grande. */
internal fun startsWell(text: String) = WellStarted.containsMatchIn(text)

private val WellStarted = Regex("""^(\p{Lu}\p{Ll}+(?!\p{L})|[^\p{L}'’])""")

private val LoneLetters = mapOf("it" to "AEIOÈ", "en" to "AI", "fr" to "AÀOÔY", "es" to "AEOUY", "pt" to "AÀEÉO")

/** Le parole che si trovano più spesso dopo «A», «E», «I» e «O», fra quelle che non ne formano un'altra: «E gli» è «Egli». */
private val ItalianWord = Regex(
    """^(A (un|una|quel|quella|quei|quelle|questo|questa|me|te|lei|noi|casa|scuola|volte|sera|mezzanotte|mezzogiorno|chi|che|dire|poco)|""" +
        """E (il|la|lo|i|le|un|una|in|di|con|per|non|che|se|quando|come|così|poi|allora|adesso|ora|tu|lui|lei|noi|loro|mentre|dopo|invece|venne|fu)|""" +
        """I (due|tre|quattro|miei|tuoi|suoi|nostri|loro|primi|giorni|ragazzi|bambini|soldati|vecchi|genitori|promessi)|O (che|forse|meglio|almeno))\b""",
    RegexOption.IGNORE_CASE,
)

/** Quello che resta di una parola inglese senza la prima lettera, se da solo non può essere una parola: «t», «nd», «fter», «lice». */
private val EnglishTail = Regex(
    """^([^\Waeiouy]+\b|(lice|re|ny|ble)\b|(?![bcfgps]l|[bcdfgptw]r|[cgpstw]h|s[ckmnpqtw]|[dt]w|kn|gn|ps)[b-df-hj-np-tv-xz]{2})""",
    RegexOption.IGNORE_CASE,
)
