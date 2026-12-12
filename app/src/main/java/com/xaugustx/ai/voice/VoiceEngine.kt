package com.xaugustx.ai.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Interfaz comun de voz OFFLINE.
 *
 * Implementacion integrada: [AndroidVoiceEngine] usa los servicios del sistema
 * Android (TextToSpeech del sistema para lectura en espanol, y SpeechRecognizer
 * del sistema solicitando modo sin conexion). Si el dispositivo no los soporta,
 * [isAvailable] es false con motivo y la UI lo deshabilita con explicacion:
 * nunca se simula voz.
 *
 * Futuro sin riesgo (NO integrado en esta entrega): un motor whisper.cpp para
 * dictado 100 % offline requeriria su propio NDK + un modelo de voz de cientos
 * de MB descargado con autorizacion expresa, como los LLM. Queda como segunda
 * implementacion posible de esta interfaz; ver README.
 */
interface VoiceEngine {
    val id: String
    val displayName: String

    /** TTS (lectura de respuestas) listo y con voz espanol disponible. */
    val isTtsReady: Boolean
    val ttsUnavailableReason: String?

    /** STT (dictado) presente en el dispositivo. El permiso de microfono lo pide la UI al usarlo. */
    val isSttAvailable: Boolean
    val sttUnavailableReason: String?

    fun speak(text: String, onError: (String) -> Unit = {})
    fun stopSpeaking()
    fun startListening(onResult: (String) -> Unit, onError: (String) -> Unit)
    fun stopListening()
    fun shutdown()
}

class AndroidVoiceEngine(context: Context) : VoiceEngine, TextToSpeech.OnInitListener {

    override val id: String = "android-system-voice"
    override val displayName: String = "Voz del sistema Android (offline)"

    private val appContext: Context = context.applicationContext
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private var ttsInitDone = false
    private var ttsInitOk = false
    private var spanishTtsOk = false

    override var isTtsReady: Boolean = false
        private set
    override var ttsUnavailableReason: String? = "Motor de voz del sistema aun no inicializado."
        private set

    override val isSttAvailable: Boolean =
        try {
            SpeechRecognizer.isRecognitionAvailable(appContext)
        } catch (_: Throwable) {
            false
        }
    override val sttUnavailableReason: String? =
        if (isSttAvailable) null
        else "El dispositivo no ofrece reconocimiento de voz del sistema (dictado no disponible)."

    init {
        try {
            tts = TextToSpeech(appContext, this, "com.google.android.tts")
            if (tts == null) {
                // Reintento con el motor por defecto del sistema si el paquete concreto no existe.
                tts = TextToSpeech(appContext, this)
            }
        } catch (t: Throwable) {
            ttsInitDone = true
            ttsInitOk = false
            ttsUnavailableReason = "No se pudo iniciar TextToSpeech del sistema: ${t.message}"
        }
    }

    override fun onInit(status: Int) {
        ttsInitDone = true
        if (status != TextToSpeech.SUCCESS) {
            ttsInitOk = false
            isTtsReady = false
            ttsUnavailableReason = "TextToSpeech del sistema no se inicio (codigo $status)."
            return
        }
        ttsInitOk = true
        val engine = tts ?: run {
            isTtsReady = false
            ttsUnavailableReason = "TextToSpeech del sistema no disponible en este dispositivo."
            return
        }
        // Espanol: preferir es-ES; aceptar es disponible en general.
        var result = engine.setLanguage(Locale("es", "ES"))
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            result = engine.setLanguage(Locale("es"))
        }
        spanishTtsOk = result != TextToSpeech.LANG_MISSING_DATA &&
            result != TextToSpeech.LANG_NOT_SUPPORTED
        if (spanishTtsOk) {
            isTtsReady = true
            ttsUnavailableReason = null
        } else {
            isTtsReady = false
            ttsUnavailableReason =
                "Este dispositivo no tiene datos de voz en espanol para TextToSpeech (lectura deshabilitada)."
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {}
            @Deprecated("Deprecated in API") override fun onError(utteranceId: String?) {}
            override fun onError(utteranceId: String?, errorCode: Int) {}
        })
    }

    override fun speak(text: String, onError: (String) -> Unit) {
        val engine = tts
        if (!isTtsReady || engine == null) {
            onError(ttsUnavailableReason ?: "Lectura de voz no disponible en este dispositivo.")
            return
        }
        val clean = text.trim()
        if (clean.isEmpty()) return
        // Trocear en frases largas evita limites de longitud del motor en algunos OEM.
        val chunks = clean.chunked(1800)
        chunks.forEachIndexed { index, chunk ->
            val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine.speak(chunk, mode, Bundle(), "xaugustx-${System.nanoTime()}-$index")
        }
    }

    override fun stopSpeaking() {
        tts?.stop()
    }

    override fun startListening(onResult: (String) -> Unit, onError: (String) -> Unit) {
        if (!isSttAvailable) {
            onError(sttUnavailableReason ?: "Dictado no disponible en este dispositivo.")
            return
        }
        stopListening()
        val main = Handler(Looper.getMainLooper())
        try {
            val rec = SpeechRecognizer.createSpeechRecognizer(appContext)
            recognizer = rec
            rec.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    main.post {
                        onError(
                            when (error) {
                                SpeechRecognizer.ERROR_AUDIO -> "Error de audio en el dictado."
                                SpeechRecognizer.ERROR_CLIENT -> "Error del reconocedor de voz."
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                                    "Falta el permiso de microfono para dictar."
                                SpeechRecognizer.ERROR_NETWORK ->
                                    "El reconocedor intento usar red y no pudo (dictado offline no disponible aqui)."
                                SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                    "Tiempo agotado del reconocedor de voz."
                                SpeechRecognizer.ERROR_NO_MATCH -> "No se entendio audio; intentalo de nuevo."
                                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "El reconocedor de voz esta ocupado."
                                SpeechRecognizer.ERROR_SERVER ->
                                    "El servicio de voz del dispositivo no respondio (posible dependencia de red del OEM)."
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No se detecto tu voz; intentalo de nuevo."
                                else -> "Error de dictado (codigo $error)."
                            }
                        )
                    }
                }
                override fun onResults(results: Bundle?) {
                    val texts = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = texts?.firstOrNull()?.trim().orEmpty()
                    main.post {
                        if (best.isNotEmpty()) onResult(best)
                        else onError("El dictado no devolvio texto.")
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                // Se solicita explicitamente reconocimiento sin conexion; algunos OEM
                // pueden ignorarlo segun su servicio (documentado: requiere prueba
                // en dispositivo; si el servicio exige red, el error se muestra).
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            rec.startListening(intent)
        } catch (t: Throwable) {
            onError("No se pudo iniciar el dictado: ${t.message}")
        }
    }

    override fun stopListening() {
        try {
            recognizer?.stopListening()
            recognizer?.destroy()
        } catch (_: Throwable) {
        }
        recognizer = null
    }

    override fun shutdown() {
        stopListening()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
        isTtsReady = false
    }

    /** Relee disponibilidad tras la inicializacion asincrona de TTS (para la UI). */
    fun refreshTtsState(): Boolean {
        if (ttsInitDone && ttsInitOk && spanishTtsOk) {
            isTtsReady = true
            ttsUnavailableReason = null
        }
        return isTtsReady
    }
}
