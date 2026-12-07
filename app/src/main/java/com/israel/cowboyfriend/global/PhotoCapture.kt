package com.israel.cowboyfriend.global

/**
 * the picture of a new cow. a picture counts only after the camera says it was taken: the file that the camera writes to
 * ([pending]) is created before the camera opens, and it stays empty when the user closes the camera without taking a
 * picture. so having that file is not enough, only a taken picture becomes the photo of the cow, which is a must to save it.
 * [T] is the address of a picture (a Uri in the app)
 */
class PhotoCapture<T : Any> {

    //the address of the picture that was taken, null until a picture was taken
    var photo: T? = null
        private set

    //the address that the camera is writing to now, null when the camera is not open
    private var pending: T? = null

    //true when the cow has a picture (the rule of saving a new cow)
    val hasPhoto: Boolean get() = photo != null

    //the camera is about to open and write to [target]
    fun cameraOpened(target: T) {
        pending = target
    }

    /**
     * the camera came back. a taken picture becomes the photo (a retake replaces the one before it); when no picture was taken
     * the photo stays as it was. gives back the address of the empty file that was left by the camera (to delete it), or null
     */
    fun cameraResult(taken: Boolean): T? {
        val target = pending ?: return null
        pending = null
        if (taken) {
            photo = target
            return null
        }
        return target
    }

    /**
     * a picture was chosen from the gallery: it becomes the photo at once (it replaces the one before it), and a camera that is
     * still open is forgotten - a picture that the user chose is a picture that exists, unlike the target of the camera
     */
    fun picked(source: T) {
        photo = source
        pending = null
    }

    //the cow was saved with its picture: the next cow starts without a picture
    fun clear() {
        photo = null
        pending = null
    }
}
