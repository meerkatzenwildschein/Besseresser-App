package de.gurum.besseresser.data
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalTime
import de.gurum.besseresser.model.HistoryEntry

/**
 * Datei-basierte Foto-Ablage für Verlaufseinträge (ein JPEG pro Eintrag in filesDir/history).
 * Zuständig für Speichern (downgesampelt), Lesen (Thumbnails), Kopieren und Löschen.
 */
class PhotoStorage(
    private val context: Context? = null,
    private val baseDir: File? = null,
    private val dispatchers: AppDispatchers = AppDispatchers()
) {

    /** Verzeichnis aller Verlaufs-Fotos (und historischer JSON-Dateien, siehe Migration). */
    fun dir(): File = baseDir ?: File(context?.filesDir, HISTORY_DIR).apply { mkdirs() }

    /** Vollständige Datei zu einem gespeicherten Dateinamen (oder null, wenn nicht vorhanden). */
    fun photoFileOf(photoFileName: String): File? =
        photoFileName.takeIf { it.isNotBlank() }
            ?.let { File(dir(), it) }
            ?.takeIf { it.exists() }

    /** Vollständige Datei zum Foto eines Eintrags (oder null). */
    fun photoFileOf(entry: HistoryEntry): File? = photoFileOf(entry.photoFile)

    /** Foto von [uri] downgesampelt (<1024px) als JPEG speichern; Qualität sinkt schrittweise,
     *  bis die Datei < 100 KB ist. Liefert den Dateinamen bei Erfolg, sonst null. */
    suspend fun saveScaledJpeg(uri: Uri, outFileName: String): String? = withContext(dispatchers.io) {
        runCatching {
            val out = File(dir(), outFileName)
            writeScaledJpeg(uri, out)
            if (out.exists() && out.length() > 0) out.name else null
        }.getOrNull()
    }

    /** Kopiert ein gespeichertes Foto unter einem neuen Dateinamen (z. B. beim Duplizieren). */
    suspend fun copyPhoto(source: File, targetFileName: String): String? = withContext(dispatchers.io) {
        runCatching {
            val targetFile = File(dir(), targetFileName)
            source.copyTo(targetFile, overwrite = true)
            if (targetFile.exists() && targetFile.length() > 0) targetFile.name else null
        }.getOrNull()
    }

    /** Löscht eine einzelne Foto-Datei (ignoriert leere Namen und Fehler). */
    suspend fun deletePhoto(photoFileName: String) = withContext(dispatchers.io) {
        if (photoFileName.isNotBlank()) {
            runCatching { File(dir(), photoFileName).delete() }
        }
    }

    /** Löscht alle Dateien im Verlaufs-Verzeichnis (Fotos wie ggf. verbliebene JSON-Altdateien). */
    suspend fun deleteAll() = withContext(dispatchers.io) {
        dir().listFiles()?.forEach { runCatching { it.delete() } }
    }

    /** Kleines Thumbnail decodieren (inSampleSize, damit die Liste flink bleibt). Läuft auf [dispatchers.io]. */
    suspend fun decodeThumb(file: File, target: Int = 200): Bitmap? = withContext(dispatchers.io) {
        decodeThumbSync(file, target)
    }

    /** Synchrone Decodierung eines Thumbnails. */
    fun decodeThumbSync(file: File, target: Int = 200): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            var sample = 1
            while (maxOf(opts.outWidth, opts.outHeight) / sample > target) sample *= 2
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample }
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Foto downgesampelt (<1024px) speichern, JPEG-Qualitaet Schritt fuer Schritt bis < 100 KB. */
    private fun writeScaledJpeg(uri: Uri, out: File) {
        val res = context?.contentResolver ?: return
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStreamRobust(res, uri, context)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
        val bmp = openStreamRobust(res, uri, context)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return
        var quality = 75
        while (quality >= 40) {
            out.outputStream().use { fos -> bmp.compress(Bitmap.CompressFormat.JPEG, quality, fos) }
            if (out.length() <= 100_000) break
            quality -= 15
        }
        bmp.recycle()
    }

    /**
     * EXIF-Rotation auslesen und in das Pixelbild drehen; Datei wird überschrieben (JPEG q90).
     * Läuft asynchron auf [dispatchers.io], um den UI-Thread freizuhalten.
     */
    suspend fun correctOrientation(file: File): Result<Unit> = withContext(dispatchers.io) {
        correctOrientationSync(file)
    }

    companion object {
        private const val HISTORY_DIR = "history"

        /**
         * Asynchrone EXIF-Korrektur auf dem angegebenen CoroutineDispatcher (Standard: Dispatchers.IO).
         */
        suspend fun correctOrientation(file: File, dispatcher: CoroutineDispatcher = Dispatchers.IO): Result<Unit> =
            withContext(dispatcher) {
                correctOrientationSync(file)
            }

        /**
         * EXIF-Rotation synchron auslesen und in das Pixelbild drehen (I/O & Bitmap-Transformation).
         * Sollte im Hintergrund aufgerufen werden (z. B. via [correctOrientation]).
         */
        fun correctOrientationSync(file: File): Result<Unit> = runCatching {
            val exif = ExifInterface(file.absolutePath)
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            val degrees = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
            if (degrees == 0) return@runCatching
            val originalDateTime = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
            val originalDigitized = exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
            val originalDateTimePlain = exif.getAttribute(ExifInterface.TAG_DATETIME)

            val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return@runCatching
            val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
            val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
            file.outputStream().use { out -> rotated.compress(Bitmap.CompressFormat.JPEG, 90, out) }
            if (rotated !== bmp) bmp.recycle()
            // EXIF auf "normal" zurücksetzen (Pixelsize ist jetzt richtig dargestellt)
            ExifInterface(file.absolutePath).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                if (originalDateTime != null) setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, originalDateTime)
                if (originalDigitized != null) setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, originalDigitized)
                if (originalDateTimePlain != null) setAttribute(ExifInterface.TAG_DATETIME, originalDateTimePlain)
                saveAttributes()
            }
        }

        /**
         * Liest den Zeitstempel (Uhrzeit) aus den EXIF-Metadaten einer Bilddatei aus.
         * Prüft nacheinander TAG_DATETIME_ORIGINAL, TAG_DATETIME_DIGITIZED und TAG_DATETIME.
         * Gibt null zurück, wenn kein gültiger Zeitstempel gefunden werden kann.
         */
        fun extractExifTime(file: File): LocalTime? = runCatching {
            if (!file.exists() || file.length() == 0L) return@runCatching null
            val exif = ExifInterface(file.absolutePath)
            val dateStr = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                ?: return@runCatching null
            parseExifTimeString(dateStr)
        }.getOrNull()

        /**
         * Parst einen EXIF-Datum/Uhrzeit-String (z.B. "2024:05:15 13:45:00" oder "2024-05-15T13:45:00") in [LocalTime].
         */
        fun parseExifTimeString(raw: String): LocalTime? = runCatching {
            val trimmed = raw.trim()
            val timePart = when {
                ' ' in trimmed -> trimmed.substringAfter(' ')
                'T' in trimmed -> trimmed.substringAfter('T')
                else -> trimmed
            }.trim()
            val parts = timePart.split(':')
            if (parts.size >= 2) {
                val hour = parts[0].toIntOrNull() ?: return@runCatching null
                val min = parts[1].toIntOrNull() ?: return@runCatching null
                val sec = if (parts.size >= 3) {
                    parts[2].takeWhile { it.isDigit() }.toIntOrNull() ?: 0
                } else 0
                if (hour in 0..23 && min in 0..59 && sec in 0..59) {
                    LocalTime.of(hour, min, sec)
                } else null
            } else null
        }.getOrNull()
    }
}
