package com.israel.cowboyfriend.UI.groups

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toDrawable
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.GroupHistory
import com.israel.cowboyfriend.classes.GroupLogRow
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.parseTimestampMillis
import com.israel.cowboyfriend.offline.CowGroupLink
import com.israel.cowboyfriend.offline.OfflineHub
import com.israel.cowboyfriend.viewmodel.GroupHistoryReader
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import kotlinx.coroutines.launch

/**
 * The history of the groups, a screen of its own: the groups that were made, moved to another grazing area, removed and brought back, and the animals
 * that moved between them, the latest first (see [GroupHistory]). it shows the last read of the phone at once and reads the server when there is a
 * network. with the argument of a group it shows what happened to that group only
 */
class GroupHistoryDialogFragment : DialogFragment() {

    /** what stays when the screen is made again (the phone was turned): the open lines and the numbers that were read for animals that left */
    class State : ViewModel() {
        val open = HashSet<String>()
        val numbers = HashMap<Int, String>()
    }

    private lateinit var model: MyViewModelSupbase
    private lateinit var state: State
    private var rows: List<GroupLogRow> = emptyList()
    private var adapter: GroupHistoryAdapter? = null

    private val groupId: String? get() = arguments?.getString(ARG_GROUP_ID)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_TITLE, 0)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_group_history, container, false)
        model = ViewModelProvider(requireActivity())[MyViewModelSupbase::class.java]
        state = ViewModelProvider(this)[State::class.java]
        view.findViewById<View>(R.id.ibGroupHistoryClose).setOnClickListener { dismiss() }
        val name = model.groups.find(groupId)?.name
        view.findViewById<TextView>(R.id.tvGroupHistoryTitle).text =
            if (name == null) getString(R.string.gh_title_all) else getString(R.string.gh_title_group, name)
        adapter = GroupHistoryAdapter(state.open)
        view.findViewById<RecyclerView>(R.id.rvGroupHistory).apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@GroupHistoryDialogFragment.adapter
            itemAnimator = null
        }
        showPending(view)
        rows = GroupHistoryReader.cached()
        show(view)
        load(view)
        return view
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ContextCompat.getColor(requireContext(), R.color.ww_saddle_dark).toDrawable())
        }
    }

    override fun onDestroyView() {
        adapter = null
        super.onDestroyView()
    }

    //the history is written by the server: changes that still wait on the phone are not in it yet
    private fun showPending(view: View) {
        val waiting = CowGroupLink.waiting(OfflineHub.db)
        view.findViewById<TextView>(R.id.tvGroupHistoryPending).apply {
            visibility = if (waiting == 0) View.GONE else View.VISIBLE
            text = getString(R.string.gh_pending, waiting)
        }
    }

    //reads the history of the server, and the numbers of animals of it that are not in the list
    private fun load(view: View) {
        if (!OfflineHub.network.online.value) {
            status(view, R.string.gh_offline)
            return
        }
        status(view, R.string.gh_loading)
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching { GroupHistoryReader.read() }
                .onSuccess {
                    rows = it
                    status(view, null)
                    show(view)
                    readNumbers(view)
                }
                .onFailure {
                    Log.w("Groups", "the history of the groups was not read", it)
                    status(view, R.string.gh_failed)
                }
        }
    }

    private suspend fun readNumbers(view: View) {
        val missing = rows.mapNotNull { it.animalId }.distinct().filter { numberOf(it) == null }
        if (missing.isEmpty()) return
        runCatching { GroupHistoryReader.numbersOf(missing) }.onSuccess { animals ->
            for (animal in animals) {
                val label = CowLabels.momLabel(animal.number, parseTimestampMillis(animal.createdAt)) ?: continue
                state.numbers[animal.id] = CowLabels.momLabelForScreen(label)
            }
            show(view)
        }.onFailure { Log.w("Groups", "the numbers of the animals were not read", it) }
    }

    private fun numberOf(id: Int): String? = model.weighings.cowOf(id)?.let { CowLabels.cowIdLabel(requireContext(), it) } ?: state.numbers[id]

    private fun status(view: View, messageRes: Int?) {
        view.findViewById<TextView>(R.id.tvGroupHistoryStatus).apply {
            visibility = if (messageRes == null) View.GONE else View.VISIBLE
            if (messageRes != null) setText(messageRes)
        }
    }

    private fun show(view: View) {
        val texts = GroupHistoryTexts(
            requireContext(), model.groups.everyGroup(), model.map.knownPastures(), { numberOf(it) }, model.currentEmail()
        )
        val lines = GroupHistory.build(rows, groupId).map { texts.line(it) }
        adapter?.submitList(lines)
        view.findViewById<View>(R.id.tvGroupHistoryEmpty).visibility = if (lines.isEmpty()) View.VISIBLE else View.GONE
    }

    companion object {
        const val TAG = "GroupHistoryDialogFragment"
        private const val ARG_GROUP_ID = "groupId"

        /** the history of the group with this id, or of all the groups */
        fun newInstance(groupId: String? = null) = GroupHistoryDialogFragment().apply { arguments = Bundle().apply { putString(ARG_GROUP_ID, groupId) } }
    }
}
