package com.giuliohome.voltapagina

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.giuliohome.voltapagina.data.Settings
import com.giuliohome.voltapagina.speech.Narration
import com.giuliohome.voltapagina.speech.Pace
import com.giuliohome.voltapagina.speech.openingLineIn
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted.Companion.WhileSubscribed
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Che cosa si vede. */
sealed interface Scene {
    /** Il buio della stanza, e la finestra sul libro. */
    data object Room : Scene

    /** La pagina che si sente. */
    data class Paper(val leaf: Leaf) : Scene
}

internal fun sceneOf(leaves: List<Leaf>, narration: Narration): Scene {
    val phrase = narration.phrase
    // Una pagina appena trovata si vede subito, anche se la prima frase non è ancora pronta.
    val leaf = if (phrase == null) leaves.lastOrNull()?.takeIf { !it.page.isComplete } else leaves.find { it.id == phrase.page }
    return if (leaf == null) Scene.Room else Scene.Paper(leaf)
}

enum class Place { BOOK, SETTINGS }

/** Quello che serve allo schermo, e che resta quando si gira il telefono. */
class BookViewModel(private val app: VoltapaginaApp, private val saved: SavedStateHandle) : ViewModel() {

    private val reader = app.reader
    private val narrator = app.narrator
    private val store = app.store

    val camera = app.camera
    val headset = app.headset
    val gaze = reader.gaze
    val leaves = reader.leaves
    val narration = narrator.narration
    val voices = narrator.voices
    val engineName get() = narrator.engineName

    /** Null finché non sono state lette. */
    val settings = store.settings

    /** Fra una frase e l'altra può non esserci niente da dire, per un istante: per così poco non si volta pagina. */
    @OptIn(FlowPreview::class)
    val scene: StateFlow<Scene> = combine(leaves, narration, ::sceneOf)
        .debounce { if (it == Scene.Room) BLINK else 0L }
        .stateIn(viewModelScope, WhileSubscribed(5_000), sceneOf(leaves.value, narration.value))

    /** Sul telefono non c'è una voce per quello che c'è da leggere. */
    val lacksVoice: Flow<Boolean> = combine(voices, narration) { voices, narration -> voices?.isEmpty() == true || narration.pace == Pace.MUTE }
        .distinctUntilChanged()

    var place: Place by mutableStateOf(saved["place"] ?: Place.BOOK)
        private set

    fun open(place: Place) {
        this.place = place
        saved["place"] = place
    }

    // ── La pagina ──

    fun allow(isAllowed: Boolean) = reader.allow(isAllowed)

    fun wake() = reader.wake()

    fun skipPage() = reader.skipPage()

    fun readAgain() = reader.readAgain()

    // ── La voce ──

    /** Per sapere che voci ci sono. */
    fun wakeVoice() = narrator.wake()

    fun play() = narrator.play()

    fun pause() = narrator.pause()

    fun playOrPause() = if (narration.value.pace.isGoing) pause() else play()

    fun next() = narrator.next()

    fun previous() = narrator.previous()

    /** Riparte dalla parola che comprende la lettera [letter]. */
    fun readFrom(leaf: Leaf, letter: Int) = narrator.goTo(leaf.id, letter)

    /** Dice l'inizio di un libro famoso. Se sta già leggendo non serve: il cambiamento si sente lì. */
    fun tryVoice(language: String) = narrator.say(openingLineIn(language), language)

    // ── Le scelte ──

    /** In che lingua sono i libri, per quanto se ne sa. */
    fun languageOf(settings: Settings, leaves: List<Leaf>): String = settings.language ?: leaves.lastOrNull()?.language ?: app.language

    fun change(change: Settings.() -> Settings) {
        viewModelScope.launch { store.change(change) }
    }

    companion object {
        private const val BLINK = 80L

        val Factory = viewModelFactory {
            initializer { BookViewModel(get(APPLICATION_KEY) as VoltapaginaApp, createSavedStateHandle()) }
        }
    }
}
