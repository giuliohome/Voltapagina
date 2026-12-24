package com.giuliohome.voltapagina.eye

import kotlin.math.abs
import kotlin.math.max

/**
 * Sceglie il momento buono per guardare: quando davanti alla fotocamera non si muove più niente. Se lo sguardo è bastato,
 * prima del prossimo aspetta che qualcosa si muova: di solito è una pagina che si volta.
 */
class Watcher {

    /** L'immagine da cui si misura la quiete: cambia appena qualcosa si muove. */
    private var last: Photo? = null
    private var stillSince = 0L
    private var calmSince = 0L

    private var lookedAt = NEVER

    /** Da quando aspetta il momento buono. */
    private var waitingSince: Long? = null

    /** Com'era la scena quando lo sguardo è bastato. */
    private var settled: Photo? = null

    /** Vero se adesso conviene guardare bene. [now] è in millisecondi. */
    fun isTime(frame: Photo, now: Long): Boolean {
        val small = frame.shrunkTo(WIDTH, HEIGHT)
        val change = last?.let(small::distanceFrom) ?: Float.MAX_VALUE
        if (change > STILL) {
            last = small
            stillSince = now
        }
        if (change > CALM) {
            calmSince = now
            // È successo qualcosa: appena torna la quiete si guarda, senza aspettare.
            lookedAt = NEVER
        }
        if (settled?.let { change > MOVED || small.distanceFrom(it) > MOVED } == true) {
            settled = null
            // Finora era tutto fermo: può essere una pagina che comincia adesso a voltarsi.
            calmSince = now
        }
        if (settled != null) return false
        val since = waitingSince ?: now.also { waitingSince = it }
        // In mano il telefono non sta mai fermo del tutto: dopo un po' va bene anche se trema. Se la quiete non arriva mai si
        // guarda lo stesso: chi lo tiene deve sapere che si muove troppo.
        val isQuiet = now - stillSince >= STILL_TIME || now - calmSince >= CALM_TIME || now - since >= TOO_LONG
        return isQuiet && now - lookedAt >= PAUSE
    }

    /** Ha guardato. Se [isEnough], finché non si muove niente è inutile riguardare. */
    fun looked(now: Long, isEnough: Boolean) {
        lookedAt = now
        waitingSince = null
        settled = last.takeIf { isEnough }
    }

    private companion object {
        const val WIDTH = 32
        const val HEIGHT = 24

        // Di quanti livelli di grigio cambia in media un punto dell'immagine rimpicciolita.
        const val STILL = 2.5f
        const val MOVED = 4f
        const val CALM = 8f

        const val STILL_TIME = 300L
        const val CALM_TIME = 1_000L
        const val TOO_LONG = 4_000L
        const val PAUSE = 1_000L
        const val NEVER = Long.MIN_VALUE / 2
    }
}

/**
 * Quanto cambia un punto, in media. Se è cambiata solo la luce, che moltiplica tutti i punti allo stesso modo, non è cambiato
 * niente: per questo la foto più scura si porta prima alla luce dell'altra.
 */
internal fun Photo.distanceFrom(other: Photo): Float {
    val light = average().coerceAtLeast(1f)
    val otherLight = other.average().coerceAtLeast(1f)
    val gain = max(1f, otherLight / light)
    val otherGain = max(1f, light / otherLight)
    var sum = 0f
    for (y in 0..<height) for (x in 0..<width) sum += abs(gain * lightAt(x, y) - otherGain * other.lightAt(x, y))
    return sum / (width * height)
}

internal fun Photo.average(): Float {
    var sum = 0L
    for (y in 0..<height) for (x in 0..<width) sum += lightAt(x, y)
    return sum.toFloat() / (width * height)
}
