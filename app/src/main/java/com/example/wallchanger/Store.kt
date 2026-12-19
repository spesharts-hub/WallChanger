package com.example.wallchanger

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

/** Фото в библиотеке приложения. modified нужен, чтобы миниатюра обновлялась после правки. */
data class Photo(val file: File, val modified: Long)

object Target {
    const val HOME = 1
    const val LOCK = 2
    const val BOTH = 3
}

class Store(context: Context) {
    private val ctx = context.applicationContext
    private val prefs = ctx.getSharedPreferences("wall", Context.MODE_PRIVATE)
    private val dir: File = File(ctx.filesDir, "photos").apply { mkdirs() }

    var intervalMin: Int
        get() = prefs.getInt("interval", 60)
        set(v) { prefs.edit().putInt("interval", v).apply() }

    var random: Boolean
        get() = prefs.getBoolean("random", true)
        set(v) { prefs.edit().putBoolean("random", v).apply() }

    var target: Int
        get() = prefs.getInt("target", Target.BOTH)
        set(v) { prefs.edit().putInt("target", v).apply() }

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(v) { prefs.edit().putBoolean("enabled", v).apply() }

    private var index: Int
        get() = prefs.getInt("index", 0)
        set(v) { prefs.edit().putInt("index", v).apply() }

    private var lastName: String?
        get() = prefs.getString("last", null)
        set(v) { prefs.edit().putString("last", v).apply() }

    fun list(): List<Photo> =
        dir.listFiles()
            ?.filter { it.isFile && !it.name.startsWith(".") }
            ?.sortedBy { it.name }
            ?.map { Photo(it, it.lastModified()) }
            ?: emptyList()

    /** Копирует выбранное фото в память приложения. Так оно остаётся доступным, даже если файл удалят. */
    fun import(uri: Uri): Photo? {
        val f = File(dir, "${System.currentTimeMillis()}_${(1000..9999).random()}.jpg")
        return try {
            val input = ctx.contentResolver.openInputStream(uri) ?: return null
            input.use { src -> f.outputStream().use { dst -> src.copyTo(dst) } }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                f.delete()
                null
            } else {
                Photo(f, f.lastModified())
            }
        } catch (e: Exception) {
            f.delete()
            null
        }
    }

    fun saveEdited(photo: Photo, bmp: Bitmap, asCopy: Boolean): File {
        val target = if (asCopy) File(dir, "${System.currentTimeMillis()}_edit.jpg") else photo.file
        val tmp = File(dir, ".tmp_${System.nanoTime()}")
        tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        return target
    }

    fun delete(photo: Photo) {
        photo.file.delete()
    }

    /** Ставит следующие обои по настройкам (случайно или по порядку). */
    fun changeNext(): Boolean {
        val all = list()
        if (all.isEmpty()) return false
        val pick: Photo = if (random) {
            val candidates = if (all.size > 1) all.filter { it.file.name != lastName } else all
            candidates.random()
        } else {
            all[index % all.size]
        }
        val ok = WallpaperApplier.apply(ctx, pick.file, target)
        if (ok) {
            lastName = pick.file.name
            index = (index + 1) % all.size
        }
        return ok
    }
}

object Images {
    /** Загружает фото, уменьшая его так, чтобы большая сторона была не меньше maxSide, и учитывает EXIF-поворот. */
    fun decode(file: File, maxSide: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeFile(file.path, opts) ?: return null
            rotateByExif(file, bmp)
        } catch (e: Throwable) {
            null
        }
    }

    private fun rotateByExif(file: File, bmp: Bitmap): Bitmap {
        val orientation = try {
            ExifInterface(file.path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                m.postRotate(90f)
                m.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                m.postRotate(270f)
                m.postScale(-1f, 1f)
            }
            else -> return bmp
        }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    /** Обрезает по центру и масштабирует точно под размер экрана. */
    fun fillTo(src: Bitmap, w: Int, h: Int): Bitmap {
        val scale = max(w.toFloat() / src.width, h.toFloat() / src.height)
        val cropW = (w / scale).roundToInt().coerceIn(1, src.width)
        val cropH = (h / scale).roundToInt().coerceIn(1, src.height)
        val x = (src.width - cropW) / 2
        val y = (src.height - cropH) / 2
        val cropped = Bitmap.createBitmap(src, x, y, cropW, cropH)
        return Bitmap.createScaledBitmap(cropped, w, h, true)
    }
}

object WallpaperApplier {
    fun apply(ctx: Context, file: File, target: Int): Boolean {
        val dm = ctx.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val src = Images.decode(file, (max(w, h) * 1.5f).toInt()) ?: return false
        return applyBitmap(ctx, Images.fillTo(src, w, h), target)
    }

    fun applyBitmap(ctx: Context, bmp: Bitmap, target: Int): Boolean {
        val flags = when (target) {
            Target.HOME -> WallpaperManager.FLAG_SYSTEM
            Target.LOCK -> WallpaperManager.FLAG_LOCK
            else -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
        }
        return try {
            WallpaperManager.getInstance(ctx).setBitmap(bmp, null, true, flags)
            true
        } catch (e: Exception) {
            false
        }
    }
}

class WallpaperWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        Store(applicationContext).changeNext()
        Result.success()
    }
}

object Scheduler {
    private const val NAME = "wall_change"

    fun enable(ctx: Context, minutes: Int) {
        val request = PeriodicWorkRequestBuilder<WallpaperWorker>(minutes.toLong(), TimeUnit.MINUTES).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
            NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun disable(ctx: Context) {
        WorkManager.getInstance(ctx).cancelUniqueWork(NAME)
    }
}
