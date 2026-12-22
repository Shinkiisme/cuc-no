package com.debtflow.feature.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

/** Turns spoken Vietnamese into text on the phone. Sound is only held in memory while listening, never written anywhere. */
class SpeechReader(private val context: Context) {
    /**
     * Listens until [stopped] turns true or [MaxSeconds] pass, then returns the text.
     * [onHeard] gets the text so far, [onLevel] the loudness from 0 to 1. Needs the microphone permission.
     */
    suspend fun listen(names: List<String>, stopped: () -> Boolean, onLevel: (Float) -> Unit, onHeard: (String) -> Unit): String = coroutineScope {
        // Recording starts at once; the model loads meanwhile and catches up.
        val loading = async(Dispatchers.Default) { recognizer() }
        val sound = FloatArray(SampleRate * MaxSeconds)
        var filled = 0
        var partial = launch { }
        try {
            withContext(Dispatchers.IO) {
                val recorder = recorder()
                try {
                    recorder.startRecording()
                    val chunk = FloatArray(SampleRate / 20)
                    while (isActive && !stopped() && filled < sound.size) {
                        val n = recorder.read(chunk, 0, minOf(chunk.size, sound.size - filled), AudioRecord.READ_BLOCKING)
                        check(n > 0) { "Không nghe được từ micro" }
                        chunk.copyInto(sound, filled, 0, n)
                        filled += n
                        onLevel(loudness(chunk, n))
                        if (partial.isCompleted && loading.isCompleted) {
                            val heard = sound.copyOf(filled)
                            partial = this@coroutineScope.launch(Dispatchers.Default) { onHeard(read(loading.await(), heard, names)) }
                        }
                    }
                } finally {
                    recorder.release()
                }
            }
            onLevel(0f)
            partial.join()
            withContext(Dispatchers.Default) { read(loading.await(), sound.copyOf(filled), names) }
        } finally {
            // Native memory is not garbage collected, and must outlive the last decode.
            withContext(kotlinx.coroutines.NonCancellable) {
                partial.join()
                runCatching { loading.await() }.getOrNull()?.release()
            }
        }
    }

    internal fun recognizer() = OfflineRecognizer(context.assets, OfflineRecognizerConfig(
        modelConfig = OfflineModelConfig(
            transducer = OfflineTransducerModelConfig("speech/encoder.int8.onnx", "speech/decoder.onnx", "speech/joiner.int8.onnx"),
            tokens = "speech/tokens.txt", modelingUnit = "bpe", bpeVocab = "speech/bpe.vocab", modelType = "transducer", numThreads = 4),
        // Beam search is what lets the saved names be listened for.
        decodingMethod = "modified_beam_search", hotwordsScore = 3f))

    internal fun read(recognizer: OfflineRecognizer, sound: FloatArray, names: List<String>): String {
        if (loudest(sound) < Silence) return ""
        val words = names.map { it.uppercase().trim() }.filter { n -> n.isNotEmpty() && n.all { it.isLetter() || it == ' ' } }.distinct()
        val stream = if (words.isEmpty()) recognizer.createStream() else recognizer.createStream(words.joinToString("/"))
        try {
            // Without some silence first, the opening word (usually a name) is often lost.
            val pause = FloatArray(SampleRate * 2 / 5)
            stream.acceptWaveform(pause + sound + pause, SampleRate)
            recognizer.decode(stream)
            return putNamesBack(recognizer.getResult(stream).text, names)
        } finally {
            stream.release()
        }
    }

    @SuppressLint("MissingPermission") // The screen asks before it calls listen().
    private fun recorder(): AudioRecord {
        val format = AudioFormat.Builder().setSampleRate(SampleRate).setChannelMask(AudioFormat.CHANNEL_IN_MONO).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).build()
        return AudioRecord.Builder().setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION).setAudioFormat(format)
            .setBufferSizeInBytes(SampleRate * Float.SIZE_BYTES).build()
    }

    private fun loudness(chunk: FloatArray, n: Int): Float {
        var sum = 0f
        for (i in 0 until n) sum += chunk[i] * chunk[i]
        return (sqrt(sum / n) * 8f).coerceAtMost(1f)
    }

    private fun loudest(sound: FloatArray) = sound.maxOfOrNull { kotlin.math.abs(it) } ?: 0f

    companion object {
        const val SampleRate = 16_000
        const val MaxSeconds = 60
        private const val Silence = 0.004f
    }
}
