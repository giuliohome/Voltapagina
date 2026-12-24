package com.giuliohome.voltapagina.eye

import kotlinx.coroutines.flow.Flow

/** La fotocamera del telefono. */
interface Camera {
    /** Quello che vede, circa dieci volte al secondo. È accesa solo finché qualcuno guarda. */
    val frames: Flow<Frame>

    /** Una foto grande di quello che vede adesso. Null se non è venuta. */
    suspend fun shoot(): Frame?
}

/** Una foto come esce dalla fotocamera. Per vederla come sullo schermo va girata in senso orario di [turn] quarti di giro. */
class Frame(val photo: Photo, val turn: Int = 0)
