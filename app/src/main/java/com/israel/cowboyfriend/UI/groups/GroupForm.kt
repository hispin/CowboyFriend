package com.israel.cowboyfriend.UI.groups

import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.chip.ChipGroup
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.helper.ChoiceChips
import com.israel.cowboyfriend.classes.GroupKind
import com.israel.cowboyfriend.classes.Pasture
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import java.util.Calendar

/**
 * The upper part of the screen of a group (item_group_form.xml): the name, the kind, the season of a calving group, the color, the grazing area, the quick
 * choices of animals and the search by number. what the user chooses is kept in [draft]; [chosenChanged] runs when the animals that are shown or
 * chosen may be others
 */
class GroupForm(
    private val view: View,
    private val draft: GroupDraft,
    private val model: MyViewModelSupbase,
    private val chosenChanged: () -> Unit
) {

    private val context = view.context

    fun bind() {
        val etName = view.findViewById<EditText>(R.id.etGroupName)
        etName.setText(draft.name)
        etName.doAfterTextChanged { draft.name = it?.toString().orEmpty() }
        bindKind()
        bindColor()
        bindPasture()
        bindQuickChoices()
        val etSearch = view.findViewById<EditText>(R.id.etGroupSearch)
        etSearch.setText(draft.search)
        etSearch.doAfterTextChanged {
            draft.search = it?.toString()?.trim().orEmpty()
            chosenChanged()
        }
    }

    /** the number of the chosen animals, in the title of their list */
    fun showCount(count: Int) {
        view.findViewById<TextView>(R.id.tvGroupAnimalsTitle).text = context.getString(R.string.group_animals_title, count)
    }

    private fun bindKind() {
        val kinds = GroupKind.entries
        val items = kinds.map { ChoiceChips.Item(context.getString(GroupCardDialogFragment.kindLabel(it))) }
        ChoiceChips(view.findViewById(R.id.cgGroupKind), items, kinds.indexOfFirst { it.stored == draft.kind }) {
            draft.kind = kinds[it].stored
            showSeason()
        }
        showSeason()
    }

    //the season belongs to a calving group only: last year, this year (the usual one) and the next
    private fun showSeason() {
        val block = view.findViewById<View>(R.id.llGroupSeason)
        val calving = draft.kind == GroupKind.CALVING.stored
        block.visibility = if (calving) View.VISIBLE else View.GONE
        if (!calving) return
        val year = Calendar.getInstance().get(Calendar.YEAR)
        val chosen = draft.season ?: year
        draft.season = chosen
        val years = (listOf(year - 1, year, year + 1) + chosen).distinct().sorted()
        ChoiceChips(view.findViewById(R.id.cgGroupSeason), years.map { ChoiceChips.Item(it.toString()) }, years.indexOf(chosen)) { draft.season = years[it] }
    }

    private fun bindColor() {
        val colors = (Pasture.COLORS + draft.color).distinct()
        ChoiceChips(view.findViewById(R.id.cgGroupColor), colors.map { ChoiceChips.Item("", it) }, colors.indexOf(draft.color)) { draft.color = colors[it] }
    }

    private fun bindPasture() {
        val areas = model.map.knownPastures().filter { !it.archived }
        val ids = ArrayList<String?>()
        val items = ArrayList<ChoiceChips.Item>()
        ids.add(null)
        items.add(ChoiceChips.Item(context.getString(R.string.cow_pasture_none)))
        for (area in areas) {
            ids.add(area.id)
            items.add(ChoiceChips.Item(area.name, area.color))
        }
        //an area that was not read yet stays a choice, so a save does not take the group out of it
        if (draft.pastureId != null && draft.pastureId !in ids) {
            ids.add(draft.pastureId)
            items.add(ChoiceChips.Item(context.getString(R.string.cow_pasture_unknown)))
        }
        ChoiceChips(view.findViewById(R.id.cgGroupPasture), items, ids.indexOf(draft.pastureId), clearable = true) { draft.pastureId = ids[it] }
    }

    //several quick choices can be on together; each shows how many animals it takes
    private fun bindQuickChoices() {
        val group = view.findViewById<ChipGroup>(R.id.cgGroupPick)
        val selection = draft.selection ?: return
        group.removeAllViews()
        for (pick in PickChip.entries) {
            val chip = TextView(context, null, 0, R.style.Ww_PastureChip)
            chip.setText(pick.labelRes)
            chip.isSelected = selection.isOn(pick)
            chip.setOnClickListener {
                selection.toggle(pick)
                chip.isSelected = selection.isOn(pick)
                chosenChanged()
            }
            (group as ViewGroup).addView(chip)
        }
    }
}
