package com.israel.cowboyfriend.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import com.israel.cowboyfriend.interfaces.CowStorageRespose
import java.io.File
import java.util.UUID

/** the pictures of the animals that wait on the phone until they are sent (it was inside the view model) */
object CowImageFiles {

    /**
     * the picture of a new cow: it is copied to a file of the app and [cowStorageRespose] gets the path of the copy at once. the
     * picture goes to the storage later, with the cow, when there is a network (the name stays from the time the picture went to
     * the storage directly)
     */
    fun upload(src: Uri?, context: Context, cowStorageRespose: CowStorageRespose) {
        val path = copyToLocal(src, context)
        if (path != null) cowStorageRespose.onRequestResult(path) else cowStorageRespose.onError()
    }

    /** copies [file] (the new picture of a cow) to a file of the app; the error is kept (with what the source looked like) when the copy fails */
    fun copyFile(file: File, context: Context): Result<File> = runCatching {
        val folder = File(context.filesDir, "offline_images").apply { mkdirs() }
        File(folder, UUID.randomUUID().toString() + ".jpg").also { file.copyTo(it, overwrite = true) }
    }.onFailure { Log.e("Offline", "the picture was not copied (source ${file.absolutePath}, exists ${file.exists()}, size ${file.length()})", it) }

    /**
     * copies the picture that the camera took to a file of the app, so it is kept until it is sent (the camera file can be removed
     * by the phone). gives back the path of the copy, or null when it could not be copied
     */
    fun copyToLocal(src: Uri?, context: Context): String? = runCatching {
        val folder = File(context.filesDir, "offline_images").apply { mkdirs() }
        val file = File(folder, UUID.randomUUID().toString() + ".jpg")
        context.contentResolver.openInputStream(src!!)!!.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        file.absolutePath
    }.onFailure { Log.e("Offline", "the picture was not copied", it) }.getOrNull()
}
