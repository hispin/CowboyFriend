package com.israel.cowboyfriend.UI.animalform

import android.animation.ObjectAnimator
import android.graphics.drawable.Animatable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.israel.cowboyfriend.R

/**
 * What the form of an animal shows while it is saved and after it: the loading overlay (a horseshoe that spins, also while the save blocks the screen
 * for a moment), and the message at the bottom (green for a success, red for a failure) that slides in and goes away by itself. it also shakes a view
 * that the user has to fill (the photo). it is shared by the screen of the calving and the screen of the added animal.
 */
class SaveFeedback(root: View) {

    private val overlay: View? = root.findViewById(R.id.loadingOverlay)
    private val spinner: ImageView? = root.findViewById(R.id.ivLoadingSpinner)
    private val banner: View? = root.findViewById(R.id.resultBanner)
    private val icon: ImageView? = root.findViewById(R.id.ivResultIcon)
    private val text: TextView? = root.findViewById(R.id.tvResultText)
    private val handler = Handler(Looper.getMainLooper())
    private val hideRunnable = Runnable { hideMessage() }
    private val density = root.resources.displayMetrics.density

    init {
        //a tap on the message takes it away
        banner?.setOnClickListener { hideMessage() }
    }

    fun showLoading() {
        overlay?.apply {
            alpha = 0f
            visibility = View.VISIBLE
            animate().alpha(1f).setDuration(150).start()
        }
        (spinner?.drawable as? Animatable)?.start()
    }

    fun hideLoading() {
        (spinner?.drawable as? Animatable)?.stop()
        overlay?.visibility = View.GONE
    }

    //a message at the bottom of the screen: a success (green icon) or a failure (red icon), it hides itself after [BANNER_MILLIS]
    fun showMessage(success: Boolean, textRes: Int) {
        val view = banner ?: return
        icon?.setImageResource(if (success) R.drawable.ic_banner_success else R.drawable.ic_banner_fail)
        text?.setText(textRes)
        handler.removeCallbacks(hideRunnable)
        view.visibility = View.VISIBLE
        view.alpha = 0f
        view.translationY = 80 * density
        view.animate().alpha(1f).translationY(0f).setDuration(220).start()
        handler.postDelayed(hideRunnable, BANNER_MILLIS)
    }

    private fun hideMessage() {
        handler.removeCallbacks(hideRunnable)
        val view = banner ?: return
        view.animate().alpha(0f).translationY(80 * density).setDuration(200).withEndAction { view.visibility = View.GONE }.start()
    }

    //a short shake from side to side, to show what is missing
    fun shake(target: View) {
        val distance = 10 * density
        ObjectAnimator.ofFloat(target, View.TRANSLATION_X, 0f, -distance, distance, -distance * 0.6f, distance * 0.6f, 0f)
            .setDuration(400)
            .start()
    }

    //the screen is going away: nothing may be posted to it any more
    fun release() {
        handler.removeCallbacks(hideRunnable)
    }

    private companion object {
        const val BANNER_MILLIS = 3200L
    }
}
