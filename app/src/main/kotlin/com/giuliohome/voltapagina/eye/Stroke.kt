package com.giuliohome.voltapagina.eye

/**
 * Una riga di testo com'è nella foto. Vicino alla piega di un libro le righe non sono diritte: per questo ha una linea di
 * mezzo che può curvare. Le misure sono in punti della foto.
 */
class Stroke(
    val left: Float,
    val right: Float,
    /** Quanto sono alte le lettere basse, come la «a». */
    val thickness: Float,
    /** La linea di mezzo: un polinomio che vale da -1, all'inizio della riga, a 1, alla fine. Prima il termine noto. */
    private val curve: DoubleArray,
    /**
     * Se non è una riga ma una lettera sola, alta più righe, di quelle con cui comincia un capitolo: il suo ritratto, senza
     * quello che ha intorno. La trova [initialIn].
     */
    val initial: Photo? = null,
) {
    val isInitial: Boolean get() = initial != null

    val width: Float get() = right - left

    /** Dove comincia l'inchiostro: chi trova le righe si ferma sempre a metà della prima lettera e dell'ultima. */
    val inkLeft: Float get() = if (isInitial) left else left - BEYOND * thickness

    /** Dove finisce l'inchiostro. */
    val inkRight: Float get() = if (isInitial) right else right + BEYOND * thickness

    /** Quanto è alta la riga, comprese le lettere che salgono e quelle che scendono. */
    val height: Float get() = thickness * FULL_HEIGHT

    /** L'altezza della linea di mezzo sopra il punto [x]. Oltre la fine della riga continua diritta. */
    fun middleAt(x: Float): Float {
        val inside = x.coerceIn(left, right)
        val at = along(inside)
        var sum = 0.0
        for (power in curve.indices.reversed()) sum = sum * at + curve[power]
        return sum.toFloat() + slopeAt(inside) * (x - inside)
    }

    /** Quanto scende la riga, in quel punto, andando a destra di uno. */
    fun slopeAt(x: Float): Float {
        val at = along(x.coerceIn(left, right))
        var sum = 0.0
        for (power in curve.size - 1 downTo 1) sum = sum * at + power * curve[power]
        return (sum * 2 / width).toFloat()
    }

    /** Da un capo all'altro, senza badare alla curva. */
    val slope: Float get() = (middleAt(right) - middleAt(left)) / width

    private fun along(x: Float): Double = (x - left) / width * 2.0 - 1

    private companion object {
        const val FULL_HEIGHT = 2.5f

        /** Quanto sporge l'inchiostro oltre i due capi, in altezze delle lettere basse. */
        const val BEYOND = 0.45f
    }
}
