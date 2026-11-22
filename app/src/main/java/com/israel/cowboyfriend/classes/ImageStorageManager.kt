package com.israel.cowboyfriend.classes

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

//the pictures that are shared with other apps (the helpers that saved a picture in the private folder of the app were not used, and were removed)
class ImageStorageManager {
    companion object {
        //save the image in external and then you can share it
        fun getImageUriByBitmap(bmp: Bitmap, context: Context?): Uri? {
            var bmpUri: Uri? = null
            try {
                //the Pictures folder of the app, or the cache folder when the external storage is not available
                val file = File(
                    context?.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context?.cacheDir,
                    "share_image_" + System.currentTimeMillis() + ".png"
                )
                FileOutputStream(file).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 90, out) }

//              For sdk 24 and up, if you need to get the Uri of a file outside your app storage you have this error.
//              @eranda.del solutions let you change the policy to allow this and it works fine.
                bmpUri = context?.let {
                    FileProvider.getUriForFile(
                        it,
                        "${it.packageName}.contentprovider", //(use your app signature + ".provider" )
                        file
                    )
                }
            } catch (e: IOException) {
                Log.e("ImageStorageManager", "the picture was not saved for sharing", e)
            }
            return bmpUri
        }
    }
}
