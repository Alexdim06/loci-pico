package io.github.alexdim06.loci.content

import android.content.Context
import android.media.AudioTrack
import com.pico.spatial.core.ecs.Entity
import java.nio.ByteBuffer
import java.nio.ByteOrder
import loci.model.Concept
import loci.model.Room

/** Recorded names and questions of the ready-made rooms (assets/voice, 16 kHz mono WAV). A room without a recording stays silent. */
class Voice(private val context: Context) {
    private val files = context.assets.list("voice").orEmpty().toSet()
    private var last: AudioTrack? = null

    fun name(room: Room, c: Concept, at: Entity?) = say(room, "${room.id}_${c.id}.wav", at, 0)
    /** After the chime of the answer. */
    fun reveal(room: Room, c: Concept, at: Entity?) = say(room, "${room.id}_${c.id}.wav", at, 450)
    fun question(room: Room, c: Concept, at: Entity?) = say(room, "q_${room.id}_${c.id}.wav", at, 150)

    private fun say(room: Room, file: String, at: Entity?, waitMs: Int) {
        hush()
        if (Sfx.muted || room.source == "ai" || file !in files) return
        runCatching {
            val b = context.assets.open("voice/$file").use { it.readBytes() }
            val wait = RATE * waitMs / 1000
            val pcm = ShortArray(wait + (b.size - WAV_HEADER) / 2)
            ByteBuffer.wrap(b, WAV_HEADER, b.size - WAV_HEADER).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm, wait, pcm.size - wait)
            last = Sfx.play(pcm, RATE, at)
        }.onFailure { android.util.Log.w("Loci", "voice $file", it) }
    }

    /** One voice at a time. */
    fun hush() { last?.let { runCatching { it.pause(); it.release() } }; last = null }

    private companion object { const val RATE = 16_000; const val WAV_HEADER = 44 }
}
