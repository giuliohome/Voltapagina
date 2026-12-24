package com.giuliohome.voltapagina.eye

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer

/** Una rete neurale già addestrata. */
fun interface Net {
    /** [shape] sono le misure di [input]: quante immagini, quanti canali, l'altezza e la larghezza. */
    fun run(input: FloatArray, vararg shape: Int): FloatArray
}

/** Una rete che gira qui: dal telefono non esce niente. */
class LocalNet(model: ByteArray) : Net {

    private val environment = OrtEnvironment.getEnvironment()

    private val session: OrtSession = OrtSession.SessionOptions().use { options ->
        // I processori veloci di un telefono sono al massimo quattro: aspettare anche gli altri fa andare più piano.
        options.setIntraOpNumThreads((Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4))
        environment.createSession(model, options)
    }

    override fun run(input: FloatArray, vararg shape: Int): FloatArray {
        val sizes = LongArray(shape.size) { shape[it].toLong() }
        return OnnxTensor.createTensor(environment, FloatBuffer.wrap(input), sizes).use { tensor ->
            session.run(mapOf(session.inputNames.first() to tensor)).use { answer ->
                val values = (answer[0] as OnnxTensor).floatBuffer
                FloatArray(values.remaining()).also(values::get)
            }
        }
    }
}
