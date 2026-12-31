package com.israel.cowboyfriend.UI.ewe

import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.global.CowIssues
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.LAST_SEEN_AT_TYPE
import com.israel.cowboyfriend.viewmodel.MotherNames
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/**
 * "seen today" of one animal from its card, and "with its mother" of a calf, as the edit window of the list had them (card_has_seen). in an open
 * tour an animal is seen when it was seen since the tour began, so one that was seen earlier today can be marked again
 */
object CardSeen {

    //the calves whose mother was marked by "with mother" of a card (calf to mother), so taking the choice back takes her mark too
    private val momMarked = HashMap<Int, Int>()

    fun bind(card: View, animal: Cow, model: MyViewModelSupbase, activity: FragmentActivity) {
        val row = card.findViewById<View>(R.id.llCardSeen)
        val id = animal.id
        val shown = id != null && !animal.isCorpse && card.resources.getBoolean(R.bool.card_has_seen)
        row.visibility = if (shown) View.VISIBLE else View.GONE
        if (!shown || id == null) return
        val seen = seenNow(animal, model)
        val female = animal is Mom || CowLabels.genderIndex(animal.gender) == 1
        val button = row.findViewById<TextView>(R.id.btnCardSeen)
        button.setText(
            when {
                seen -> if (female) R.string.card_seen_female else R.string.card_seen
                else -> if (female) R.string.card_mark_seen_female else R.string.card_mark_seen
            }
        )
        button.setTextColor(ContextCompat.getColor(card.context, if (seen) R.color.ewe_add else R.color.ww_rust_dark))
        //the animal is read again at the tap: the list may have been read again since the card was drawn
        button.setOnClickListener {
            val now = find(model, id) ?: return@setOnClickListener
            if (seenNow(now, model)) askUndo(now, model, activity) else mark(now, model)
        }
        bindWithMom(row.findViewById(R.id.btnCardWithMom), animal, seen, model)
    }

    private fun bindWithMom(button: TextView, animal: Cow, seen: Boolean, model: MyViewModelSupbase) {
        val calf = animal as? Calf
        val mother = calf?.let { MotherNames.momOf(it, model.cowsDetails.orEmpty()) }
        val shown = calf != null && seen && mother != null && !mother.isCorpse
        button.visibility = if (shown) View.VISIBLE else View.GONE
        if (!shown) return
        val with = withMother(calf!!)
        button.setText(if (with) R.string.card_with_mom else R.string.card_mark_with_mom)
        button.setTextColor(ContextCompat.getColor(button.context, if (with) R.color.ewe_add else R.color.ww_saddle_dark))
        button.setOnClickListener {
            val now = find(model, calf.id ?: 0) as? Calf ?: return@setOnClickListener
            setWithMother(now, !withMother(now), model)
            model.tours.dbLoadTourState()
        }
    }

    private fun find(model: MyViewModelSupbase, id: Int): Cow? = model.cowsDetails?.firstOrNull { it.id == id }

    private fun withMother(calf: Calf): Boolean = calf.with_mom != null && calf.with_mom == calf.last_seen_at

    private fun seenNow(animal: Cow, model: MyViewModelSupbase): Boolean {
        val since = model.tours.tourState.value?.takeIf { it.openTourId != null }?.startedAtMillis ?: 0L
        return CowIssues.isSeenToday(animal) && (animal.last_seen_at ?: 0L) >= since
    }

    private fun mark(animal: Cow, model: MyViewModelSupbase) {
        model.dbQuickMarkSeen(animal)
        model.tours.dbLoadTourState()
    }

    //a mark is taken back only after a question: a tap by mistake must not erase a visit
    private fun askUndo(animal: Cow, model: MyViewModelSupbase, activity: FragmentActivity) = EwePicker.ask(
        activity, model, activity.getString(R.string.card_unseen_title), activity.getString(R.string.card_unseen_message, EweName.title(activity, animal)),
        activity.getString(R.string.card_unseen_yes), serious = false
    ) {
        val now = animal.id?.let { find(model, it) } ?: return@ask
        //"with mother" goes first, so a mark that the mother got from it goes too
        if (now is Calf && withMother(now)) setWithMother(now, false, model)
        if (now.undoSeenToday()) model.dbUpdateCowDetails(now, LAST_SEEN_AT_TYPE)
        model.tours.dbLoadTourState()
    }

    private fun setWithMother(calf: Calf, with: Boolean, model: MyViewModelSupbase) {
        val id = calf.id ?: return
        if (with) {
            val mother = MotherNames.momOf(calf, model.cowsDetails.orEmpty())
            val wasSeen = mother != null && CowIssues.isSeenToday(mother)
            model.dbSetWithMom(calf, true)
            val motherId = mother?.id
            if (mother != null && motherId != null && !wasSeen && CowIssues.isSeenToday(mother)) momMarked[id] = motherId
        } else {
            model.dbSetWithMom(calf, false)
            val mother = momMarked.remove(id)?.let { find(model, it) } ?: return
            if (mother.undoSeenToday()) model.dbUpdateCowDetails(mother, LAST_SEEN_AT_TYPE)
        }
    }
}
