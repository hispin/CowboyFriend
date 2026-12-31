package com.israel.cowboyfriend.UI.ewe

import android.content.Context
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.Keep
import androidx.core.content.ContextCompat
import androidx.core.widget.TextViewCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.Unmarked
import com.israel.cowboyfriend.UI.AnimalCardScreen
import com.israel.cowboyfriend.UI.widget.TagFlow
import com.israel.cowboyfriend.adapter.CowCardLook
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.EventSummary
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.PregnancyEvents
import com.israel.cowboyfriend.classes.WeanedFor
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/**
 * The light row of the list of the flock: who it is, was it seen, and what needs attention today. the lambings, the events, the treatments, the weighings,
 * the note, the group and the adding are in the card of the animal, which opens with a tap. named in values/screens.xml (see [CowCardLook])
 */
@Keep
open class LightRow : CowCardLook {

    //what only tells something in this app; an app may keep the frame of some (they lead somewhere there)
    protected open val onlyTells: List<Int> get() = ONLY_TELLS

    override fun apply(card: View, cow: Cow) {
        MOVED_TO_THE_CARD.forEach { card.findViewById<View>(it).visibility = View.GONE }
        //the last treatment moved too, but the warning that the milk or the meat cannot be used yet stays
        if (cow.isCorpse || EventSummary.activeWithdrawal(cow, System.currentTimeMillis()) == null) card.findViewById<View>(R.id.tvLastTreatment).visibility = View.GONE
        showOpenSign(card.findViewById(R.id.ivCowImg), cow)
        fitNumber(card.findViewById(R.id.tvCowNum), cow)
        showState(card.findViewById(R.id.tvCalvings), card.findViewById(R.id.tvCorpseStamp), cow)
        showNursing(card.findViewById(R.id.tvNursing), cow)
        showBreed(card.findViewById(R.id.tvCowType), cow)
        showPurpose(card.findViewById(R.id.tvCowType), cow)
        showMother(card.findViewById(R.id.tvMonNum), cow)
        //last, after the colors were given: what only tells something looks like text, and only what leads to another animal keeps the frame of a button
        onlyTells.forEach { asText(card.findViewById(it)) }
        separateState(card)
        //the dark plate is gone, so the light letters of the stamp of a dead animal become dark
        card.findViewById<TextView>(R.id.tvCorpseStamp).let { stamp ->
            val ink = ContextCompat.getColor(stamp.context, R.color.ww_ink)
            stamp.setTextColor(ink)
            TextViewCompat.setCompoundDrawableTintList(stamp, ColorStateList.valueOf(ink))
        }
        //every row has the same height, whatever it tells
        RowHeight.fix(card, NUMBER_SP)
    }

    //the state and "nursing" have a line of their own above the rest ("not seen since", "the lamb was seen"...), so they are never mixed with it
    private fun separateState(card: View) {
        (card.findViewById<View>(R.id.tvLastSeen).parent as TagFlow).ownLine = STATE_LINE
    }

    //plain text with its icon and its color: no frame, and a tap on it opens the card like the rest of the row
    private fun asText(line: TextView) {
        line.background = null
        line.setPaddingRelative(0, 0, 0, 0)
        line.setOnClickListener(null)
        line.isClickable = false
    }

    //the mother is a button (a tap opens her card), but "unknown mother" leads nowhere
    private fun showMother(tag: TextView, cow: Cow) {
        if (cow.number_mom == null) asText(tag) else asButton(tag, R.drawable.shape_ww_chip_info_bg)
    }

    //the row is used again for other animals, so a tag that was made text gets its frame back
    private fun asButton(tag: TextView, frame: Int) {
        fun dp(value: Int) = (value * tag.resources.displayMetrics.density).toInt()
        tag.setBackgroundResource(frame)
        //the space inside a chip (Ww.StatusChip)
        tag.setPaddingRelative(dp(10), dp(5), dp(12), dp(5))
    }

    //the breed after the stage and the sex: "ewe · female · Dorper". the line was written by the list just before, so it is only added to
    private fun showBreed(line: TextView, cow: Cow) {
        val name = Breeds.name(line.context, cow.breed) ?: return
        line.text = if (line.text.isNullOrBlank()) name else line.context.getString(R.string.ewe_type_and_breed, line.text, name)
        line.visibility = View.VISIBLE
    }

    //what a weaned one that stayed young is for, after the stage and the sex: "calf · female · for sale"
    private fun showPurpose(line: TextView, cow: Cow) {
        //or that it was chosen as a replacement heifer
        val tag = WeanedFor.labelRes(cow) ?: R.string.replacement_tag.takeIf { com.israel.cowboyfriend.classes.Replacement.isCandidate(cow) }
        val purpose = tag?.let { line.context.getString(it) } ?: return
        line.text = if (line.text.isNullOrBlank()) purpose else line.context.getString(R.string.ewe_type_and_breed, line.text, purpose)
        line.visibility = View.VISIBLE
    }

    //a red triangle on the corner of the picture, next to the number, while something is open (a problem, a suspected abortion); what it is, is first in the
    //card. it is on the picture because a long number leaves no room in its line
    private fun showOpenSign(photo: ImageView, cow: Cow) {
        val open = EweCard.hasOpen(cow)
        photo.foreground = if (open) openSign(photo.context) else null
        photo.contentDescription = photo.context.getString(if (open) R.string.ewe_open_event else R.string.cow_details)
    }

    private fun openSign(context: Context): LayerDrawable {
        fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()
        val red = ContextCompat.getColor(context, R.color.ww_rust_dark)
        val circle = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ContextCompat.getColor(context, R.color.ewe_paper))
            setStroke(dp(1), red)
        }
        val triangle = ContextCompat.getDrawable(context, R.drawable.ic_chip_warning)!!.mutate().apply { setTint(red) }
        return LayerDrawable(arrayOf(circle, triangle)).apply {
            listOf(SIGN_DP, TRIANGLE_DP).forEachIndexed { layer, size ->
                setLayerSize(layer, dp(size), dp(size))
                setLayerGravity(layer, Gravity.BOTTOM or Gravity.END)
            }
            val inside = dp((SIGN_DP - TRIANGLE_DP) / 2)
            setLayerInsetRelative(1, 0, 0, inside, inside + dp(1))
        }
    }

    //a number of five digits is a little smaller, so the year next to it is not cut on a narrow phone
    private fun fitNumber(number: TextView, cow: Cow) {
        //the words "not marked" are longer than a number: smaller, and in another color so they stand out
        val unmarked = Unmarked.isShown(number.context, cow)
        number.setTextColor(ContextCompat.getColor(number.context, if (unmarked) R.color.ww_saddle_dark else R.color.ww_ink))
        number.textSize = if (unmarked) UNMARKED_SP else if ((cow.number ?: 0) >= LONG_NUMBER) LONG_NUMBER_SP else NUMBER_SP
    }

    //the state of a ewe in the same words as in her card, right before "nursing". [line] is the place of the number of the lambings, which is only in the card
    private fun showState(line: TextView, stamp: View, cow: Cow) {
        val state = (cow as? Mom)?.let { EweState.of(it) }
        line.visibility = if (state == null) View.GONE else View.VISIBLE
        if (state == null) return
        line.text = state.text(line.context, cow)
        //"dead" is written here, so the stamp does not say it again
        if (state == EweState.DEAD) stamp.visibility = View.GONE
        //close to the expected day, or after it: the warning sign and its color, as before
        val now = System.currentTimeMillis()
        val near = state == EweState.PREGNANT &&
            PregnancyEvents.openPregnancy(cow)?.let { EventSummary.toneOf(it, cow.treatments, now) == EventSummary.Tone.NEAR } == true
        val color = ContextCompat.getColor(line.context, if (near) R.color.ww_saddle_dark else state.color)
        line.setTextColor(color)
        line.setCompoundDrawablesRelativeWithIntrinsicBounds(if (near) R.drawable.ic_chip_warning else R.drawable.ic_chip_cow, 0, 0, 0)
        TextViewCompat.setCompoundDrawableTintList(line, ColorStateList.valueOf(color))
    }

    //one tag "nursing 99901 ’26" in place of "nursing" and a tag for each lamb
    private fun showNursing(tag: TextView, cow: Cow) {
        val activity = activityOf(tag.context) ?: return
        val model = ViewModelProvider(activity)[MyViewModelSupbase::class.java]
        val lambs = NursingLambs.of(cow, model.cowsDetails)
        tag.text = NursingLambs.text(tag.context, lambs)
        //without a known lamb it only tells that she nurses
        if (lambs.isEmpty()) return asText(tag)
        asButton(tag, R.drawable.shape_ww_chip_ok_bg)
        tag.setOnClickListener { NursingLambs.pick(activity, model, lambs) { AnimalCardScreen.open(activity, it) } }
    }

    private fun activityOf(context: Context): FragmentActivity? =
        generateSequence(context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<FragmentActivity>().firstOrNull()

    protected companion object {
        const val SIGN_DP = 28
        const val TRIANGLE_DP = 18
        const val LONG_NUMBER = 10_000
        //the size of the number in item_cow.xml, and the smaller one
        const val NUMBER_SP = 26f
        const val LONG_NUMBER_SP = 22f
        const val UNMARKED_SP = 18f
        val MOVED_TO_THE_CARD = listOf(
            R.id.tvEvent1, R.id.tvCalfLink1, R.id.tvCalfLink2, R.id.tvCalfLink3, R.id.tvHealth, R.id.tvEvent2, R.id.tvEventMore,
            R.id.tvWeight, R.id.tvAddEvent, R.id.tvComment, R.id.tvPasture,
            //the pencil is at the top of the card of the animal
            R.id.ivEditCow
        )
        val STATE_LINE = listOf(R.id.tvCalvings, R.id.tvNursing)
        val ONLY_TELLS = listOf(
            R.id.tvLastSeen, R.id.tvMomSeenCalfNot, R.id.tvCalfNotSeen, R.id.tvCalfSeenMomNot, R.id.tvMomNotSeen, R.id.tvWithMomStatus, R.id.tvEarTagStatus,
            R.id.tvCalvings, R.id.tvHardCalving, R.id.tvLastTreatment, R.id.tvCorpseStamp, R.id.tvPending
        )
    }
}
