package it.timervocale

import android.app.Instrumentation
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.StorageService

/** Fa passare frasi registrate (assets/NN.wav + cases.txt) nel vero riconoscitore. */
class VoiceCheck : Instrumentation() {
    private var screen = false

    override fun onCreate(args: Bundle?) {
        super.onCreate(args)
        screen = args?.getString("check") == "screen"
        start()
    }

    /** Con "-e check screen" prova l'app a schermo, altrimenti le frasi. */
    override fun onStart() = if (screen) screenCheck() else voiceCheck()

    private fun voiceCheck() {
        val out = StringBuilder("\n")
        var failed = 0
        try {
            val model = Model(StorageService.sync(targetContext, "model-it", "model"))
            val rec = Recognizer(model, 16000f, JSONArray(grammarPhrases()).toString())
            val cases = context.assets.open("cases.txt").bufferedReader().readLines().filter { it.isNotBlank() }
            for (line in cases) {
                val (file, running, expected, phrase) = line.split('|')
                val pcm = context.assets.open(file).readBytes().drop(44).toByteArray()
                val v = VoiceInterpreter()
                val got = mutableListOf<Command>()
                val heard = mutableListOf<String>()
                var time = 0L
                rec.reset()
                for (from in pcm.indices step 6400) { // blocchi da 0,2 s, come SpeechService
                    val chunk = pcm.copyOfRange(from, minOf(from + 6400, pcm.size))
                    time += 200
                    val command = if (rec.acceptWaveForm(chunk, chunk.size)) {
                        val text = JSONObject(rec.result).optString("text")
                        if (text.isNotEmpty()) heard += text
                        v.onFinal(text, running == "1", time)
                    } else {
                        v.onPartial(JSONObject(rec.partialResult).optString("partial"), running == "1")
                            ?.also { rec.reset() }
                    }
                    command?.let { got += it }
                }
                val ok = got.joinToString(",") == expected
                if (!ok) failed++
                out.append("${if (ok) "OK  " else "FAIL"} \"$phrase\" -> $got  sentito=$heard\n")
            }
            // il suono di conferma non deve valere come comando
            val tone = confirmTone(16000) + ShortArray(32000)
            rec.reset()
            rec.acceptWaveForm(tone, tone.size)
            val heard = JSONObject(rec.finalResult).optString("text")
            val toneOk = parseCommand(heard) == null
            if (!toneOk) failed++
            out.append("${if (toneOk) "OK  " else "FAIL"} suono di conferma: sentito=[$heard]\n")
            out.append("${cases.size} frasi, $failed errori\n")
        } catch (e: Throwable) {
            failed++
            out.append(e.stackTraceToString())
        }
        finish(if (failed == 0) -1 else 1, Bundle().apply { putString("stream", out.toString()) })
    }
}
