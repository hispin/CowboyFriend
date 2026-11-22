package com.israel.cowboyfriend

import com.israel.cowboyfriend.global.PhotoCapture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

//the picture of a new cow is a must: only a picture that the camera really took counts (the address of a picture is a text here)
class PhotoCaptureTest {

    @Test
    fun newCowHasNoPhoto() {
        assertFalse(PhotoCapture<String>().hasPhoto)
    }

    @Test
    fun openingTheCameraIsNotAPhoto() {
        val capture = PhotoCapture<String>()
        capture.cameraOpened("a")
        assertFalse(capture.hasPhoto)
    }

    @Test
    fun aTakenPictureIsThePhoto() {
        val capture = PhotoCapture<String>()
        capture.cameraOpened("a")
        assertNull(capture.cameraResult(true))
        assertTrue(capture.hasPhoto)
        assertEquals("a", capture.photo)
    }

    @Test
    fun aClosedCameraIsNotAPhotoAndTheEmptyFileIsGivenBackToDelete() {
        val capture = PhotoCapture<String>()
        capture.cameraOpened("a")
        assertEquals("a", capture.cameraResult(false))
        assertFalse(capture.hasPhoto)
    }

    @Test
    fun aClosedCameraOnARetakeKeepsThePreviousPhoto() {
        val capture = PhotoCapture<String>()
        capture.cameraOpened("first")
        capture.cameraResult(true)
        capture.cameraOpened("second")
        assertEquals("second", capture.cameraResult(false))
        assertEquals("first", capture.photo)
    }

    @Test
    fun aRetakeReplacesThePreviousPhoto() {
        val capture = PhotoCapture<String>()
        capture.cameraOpened("first")
        capture.cameraResult(true)
        capture.cameraOpened("second")
        capture.cameraResult(true)
        assertEquals("second", capture.photo)
    }

    @Test
    fun aResultWithoutOpeningTheCameraChangesNothing() {
        val capture = PhotoCapture<String>()
        assertNull(capture.cameraResult(true))
        assertFalse(capture.hasPhoto)
    }

    @Test
    fun afterSavingTheNextCowStartsWithoutAPhoto() {
        val capture = PhotoCapture<String>()
        capture.cameraOpened("a")
        capture.cameraResult(true)
        capture.clear()
        assertFalse(capture.hasPhoto)
        assertNull(capture.photo)
    }
}
