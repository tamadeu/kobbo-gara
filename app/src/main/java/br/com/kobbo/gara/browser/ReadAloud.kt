package br.com.kobbo.gara.browser

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * Lê o texto de uma página em voz alta com o sintetizador de voz do Android, um bloco
 * (parágrafo) de cada vez, para poder pausar, voltar e avançar.
 */
class ReadAloud(private val context: Context) : TextToSpeech.OnInitListener {

    enum class State { IDLE, LOADING, SPEAKING, PAUSED }

    var state by mutableStateOf(State.IDLE)
        private set
    var title by mutableStateOf("")
        private set
    var index by mutableIntStateOf(0)
        private set
    var total by mutableIntStateOf(0)
        private set

    /** Avisos para a pessoa (voz indisponível, por exemplo). */
    var onMessage: (String) -> Unit = {}

    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    private var items: List<String> = emptyList()
    private var language: Locale = Locale.forLanguageTag("pt-BR")

    fun prepare() {
        state = State.LOADING
        if (tts == null) tts = TextToSpeech(context.applicationContext, this)
    }

    fun start(title: String, lang: String, blocks: List<String>) {
        if (blocks.isEmpty()) {
            state = State.IDLE
            onMessage("Não achei texto para ler nesta página")
            return
        }
        this.title = title
        val maxLength = TextToSpeech.getMaxSpeechInputLength() - 1
        items = blocks.flatMap { split(it, maxLength) }
        total = items.size
        index = 0
        language = lang.takeIf { it.isNotBlank() }?.let(Locale::forLanguageTag) ?: Locale.forLanguageTag("pt-BR")
        prepare()
        if (ready) speak()
    }

    override fun onInit(status: Int) {
        main.post {
            ready = status == TextToSpeech.SUCCESS
            if (!ready) {
                state = State.IDLE
                onMessage("A leitura em voz alta não está disponível neste aparelho")
                return@post
            }
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    main.post { if (state == State.SPEAKING && utteranceId == "b$index") next() }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    main.post { if (state == State.SPEAKING && utteranceId == "b$index") next() }
                }
            })
            if (items.isNotEmpty() && state == State.LOADING) speak()
        }
    }

    private fun speak() {
        val engine = tts ?: return
        val result = engine.setLanguage(language)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.forLanguageTag("pt-BR"))
        }
        state = State.SPEAKING
        engine.speak(items[index], TextToSpeech.QUEUE_FLUSH, null, "b$index")
    }

    fun pause() {
        if (state != State.SPEAKING) return
        state = State.PAUSED
        tts?.stop()
    }

    fun resume() {
        if (state == State.PAUSED && items.isNotEmpty()) speak()
    }

    fun next() {
        if (index < items.lastIndex) {
            index++
            speak()
        } else {
            stop()
        }
    }

    fun previous() {
        if (items.isEmpty()) return
        index = (index - 1).coerceAtLeast(0)
        speak()
    }

    fun stop() {
        tts?.stop()
        state = State.IDLE
        items = emptyList()
        total = 0
        index = 0
    }

    fun release() {
        stop()
        tts?.shutdown()
        tts = null
        ready = false
    }

    // Blocos longos demais para o sintetizador são quebrados nas frases.
    private fun split(text: String, maxLength: Int): List<String> {
        if (text.length <= maxLength) return listOf(text)
        val parts = mutableListOf<String>()
        val current = StringBuilder()
        text.split(Regex("(?<=[.!?])\\s+")).forEach { sentence ->
            if (current.length + sentence.length + 1 > maxLength && current.isNotEmpty()) {
                parts.add(current.toString())
                current.clear()
            }
            if (sentence.length > maxLength) {
                sentence.chunked(maxLength).forEach { parts.add(it) }
            } else {
                if (current.isNotEmpty()) current.append(' ')
                current.append(sentence)
            }
        }
        if (current.isNotEmpty()) parts.add(current.toString())
        return parts
    }
}
