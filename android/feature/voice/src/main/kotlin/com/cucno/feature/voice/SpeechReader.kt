package com.cucno.feature.voice

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

/** [text] is what was heard; [otherwise] is what the second model made of it a little faster and slower, where that was something else. */
class Speech(val text: String, val otherwise: List<String>)

/** Turns spoken Vietnamese into text on the phone. Sound is only held in memory while listening, never written anywhere. */
class SpeechReader(private val context: Context) {
    // Held while listening and while freeing, so the model is never freed under a decode, or twice.
    private val lock = Mutex()
    private var kept: OfflineRecognizer? = null
    private var second: OfflineRecognizer? = null
    private var idle: Job? = null

    /**
     * Listens until [stopped] turns true or [MaxSeconds] pass, then returns the text.
     * [onHeard] gets the text so far, [onLevel] the loudness from 0 to 1. Needs the microphone permission.
     * With [dishes] of a bill it listens for those and returns plain lower-case text for [dishesIn].
     */
    suspend fun listen(names: List<String>, stopped: () -> Boolean, onLevel: (Float) -> Unit, onHeard: (String) -> Unit, dishes: List<String> = emptyList()): Speech = lock.withLock {
        idle?.cancel()
        try {
            record(names, dishForms(dishes).takeIf { dishes.isNotEmpty() }, stopped, onLevel, onHeard)
        } finally {
            // shortcut: freed by a timer only; also free on onTrimMemory if small phones kill the app for memory.
            idle = CoroutineScope(Dispatchers.Default).launch {
                delay(KeepMillis)
                lock.withLock { kept?.release(); kept = null; second?.release(); second = null }
            }
        }
    }

    private suspend fun record(names: List<String>, dishes: List<String>?, stopped: () -> Boolean, onLevel: (Float) -> Unit, onHeard: (String) -> Unit): Speech = coroutineScope {
        // Recording starts at once; the model loads meanwhile and catches up. It is stored as soon as it exists, even if we are cancelled.
        val loading = async(Dispatchers.Default) { kept ?: recognizer(First).also { kept = it } }
        val loadingSecond = async(Dispatchers.Default) { val first = loading.await(); second ?: if (roomy()) recognizer(Second).also { second = it } else first }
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
                            partial = this@coroutineScope.launch(Dispatchers.Default) { onHeard(read(loading.await(), heard, names, dishes)) }
                        }
                    }
                } finally {
                    recorder.release()
                }
            }
            onLevel(0f)
            partial.join()
            withContext(Dispatchers.Default) {
                val recognizer = loading.await()
                val said = sound.copyOf(filled)
                val text = read(recognizer, said, names, dishes)
                // A model repeats its own mistakes, another one makes different ones. On 688 made-up recordings this found
                // 7 in 10 of the mistakes nothing else pointed at; the first model listening again found 3 in 10.
                Speech(text, if (text.isEmpty()) emptyList() else Speeds.map { val other = loadingSecond.await(); ensureActive(); read(other, faster(said, it), names, dishes) }.distinct() - text)
            }
        } finally {
            // The model must outlive the last decode.
            withContext(kotlinx.coroutines.NonCancellable) { partial.join() }
        }
    }

    /** Both models at work take about 600 MB; a phone short of memory would close the app, so there the first checks itself. */
    private fun roomy() = ActivityManager.MemoryInfo().also(context.getSystemService(ActivityManager::class.java)::getMemoryInfo).availMem > 1_000_000_000

    internal fun recognizer(model: String) = OfflineRecognizer(context.assets, OfflineRecognizerConfig(
        modelConfig = OfflineModelConfig(
            transducer = OfflineTransducerModelConfig("$model/encoder.int8.onnx", "$model/decoder.onnx", "$model/joiner.int8.onnx"),
            tokens = "$model/tokens.txt", modelingUnit = "bpe", bpeVocab = "$model/bpe.vocab", modelType = "transducer", numThreads = 4),
        // Beam search is what lets the saved names be listened for.
        decodingMethod = "modified_beam_search", maxActivePaths = 8, hotwordsScore = 4f))

    /** [dishes] are the forms of a bill's dishes, null when it is not dishes being listened for. */
    internal fun read(recognizer: OfflineRecognizer, sound: FloatArray, names: List<String>, dishes: List<String>? = null): String {
        if (loudest(sound) < Silence) return ""
        val words = names.map { it.uppercase().trim() }.filter { n -> n.isNotEmpty() && n.all { it.isLetter() || it == ' ' } }.distinct()
        val stream = recognizer.createStream((words + OrderWords + dishes.orEmpty().map { "${it.uppercase()} :$DishScore" }).joinToString("/"))
        try {
            // Without some silence first, the opening word (usually a name) is often lost.
            val pause = FloatArray(SampleRate / 10)
            stream.acceptWaveform(pause + tidy(sound) + pause, SampleRate)
            recognizer.decode(stream)
            val text = recognizer.getResult(stream).text
            return if (dishes == null) putNamesBack(text, names) else text.lowercase()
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
        private val Speeds = listOf(1.08f, 0.93f)
        internal const val First = "speech"
        internal const val Second = "speech2"
        private const val KeepMillis = 30_000L

        private const val DishScore = 3f

        // Money and dish words, listened for more weakly than the names.
        private val OrderWords = (
            "lăm,nhăm,chục,trăm,nghìn,ngàn,triệu,rưỡi,củ,mươi,mỗi người,chia đều,đã gửi,đã chuyển,tổng,cơm gà,cơm tấm," +
            "cơm sườn,phở,bún bò,bún chả,bún đậu,trà sữa,cà phê,bánh mì,lẩu,hủ tiếu,bạc xỉu,sinh tố,nước mía,trà đá,xôi,chè," +
            "ship,tiền vé").split(",").map { "${it.uppercase()} :1.5" }
    }
}
