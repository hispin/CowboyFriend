package com.israel.cowboyfriend.UI.groups

import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.appbar.AppBarLayout
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.CowFilter
import com.israel.cowboyfriend.UI.helper.ChoiceChips
import com.israel.cowboyfriend.UI.helper.ChoiceMenu
import com.israel.cowboyfriend.UI.helper.KeyboardKeys
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Pasture
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/**
 * The upper part of the screen of a group (fragment_group_edit.xml), kept short so the animals are seen at once: the name, the grazing area, the color (only
 * when an existing group is edited; a new one gets a free color by itself), the search by number and which animals are shown. what the user chooses is
 * kept in [draft]; [shownChanged] runs when other animals are shown or chosen
 */
class GroupForm(
    private val view: View,
    private val draft: GroupDraft,
    private val model: MyViewModelSupbase,
    private val isNew: Boolean,
    //the id of the group that is edited (null for a new one): it is not one of the groups to take animals from
    private val thisGroup: String?,
    private val shownChanged: () -> Unit
) {

    private val context = view.context
    private var filterMenu: ChoiceMenu? = null
    private var freeCount = 0

    fun bind() {
        val etName = view.findViewById<EditText>(R.id.etGroupName)
        etName.setText(draft.name)
        etName.doAfterTextChanged { draft.name = it?.toString().orEmpty() }
        bindColor()
        bindPasture()
        bindFilter()
        bindSearch()
    }

    private fun bindSearch() {
        val etSearch = view.findViewById<EditText>(R.id.etGroupSearch)
        etSearch.setText(draft.search)
        etSearch.doAfterTextChanged {
            draft.search = it?.toString()?.trim().orEmpty()
            shownChanged()
        }
        //the details go up while a number is searched, so there is room for the results above the keyboard
        etSearch.setOnFocusChangeListener { _, focused -> if (focused) showDetails(false) }
        //the key of the keyboard adds the animal when it is clear which one is meant; the keyboard stays open for the next number,
        //and closes when there is nothing to add
        KeyboardKeys.ownDone(etSearch) {
            draft.selection?.run { meantBy(draft.search)?.takeIf { !isChosen(it) } }?.let { addFound(it) } != null
        }
    }

    /** an animal that was found by its number goes in, and the search is empty for the next number */
    fun addFound(cow: Cow) {
        draft.selection?.add(cow)
        //(the change of the text shows the list again)
        view.findViewById<EditText>(R.id.etGroupSearch).setText("")
    }

    /** the name and the grazing area above the search: shown or scrolled away */
    fun showDetails(shown: Boolean) = view.findViewById<AppBarLayout>(R.id.ablGroupEdit).setExpanded(shown)

    /** the button that adds all the animals that a filter shows ([free]: the ones that are not chosen yet); only with a filter, not in a search */
    fun showAddAll(free: List<Cow>) {
        val button = view.findViewById<TextView>(R.id.btnGroupAddAll)
        if ((draft.filter == null && draft.fromGroup == null) || draft.search.isNotEmpty() || free.isEmpty()) {
            button.visibility = View.GONE
            return
        }
        button.text = context.getString(R.string.group_add_all, free.size)
        button.visibility = View.VISIBLE
        button.setOnClickListener {
            draft.selection?.setAll(free, true)
            shownChanged()
        }
    }

    //the title of the column to choose from says what the column shows, and chooses it: the whole herd, the nursing, the pregnant, or the animals of
    //another group (so they can be moved from it to this one)
    private fun bindFilter() {
        val names = FILTERS.map { context.getString(it?.labelRes ?: R.string.group_all_herd) }.toMutableList()
        val items = names.map { ChoiceChips.Item(it) }.toMutableList()
        val groups = model.groups.known().filter { it.id != thisGroup }
        for (group in groups) {
            names.add(group.name)
            items.add(ChoiceChips.Item(context.getString(R.string.group_from_group, group.name), group.color.ifEmpty { null }))
        }
        val fromGroup = groups.indexOfFirst { it.id == draft.fromGroup }
        val chosen = if (fromGroup >= 0) FILTERS.size + fromGroup else FILTERS.indexOf(draft.filter).coerceAtLeast(0)
        //a search looks in the whole herd, whatever was chosen
        val title = { position: Int -> context.getString(R.string.group_column, names[if (draft.search.isEmpty()) position else 0], freeCount) }
        val question = context.getString(R.string.group_filter_question)
        filterMenu = ChoiceMenu(view.findViewById(R.id.tvGroupFreeTitle), items, chosen, title, question) {
            draft.filter = FILTERS.getOrNull(it)
            draft.fromGroup = groups.getOrNull(it - FILTERS.size)?.id
            shownChanged()
        }
    }

    /** how many animals the column to choose from has now: its title says it */
    fun showFree(count: Int) {
        freeCount = count
        filterMenu?.refresh()
    }

    private fun bindColor() {
        view.findViewById<View>(R.id.llGroupColor).visibility = if (isNew) View.GONE else View.VISIBLE
        if (isNew) return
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
        val button = view.findViewById<TextView>(R.id.btnGroupPasture)
        //a ranch without grazing areas has nothing to choose
        button.visibility = if (ids.size == 1) View.GONE else View.VISIBLE
        //without an area the box says only what it is for
        val label = { position: Int -> if (position == 0) context.getString(R.string.group_pasture_short) else context.getString(R.string.cow_pasture_card, items[position].label) }
        ChoiceMenu(button, items, ids.indexOf(draft.pastureId), label) { draft.pastureId = ids[it] }
    }

    private companion object {
        //what the list can show; null: all the animals
        val FILTERS = listOf(null, CowFilter.NURSING, CowFilter.PREGNANT)
    }
}
