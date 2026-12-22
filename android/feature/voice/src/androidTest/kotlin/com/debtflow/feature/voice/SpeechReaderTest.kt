package com.debtflow.feature.voice

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SpeechReaderTest {
    @Test fun readsASpokenSentenceWithTheSavedName() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val wav = instrumentation.context.assets.open("dung.wav").use { it.readBytes() }
        val samples = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN).apply { position(44) }.asShortBuffer()
        val sound = FloatArray(samples.remaining()) { samples.get() / 32768f }
        val reader = SpeechReader(instrumentation.targetContext)
        val started = System.currentTimeMillis()
        val recognizer = reader.recognizer()
        val loaded = System.currentTimeMillis()
        val text = reader.read(recognizer, sound, listOf("Dũng", "Minh"))
        println("load ${loaded - started} ms, read ${sound.size / 16} ms of sound in ${System.currentTimeMillis() - loaded} ms: $text")
        recognizer.release()
        assertEquals("Dũng chín mươi nghìn đã gửi năm mươi nghìn còn bốn mươi nghìn", text)
    }
}
