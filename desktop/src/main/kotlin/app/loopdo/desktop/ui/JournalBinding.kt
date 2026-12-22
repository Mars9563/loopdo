package app.loopdo.desktop.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.loopdo.client.journal.JournalViewModel
import app.loopdo.client.journal.LineDrafts
import app.loopdo.client.journal.Lru
import app.loopdo.desktop.store.FilePopupDrafts
import app.loopdo.desktop.journal.compressPhoto
import app.loopdo.screens.JournalUi
import app.loopdo.screens.Photos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import java.io.File
import java.time.LocalDate
import java.util.UUID

/** What the laptop's writer asks for besides what a journal day can do: drafts it shares with quick add, and photo files. */
interface WriterUi : JournalUi {
    /** Moves whenever any draft changes. */
    val draftVersion: StateFlow<Long>
    fun draftFor(date: LocalDate): String
    /** Days with unsent text. */
    fun draftDates(): Set<LocalDate>
    /** [earlierDay]: the writer is on an unsaved draft from before the day ended (it keeps its own day and time). */
    fun keepDraft(date: LocalDate, text: String, earlierDay: Boolean = false)
    fun addLines(date: LocalDate, input: String, onSaved: () -> Unit, onError: (String) -> Unit, earlierDay: Boolean = false)
    fun addPhoto(date: LocalDate, file: File)
}

/** The shared JournalViewModel behind [WriterUi]; photos are compressed into [photoDir]. */
class JournalBinding(private val vm: JournalViewModel, private val photoDir: File, store: FilePopupDrafts, private val lines: LineDrafts) : WriterUi {
    override val draftVersion = store.version
    override fun draftFor(date: LocalDate) = vm.draftFor(date)
    override fun draftDates(): Set<LocalDate> = lines.dates().filter { lines.line(it).first.isNotEmpty() }.toSet()
    override fun keepDraft(date: LocalDate, text: String, earlierDay: Boolean) = vm.keepDraft(date, text, earlierDay)
    override fun addLines(date: LocalDate, input: String, onSaved: () -> Unit, onError: (String) -> Unit, earlierDay: Boolean) = vm.addLines(date, input, onSaved, onError, earlierDay)
    override fun editLine(date: LocalDate, id: String, text: String, onSaved: () -> Unit, onError: (String) -> Unit) { vm.editLine(date, id, text, onSaved, onError) }
    override fun deleteLine(date: LocalDate, id: String) { vm.deleteLine(date, id) }
    override fun setMood(date: LocalDate, mood: Int?) { vm.setMood(date, mood) }
    override fun deletePhoto(id: String) { vm.deletePhoto(id) }
    override fun addPhoto(date: LocalDate, file: File) {
        vm.addPhoto(date) { val id = UUID.randomUUID(); compressPhoto(file, File(photoDir, "$id.webp"), id) }
    }
}

/** The laptop's photos: its own copy, the cache or a download, decoded off the UI thread; small ones are kept near. */
class DeskPhotos(private val file: suspend (id: String, localPath: String?) -> File?) : Photos {
    private val near = Lru<String, ImageBitmap>(64)
    override suspend fun image(id: String, localPath: String?, px: Int): ImageBitmap? {
        val key = "$id@$px"
        near[key]?.let { return it }
        return withContext(Dispatchers.IO) { runCatching { file(id, localPath)?.let { small(it.readBytes(), px) } }.getOrNull() }?.also { if (px <= 400) near[key] = it }
    }

    /** At about twice [px] on the short edge, so it is sharp at 200% too. */
    private fun small(bytes: ByteArray, px: Int): ImageBitmap {
        val full = Image.makeFromEncoded(bytes)
        val by = px * 2f / minOf(full.width, full.height)
        if (by >= 1f) return full.toComposeImageBitmap()
        val w = (full.width * by).toInt().coerceAtLeast(1); val h = (full.height * by).toInt().coerceAtLeast(1)
        val s = Surface.makeRasterN32Premul(w, h)
        s.canvas.drawImageRect(full, org.jetbrains.skia.Rect.makeWH(full.width.toFloat(), full.height.toFloat()), org.jetbrains.skia.Rect.makeWH(w.toFloat(), h.toFloat()), SamplingMode.MITCHELL, null, true)
        return s.makeImageSnapshot().toComposeImageBitmap()
    }
}

/** The desktop's file chooser (KDE's, through AWT); null when cancelled. */
fun pickPhotoFile(): File? {
    val d = java.awt.FileDialog(null as java.awt.Frame?, "Add a photo", java.awt.FileDialog.LOAD)
    d.setFilenameFilter { _, name -> name.lowercase().substringAfterLast('.', "") in setOf("jpg", "jpeg", "png", "webp", "heic", "gif", "bmp") }
    d.isMultipleMode = false
    d.isVisible = true
    return d.files.firstOrNull()
}
