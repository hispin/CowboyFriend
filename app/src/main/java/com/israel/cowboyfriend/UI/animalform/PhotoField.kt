package com.israel.cowboyfriend.UI.animalform

import android.content.ContentValues
import android.net.Uri
import android.provider.MediaStore
import android.view.View
import android.widget.ImageView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.global.PhotoCapture

/**
 * The photo of the animal in the form: the camera button, the polaroid preview and the rule that an animal is not saved without a picture that the
 * camera really took (see [PhotoCapture]). it must be created together with the fragment (it registers the camera result), and the fragment calls
 * [bind] when its view exists.
 */
class PhotoField(private val fragment: Fragment) {

    private val capture = PhotoCapture<Uri>()
    private var preview: ImageView? = null
    private var cameraButton: View? = null

    private val launcher = fragment.registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        //only a picture that was really taken is the photo; the empty file that a closed camera leaves is removed
        capture.cameraResult(success)?.let { emptyFile ->
            runCatching { fragment.context?.contentResolver?.delete(emptyFile, null, null) }
        }
        //the preview shows the photo (a closed camera on a retake keeps the photo that was there)
        capture.photo?.let { preview?.setImageURI(it) }
    }

    //the address of the picture that was taken, null until one was
    val photo: Uri? get() = capture.photo

    fun bind(previewView: ImageView, camera: View) {
        preview = previewView
        cameraButton = camera
        camera.setOnClickListener { takePicture() }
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

    //the animal was saved: the next one starts without a picture
    fun clear() {
        capture.clear()
        preview?.setImageResource(R.drawable.ic_photo_placeholder)
    }

    //the animal cannot be saved without a picture: scrolls to the preview and shakes it and the camera button
    fun showRequired(feedback: SaveFeedback) {
        feedback.showMessage(false, R.string.photo_required)
        preview?.let { view ->
            view.requestRectangleOnScreen(android.graphics.Rect(0, 0, view.width, view.height), false)
            feedback.shake(view)
        }
        cameraButton?.let { feedback.shake(it) }
    }
}
