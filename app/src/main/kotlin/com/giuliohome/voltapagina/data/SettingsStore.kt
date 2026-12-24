package com.giuliohome.voltapagina.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Le scelte salvate. La copia buona è quella in memoria, che cambia subito: il file la segue. */
class SettingsStore(file: JsonFile<Settings>, scope: CoroutineScope) {

    private val current = MutableStateFlow<Settings?>(null)

    /** Null finché non sono state lette. */
    val settings: StateFlow<Settings?> = current.asStateFlow()

    init {
        scope.launch {
            var saved = file.read() ?: Settings()
            current.value = saved
            current.filterNotNull().collect {
                if (it == saved) return@collect
                file.write(it)
                saved = it
            }
        }
    }

    suspend fun read(): Settings = settings.filterNotNull().first()

    suspend fun change(change: Settings.() -> Settings) {
        read()
        current.update { it?.change() }
    }
}
