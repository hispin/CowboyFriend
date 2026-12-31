package com.israel.cowboyfriend.UI.ewe

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Weighing
import com.israel.cowboyfriend.classes.WeighingKind
import com.israel.cowboyfriend.classes.Weighings
import com.israel.cowboyfriend.global.CowLabels

/**
 * A new weighing, from the card of a lamb, a ram or a ewe: why, how much and which day. a birth weight is offered only while the lamb has none (it is
 * born once), and a grown animal has only a usual weighing
 */
class LambWeighingDialogFragment : EweFormDialogFragment() {

    private var kind = WeighingKind.REGULAR
    //a day that the user chose stays when the kind changes
    private var dayChosen = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_lamb_weighing, container, false)
        savedInstanceState?.let {
            kind = WeighingKind.fromStored(it.getString(STATE_KIND))
            dayChosen = it.getBoolean(STATE_DAY_CHOSEN)
        }
        bindForm(view, R.string.lamb_weighing_title, savedInstanceState)
        val saved = editing()
        if (saved != null) bindSaved(view, saved, savedInstanceState == null)
        val hasBirth = saved?.kind != WeighingKind.BIRTH && animal()?.weighings.orEmpty().any { it.kind == WeighingKind.BIRTH }
        val grown = CowLabels.typeIndex(animal()?.cowType) !in YOUNG
        val kinds = if (grown) listOf(WeighingKind.REGULAR) else listOfNotNull(WeighingKind.REGULAR, WeighingKind.WEANING, WeighingKind.BIRTH.takeIf { !hasBirth })
        view.findViewById<View>(R.id.llLambWeighingKind).visibility = if (grown) View.GONE else View.VISIBLE
        choice(view.findViewById(R.id.llLambWeighingKind), kinds.map { getString(nameOf(it)) }, kinds.indexOf(kind)) {
            kind = kinds[it]
            if (!dayChosen) changeDay(usualDay())
        }
        view.findViewById<View>(R.id.btnLambWeighingSave).setOnClickListener { save(view, it) }
        return view
    }

    //a weighing that is saved already: its day was chosen, so it does not follow the kind
    private fun editing(): Weighing? = itemId?.let { id -> animal()?.weighings?.firstOrNull { it.id == id } }

    private fun bindSaved(view: View, weighing: Weighing, first: Boolean) {
        bindHeader(view, getString(R.string.ewe_item_edit_title, getString(R.string.weighing_kind_regular)))
        if (!first) return
        changeDay(weighing.weighedAt)
        dayChosen = true
        kind = weighing.kind
        view.findViewById<EditText>(R.id.etLambWeight).setText(Weighings.kgText(weighing.weightKg))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_KIND, kind.stored)
        outState.putBoolean(STATE_DAY_CHOSEN, dayChosen)
    }

    override fun onDayChanged() {
        dayChosen = true
    }

    private fun nameOf(of: WeighingKind): Int = when (of) {
        WeighingKind.BIRTH -> R.string.weighing_kind_birth
        WeighingKind.WEANING -> R.string.weighing_kind_weaning
        WeighingKind.REGULAR -> R.string.weighing_kind_regular
    }

    //a birth weight is of the day of the birth, and a weaning weight of the day of the weaning, when they are known
    private fun usualDay(): Long = when (kind) {
        WeighingKind.BIRTH -> animal()?.created_at
        WeighingKind.WEANING -> animal()?.weanedAt
        WeighingKind.REGULAR -> null
    } ?: System.currentTimeMillis()

    private fun save(view: View, button: View) {
        val weight = Weighings.parseKg(view.findViewById<EditText>(R.id.etLambWeight).text.toString())
        if (weight == null || (kind == WeighingKind.BIRTH && weight > NewLambing.MAX_BIRTH_KG)) {
            val message = if (kind == WeighingKind.BIRTH) getString(R.string.lamb_birth_weight_wrong, Weighings.kgText(NewLambing.MAX_BIRTH_KG)) else getString(R.string.weighing_invalid)
            Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
            view.findViewById<View>(R.id.etLambWeight).requestFocus()
            return
        }
        //one tap saves one weighing
        button.isEnabled = false
        hideKeyboard()
        val old = editing()
        val saved = when {
            old != null -> model().weighings.update(eweId, old, weight, dayMillis(old.weighedAt), kind)
            itemId != null -> false
            else -> model().weighings.add(eweId, weight, dayMillis(), kind)
        }
        Toast.makeText(requireContext(), if (saved) R.string.weighing_saved else R.string.history_save_failed, Toast.LENGTH_SHORT).show()
        if (saved) dismiss() else button.isEnabled = true
    }

    private companion object {
        val YOUNG = listOf(CowLabels.TYPE_CALF, CowLabels.TYPE_BREEDING_CALF, CowLabels.TYPE_HEIFER)
        const val STATE_KIND = "kind"
        const val STATE_DAY_CHOSEN = "dayChosen"
    }
}
