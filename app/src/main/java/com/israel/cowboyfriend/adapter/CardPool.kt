package com.israel.cowboyfriend.adapter

import androidx.recyclerview.widget.RecyclerView

/**
 * Empty cards of the list that are made in advance, one at a time while nothing moves on the screen. making a card takes much longer than filling it, so
 * a card that was first made in the middle of a scroll stopped the scroll for a moment
 */
object CardPool {

    /** keeps cards that left the screen, and makes [AHEAD] cards ready. called once, after the list got its adapter */
    @JvmStatic
    fun prepare(list: RecyclerView) {
        list.setItemViewCacheSize(KEPT)
        list.recycledViewPool.setMaxRecycledViews(0, MOST)
        list.postDelayed({ addOne(list, AHEAD) }, PAUSE_MILLIS)
    }

    private fun addOne(list: RecyclerView, left: Int) {
        val adapter = list.adapter
        if (left == 0 || adapter == null || !list.isAttachedToWindow) return
        val still = list.scrollState == RecyclerView.SCROLL_STATE_IDLE && !list.isComputingLayout
        if (still) list.recycledViewPool.putRecycledView(adapter.createViewHolder(list, 0))
        list.postDelayed({ addOne(list, if (still) left - 1 else left) }, PAUSE_MILLIS)
    }

    private const val KEPT = 10
    private const val MOST = 24
    private const val AHEAD = 14
    //between two cards, so a touch on the screen is answered at once
    private const val PAUSE_MILLIS = 80L
}
