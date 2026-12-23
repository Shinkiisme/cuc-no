package com.cucno.feature.voice

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SpeechReaderTest {
    @Test fun readsASpokenSentenceWithTheSavedName() = listOf(SpeechReader.First, SpeechReader.Second).forEach { model ->
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val wav = instrumentation.context.assets.open("dung.wav").use { it.readBytes() }
        val samples = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN).apply { position(44) }.asShortBuffer()
        val sound = FloatArray(samples.remaining()) { samples.get() / 32768f }
        val reader = SpeechReader(instrumentation.targetContext)
        val started = System.currentTimeMillis()
        val recognizer = reader.recognizer(model)
        val loaded = System.currentTimeMillis()
        val text = reader.read(recognizer, sound, listOf("Dũng", "Minh"))
        println("$model: load ${loaded - started} ms, read ${sound.size / 16} ms of sound in ${System.currentTimeMillis() - loaded} ms: $text")
        recognizer.release()
        assertEquals(model, "Dũng chín mươi nghìn đã gửi năm mươi nghìn còn bốn mươi nghìn", text)
    }
}
