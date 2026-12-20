package com.israel.cowboyfriend.UI.ewe

import android.content.Context
import android.util.AttributeSet
import android.widget.LinearLayout
import android.widget.TextView
import com.israel.cowboyfriend.R

/**
 * The row of the settings (only in the sheep app, in its fragment_settings.xml) of the days between two lambings that are close enough for
 * a warning ([LambingGap]): minus, the days, plus. it binds itself, so the shared settings screen has nothing to do with it
 */
class LambingGapSetting(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {

    override fun onFinishInflate() {
        super.onFinishInflate()
        findViewById<TextView>(R.id.btnLambingGapMinus).setOnClickListener { change(-LambingGap.STEP_DAYS) }
        findViewById<TextView>(R.id.btnLambingGapPlus).setOnClickListener { change(LambingGap.STEP_DAYS) }
        show()
    }

    private fun change(step: Int) {
        LambingGap.setDays(context, LambingGap.days(context) + step)
        show()
    }

    private fun show() {
        findViewById<TextView>(R.id.tvLambingGap).text = context.getString(R.string.settings_lambing_gap_days, LambingGap.days(context))
    }
}
