package com.cucno.feature.scan

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BillPhotoReaderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val reader = BillPhotoReader(context)

    @Test fun readsASidewaysPhotoWithoutInternet() = runBlocking {
        assertEquals(PackageManager.PERMISSION_DENIED, context.checkSelfPermission("android.permission.INTERNET"))
        val upright = Bitmap.createBitmap(900, 300, Bitmap.Config.ARGB_8888)
        Canvas(upright).apply {
            drawColor(Color.WHITE)
            drawText("PHO BO 55.000", 60f, 180f, Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 72f })
        }
        val sideways = Bitmap.createBitmap(upright, 0, 0, 900, 300, Matrix().apply { postRotate(-90f) }, true)
        val file = File(context.cacheDir, "sideways.jpg")
        file.outputStream().use { sideways.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        ExifInterface(file).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }

        val line = reader.read(Uri.fromFile(file)).single()

        assertTrue(line.text, "55.000" in line.text)
        assertTrue(line.right - line.left > line.bottom - line.top)
    }

    @Test fun readsAnUpsideDownBillWithoutExif() = runBlocking {
        val upright = Bitmap.createBitmap(900, 500, Bitmap.Config.ARGB_8888)
        Canvas(upright).apply {
            drawColor(Color.WHITE)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 48f }
            // The total does not add up, so the second try runs too.
            listOf("Pho bo" to "55.000", "Tra da" to "5.000", "Tong cong" to "70.000").forEachIndexed { i, (name, price) ->
                drawText(name, 60f, 120f + i * 100, paint)
                drawText(price, 600f, 120f + i * 100, paint)
            }
        }
        val turned = Bitmap.createBitmap(upright, 0, 0, 900, 500, Matrix().apply { postRotate(180f) }, true)
        val file = File(context.cacheDir, "turned.jpg")
        file.outputStream().use { turned.compress(Bitmap.CompressFormat.JPEG, 95, it) }

        val draft = reader.readBill(Uri.fromFile(file), emptyList())

        assertEquals(listOf(55000L, 5000L), draft.items.map { it.amountVnd })
        assertEquals(70000L, draft.statedTotalVnd)
    }

    @Test fun readsVietnameseToneMarks() = runBlocking {
        val picture = Bitmap.createBitmap(900, 200, Bitmap.Config.ARGB_8888)
        Canvas(picture).apply {
            drawColor(Color.WHITE)
            drawText("Trà sữa trân châu", 60f, 120f, Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 56f })
        }
        val file = File(context.cacheDir, "tones.jpg")
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 95, it) }

        assertEquals("Trà sữa trân châu", reader.read(Uri.fromFile(file)).single().text)
    }

    @Test(expected = java.io.IOException::class) fun brokenFileThrows() {
        val file = File(context.cacheDir, "broken.jpg").apply { writeText("not a picture") }
        runBlocking { reader.read(Uri.fromFile(file)) }
    }
}
