package com.cucno.app.ui.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/** For an emulator without a camera: a picture in the cache, called scan.jpg, stands in for every frame. */
fun standInFrame(context: Context): Bitmap? = File(context.cacheDir, "scan.jpg").takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.path) }
