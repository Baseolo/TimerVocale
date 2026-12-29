package it.timervocale

import android.Manifest.permission.RECORD_AUDIO
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService

class MainActivity : Activity(), RecognitionListener {
    private val handler = Handler(Looper.getMainLooper())
    private val interpreter = VoiceInterpreter()
    private lateinit var sounds: Sounds
    private lateinit var activityView: TextView
    private lateinit var countdownView: TextView
    private lateinit var statusView: TextView
    private lateinit var ring: RingLayout
    private lateinit var micIcon: View
    private lateinit var idleHints: View
    private lateinit var stopHint: View

    private var model: Model? = null
    private var modelLoading = false
    private var recognizer: Recognizer? = null
    private var speech: SpeechService? = null
    private var visible = false
    private var destroyed = false

    // Tempi su SystemClock.elapsedRealtime(); 0 = fermo
    private var activityStart = 0L
    private var activityElapsed = 0L
    private var countdownEnd = 0L
    private var countdownTotal = 0L

    private val activityTick = object : Runnable {
        override fun run() {
            activityElapsed = now() - activityStart
            showActivity()
            handler.postDelayed(this, 1000 - activityElapsed % 1000)
        }
    }

    private val countdownTick = object : Runnable {
        override fun run() {
            val left = ((countdownEnd - now() + 999) / 1000).toInt().coerceAtLeast(0)
            showCountdown(left)
            cueFor(left)?.let(sounds::play)
            if (left == 0) endCountdown()
            else handler.postDelayed(this, (countdownEnd - (left - 1) * 1000L - now()).coerceAtLeast(1))
        }
    }

    private val resumeListening = Runnable { speech?.setPause(false) }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(R.layout.main)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream = AudioManager.STREAM_MUSIC
        activityView = findViewById(R.id.activityTimer)
        countdownView = findViewById(R.id.countdown)
        statusView = findViewById(R.id.status)
        ring = findViewById(R.id.ring)
        micIcon = findViewById(R.id.mic)
        idleHints = findViewById(R.id.idleHints)
        stopHint = findViewById(R.id.stopHint)
        sounds = Sounds()
        state?.let {
            activityStart = it.getLong("activityStart")
            activityElapsed = it.getLong("activityElapsed")
            countdownEnd = it.getLong("countdownEnd")
            countdownTotal = it.getLong("countdownTotal")
        }
        showActivity()
        if (activityStart > 0) activityTick.run()
        if (countdownEnd > now()) {
            ring.start(countdownEnd, countdownTotal)
            countdownTick.run()
        } else countdownEnd = 0
        showHints()
        if (!hasMic()) requestPermissions(arrayOf(RECORD_AUDIO), 1)
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putLong("activityStart", activityStart)
        out.putLong("activityElapsed", activityElapsed)
        out.putLong("countdownEnd", countdownEnd)
        out.putLong("countdownTotal", countdownTotal)
    }

    override fun onStart() {
        super.onStart()
        visible = true
        listen()
    }

    override fun onStop() {
        visible = false
        stopListening()
        super.onStop()
    }

    override fun onDestroy() {
        destroyed = true
        handler.removeCallbacksAndMessages(null)
        sounds.release()
        model?.close()
        model = null
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) = listen()

    // --- Ascolto ---

    private fun hasMic() = checkSelfPermission(RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun listen() {
        if (!visible || speech != null) return
        if (!hasMic()) return problem(R.string.no_mic) {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            )
        }
        val model = model ?: return loadModel()
        try {
            val r = Recognizer(model, SAMPLE_RATE, JSONArray(grammarPhrases()).toString())
            recognizer = r
            speech = SpeechService(r, SAMPLE_RATE).also { it.startListening(this) }
            showListening()
        } catch (e: Exception) {
            onError(e)
        }
    }

    private fun loadModel() {
        if (modelLoading) return
        modelLoading = true
        status(R.string.loading, OK)
        StorageService.unpack(this, "model-it", "model", { loaded ->
            modelLoading = false
            if (destroyed) loaded.close() else {
                model = loaded
                listen()
            }
        }, { e ->
            modelLoading = false
            Log.e(TAG, "modello", e)
            if (!destroyed) problem(R.string.model_error) { listen() }
        })
    }

    private fun stopListening() {
        speech?.let { it.cancel(); it.shutdown() }
        speech = null
        recognizer?.close()
        recognizer = null
    }

    override fun onPartialResult(hypothesis: String) {
        if (speech == null) return
        val text = JSONObject(hypothesis).optString("partial")
        interpreter.onPartial(text, countdownEnd > 0)?.let {
            execute(it) // azzera anche il riconoscitore: lo stesso "stop" non torna come risultato finale
        }
    }

    override fun onResult(hypothesis: String) {
        if (speech == null) return
        val text = JSONObject(hypothesis).optString("text")
        interpreter.onFinal(text, countdownEnd > 0, now())?.let(::execute)
    }

    override fun onFinalResult(hypothesis: String) = Unit
    override fun onTimeout() = Unit

    override fun onError(e: Exception) {
        Log.e(TAG, "microfono", e)
        stopListening()
        problem(R.string.mic_error) { listen() }
    }

    // --- Comandi ---

    private fun execute(command: Command) {
        Log.i(TAG, "comando: $command")
        if (command == Command.BadCountdown) return status(R.string.bad_countdown, WARN)
        confirm()
        when (command) {
            Command.StartActivity -> if (activityStart == 0L) {
                activityStart = now()
                activityTick.run()
            }
            Command.EndActivity -> if (activityStart > 0) {
                handler.removeCallbacks(activityTick)
                activityElapsed = now() - activityStart
                activityStart = 0
                showActivity()
            }
            is Command.Countdown -> {
                countdownTotal = command.seconds * 1000L
                countdownEnd = now() + countdownTotal
                ring.start(countdownEnd, countdownTotal)
                showCountdown(command.seconds)
                showHints()
                handler.postDelayed(countdownTick, 1000)
            }
            Command.Stop -> endCountdown()
            Command.Reset -> {
                handler.removeCallbacks(activityTick)
                activityStart = 0
                activityElapsed = 0
                showActivity()
                endCountdown()
                countdownView.text = ""
                micIcon.visibility = View.VISIBLE
            }
            // lascia finire il suono di conferma
            Command.Exit -> handler.postDelayed({ finishAndRemoveTask() }, sounds.confirmMs + 100)
            Command.BadCountdown -> Unit
        }
        showListening()
    }

    /** Suona la conferma; intanto il microfono è in pausa, così l'app non ascolta sé stessa. */
    private fun confirm() {
        speech?.setPause(true)
        speech?.reset()
        handler.removeCallbacks(resumeListening)
        handler.postDelayed(resumeListening, sounds.confirmMs + 150)
        sounds.playConfirm()
    }

    private fun endCountdown() {
        handler.removeCallbacks(countdownTick)
        countdownEnd = 0
        ring.stop()
        countdownView.setTextColor(getColor(R.color.dim))
        showHints()
        if (speech != null) showListening()
    }

    // --- Schermo ---

    private fun now() = SystemClock.elapsedRealtime()

    private fun showActivity() {
        activityView.isActivated = activityStart > 0
        activityView.text = getString(R.string.activity_label, formatActivity(activityElapsed / 1000))
    }

    private fun showCountdown(left: Int) {
        micIcon.visibility = View.GONE
        countdownView.setTextColor(getColor(if (left <= LAST_SECONDS) R.color.coral else R.color.white))
        countdownView.text = formatCountdown(left)
    }

    private fun showHints() {
        val running = countdownEnd > 0
        idleHints.visibility = if (running) View.INVISIBLE else View.VISIBLE
        stopHint.visibility = if (running) View.VISIBLE else View.INVISIBLE
    }

    private fun showListening() =
        status(if (countdownEnd > 0) R.string.listening_stop else R.string.listening, OK)

    private fun status(text: Int, color: Int) {
        statusView.setText(text)
        statusView.setTextColor(getColor(color))
        statusView.setOnClickListener(null)
        statusView.isClickable = false
    }

    private fun problem(text: Int, onTap: () -> Unit) {
        status(text, WARN)
        statusView.setOnClickListener { onTap() }
    }

    private companion object {
        const val TAG = "TimerVocale"
        const val SAMPLE_RATE = 16000f
        val OK = R.color.mint
        val WARN = R.color.amber
    }
}
