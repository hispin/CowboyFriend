package com.israel.cowboyfriend.recorder

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import com.israel.cowboyfriend.MyScreensActivity
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/** "Record" at the bottom of the main screen, between its two buttons; while recording it is "Stop" with the time. Only the owner sees it (recorder_owner, one for each app). */
class RecorderButton(private val activity: MyScreensActivity) {

    private val owner = activity.getString(R.string.recorder_owner)
    private val density = activity.resources.displayMetrics.density
    private val view = TextView(activity).apply {
        textSize = 15f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        minHeight = dp(44)
        minWidth = dp(80)
        setPadding(dp(14), 0, dp(14), 0)
        elevation = dp(6).toFloat()
        background = GradientDrawable().apply { setColor(RED); cornerRadius = dp(6).toFloat() }
        visibility = View.GONE
        setOnClickListener { click() }
    }

    //once a second: the time, and whether the user of the app is the owner (he may sign in or out while the screen is open)
    private val tick = object : Runnable {
        override fun run() {
            show()
            view.postDelayed(this, DateUtils.SECOND_IN_MILLIS)
        }
    }

    fun attach() {
        val place = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        val bars = ViewCompat.getRootWindowInsets(activity.window.decorView)?.getInsets(WindowInsetsCompat.Type.systemBars())?.bottom ?: dp(48)
        place.bottomMargin = bars + dp(34)
        activity.findViewById<FrameLayout>(android.R.id.content).addView(view, place)
        tick.run()
    }

    fun detach() {
        view.removeCallbacks(tick)
        (view.parent as? ViewGroup)?.removeView(view)
    }

    private fun show() {
        val since = RecorderService.startedAt
        val mine = ViewModelProvider(activity)[MyViewModelSupbase::class.java].currentEmail().equals(owner, ignoreCase = true)
        //a recording that runs can always be stopped, also after signing out
        view.visibility = if (mine || since != null) View.VISIBLE else View.GONE
        view.text = if (since == null) activity.getString(R.string.recorder_start)
        else activity.getString(R.string.recorder_stop, DateUtils.formatElapsedTime((SystemClock.elapsedRealtime() - since) / DateUtils.SECOND_IN_MILLIS))
        //Android ends a recording when the phone locks, so the screen stays on while it runs
        if (since != null) activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun click() {
        if (RecorderService.startedAt != null) activity.startService(RecorderService.stopIntent(activity))
        else activity.startActivity(Intent(activity, RecorderConsentActivity::class.java))
    }

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        val RED = Color.rgb(0xB5, 0x45, 0x1D)
    }
}
