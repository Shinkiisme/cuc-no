package com.debtflow.feature.scan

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

    @Test(expected = java.io.IOException::class) fun brokenFileThrows() {
        val file = File(context.cacheDir, "broken.jpg").apply { writeText("not a picture") }
        runBlocking { reader.read(Uri.fromFile(file)) }
    }
}
