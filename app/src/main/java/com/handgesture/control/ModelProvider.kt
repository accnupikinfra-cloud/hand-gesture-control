package com.handgesture.control

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Gets the MediaPipe hand model (about 7.5 MB). It is downloaded once on first start and
 * kept in the app's private storage. If you put hand_landmarker.task into
 * app/src/main/assets/ before building, no download is needed.
 */
object ModelProvider {
    private const val FILE_NAME = "hand_landmarker.task"
    private const val MODEL_URL =
        "https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/latest/hand_landmarker.task"
    private const val MIN_SIZE = 1_000_000L

    fun ensureModel(ctx: Context): File? {
        val target = File(ctx.filesDir, FILE_NAME)
        if (target.exists() && target.length() > MIN_SIZE) return target

        // 1) bundled in assets?
        try {
            ctx.assets.open(FILE_NAME).use { input ->
                target.outputStream().use { out -> input.copyTo(out) }
            }
            if (target.length() > MIN_SIZE) return target
        } catch (_: Exception) {
        }

        // 2) download
        return try {
            val tmp = File(ctx.filesDir, "$FILE_NAME.tmp")
            val conn = URL(MODEL_URL).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.inputStream.use { input ->
                tmp.outputStream().use { out -> input.copyTo(out) }
            }
            if (tmp.length() > MIN_SIZE && tmp.renameTo(target)) target else null
        } catch (_: Exception) {
            null
        }
    }
}
