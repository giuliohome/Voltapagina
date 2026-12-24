package com.giuliohome.voltapagina.data

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Un oggetto salvato in un file, per ritrovarlo alla prossima apertura. La copia buona è quella in memoria: se il file
 * manca, è rovinato o il telefono non riesce a scriverlo, l'app va avanti lo stesso.
 */
class JsonFile<T : Any>(
    private val file: File,
    private val serializer: KSerializer<T>,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {

    suspend fun read(): T? = withContext(io) {
        try {
            SavedJson.decodeFromString(serializer, file.readText())
        } catch (_: IOException) {
            null
        } catch (_: SerializationException) {
            null
        }
    }

    suspend fun write(value: T): Unit = withContext(io) { file.rewrite(SavedJson.encodeToString(serializer, value)) }
}

/** Scrive di fianco e poi scambia i file: se l'app viene chiusa a metà, o non c'è più spazio, resta quello di prima. */
private fun File.rewrite(text: String) {
    val draft = resolveSibling("$name.tmp")
    try {
        draft.writeText(text)
        Files.move(draft.toPath(), toPath(), REPLACE_EXISTING, ATOMIC_MOVE)
    } catch (_: IOException) {
        draft.delete()
    }
}

private val SavedJson = Json { ignoreUnknownKeys = true }
