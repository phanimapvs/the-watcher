package dev.akshobhya.screenlog.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Pictures in your journal. They're copies inside the app, so deleting the original changes nothing here. */
class Photos(private val context: Context) {
    val dir get() = File(context.filesDir, "photos").apply { mkdirs() }
    fun file(name: String) = File(dir, name)

    /** Null when the picture can't be read. */
    suspend fun keep(from: Uri): String? = withContext(Dispatchers.IO) {
        val out = file(UUID.randomUUID().toString() + ".jpg")
        runCatching {
            // Scaled to 1,600 pixels; Android 8 has no decoder that turns pictures upright, so it keeps the file as it is.
            if (Build.VERSION.SDK_INT >= 28) {
                val b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, from)) { d, info, _ ->
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val s = 1600f / maxOf(info.size.width, info.size.height); if (s < 1) d.setTargetSize((info.size.width * s).toInt().coerceAtLeast(1), (info.size.height * s).toInt().coerceAtLeast(1))
                }
                out.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }; b.recycle()
            } else context.contentResolver.openInputStream(from)!!.use { i -> out.outputStream().use { i.copyTo(it) } }
            out.name
        }.getOrElse { out.delete(); null }
    }

    /** Clears pictures no viewing uses any more. Only at start, when nothing can still be undone. */
    suspend fun tidy(used: Set<String>) = withContext(Dispatchers.IO) { dir.listFiles()?.filter { it.name !in used && System.currentTimeMillis() - it.lastModified() > DAY }?.forEach { it.delete() } }
}
