package com.israel.cowboyfriend.global

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * A picture that the user chooses from the gallery instead of taking it with the camera (the picker of Android: it needs no
 * permission, and it shows only what the user chooses). the chosen picture can be of any kind (jpg, png, heic...) and of any
 * size, so it is turned to a normal jpeg file of the cache folder - the same kind of file that the camera gives - and the rest
 * of the app (the form, the replace window, the upload) works with it as with a taken picture.
 */
object GalleryPicture {

    private const val FOLDER = "cow_photos"
    private const val MAX_SIDE = 2048
    private const val QUALITY = 90

    /**
     * reads the chosen picture ([source] is the address that the picker gave) and writes it as a jpeg file of the cache folder.
     * the rotation of the picture is applied by Glide. gives back the file, or null when the picture could not be read.
     * it works on a background thread, so call it from a coroutine
     */
    suspend fun toJpegFile(context: Context, source: Uri): File? = withContext(Dispatchers.IO) {
        runCatching {
            val appContext = context.applicationContext
            val bitmap = Glide.with(appContext)
                .asBitmap()
                .load(source)
                .skipMemoryCache(true)
                .diskCacheStrategy(DiskCacheStrategy.NONE)
                .fitCenter()
                .submit(MAX_SIDE, MAX_SIDE)
                .get()
            val folder = File(appContext.cacheDir, FOLDER).apply { mkdirs() }
            val file = File(folder, "gallery_${System.currentTimeMillis()}.jpg")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
            file.takeIf { it.length() > 0 }
        }.getOrNull()
    }
}
