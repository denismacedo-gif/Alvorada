package com.example.sleep

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object SleepClipStorage {
    private const val CLIPS_DIR_NAME = "sleep_clips"
    const val MAX_CLIPS_TOTAL = 80

    fun clipsDir(context: Context): File =
        File(context.filesDir, CLIPS_DIR_NAME).apply { mkdirs() }

    fun saveTrimmedNoiseClip(
        clipsDir: File,
        timestampMillis: Long,
        category: SleepSoundCategory,
        pcm: ShortArray,
        sampleRate: Int
    ): String {
        if (pcm.isEmpty()) return ""
        clipsDir.mkdirs()

        // Enforce rolling storage cap so overnight monitoring stays compact
        val existing = clipsDir.listFiles { f -> f.isFile && f.name.endsWith(".wav") }
            ?.sortedBy { it.lastModified() }
            .orEmpty()
        if (existing.size >= MAX_CLIPS_TOTAL) {
            val removeCount = (existing.size - MAX_CLIPS_TOTAL + 1).coerceAtLeast(0)
            existing.take(removeCount).forEach { runCatching { it.delete() } }
        }

        val outFile = File(clipsDir, "sleep_${timestampMillis}_${category.name.lowercase()}.wav")
        return if (writeWavMono16Bit(outFile, pcm, sampleRate)) {
            outFile.absolutePath
        } else {
            ""
        }
    }

    fun writeWavMono16Bit(
        outputFile: File,
        pcm: ShortArray,
        sampleRate: Int
    ): Boolean {
        if (pcm.isEmpty() || sampleRate <= 0) return false
        return runCatching {
            val dataSizeBytes = pcm.size * 2
            val riffChunkSize = 36 + dataSizeBytes
            val byteRate = sampleRate * 2 // mono * 16-bit

            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(riffChunkSize)
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16) // PCM subchunk size
                putShort(1) // AudioFormat = PCM
                putShort(1) // NumChannels = 1 (mono)
                putInt(sampleRate)
                putInt(byteRate)
                putShort(2) // BlockAlign
                putShort(16) // BitsPerSample
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(dataSizeBytes)
            }.array()

            val payload = ByteArray(dataSizeBytes)
            ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm)

            FileOutputStream(outputFile).use { fos ->
                fos.write(header)
                fos.write(payload)
            }
            true
        }.getOrDefault(false)
    }

    fun deleteAllClips(context: Context) {
        runCatching {
            val dir = File(context.filesDir, CLIPS_DIR_NAME)
            if (dir.exists()) {
                dir.listFiles()?.forEach { it.delete() }
            }
        }
    }
}

class SleepClipPlayer {
    private var mediaPlayer: MediaPlayer? = null
    private val _playingClipPath = MutableStateFlow<String?>(null)
    val playingClipPath: StateFlow<String?> = _playingClipPath.asStateFlow()

    fun togglePlay(clipPath: String) {
        if (clipPath.isBlank()) return
        if (_playingClipPath.value == clipPath) {
            stop()
            return
        }
        stop()

        val file = File(clipPath)
        if (!file.exists() || file.length() <= 44L) return

        val player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener { stop() }
                setOnErrorListener { _, _, _ ->
                    stop()
                    true
                }
                prepare()
                start()
            }
        }.getOrNull()

        if (player == null) {
            _playingClipPath.value = null
            return
        }
        mediaPlayer = player
        _playingClipPath.value = clipPath
    }

    fun stop() {
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _playingClipPath.value = null
    }
}
