package io.github.alexdim06.loci.content

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin

/** Short synthesized tones (no audio assets, no licences). Every sound is optional: failures are swallowed. */
object Sfx {
    enum class Kind(val notes: List<Pair<Double, Int>>) { // Hz to ms
        SPAWN(listOf(523.25 to 90, 659.25 to 90, 783.99 to 160)),
        GRAB(listOf(440.0 to 70)),
        DROP(listOf(330.0 to 90)),
        CORRECT(listOf(659.25 to 90, 880.0 to 180)),
        WRONG(listOf(294.0 to 120, 220.0 to 200)),
        FINISH(listOf(523.25 to 110, 659.25 to 110, 783.99 to 110, 1046.5 to 300)),
    }

    @Volatile var muted = false
    private const val RATE = 22050

    fun pcm(kind: Kind): ShortArray {
        val out = ArrayList<Short>()
        for ((hz, ms) in kind.notes) {
            val n = RATE * ms / 1000
            for (i in 0 until n) {
                val env = minOf(1.0, i / 200.0, (n - i) / 400.0) // click-free attack/release
                out += (sin(2 * PI * hz * i / RATE) * env * 0.35 * Short.MAX_VALUE).toInt().toShort()
            }
        }
        return out.toShortArray()
    }

    private val cache = HashMap<Kind, ShortArray>()

    fun play(kind: Kind) {
        if (muted) return
        runCatching {
            val data = cache.getOrPut(kind) { pcm(kind) }
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(data.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(data, 0, data.size)
            track.setNotificationMarkerPosition(data.size - 1)
            track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(t: AudioTrack) = t.release()
                override fun onPeriodicNotification(t: AudioTrack) {}
            })
            track.play()
        }
    }
}
