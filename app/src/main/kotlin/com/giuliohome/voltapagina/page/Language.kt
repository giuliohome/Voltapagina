package com.giuliohome.voltapagina.page

/**
 * In che lingua è scritto un testo, guardando le parole piccole che ci sono sempre. Null se sono troppo poche per dirlo, o se
 * è una lingua che l'app non conosce.
 */
fun languageOf(text: String): String? {
    val words = Words.findAll(text.lowercase()).map { it.value }.toList()
    val hits = SmallWords.mapValues { (_, small) -> words.count { it in small } }.entries.sortedByDescending { it.value }
    val (best, second) = hits
    val isClear = best.value >= 4 && best.value > 1.3 * second.value && best.value > 0.12 * words.size
    return if (isClear) best.key else null
}

/** Le lingue che l'app sa leggere e riconoscere. */
val KnownLanguages: Set<String> get() = SmallWords.keys

private val Words = Regex("""\p{L}+""")

private fun small(words: String) = words.split(' ').toSet()

private val SmallWords = mapOf(
    "it" to small("il lo la i gli le un uno una di del della dei delle degli che e è non per con si in nel nella da dal dalla al alla ma come più era sono anche ci ne mi se su questo quella ho ha io"),
    "en" to small("the an of and to in is was it he she his her that with for on as had not but at by they you i be this from have were which or are my me him so"),
    "fr" to small("le la les un une des du de et est il elle que qui dans en ne pas pour sur au aux avec se ce son sa ses par plus je nous vous mais où était avait on cette comme"),
    "de" to small("der die das den dem des ein eine einen einem einer und ist war nicht er sie es ich zu mit auf in im von für an als auch sich wie aber hatte so dass aus nach bei nur"),
    "es" to small("el la los las un una de del que y en no se por con su sus para al lo como más pero era había es ya muy le les me mi sin sobre este esta cuando"),
    "pt" to small("o os as um uma de do da dos das que e em no na não se por com para ao mais mas era como seu sua ele ela foi ou já muito pelo pela isso quando"),
)
