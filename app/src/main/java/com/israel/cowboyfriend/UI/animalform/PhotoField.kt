package com.israel.cowboyfriend.UI.animalform

import android.content.ContentValues
import android.net.Uri
import android.provider.MediaStore
import android.view.View
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.global.GalleryPicture
import com.israel.cowboyfriend.global.PhotoCapture
import kotlinx.coroutines.launch

/**
 * The photo of the animal in the form: the camera button, the polaroid preview and the quiet note that there is no picture yet (an animal can be
 * saved without one). only a picture that the camera really took counts (see [PhotoCapture]). it must be created together with the fragment (it
 * registers the camera result), and the fragment calls [bind] when its view exists.
 */
class PhotoField(private val fragment: Fragment) {

    private val capture = PhotoCapture<Uri>()
    private var preview: ImageView? = null
    //shown while there is no picture
    private var noPhotoNote: View? = null

    private val launcher = fragment.registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        //only a picture that was really taken is the photo; the empty file that a closed camera leaves is removed
        capture.cameraResult(success)?.let { emptyFile ->
            runCatching { fragment.context?.contentResolver?.delete(emptyFile, null, null) }
        }
        //the preview shows the photo (a closed camera on a retake keeps the photo that was there)
        capture.photo?.let { preview?.setImageURI(it) }
        showNote()
    }

    //a picture chosen from the gallery (the picker of Android, no permission): it is turned to a jpeg file, and that file is the photo
    private val galleryLauncher = fragment.registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { chosen ->
        //null = the user closed the picker without choosing
        if (chosen == null) return@registerForActivityResult
        val context = fragment.context ?: return@registerForActivityResult
        fragment.viewLifecycleOwner.lifecycleScope.launch {
            val file = GalleryPicture.toJpegFile(context, chosen)
            if (file == null) {
                Toast.makeText(context, R.string.gallery_picture_failed, Toast.LENGTH_LONG).show()
            } else {
                val uri = Uri.fromFile(file)
                capture.picked(uri)
                preview?.setImageURI(uri)
                showNote()
            }
        }
    }

    //the address of the picture that was taken, null until one was
    val photo: Uri? get() = capture.photo

    //[gallery] is the button of choosing a picture from the gallery, in the same form as the camera button
    fun bind(previewView: ImageView, camera: View, gallery: View, note: View) {
        preview = previewView
        noPhotoNote = note
        showNote()
        camera.setOnClickListener { takePicture() }
        gallery.setOnClickListener { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }

    //the file for the picture is only a target: it becomes the photo when the camera says that a picture was taken
    private fun takePicture() {
        val target = createImageUri() ?: return
        capture.cameraOpened(target)
        launcher.launch(target)
    }

    private fun createImageUri(): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "IMG_${System.currentTimeMillis()}")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        }
        return fragment.requireContext().contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
    }

    private fun showNote() {
        noPhotoNote?.visibility = if (capture.photo == null) View.VISIBLE else View.GONE
    }
}
