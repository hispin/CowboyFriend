package com.israel.cowboyfriend.global

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.ImageStorageManager
import java.io.File

//the sharing of pictures and videos. (the helpers that saved a picture or a video in the gallery, opened a downloaded file and made a bitmap from a
//vector drawable were not used, and were removed)

//share image from selected alarm
fun shareImage(bitmap: Bitmap, activity: Activity?) {
    //convert bitmap to Uri:save the image in external and then you can share it
    val uri = activity?.let { ImageStorageManager.getImageUriByBitmap(bitmap, it) }

    if (uri != null) {
        val intent = Intent(Intent.ACTION_SEND)
        //the shared file is a png (see ImageStorageManager) and the receiving app may read it
        intent.type = "image/png"
        intent.putExtra(Intent.EXTRA_STREAM, uri)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        activity.startActivity(Intent.createChooser(intent, activity.getString(R.string.share_chooser_picture)))
    }
}

/**
 * shares a picture file (a jpg, for example a photo that was just taken) with the share sheet of the phone, as it is -
 * unlike [shareImage] it keeps the full quality and does not need the picture in memory
 */
fun shareImageFile(file: File, activity: Activity) {
    val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.contentprovider", file)
    val intent = Intent(Intent.ACTION_SEND)
    intent.type = "image/jpeg"
    intent.putExtra(Intent.EXTRA_STREAM, uri)
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    activity.startActivity(Intent.createChooser(intent, activity.getString(R.string.share_chooser_picture)))
}

//the packages of WhatsApp and of WhatsApp Business: the first one that is installed gets the share
private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

/**
 * shares a picture ([bitmap]) or a text ([text], for example the link of a video) straight to WhatsApp, without the list
 * of the apps. returns false when WhatsApp is not installed (nothing was shared), so the caller can tell the user
 */
fun shareToWhatsApp(activity: Activity, bitmap: Bitmap? = null, text: String? = null): Boolean {
    val uri = bitmap?.let { ImageStorageManager.getImageUriByBitmap(it, activity) }
    if (bitmap != null && uri == null) return false

    for (whatsApp in WHATSAPP_PACKAGES) {
        val intent = Intent(Intent.ACTION_SEND).setPackage(whatsApp)
        if (uri != null) {
            intent.type = "image/png"
            intent.putExtra(Intent.EXTRA_STREAM, uri)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } else {
            intent.type = "text/plain"
            intent.putExtra(Intent.EXTRA_TEXT, text.orEmpty())
        }
        try {
            activity.startActivity(intent)
            return true
        } catch (e: ActivityNotFoundException) {
            //this WhatsApp is not installed: try the next one
        }
    }
    return false
}

/**
 * share link of video
 */
fun shareVideo(imgPath: String, context: Context) {

    val intentToEmailFile = Intent(Intent.ACTION_SEND)
    intentToEmailFile.type = "text/plain"
    intentToEmailFile.putExtra(
        Intent.EXTRA_TEXT, imgPath
    )
    intentToEmailFile.putExtra(
        Intent.EXTRA_SUBJECT,
        context.resources.getString(R.string.share_title )
    )
    val chooserIntent: Intent =
        Intent.createChooser(intentToEmailFile, "Send email")
    context.startActivity(chooserIntent)

}
