package app.loopdo.android.journal

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.loopdo.client.journal.JournalViewModel
import app.loopdo.client.journal.Lru
import app.loopdo.screens.Photos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Decoded photos near the screen (the feed is lazy; a year of photos is never held at once). */
private val NEAR = Lru<String, ImageBitmap>(64)

/** The phone's photos: its own copy, the cache or a download, decoded small off the main thread. */
class PhonePhotos(private val vm: JournalViewModel) : Photos {
    override suspend fun image(id: String, localPath: String?, px: Int): ImageBitmap? {
        val key = "$id@$px"
        NEAR[key]?.let { return it }
        return withContext(Dispatchers.IO) { vm.photo(id, localPath)?.let { decodeSampled(it, px) } }?.also { if (px <= 400) NEAR[key] = it }
    }
}

/** Decodes [file] at about [px] on the short edge (power-of-two sampling), or null if it can't be read. */
fun decodeSampled(file: File, px: Int): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2
    BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}.getOrNull()
