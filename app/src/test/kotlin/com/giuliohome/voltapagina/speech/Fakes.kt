package com.giuliohome.voltapagina.speech

/** Un motore che non fa rumore: tiene la coda, e parla quando glielo dice la prova. */
internal class FakeEngine(
    override val voices: List<Voice>,
    private val listener: EngineListener,
    override val name: String? = null,
) : Engine {

    /** Un ordine in coda. [text] è null se è un silenzio. */
    class Order(val id: String, val text: String?, val voice: Voice?, val rate: Float, val pitch: Float)

    val queue = ArrayList<Order>()

    /** Quello che c'è da dire, senza i silenzi. */
    val texts get() = queue.mapNotNull { it.text }
    var isBroken = false
    var isClosed = false
    override var isSpeaking = false

    override fun speak(id: String, text: String, voice: Voice, rate: Float, pitch: Float): Boolean {
        if (isBroken) return false
        isSpeaking = true
        return queue.add(Order(id, text, voice, rate, pitch))
    }

    override fun rest(id: String, millis: Long) {
        queue += Order(id, null, null, 1f, 1f)
    }

    override fun stop() {
        isSpeaking = false
        queue.clear()
    }

    override fun close() {
        isClosed = true
    }

    /** Comincia la prima cosa in coda. */
    fun starts() = listener.onStart(queue.first().id)

    /** Si sente [word], nella prima cosa in coda. */
    fun says(word: String) {
        val order = queue.first()
        order.text!!.indexOf(word).let { listener.onWord(order.id, it, it + word.length) }
    }

    /** Dice tutta la prima cosa in coda. */
    fun finishesOne() {
        val order = queue.first()
        listener.onStart(order.id)
        listener.onEnd(order.id)
        queue.remove(order)
        isSpeaking = queue.isNotEmpty()
    }

    /** Un'altra app che usa lo stesso motore, come TalkBack, gli toglie di mano tutto. */
    fun isSilenced() {
        val lost = queue.toList()
        stop()
        for (order in lost) listener.onStop(order.id)
    }

    /** Non riesce a dire la prima cosa in coda. */
    fun failsOne() {
        val order = queue.removeFirst()
        isSpeaking = queue.isNotEmpty()
        listener.onStart(order.id)
        listener.onFail(order.id)
    }
}

internal class FakeFloor : Floor {
    var isFree = true
    val isTaken get() = onCue != null
    private var onCue: ((Cue) -> Unit)? = null

    override fun take(onCue: (Cue) -> Unit): Boolean {
        // Come quello vero: chi ha la parola, o è in fila per riaverla, non la chiede di nuovo.
        if (!isTaken && !isFree) return false
        this.onCue = onCue
        return true
    }

    override fun leave() {
        onCue = null
    }

    fun cue(cue: Cue) = onCue!!(cue)
}
