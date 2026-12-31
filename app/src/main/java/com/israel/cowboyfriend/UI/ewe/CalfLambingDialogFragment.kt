package com.israel.cowboyfriend.UI.ewe

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.animalform.CalvingDialogFragment
import com.israel.cowboyfriend.UI.ewe.EweFormDialogFragment.Companion.forEwe
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingDifficulty
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.offline.CalvingDetailsSync
import com.israel.cowboyfriend.offline.OfflineHub
import kotlin.math.abs

/**
 * Cattle: the screen of a new calving, before its calf (a calving takes one calf). it is the screen of a new lambing of the sheep app
 * (fragment_lambing.xml) without the lambs: the day, the place, how it went, the milk and a note, and "add calf" at the bottom, which opens the screen
 * of the calf (CalvingDialogFragment) with this day. nothing is saved before the calf: when it is, the calving is recorded with what was entered
 * here, and its card opens instead of this screen
 */
class CalfLambingDialogFragment : EweFormDialogFragment() {

    private var difficulty = CalvingDifficulty.NONE
    private var milk: Int? = null
    //the day of the calf that was asked for here, 0 while none was
    private var askedAt = 0L
    private val place = EwePlaceField(this)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_lambing, container, false)
        difficulty = savedInstanceState?.getInt(STATE_DIFFICULTY) ?: CalvingDifficulty.NONE
        milk = savedInstanceState?.getInt(STATE_MILK)?.takeIf { it > 0 }
        askedAt = savedInstanceState?.getLong(STATE_ASKED) ?: 0L
        bindForm(view, R.string.lambing_title, savedInstanceState)
        place.bind(view, savedInstanceState)
        //one calf: there is no number to choose (the column next to the day)
        (view.findViewById<View>(R.id.llLambCount).parent as View).visibility = View.GONE
        val names = CalvingDifficulty.LABELS.indices.map { LambText.howItWent(requireContext(), it) }
        choice(view.findViewById(R.id.llLambingWent), names, difficulty) { difficulty = it }
        bindMilk(view.findViewById(R.id.llLambingMilk), milk) { milk = it }
        view.findViewById<TextView>(R.id.btnLambingSave).apply {
            setText(R.string.lambing_card_add_calf)
            setOnClickListener { askCalf() }
        }
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        model()._cowsDetails.observe(viewLifecycleOwner) { finishWithCalf() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_DIFFICULTY, difficulty)
        outState.putInt(STATE_MILK, milk ?: 0)
        outState.putLong(STATE_ASKED, askedAt)
        place.save(outState)
    }

    override fun onDestroyView() {
        place.stop()
        super.onDestroyView()
    }

    private fun askCalf() {
        val mother = ewe() ?: return
        hideKeyboard()
        //the calving of this day has its calf already: its card is shown (there is no second calf)
        val recorded = withCalf(mother, day)
        if (recorded != null) return openCard(mother, recorded)
        //a calving close to another one, or of a cow that is not recorded as pregnant: a warning, and the user can go on
        GapWarning.check(requireContext(), mother, CalvingOutcome.ALIVE, day) { openCalf(mother) }
    }

    private fun openCalf(mother: Mom) {
        val manager = requireActivity().supportFragmentManager
        //a second tap while the screen opens does not open another one
        if (manager.isStateSaved || manager.findFragmentByTag(CALF_TAG) != null) return
        askedAt = day
        CalvingDialogFragment.newInstance(mother.id, Calving(calvedAt = day, difficulty = difficulty)).show(manager, CALF_TAG)
    }

    //the calf was saved: the calving gets what was entered here, and its card replaces this screen
    private fun finishWithCalf() {
        val at = askedAt
        if (at == 0L) return
        val mother = ewe() ?: return
        val calving = withCalf(mother, at) ?: return
        askedAt = 0L
        saveDetails(mother, calving)
        openCard(mother, withCalf(mother, at) ?: calving)
    }

    private fun withCalf(mother: Mom, at: Long): Calving? = mother.calvings.firstOrNull {
        it.outcome == CalvingOutcome.ALIVE && abs(it.calvedAt - at) < Calving.SAME_CALVING_MILLIS && hasCalf(it, model().cowsDetails.orEmpty())
    }

    //the note, the place and the milk of this screen, saved as the screen of a lambing saves them
    private fun saveDetails(mother: Mom, calving: Calving) {
        val typed = view?.findViewById<EditText>(R.id.etLambingNote)?.text?.toString().orEmpty().trim()
        val where = place.value
        if (typed.isEmpty() && where == null && milk == null) return
        val db = OfflineHub.db
        val note = listOf(calving.notes.orEmpty().trim(), typed).filter { it.isNotEmpty() }.joinToString(" · ")
        if (typed.isNotEmpty() || where != null) CalvingDetailsSync.save(db, mother, calving, calving.litterSize, note.ifEmpty { null }, where)
        LambingSaver.saveMilk(db, mother, calving, milk)
        model()._cowsDetails.value = model().cowsDetails?.toList()
        OfflineHub.requestSync()
    }

    private fun openCard(mother: Mom, calving: Calving) {
        val manager = parentFragmentManager
        if (manager.isStateSaved) return
        LambingCardDialogFragment.of(calving).forEwe(eweId, EweName.title(requireContext(), mother)).show(manager, CARD_TAG)
        dismissAllowingStateLoss()
    }

    companion object {
        const val TAG = "CalfLambingDialogFragment"
        private const val CALF_TAG = "CalvingDialogFragment"
        private const val CARD_TAG = "LambingCardDialogFragment"
        private const val STATE_DIFFICULTY = "difficulty"
        private const val STATE_MILK = "milk"
        private const val STATE_ASKED = "askedAt"

        /** true when a calf of this calving is in the list of the animals */
        fun hasCalf(calving: Calving, animals: List<Cow>): Boolean = animals.any { it.id != null && it.id in calving.calfIds }

        /** after "a live calf": this screen in the cattle app; the screen of the calf in the sheep app, and for an animal that is not a mother */
        fun start(activity: FragmentActivity, mother: Cow) {
            val id = mother.id ?: return
            val manager = activity.supportFragmentManager
            if (!activity.resources.getBoolean(R.bool.card_calving_single) || mother !is Mom) {
                CalvingDialogFragment.newInstance(id).show(manager, CALF_TAG)
                return
            }
            if (manager.isStateSaved || manager.findFragmentByTag(TAG) != null) return
            CalfLambingDialogFragment().forEwe(id, EweName.title(activity, mother)).show(manager, TAG)
        }
    }
}
