package com.israel.cowboyfriend.UI

import androidx.annotation.Keep
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.ewe.LightRow

/**
 * The row of the list of the herd: the light row of the sheep list ([LightRow]), with one difference. the warnings about a mother and her calf
 * ("the calf was not seen") lead to the other animal with a tap in this app, so they keep the frame of a button. named in values/screens.xml
 */
@Keep
class CattleRow : LightRow() {

    override val onlyTells: List<Int> get() = super.onlyTells - LEAD_SOMEWHERE.toSet()

    private companion object {
        val LEAD_SOMEWHERE = listOf(R.id.tvMomSeenCalfNot, R.id.tvCalfNotSeen, R.id.tvCalfSeenMomNot, R.id.tvMomNotSeen)
    }
}
