package it.timervocale

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin

enum class Cue { LIGHT, MEDIUM, END }

/** Suono da emettere quando mancano [remaining] secondi, o null. */
fun cueFor(remaining: Int): Cue? = when {
    remaining == 0 -> Cue.END
    remaining % 15 == 0 -> Cue.MEDIUM
    remaining % 5 == 0 -> Cue.LIGHT
    else -> null
}

/** Conferma di un comando: due note morbide che salgono (do-sol), diverse dai suoni del countdown. */
internal fun confirmTone(rate: Int): ShortArray {
    val second = rate * 110 / 1000
    return ShortArray(rate * 380 / 1000) { i ->
        fun note(hz: Double, from: Int): Double {
            val t = (i - from).toDouble() / rate
            if (t < 0) return 0.0
            val wave = sin(2 * PI * hz * t) + 0.25 * sin(4 * PI * hz * t)
            return wave * min(1.0, t / 0.005) * exp(-11 * t)
        }
        val end = min(1.0, (rate * 380 / 1000 - 1 - i) / (rate * 0.02))
        ((note(523.25, 0) + note(783.99, second)) * end * 0.4 * Short.MAX_VALUE).toInt().toShort()
    }
}

/** Tutti i suoni sono sintetizzati, così volume e durata si regolano qui. */
class Sounds {
    private val tracks = mapOf(
        Cue.LIGHT to track(tone(hz = 1000.0, ms = 50, volume = 0.12, square = false)),
        Cue.MEDIUM to track(tone(hz = 880.0, ms = 220, volume = 0.55, square = false)),
        Cue.END to track(tone(hz = 1500.0, ms = 350, volume = 0.95, square = true)),
    )

    private val confirmPcm = confirmTone(RATE)
    private val confirmTrack = track(confirmPcm)
    val confirmMs = confirmPcm.size * 1000L / RATE

    fun play(cue: Cue) = restart(tracks.getValue(cue))

    fun playConfirm() = restart(confirmTrack)

    private fun restart(t: AudioTrack) {
        t.stop()
        t.reloadStaticData()
        t.play()
    }

    fun release() {
        tracks.values.forEach { it.release() }
        confirmTrack.release()
    }

    private fun tone(hz: Double, ms: Int, volume: Double, square: Boolean): ShortArray {
        val n = RATE * ms / 1000
        val fade = RATE * 3 / 1000
        return ShortArray(n) { i ->
            val wave = sin(2 * PI * hz * i / RATE).let { if (square) 0.6 * sign(it) + 0.4 * it else it }
            // attacco immediato e coda che si smorza; 3 ms di sfumatura evitano i "click"
            val envelope = exp(-3.0 * i / n) * min(1.0, min(i, n - 1 - i).toDouble() / fade)
            (wave * envelope * volume * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun track(pcm: ShortArray) = AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .setAudioFormat(
            AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
        )
        .setTransferMode(AudioTrack.MODE_STATIC)
        .setBufferSizeInBytes(pcm.size * 2)
        .build()
        .apply { write(pcm, 0, pcm.size) }

    private companion object { const val RATE = 44100 }
}
