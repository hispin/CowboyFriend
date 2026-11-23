package com.israel.cowboyfriend.UI

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.Manifest
import android.content.pm.PackageManager
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.widget.TextViewCompat
import com.israel.cowboyfriend.UI.widget.VoiceInputDialog
import com.israel.cowboyfriend.global.AppLanguage
import com.israel.cowboyfriend.global.CowIssues
import com.israel.cowboyfriend.global.displayKey
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.classes.TourState
import com.israel.cowboyfriend.global.DialogSizing
import com.israel.cowboyfriend.global.CowQuery
import com.israel.cowboyfriend.global.VoiceNumbers
import com.israel.cowboyfriend.global.getStringFromCalendar
import java.util.Calendar
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.adapter.MyCowAdapter
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.PregnancyEvents
import com.israel.cowboyfriend.global.ACTION_PICTURE_KEY
import com.israel.cowboyfriend.global.ACTION_EDIT_COW_TYPE
import com.israel.cowboyfriend.global.ACTION_SHOW_COMMENT_TYPE
import com.israel.cowboyfriend.global.ALL_FIELDS_TYPE
import com.israel.cowboyfriend.global.LAST_SEEN_AT_TYPE
import com.israel.cowboyfriend.global.CURRENT_LOCATION_LATITUDE
import com.israel.cowboyfriend.global.CURRENT_LOCATION_LONGITUDE
import com.israel.cowboyfriend.global.GET_CURRENT_SINGLE_LOCATION_KEY
import com.israel.cowboyfriend.services.ServiceFindSingleLocation
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.widget.ArrayAdapter
import android.widget.Spinner
import com.israel.cowboyfriend.global.ACTION_SHOW_HEALTH_TYPE
import com.israel.cowboyfriend.global.ACTION_TAKE_PHOTO_TYPE
import com.israel.cowboyfriend.global.ACTION_ADD_EVENT_TYPE
import com.israel.cowboyfriend.global.ACTION_SHOW_HISTORY_TYPE
import com.israel.cowboyfriend.global.ACTION_SHOW_CALF_TYPE
import com.israel.cowboyfriend.global.ACTION_SHOW_CALVINGS_TYPE
import com.israel.cowboyfriend.global.ACTION_SHOW_MOM_TYPE
import com.israel.cowboyfriend.global.ACTION_OPEN_CALF_TYPE
import com.israel.cowboyfriend.UI.events.CalvingsListDialog
import com.israel.cowboyfriend.UI.events.CowEventDialogs
import com.israel.cowboyfriend.UI.animalform.AddAnimalDialogFragment
import com.israel.cowboyfriend.UI.animalform.CalvingDialogFragment
import com.israel.cowboyfriend.classes.CalvingDifficulty
import com.israel.cowboyfriend.classes.HealthIssues
import com.israel.cowboyfriend.global.ACTION_SHOW_LARGE_TYPE
import com.israel.cowboyfriend.global.ACTION_TYPE_KEY
import com.israel.cowboyfriend.global.ACTION_UPDATE_TYPE
import com.israel.cowboyfriend.global.IMAGE_PATH_KEY
import com.israel.cowboyfriend.global.IMAGE_TIME_KEY
import com.israel.cowboyfriend.global.shareVideo
import com.israel.cowboyfriend.interfaces.CowRepositoryCB
import com.israel.cowboyfriend.interfaces.InterOnItemClickListener
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

class CattleTourFragment : Fragment() {

    private var rcShowCows: RecyclerView? =null
    //the grid of the quick mark (instead of the cards while it is chosen), its tiles, and the button that switches between the two
    private var rcGrid: RecyclerView? = null
    private var tileAdapter: com.israel.cowboyfriend.adapter.CowTileAdapter? = null
    private var btnViewMode: ImageView? = null
    //the key of the amber tile, shown above the grid only while such a tile is in it
    //the key of the signs of the grid (two rows, each with its own icon)
    private var tvGridLegend: View? = null
    private var gridMode = false
    private var myViewModelSupbase: MyViewModelSupbase? = null
    private var myCowsAdapter: MyCowAdapter?=null
    private var fbRefreshCows: View? = null

    //the list filters: all cows, only calves, only calves not seen today, only bulls
    //the segments of the bar are: all, calves, bulls, pregnant, nursing. ATTENTION, CALVES_NOT_SEEN_TODAY and HEALTH have no segment now (ATTENTION is still
    //opened from the summary of the tour)
    private enum class CowFilter { ALL, ATTENTION, CALVES, CALVES_NOT_SEEN_TODAY, BULLS, HEALTH, PREGNANT, NURSING }
    private var currentFilter = CowFilter.ALL
    //all the cows from the database, the list on the screen is this list after the filter
    private var allCows = ArrayList<Cow>()
    //counter of the cows shown, the message for an empty result and the filter chips
    private var tvCowsCount: TextView? = null
    private var tvEmptyList: TextView? = null
    //fixed saving overlay (spinning horseshoe) and the result banner shown after a save
    private var loadingOverlay: View? = null
    private var ivLoadingSpinner: ImageView? = null
    private var resultBanner: View? = null
    private var ivResultIcon: ImageView? = null
    private var tvResultText: TextView? = null
    //how long the result banner stays on the screen
    private val RESULT_BANNER_MILLIS = 3200L
    //the id of the reading aloud of the question of the voice marking
    private val VOICE_MARK_UTTERANCE = "voice_mark_confirm"
    //the most calvings the stepper of the edit window goes up to
    private val MAX_CALVINGS = 30
    //hides the result banner by itself after RESULT_BANNER_MILLIS
    private val resultHandler = Handler(Looper.getMainLooper())
    private val hideResultRunnable = Runnable { hideResult() }
    private var filterChips: Map<CowFilter, TextView> = emptyMap()
    //the tour bar: the state of the tour and its button (start / end), and the last state loaded from the database
    private var llTourPill: View? = null
    private var ivTourPill: ImageView? = null
    private var tvTourPill: TextView? = null
    private var tourState = TourState()
    //true while a tour is being started or ended (a second tap does nothing)
    private var tourBusy = false

    //voice search: the cows that were asked for (number and optional year of birth), in order (empty = no search),
    //and the chip that shows and cancels it
    private var searchQueries: List<CowQuery> = emptyList()
    private var chipSearch: TextView? = null
    //spoken instruction before listening; when Hebrew speech is not available the dialog opens directly
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false

    //what to do after the microphone permission was just granted (dictation of a comment); null = the voice search
    private var afterMicPermission: (() -> Unit)? = null

    //asks for the microphone once, then continues with the action that needed it
    private val micPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = afterMicPermission
        afterMicPermission = null
        if (granted) { if (action != null) action() else startVoiceSearch() }
        else Toast.makeText(requireActivity(), R.string.voice_permission_denied, Toast.LENGTH_SHORT).show()
    }

    //keep a reference to the currently open large picture/video dialog so we can
    //stop its progress bar once a callback (e.g. share) it triggered completes
    private var largePictureVideoDialog: LargePictureVideoDialogFragment? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        //text to speech, used to read a comment aloud
        textToSpeech = TextToSpeech(requireContext()) { status ->
            if (status == TextToSpeech.SUCCESS) {
                //the voice speaks in the language chosen in the app
                val result = textToSpeech?.setLanguage(AppLanguage.speechLocale())
                ttsReady = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
                //the end of the reading aloud of the question of the voice marking starts the listening for the answer (the reading of a comment needs nothing)
                textToSpeech?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) = voiceMarkSpeechEnded(utteranceId)
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) = voiceMarkSpeechEnded(utteranceId)
                })
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View? {
        // Inflate the layout for this fragment
        val view= inflater.inflate(R.layout.fragment_cattle_tour, container, false)

        initViews(view)

        //the plate of the changes that were not sent: a tap sends them again. it is set here on the inflated view - inside setObservers the property "view" is
        //still null (onCreateView did not return yet), so the tap was never connected and the plate did nothing
        view.findViewById<View>(R.id.tvSyncStatus).setOnClickListener { myViewModelSupbase?.syncNow() }

        myViewModelSupbase = ViewModelProvider(requireActivity())[MyViewModelSupbase::class.java]


        setObservers()

        getCowDetails()

        return view
    }

    /**
     * set observers
     */
    private fun setObservers() {
        myViewModelSupbase?._cowsDetails?.observe(viewLifecycleOwner) {
            //keep the full list and show it through the selected filter
            allCows = ArrayList(it)
            applyFilter()
            updateAttentionChip()
        }
        //the tour bar follows the state of the tour (no tour, or the progress of the open tour)
        myViewModelSupbase?.tours?.tourState?.observe(viewLifecycleOwner) {
            tourState = it
            updateTourBar()
        }
        //work without a network: the plate under the tabs shows that there is no network, and how many changes wait to be sent
        myViewModelSupbase?.syncStatus?.observe(viewLifecycleOwner) { showSyncStatus(it) }
        //the cow picture window replaced the picture of a cow
        activity?.supportFragmentManager?.setFragmentResultListener(CowPhotoDialogFragment.RESULT_KEY, viewLifecycleOwner) { _, result ->
            showPhotoReplaced(result.getBoolean(CowPhotoDialogFragment.RESULT_OLD_DELETED, true))
            markSeenByPhoto(result.getInt(CowPhotoDialogFragment.RESULT_COW_ID, -1))
        }
        //the summary of a tour asked to show the cows that need attention
        activity?.supportFragmentManager?.setFragmentResultListener(TourSummaryDialogFragment.RESULT_KEY, viewLifecycleOwner) { _, result ->
            if (result.getString(TourSummaryDialogFragment.RESULT_ACTION) == TourSummaryDialogFragment.ACTION_SHOW_ATTENTION) {
                selectFilter(CowFilter.ATTENTION)
                //the summary may have been opened from the tour history, which is a full screen window under it: close it too,
                //otherwise the user lands back in the history instead of the list of the cows
                (activity?.supportFragmentManager?.findFragmentByTag("TourHistoryDialogFragment") as? androidx.fragment.app.DialogFragment)?.dismiss()
            }
        }
    }

    //the last state of the work without a network, kept so the plate can be decided again when the view (grid or cards) is changed
    private var lastSyncStatus: com.israel.cowboyfriend.offline.SyncStatus? = null
    //when the changes that wait started to wait (0 = nothing waits), and the check that shows the plate in the grid when they wait too long
    private var syncPendingSince = 0L
    private val recheckSyncPlate = Runnable { lastSyncStatus?.let { showSyncStatus(it) } }
    //in the grid a change that is sent within this time does not show the plate
    private val SYNC_QUIET_MILLIS = 6000L

    /**
     * the plate of the work without a network (it floats over the top of the screen and takes no room): no network (amber), changes that are being sent or wait (sand), changes that gave up
     * (rust), or nothing (hidden)
     */
    private fun showSyncStatus(status: com.israel.cowboyfriend.offline.SyncStatus) {
        lastSyncStatus = status
        val plate = view?.findViewById<TextView>(R.id.tvSyncStatus) ?: return
        //since when changes have been waiting without a break (0 = nothing waits)
        val now = System.currentTimeMillis()
        if (status.pending == 0) syncPendingSince = 0L else if (syncPendingSince == 0L) syncPendingSince = now
        //in the grid every tap saves and sends a change, and a plate that came with every tap was noise: while there is a network, nothing failed and the change is
        //sent in a moment, it is not shown there. it still floats when it matters: no network (the changes wait on the phone), changes that were not sent, or a change
        //that is still waiting after a few seconds (the network is on but the server is not reached)
        resultHandler.removeCallbacks(recheckSyncPlate)
        if (gridMode && status.online && status.failed == 0 && now - syncPendingSince < SYNC_QUIET_MILLIS) {
            plate.visibility = View.GONE
            if (status.pending > 0) resultHandler.postDelayed(recheckSyncPlate, SYNC_QUIET_MILLIS + 100)
            return
        }
        val color = when {
            status.failed > 0 -> R.color.ww_rust_dark
            else -> R.color.ww_saddle_dark
        }
        val text = when {
            !status.online && status.pending > 0 -> getString(R.string.sync_offline_pending, status.pending)
            !status.online -> getString(R.string.sync_offline)
            status.failed > 0 -> getString(R.string.sync_failed, status.failed)
            status.syncing -> getString(R.string.sync_sending, status.pending)
            status.pending > 0 -> getString(R.string.sync_waiting, status.pending)
            else -> null
        }
        if (text == null) {
            plate.visibility = View.GONE
            return
        }
        plate.text = text
        plate.setTextColor(ContextCompat.getColor(plate.context, color))
        //a small icon (12dp): the plate is thin, it sits in the narrow space between the counter and the filters
        val iconSize = (12 * plate.resources.displayMetrics.density).toInt()
        val icon = ContextCompat.getDrawable(plate.context, if (status.online) R.drawable.ic_chip_sync else R.drawable.ic_chip_offline)?.mutate()
        icon?.setBounds(0, 0, iconSize, iconSize)
        plate.setCompoundDrawablesRelative(icon, null, null, null)
        TextViewCompat.setCompoundDrawableTintList(plate, android.content.res.ColorStateList.valueOf(ContextCompat.getColor(plate.context, color)))
        plate.setBackgroundResource(if (status.failed > 0) R.drawable.shape_ww_chip_bad_bg else R.drawable.shape_ww_chip_warn_bg)
        plate.visibility = View.VISIBLE
    }

    //the cow picture window replaced the picture of a cow: the list is already refreshed, the banner tells how it went
    private fun showPhotoReplaced(oldDeleted: Boolean) {
        showTourMessage(if (oldDeleted) R.string.cow_photo_replaced else R.string.cow_photo_replaced_old_kept, oldDeleted)
    }

    /**
     * a new picture of a cow means the cowboy saw it: during an open tour the cow is marked as seen (a visit of the tour), like
     * after editing it. nothing happens without an open tour, for a dead cow, or for a cow that was already seen in this tour
     */
    private fun markSeenByPhoto(cowId: Int) {
        val cow = allCows.firstOrNull { it.id == cowId } ?: return
        if (tourState.openTourId == null || cow.isCorpse) return
        val tourStart = tourState.startedAtMillis
        val seenInTour = isSeenToday(cow) && (tourStart == null || (cow.last_seen_at ?: 0L) >= tourStart)
        if (seenInTour) return
        cow.markSeenNow()
        lastPosition = allCows.indexOf(cow).takeIf { it >= 0 } ?: lastPosition
        myViewModelSupbase?.dbUpdateCowDetails(cow, LAST_SEEN_AT_TYPE, object : CowRepositoryCB {
            override fun onRequestResult(result: Int) {
                //the progress of the tour changed
                if (isAdded && result == 1) myViewModelSupbase?.tours?.dbLoadTourState()
            }
        })
    }

    //the segment "needs attention" shows how many cows need attention (its short name, and the number under it: the segment is narrow)
    private fun updateAttentionChip() {
        val count = allCows.count { CowIssues.needsAttention(it) }
        filterChips[CowFilter.ATTENTION]?.text =
            if (count > 0) getString(R.string.filter_bar_with_count, getString(R.string.filter_bar_attention), count) else getString(R.string.filter_bar_attention)
    }

    /**
     * the tour pill (above the refresh button): only a flag while there is no tour, and turquoise with the progress
     * ("12/18") while a tour is open. everything else about the tour is in the tour window (see [showTourDialog])
     */
    private fun updateTourBar() {
        val open = tourState.openTourId != null
        llTourPill?.setBackgroundResource(if (open) R.drawable.shape_ww_tour_pill_active else R.drawable.shape_ww_tour_pill_idle)
        ivTourPill?.setColorFilter(ContextCompat.getColor(requireContext(), if (open) R.color.ww_parchment else R.color.ww_iron))
        tvTourPill?.apply {
            visibility = if (open) View.VISIBLE else View.GONE
            text = "${tourState.seen}/${tourState.alive}"
        }
    }

    /**
     * the tour window: the state of the tour (no tour, or the progress of the open one), the main button (start / end the
     * tour) and the tour history. ending the tour is done from this window, so it is a deliberate action: the window tells
     * how many cows were not seen yet right above the button
     */
    private fun showTourDialog() {
        val ctx = context ?: return
        val state = tourState
        val open = state.openTourId != null
        val content = LayoutInflater.from(ctx).inflate(R.layout.dialog_tour, null, false)
        val dialog = newAppDialog(ctx, content, 0.92f, null)

        val headline = content.findViewById<TextView>(R.id.tvTourDialogHeadline)
        val info = content.findViewById<TextView>(R.id.tvTourDialogInfo)
        val main = content.findViewById<TextView>(R.id.btnTourDialogMain)
        if (open) {
            headline.text = getString(R.string.summary_seen_of, state.seen, state.alive)
            val notSeen = (state.alive - state.seen).coerceAtLeast(0)
            val lines = ArrayList<String>()
            state.startedAtMillis?.let {
                val time = getStringFromCalendar(Calendar.getInstance().apply { timeInMillis = it }, "HH:mm", ctx)
                lines.add(getString(R.string.tour_dialog_since, androidx.core.text.BidiFormatter.getInstance().unicodeWrap(time, androidx.core.text.TextDirectionHeuristicsCompat.LTR)))
            }
            lines.add(if (notSeen > 0) getString(R.string.tour_end_not_seen, notSeen) else getString(R.string.tour_end_all_seen))
            info.text = lines.joinToString("\n")
            //the progress bar
            content.findViewById<View>(R.id.llTourDialogTrack).visibility = View.VISIBLE
            val percent = if (state.alive > 0) (state.seen * 100f / state.alive).coerceIn(0f, 100f) else 0f
            content.findViewById<View>(R.id.vTourDialogFill).let {
                (it.layoutParams as android.widget.LinearLayout.LayoutParams).weight = percent
            }
            //ending is the heavier action: the sand button with rust text
            main.setText(R.string.tour_end)
            main.setBackgroundResource(R.drawable.shape_ww_btn_rect_sand)
            main.setTextColor(ContextCompat.getColor(ctx, R.color.ww_rust_dark))
        } else {
            headline.setText(R.string.tour_dialog_idle_headline)
            info.setText(R.string.tour_dialog_idle_info)
            main.setText(R.string.tour_start)
        }

        main.setOnClickListener {
            dialog.dismiss()
            if (tourBusy) return@setOnClickListener
            val tourId = state.openTourId
            if (tourId == null) startTour() else endTour(tourId)
        }
        content.findViewById<View>(R.id.btnTourDialogHistory).setOnClickListener {
            dialog.dismiss()
            activity?.supportFragmentManager?.let { TourHistoryDialogFragment().show(it, "TourHistoryDialogFragment") }
        }
        content.findViewById<View>(R.id.btnTourDialogDashboard).setOnClickListener {
            dialog.dismiss()
            activity?.supportFragmentManager?.let { RanchDashboardDialogFragment().show(it, "RanchDashboardDialogFragment") }
        }
        content.findViewById<View>(R.id.btnTourDialogClose).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun startTour() {
        tourBusy = true
        myViewModelSupbase?.tours?.dbStartTour { ok ->
            tourBusy = false
            if (!isAdded) return@dbStartTour
            if (ok) showTourMessage(R.string.tour_started, true) else showTourMessage(R.string.tour_start_failed, false)
        }
    }

    //ends the tour: the loading overlay, then the summary screen (or a failure message)
    private fun endTour(tourId: String) {
        tourBusy = true
        showLoading()
        myViewModelSupbase?.tours?.dbEndTour(tourId) { summary ->
            tourBusy = false
            if (!isAdded) return@dbEndTour
            hideLoading()
            if (summary == null) {
                showTourMessage(R.string.tour_end_failed, false)
            } else {
                activity?.supportFragmentManager?.let { TourSummaryDialogFragment.newInstance(summary).show(it, "TourSummaryDialogFragment") }
            }
        }
    }

    //a short message at the bottom (the same banner as the save result): success or failure
    private fun showTourMessage(messageRes: Int, success: Boolean) {
        val banner = resultBanner ?: return
        ivResultIcon?.setImageResource(if (success) R.drawable.ic_banner_success else R.drawable.ic_banner_fail)
        tvResultText?.setText(messageRes)
        resultHandler.removeCallbacks(hideResultRunnable)
        banner.visibility = View.VISIBLE
        banner.alpha = 0f
        banner.translationY = 80 * resources.displayMetrics.density
        banner.animate().alpha(1f).translationY(0f).setDuration(220).start()
        resultHandler.postDelayed(hideResultRunnable, RESULT_BANNER_MILLIS)
    }


    private fun initViews(view: View) {
        rcShowCows=view.findViewById(R.id.rcShowCows)
        initGrid(view)
        fbRefreshCows=view.findViewById(R.id.fbRefreshCows)
        tvCowsCount=view.findViewById(R.id.tvCowsCount)
        tvEmptyList=view.findViewById(R.id.tvEmptyList)
        //the tour pill opens the tour window
        llTourPill = view.findViewById(R.id.llTourPill)
        ivTourPill = view.findViewById(R.id.ivTourPill)
        tvTourPill = view.findViewById(R.id.tvTourPill)
        llTourPill?.setOnClickListener { showTourDialog() }
        loadingOverlay = view.findViewById(R.id.loadingOverlay)
        ivLoadingSpinner = view.findViewById(R.id.ivLoadingSpinner)
        resultBanner = view.findViewById(R.id.resultBanner)
        ivResultIcon = view.findViewById(R.id.ivResultIcon)
        tvResultText = view.findViewById(R.id.tvResultText)
        resultBanner?.setOnClickListener { hideResult() }
        chipSearch=view.findViewById(R.id.chipSearch)
        //tapping the search chip cancels the voice search and shows the list of the selected filter again
        chipSearch?.setOnClickListener { clearSearch() }
        view.findViewById<View>(R.id.ivVoiceSearch).setOnClickListener { startVoiceSearch() }
        //the small "?" next to the microphone opens the guide of the voice search
        view.findViewById<View>(R.id.btnSearchGuide).setOnClickListener { showSearchGuide() }
        //the small floating plus: it opens two small choices that add to the herd, a calving (the mother is chosen first, or is "unknown") and an
        //added animal (a bought one); they close by themselves when the list is scrolled or one of them is chosen
        val addMenu = view.findViewById<View>(R.id.llAddMenu)
        val fabAdd = view.findViewById<View>(R.id.fabAdd)
        //a dark veil over the list while the choices are open, so they stand out from the cards; a tap on it closes them
        val addScrim = view.findViewById<View>(R.id.vAddScrim)
        val closeAddMenu = {
            addMenu.visibility = View.GONE
            addScrim.visibility = View.GONE
            fabAdd.animate().rotation(0f).setDuration(150).start()
        }
        fabAdd.setOnClickListener {
            if (addMenu.visibility == View.VISIBLE) {
                closeAddMenu()
            } else {
                addMenu.visibility = View.VISIBLE
                addScrim.visibility = View.VISIBLE
                //the plus turns into a cross while the choices are open
                fabAdd.animate().rotation(45f).setDuration(150).start()
            }
        }
        addScrim.setOnClickListener { closeAddMenu() }
        val openCalving = {
            closeAddMenu()
            CalvingDialogFragment.newInstance().show(requireActivity().supportFragmentManager, "CalvingDialogFragment")
        }
        val openAddAnimal = {
            closeAddMenu()
            AddAnimalDialogFragment.newInstance().show(requireActivity().supportFragmentManager, "AddAnimalDialogFragment")
        }
        view.findViewById<View>(R.id.rowAddCalving).setOnClickListener { openCalving() }
        view.findViewById<View>(R.id.fabCalving).setOnClickListener { openCalving() }
        view.findViewById<View>(R.id.rowAddAnimal).setOnClickListener { openAddAnimal() }
        view.findViewById<View>(R.id.fabAddAnimal).setOnClickListener { openAddAnimal() }
        view.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.rcShowCows).addOnScrollListener(
            object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: androidx.recyclerview.widget.RecyclerView, dx: Int, dy: Int) {
                    if ((dx != 0 || dy != 0) && addMenu.visibility == View.VISIBLE) closeAddMenu()
                }
            }
        )
        //each chip selects its filter; tapping the selected chip again goes back to showing all the cows
        filterChips = mapOf(
            CowFilter.ALL to view.findViewById<TextView>(R.id.chipFilterAll),
            CowFilter.CALVES to view.findViewById<TextView>(R.id.chipFilterCalves),
            CowFilter.BULLS to view.findViewById<TextView>(R.id.chipFilterBulls),
            CowFilter.PREGNANT to view.findViewById<TextView>(R.id.chipFilterPregnant),
            CowFilter.NURSING to view.findViewById<TextView>(R.id.chipFilterNursing)
        )
        filterChips.forEach { (filter, chip) ->
            chip.setOnClickListener {
                selectFilter(if (currentFilter == filter && searchQueries.isEmpty()) CowFilter.ALL else filter)
            }
        }
        //the filters are one bar of equal segments (nothing scrolls), so there is no need to scroll to the first one
        updateFilterChips()
        fbRefreshCows?.setOnClickListener {
            myCowsAdapter=null
            getCowDetails()
        }
    }

    /**
     * get details of all cows
     */
    fun getCowDetails(){
        myViewModelSupbase?.dbGetCowsDetails()
        //the state of the tour (an open tour and its progress) is loaded together with the cows
        myViewModelSupbase?.tours?.dbLoadTourState()
    }

//    private fun getCowDetails1() {
//
//        myViewModelSupbase?.getCowsDetails(object :
//            CowRepositoryCBselect {
//
//
//            override fun onRequestResult(cowsDto: ArrayList<CowDto>?) {
//
//                val cowsDetails =ArrayList<CowDetails>()
//
//                val iterator = cowsDto?.iterator()
//
//                while (iterator?.hasNext() == true) {
//                    val item = iterator.next()
//                    val cow =CowDetails(
//                        number=item.number, number_mom=item.number_mom
//                        , gender=item.gender, image_url=item.image_url, user_id=item.user_id, comment = item.comment, latitude = item.latitude, longitude = item.longitude
//                    )
//                    cowsDetails.add(cow)
//                }
//                showCowsDetails(cowsDetails)
//            }
//        })
//    }


    //true when the cow was seen today (same day, month and year as now)
    private fun isSeenToday(cow: Cow): Boolean {
        val seen = cow.last_seen_at ?: return false
        val seenDate = Calendar.getInstance().apply { timeInMillis = seen }
        val today = Calendar.getInstance()
        return seenDate.get(Calendar.YEAR) == today.get(Calendar.YEAR)
                && seenDate.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
    }

    //change the filter, show it on the chips and refresh the list; choosing a filter also cancels a voice search
    private fun selectFilter(filter: CowFilter) {
        currentFilter = filter
        searchQueries = emptyList()
        //a new filter works out again who is hidden
        hideSeenIds = null
        //the row positions change with the filter, so the last edited row is no longer valid
        lastPosition = null
        updateFilterChips()
        applyFilter()
    }

    //only the chip of the current filter is selected (dark), the others are sand colored;
    //during a voice search none of them is selected and the search chip shows the searched number
    private fun updateFilterChips() {
        filterChips.forEach { (filter, chip) -> chip.isSelected = searchQueries.isEmpty() && filter == currentFilter }
        chipSearch?.let { chip ->
            val queries = searchQueries
            chip.visibility = if (queries.isNotEmpty()) View.VISIBLE else View.GONE
            //the search chip is always shown selected (dark) while it is visible
            chip.isSelected = true
            if (queries.isNotEmpty()) chip.text = getString(R.string.search_number_chip, queries.joinToString(", ") { it.label() })
        }
    }

    /**
     * show the cows that match the voice search (when there is one) or the current filter, with the counter
     * and the empty message. the cow types are the items of the cow_type array: the first one is the calf,
     * the last one is the bull
     */
    private fun applyFilter() {
        //the cow type is saved as Hebrew text whatever the language of the app is, so it is compared by its position
        //"calves" are the young animals: a calf, a breeding calf and a heifer; "bulls" are the grown males: a bull and a steer
        val isCalf = { cow: Cow -> CowLabels.typeIndex(cow.cowType).let { it == CowLabels.TYPE_CALF || it == CowLabels.TYPE_BREEDING_CALF || it == CowLabels.TYPE_HEIFER } }
        val isBull = { cow: Cow -> CowLabels.typeIndex(cow.cowType).let { it == CowLabels.TYPE_BULL || it == CowLabels.TYPE_STEER } }
        val queries = searchQueries
        val filtered = if (queries.isNotEmpty()) {
            //every cow that matches one of the asked cows is shown, in the order they were said: the number must be
            //the same, and when a year was said also the last two digits of the year of birth (two cows with the
            //same number both appear)
            val matches = LinkedHashSet<Cow>()
            for (query in queries) {
                allCows.filter { cow -> cow.number == query.number && (query.year == null || birthYearTwoDigits(cow) == query.year) }
                    .forEach { matches.add(it) }
            }
            matches.toList()
        } else when (currentFilter) {
            CowFilter.ALL -> allCows
            //the cows that need attention (see CowIssues: the same rules as the tour summary)
            CowFilter.ATTENTION -> allCows.filter { CowIssues.needsAttention(it) }
            CowFilter.CALVES -> allCows.filter { isCalf(it) }
            CowFilter.CALVES_NOT_SEEN_TODAY -> allCows.filter { isCalf(it) && !isSeenToday(it) }
            CowFilter.BULLS -> allCows.filter { isBull(it) }
            //the cows with a health problem (a corpse is not shown)
            CowFilter.HEALTH -> allCows.filter { it.hasHealthProblem() && !it.isCorpse }
            //the pregnant cows: an open pregnancy event (a corpse is not shown)
            CowFilter.PREGNANT -> allCows.filter { PregnancyEvents.isPregnant(it) && it is Mom && !it.isCorpse }
            //the nursing mothers: she calved and a living calf of hers is not weaned yet (the mark is worked out for the whole list when it is loaded)
            CowFilter.NURSING -> allCows.filter { it.isNursing }
        }
        showCowsDetails(ArrayList(filtered))
        //the same cows as tiles in the grid (the grid is only drawn while it is chosen, but it is kept current). with "hide the animals that were seen" the
        //animals that were seen (and the dead ones) when the list was last worked out are left out; one that is marked now stays until then, so the tiles do
        //not move under the finger (see hideSeenIds)
        if (hideSeen && hideSeenIds == null && allCows.isNotEmpty()) {
            hideSeenIds = allCows.filter { it.isCorpse || isSeenToday(it) }.mapNotNull { it.id }.toSet()
        }
        val hiddenIds = if (hideSeen) hideSeenIds.orEmpty() else emptySet()
        val tiles = filtered.filter { it.id !in hiddenIds }.mapNotNull { com.israel.cowboyfriend.adapter.CowTileAdapter.Tile.of(it) }
        tileAdapter?.submitList(tiles)
        //the key stays on the screen all the time in the grid: when it came and went, the tiles below it jumped by a line, and a tap landed on another animal
        tvGridLegend?.visibility = if (gridMode) View.VISIBLE else View.GONE

        //the counter is the same in the grid and in the cards (it showed "7/9" in the grid and "10 of 14" in the cards for the same filter): "seen 12 of 40", for
        //the animals of the filter or the search (dead animals are not counted)
        val alive = filtered.filter { !it.isCorpse }
        tvCowsCount?.text = getString(R.string.cows_count_seen, alive.count { CowIssues.isSeenToday(it) }, alive.size)
        //nothing matches: a message instead of an empty screen
        //(in the grid with the seen ones hidden, an empty grid means that all of them were seen)
        val allHidden = gridMode && hideSeen && tiles.isEmpty() && filtered.isNotEmpty()
        tvEmptyList?.setText(
            when {
                allHidden -> R.string.grid_all_seen
                queries.isNotEmpty() -> R.string.no_cow_with_number
                else -> R.string.no_cows_match_filter
            }
        )
        tvEmptyList?.visibility = if (filtered.isEmpty() || allHidden) View.VISIBLE else View.GONE
    }

    // ----- the voice marking (the grid) -----

    /**
     * in the grid, the animals that were said with the voice ("12 26 פסיק 7 24 סוף") are shown in a window, one row for each, before anything is marked: the ones
     * that will be marked as seen, the ones that were already seen, a dead one, a number that no animal has, and a number that several animals have without a
     * year said (it is not guessed which one). "mark" marks the first kind (a quick mark, like a tap on the tile) and "show only them" is the voice search of
     * the cards. it is a confirmed action in a window, so it works also while the grid is locked (the lock is against touches by mistake)
     */
    private fun showVoiceMarkDialog(queries: List<CowQuery>) {
        val ctx = context ?: return
        val content = LayoutInflater.from(ctx).inflate(R.layout.dialog_voice_mark, null, false)
        val list = content.findViewById<LinearLayout>(R.id.llVoiceMarkRows)
        val plan = com.israel.cowboyfriend.global.VoiceMarkPlan.of(queries, allCows)

        //one row for each spoken animal: an icon and a few words of what happens to it
        for (row in plan.rows) {
            val (iconRes, tintRes, noteRes) = when (row.kind) {
                com.israel.cowboyfriend.global.VoiceMarkPlan.Kind.WILL_MARK -> Triple(R.drawable.ic_chip_check, R.color.ww_turquoise_dark, R.string.voice_mark_will)
                com.israel.cowboyfriend.global.VoiceMarkPlan.Kind.ALREADY_SEEN -> Triple(R.drawable.ic_chip_eye, R.color.ww_saddle_dark, R.string.voice_mark_already)
                com.israel.cowboyfriend.global.VoiceMarkPlan.Kind.DEAD -> Triple(R.drawable.ic_chip_skull, R.color.ww_saddle_dark, R.string.voice_mark_dead)
                com.israel.cowboyfriend.global.VoiceMarkPlan.Kind.MISSING -> Triple(R.drawable.ic_chip_warning, R.color.ww_rust_dark, R.string.voice_mark_missing)
                com.israel.cowboyfriend.global.VoiceMarkPlan.Kind.AMBIGUOUS -> Triple(R.drawable.ic_chip_warning, R.color.ww_rust_dark, R.string.voice_mark_ambiguous)
            }
            val view = LayoutInflater.from(ctx).inflate(R.layout.item_voice_mark_row, list, false)
            view.findViewById<ImageView>(R.id.ivVoiceMarkIcon).apply {
                setImageResource(iconRes)
                imageTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(ctx, tintRes))
            }
            view.findViewById<TextView>(R.id.tvVoiceMarkName).text = row.name
            view.findViewById<TextView>(R.id.tvVoiceMarkNote).setText(noteRes)
            list.addView(view)
        }
        //many rows: the list scrolls inside the window (the buttons stay in view)
        if (list.childCount > 6) {
            content.findViewById<View>(R.id.svVoiceMark).layoutParams.height = (300 * resources.displayMetrics.density).toInt()
        }

        val dialog = newAppDialog(ctx, content, 0.92f, null)
        val yes = content.findViewById<TextView>(R.id.btnVoiceMarkYes)
        //the marking itself: the same for the button "mark" and for a spoken "yes"
        val markThem = {
            dialog.dismiss()
            plan.toMark.forEach { myViewModelSupbase?.dbQuickMarkSeen(it) }
            //the progress of an open tour changed
            myViewModelSupbase?.tours?.dbLoadTourState()
            Toast.makeText(ctx, getString(R.string.voice_mark_done, plan.toMark.size), Toast.LENGTH_SHORT).show()
            if (!gridLocked) restartAutoLock()
        }
        if (plan.toMark.isEmpty()) {
            yes.visibility = View.GONE
        } else {
            yes.text = getString(R.string.voice_mark_yes, plan.toMark.size)
            yes.setOnClickListener { markThem() }
        }
        content.findViewById<View>(R.id.btnVoiceMarkShow).setOnClickListener {
            dialog.dismiss()
            applySearch(queries)
        }
        content.findViewById<View>(R.id.btnVoiceMarkCancel).setOnClickListener { dialog.dismiss() }
        //whatever closes the window (a button, a touch outside, a spoken answer) stops the voice
        dialog.setOnDismissListener { stopVoiceConfirmation() }
        dialog.show()
        //the window is on the screen and, at the same time, the app reads the animals aloud and asks; a spoken yes marks them, a spoken no closes the window
        //without a change
        if (plan.toMark.isNotEmpty()) {
            startVoiceConfirmation(plan, content.findViewById(R.id.tvVoiceMarkStatus), onYes = markThem, onNo = { dialog.dismiss() })
        }
    }

    // ----- the confirmation of the voice marking by voice -----

    //the listening for the spoken yes or no, and what to do when the reading aloud ends (null when nothing waits)
    private var yesNoListener: com.israel.cowboyfriend.UI.widget.VoiceYesNoListener? = null
    private var afterVoiceMarkSpeech: (() -> Unit)? = null

    /**
     * reads the animals that will be marked aloud ("לסמן כנראו: 12 שנה 26, 7 שנה 24. לאשר?"), and when the reading ends, listens for a yes or a no. the window of
     * the marking stays on the screen all the time (its line of status says what the voice does), and its buttons work too. when the answer is not understood
     * after a few tries, the line says so and the buttons are what is left. nothing is done without the answer: it is only a "yes" that marks
     */
    private fun startVoiceConfirmation(plan: com.israel.cowboyfriend.global.VoiceMarkPlan, status: TextView, onYes: () -> Unit, onNo: () -> Unit) {
        val ctx = context ?: return
        //without the microphone or a recognizer there is no voice confirmation: the window is used with its buttons
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) return
        stopVoiceConfirmation()
        val listener = com.israel.cowboyfriend.UI.widget.VoiceYesNoListener(
            ctx,
            onAnswer = { yes -> if (yes) onYes() else onNo() },
            onGiveUp = { status.setText(R.string.voice_mark_status_unclear) }
        )
        yesNoListener = listener
        status.visibility = View.VISIBLE
        val listen = {
            status.setText(R.string.voice_mark_status_listening)
            listener.start()
        }
        val tts = textToSpeech
        if (ttsReady && tts != null) {
            status.setText(R.string.voice_mark_status_speaking)
            //the microphone starts when the reading ends, so it does not hear the voice of the app
            afterVoiceMarkSpeech = listen
            val yearWord = getString(R.string.voice_mark_say_year)
            val named = plan.rows.filter { it.kind == com.israel.cowboyfriend.global.VoiceMarkPlan.Kind.WILL_MARK }
                .joinToString(", ") { it.name.replace("’", "$yearWord ") }
            val skipped = plan.rows.size - plan.toMark.size
            val skippedText = if (skipped > 0) " " + getString(R.string.voice_mark_say_skipped, skipped) + "." else ""
            val text = getString(R.string.voice_mark_say_intro) + ": " + named + "." + skippedText + " " + getString(R.string.voice_mark_say_ask)
            val params = Bundle().apply { putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, VOICE_MARK_UTTERANCE) }
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, VOICE_MARK_UTTERANCE)
        } else {
            listen()
        }
    }

    //the reading aloud ended (it runs on another thread): when it was the question of the voice marking, the listening starts
    private fun voiceMarkSpeechEnded(utteranceId: String?) {
        if (utteranceId != VOICE_MARK_UTTERANCE) return
        activity?.runOnUiThread {
            val next = afterVoiceMarkSpeech
            afterVoiceMarkSpeech = null
            next?.invoke()
        }
    }

    //the window closed (or the screen is left): the reading aloud and the listening stop
    private fun stopVoiceConfirmation() {
        afterVoiceMarkSpeech = null
        yesNoListener?.stop()
        yesNoListener = null
        textToSpeech?.stop()
    }

    // ----- hide the animals that were seen (the grid) -----

    //true while the grid leaves out the animals that were seen today and the dead ones (a choice that is kept)
    private var hideSeen = false
    //the animals that were left out when the grid was last worked out (null = to be worked out at the next drawing). one that is marked after that stays in
    //the grid with its check until the next time (the filter is changed, the lock closes, the button is tapped), so the tiles do not jump under the finger
    private var hideSeenIds: Set<Int>? = null
    private var btnHideSeen: ImageView? = null

    private fun toggleHideSeen() {
        val ctx = context ?: return
        hideSeen = !hideSeen
        com.israel.cowboyfriend.global.AppSettings.setGridHideSeen(ctx, hideSeen)
        hideSeenIds = null
        showHideSeenButton()
        applyFilter()
    }

    //the button: sand when everybody is shown, turquoise while the seen ones are hidden
    private fun showHideSeenButton() {
        val button = btnHideSeen ?: return
        val ctx = button.context
        button.setBackgroundResource(if (hideSeen) R.drawable.shape_ww_chip_ok_bg else R.drawable.shape_ww_chip_bg)
        button.imageTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(ctx, if (hideSeen) R.color.ww_turquoise_dark else R.color.ww_saddle_dark))
        button.contentDescription = getString(if (hideSeen) R.string.grid_show_all else R.string.grid_hide_seen)
    }

    /**
     * voice search: opens the listening dialog at once (no spoken introduction).
     * needs the microphone permission and a speech recognizer
     */
    private fun startVoiceSearch() {
        val ctx = context ?: return
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            Toast.makeText(ctx, R.string.voice_error, Toast.LENGTH_SHORT).show()
            return
        }
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        //no spoken introduction: the dialog already shows what to say, so it opens and listens at once
        showVoiceSearchDialog()
    }

    //the in-app voice dialog: only a number is accepted, noise and other words are ignored by the dialog
    private fun showVoiceSearchDialog() {
        val ctx = context ?: return
        VoiceInputDialog(
            context = ctx,
            prompt = getString(R.string.voice_prompt_search_cow),
            //dictation: the dialog keeps listening, pauses are allowed, and it closes only when the last word of a sentence
            //is "end" / "סוף" (the Hebrew recognizer may write "end" in Hebrew letters, so "אנד" counts too)
            freeText = true,
            biasStrings = (0..9).map { it.toString() },
            resolve = { it.trim().takeIf { text -> text.isNotEmpty() } },
            endWords = listOf("סוף", "end", "אנד"),
            onResult = { text ->
                //the whole sentence (without the end word) becomes the list of asked cows
                val queries = VoiceNumbers.parseCowQueries(text)
                if (queries.isEmpty()) {
                    Toast.makeText(ctx, R.string.voice_search_not_understood, Toast.LENGTH_SHORT).show()
                } else if (gridMode) {
                    //in the grid the spoken animals can be marked as seen (after the user confirms), or shown as a search
                    showVoiceMarkDialog(queries)
                } else {
                    applySearch(queries)
                }
            },
            onFailed = { Toast.makeText(ctx, R.string.voice_search_not_understood, Toast.LENGTH_SHORT).show() }
        ).show()
    }

    //the last two digits of the year of birth of the cow (created_at), or null when the birth date is not known
    private fun birthYearTwoDigits(cow: Cow): Int? {
        val created = cow.created_at ?: return null
        val calendar = Calendar.getInstance().apply { timeInMillis = created }
        return calendar.get(Calendar.YEAR) % 100
    }

    //show only the asked cows
    private fun applySearch(queries: List<CowQuery>) {
        searchQueries = queries
        lastPosition = null
        updateFilterChips()
        applyFilter()
    }

    /**
     * fixed loading overlay (does not scroll with the list); the horseshoe is an animated vector, so it keeps
     * spinning even while the save blocks the main thread
     */
    private fun showLoading() {
        loadingOverlay?.apply {
            alpha = 0f
            visibility = View.VISIBLE
            animate().alpha(1f).setDuration(150).start()
        }
        (ivLoadingSpinner?.drawable as? android.graphics.drawable.Animatable)?.start()
    }

    private fun hideLoading() {
        (ivLoadingSpinner?.drawable as? android.graphics.drawable.Animatable)?.stop()
        loadingOverlay?.visibility = View.GONE
    }

    /**
     * fixed result message at the bottom of the screen: slides in and hides itself after a few seconds, or when tapped
     */
    private fun showResult(success: Boolean) {
        val banner = resultBanner ?: return
        ivResultIcon?.setImageResource(if (success) R.drawable.ic_banner_success else R.drawable.ic_banner_fail)
        tvResultText?.setText(if (success) R.string.cow_saved else R.string.cow_save_failed)
        resultHandler.removeCallbacks(hideResultRunnable)
        banner.visibility = View.VISIBLE
        banner.alpha = 0f
        banner.translationY = 80 * resources.displayMetrics.density
        banner.animate().alpha(1f).translationY(0f).setDuration(220).start()
        resultHandler.postDelayed(hideResultRunnable, RESULT_BANNER_MILLIS)
    }

    private fun hideResult() {
        resultHandler.removeCallbacks(hideResultRunnable)
        val banner = resultBanner ?: return
        banner.animate().alpha(0f).translationY(80 * resources.displayMetrics.density).setDuration(200)
            .withEndAction { banner.visibility = View.GONE }.start()
    }

    /**
     * saves the edited cow: the edit window closes, the loading overlay shows, and when the database answers the loading
     * stops and the success / failure message is shown. on failure the list is loaded again from the database, because
     * the cow in memory already holds the edited values
     */
    private fun saveEditedCow(cow: Cow, position: Int) {
        lastPosition = position
        showLoading()
        //a short delay so the overlay is drawn before the save blocks the main thread
        Handler(Looper.getMainLooper()).postDelayed({
            myViewModelSupbase?.dbUpdateCowDetails(cow, ALL_FIELDS_TYPE, object : CowRepositoryCB {
                override fun onRequestResult(result: Int) {
                    if (!isAdded) return
                    hideLoading()
                    showResult(result == 1)
                    if (result != 1) getCowDetails()
                    //the cow was changed: the progress of an open tour changed too
                    else myViewModelSupbase?.tours?.dbLoadTourState()
                }
            })
        }, 500)
    }

    //creates the window of a dialog in the style of the app: transparent background, dimmed screen, the width in percent
    private fun newAppDialog(ctx: Context, content: View, widthPercent: Float, heightPercent: Float?): android.app.Dialog {
        return android.app.Dialog(ctx).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            setContentView(content)
            window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            //the width is a part of the screen but never wider than the limit (so a wide landscape screen keeps a normal window)
            //the edit window (it has a height) has two columns in landscape, so it may be wider
            DialogSizing.apply(this, widthPercent, heightPercent, if (heightPercent != null) 760 else 560)
            //the keyboard pushes the window up instead of covering the field
            window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            window?.setDimAmount(0.55f)
        }
    }

    /**
     * the comment window of a cow, VIEW only: shows the comment and reads it aloud (Hebrew) when it opens;
     * the speaker badge reads it again. closing the window stops the reading. the comment is edited in the edit window
     */
    private fun showCommentViewDialog(cow: Cow) {
        val ctx = context ?: return
        val comment = cow.comment?.trim()
        if (comment.isNullOrEmpty()) return

        val content = LayoutInflater.from(ctx).inflate(R.layout.dialog_comment, null, false)
        content.findViewById<TextView>(R.id.tvCommentTitle).text =
            getString(R.string.comment_title) + " " + getString(R.string.card_cow_number, com.israel.cowboyfriend.global.CowLabels.cowIdLabel(cow))
        content.findViewById<TextView>(R.id.tvCommentText).text = comment
        //in landscape the screen is short: the comment plate gets a limited height and scrolls, the close button stays visible
        if (DialogSizing.isLandscape(ctx)) {
            content.findViewById<View>(R.id.svComment).layoutParams.height = (ctx.resources.displayMetrics.heightPixels * 0.4f).toInt()
        }

        val dialog = newAppDialog(ctx, content, 0.92f, null)
        //the reading must stop whenever the window goes away
        dialog.setOnDismissListener { textToSpeech?.stop() }
        content.findViewById<View>(R.id.btnCommentClose).setOnClickListener { dialog.dismiss() }

        //a separate utterance id so the reading does not start the voice search dialog
        val read = {
            if (ttsReady) {
                val params = Bundle()
                params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "read_comment")
                textToSpeech?.speak(comment, TextToSpeech.QUEUE_FLUSH, params, "read_comment")
            }
        }
        content.findViewById<View>(R.id.ivCommentSpeak).setOnClickListener { read() }
        dialog.show()
        read()
    }

    // ----- the grid of the quick mark -----

    //the grid and the button that switches to it: the last choice is kept on the phone
    private fun initGrid(view: View) {
        val ctx = context ?: return
        rcGrid = view.findViewById(R.id.rcGrid)
        btnViewMode = view.findViewById(R.id.btnViewMode)
        tvGridLegend = view.findViewById(R.id.tvGridLegend)
        val adapter = com.israel.cowboyfriend.adapter.CowTileAdapter(
            onTap = { id -> quickMark(id) },
            onLongTap = { id -> allCows.firstOrNull { it.id == id }?.let { openCowDetails(it) } }
        )
        tileAdapter = adapter
        rcGrid?.layoutManager = androidx.recyclerview.widget.GridLayoutManager(ctx, resources.getInteger(R.integer.cow_grid_columns))
        rcGrid?.adapter = adapter
        //the tiles change by a diff: no blink when only a tile changes
        rcGrid?.itemAnimator = null
        gridMode = com.israel.cowboyfriend.global.AppSettings.cowListGrid(ctx)
        btnViewMode?.setOnClickListener {
            gridMode = !gridMode
            com.israel.cowboyfriend.global.AppSettings.setCowListGrid(ctx, gridMode)
            applyViewMode()
            applyFilter()
        }
        //hide the animals that were seen: the last choice is kept
        hideSeen = com.israel.cowboyfriend.global.AppSettings.gridHideSeen(ctx)
        btnHideSeen = view.findViewById(R.id.btnHideSeen)
        btnHideSeen?.setOnClickListener { toggleHideSeen() }
        showHideSeenButton()
        //the lock of the grid: it opens locked; a tap on the lock opens it for marking, and it locks again by itself (see restartAutoLock)
        btnGridLock = view.findViewById(R.id.btnGridLock)
        btnGridLock?.setOnClickListener { if (gridLocked) unlockGrid() else lockGrid() }
        //every touch on the grid (a tap, a scroll, a long tap) keeps it open for a while longer; the touch is not taken, it goes on to the tile
        rcGrid?.addOnItemTouchListener(object : androidx.recyclerview.widget.RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: androidx.recyclerview.widget.RecyclerView, e: android.view.MotionEvent): Boolean {
                if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN && !gridLocked) restartAutoLock()
                return false
            }
        })
        applyViewMode()
    }

    // ----- the lock of the grid -----

    //true while the grid does not take taps on the tiles (it opens locked: a touch by mistake, in a pocket or when the screen wakes, must not mark an animal)
    private var gridLocked = true
    private var btnGridLock: ImageView? = null
    //locks the grid after the time without touches that is chosen in the settings
    private val autoLockRunnable = Runnable { lockGrid() }

    private fun unlockGrid() {
        gridLocked = false
        showGridLock()
        restartAutoLock()
    }

    private fun lockGrid() {
        gridLocked = true
        resultHandler.removeCallbacks(autoLockRunnable)
        //a choice that is open next to a tile closes with the lock
        withMomPopup?.dismiss()
        showGridLock()
        //with the seen ones hidden, the animals that were marked while it was open leave the grid now (nobody is touching it)
        if (hideSeen && gridMode && hideSeenIds != null) {
            hideSeenIds = null
            if (allCows.isNotEmpty() && view != null) applyFilter()
        }
    }

    //the time without touches starts again (the time is read from the settings each time, so a change there is used at once)
    private fun restartAutoLock() {
        val ctx = context ?: return
        resultHandler.removeCallbacks(autoLockRunnable)
        resultHandler.postDelayed(autoLockRunnable, com.israel.cowboyfriend.global.AppSettings.gridLockMillis(ctx))
    }

    //the button of the lock: a closed lock (sand) while it is locked, an open lock (turquoise) while the grid takes taps
    private fun showGridLock() {
        val button = btnGridLock ?: return
        val ctx = button.context
        button.setImageResource(if (gridLocked) R.drawable.ic_lock_closed else R.drawable.ic_lock_open)
        button.setBackgroundResource(if (gridLocked) R.drawable.shape_ww_chip_bg else R.drawable.shape_ww_chip_ok_bg)
        button.imageTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(ctx, if (gridLocked) R.color.ww_saddle_dark else R.color.ww_turquoise_dark))
        button.contentDescription = getString(if (gridLocked) R.string.grid_unlock else R.string.grid_lock)
    }

    //a tap on a tile while the grid is locked: nothing is marked; the lock shakes a little and a short note says why
    private fun showGridLockedNote() {
        val button = btnGridLock
        if (button != null) {
            val distance = 6 * resources.displayMetrics.density
            android.animation.ObjectAnimator.ofFloat(button, View.TRANSLATION_X, 0f, -distance, distance, -distance * 0.6f, distance * 0.6f, 0f).setDuration(350).start()
        }
        rcGrid?.performHapticFeedback(android.view.HapticFeedbackConstants.REJECT)
        context?.let { Toast.makeText(it, R.string.grid_locked_hint, Toast.LENGTH_SHORT).show() }
    }

    //the screen is left (another tab, the app in the background, the screen off): the grid locks, so it opens locked again
    override fun onPause() {
        stopVoiceConfirmation()
        lockGrid()
        super.onPause()
    }

    //shows the grid or the cards, and the icon of the button shows what a tap switches to
    private fun applyViewMode() {
        rcShowCows?.visibility = if (gridMode) View.GONE else View.VISIBLE
        rcGrid?.visibility = if (gridMode) View.VISIBLE else View.GONE
        btnViewMode?.setImageResource(if (gridMode) R.drawable.ic_view_list else R.drawable.ic_view_grid)
        //the lock is only for the grid; leaving the grid locks it, so it is locked when the user comes back to it
        btnGridLock?.visibility = if (gridMode) View.VISIBLE else View.GONE
        if (!gridMode) lockGrid() else showGridLock()
        //coming to the grid works out again who is hidden
        if (gridMode) hideSeenIds = null
        //the plate of the changes that are being sent shows in the cards and not in the grid (see showSyncStatus)
        lastSyncStatus?.let { showSyncStatus(it) }
    }

    /**
     * a tap on a tile: the animal was seen now. it is saved on the phone at once (and sent when there is a network, like every change), so the tap is not
     * slowed down. an animal that was already seen today is not changed by a tap (so a second tap by mistake does nothing): it is taken back from its
     * window (a long tap), in the edit window. a dead animal is not marked
     */
    private fun quickMark(id: Int) {
        //the grid is locked: nothing is marked (a long tap, which opens the window of the animal, is not affected)
        if (gridLocked) {
            showGridLockedNote()
            return
        }
        restartAutoLock()
        val cow = allCows.firstOrNull { it.id == id } ?: return
        if (cow.isCorpse) return
        //an animal that was already seen today is not changed, but a tap on a calf still opens the small choice "with mom / without mom"
        if (isSeenToday(cow)) {
            showWithMomPopup(cow)
            return
        }
        rcGrid?.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
        lastPosition = allCows.indexOf(cow).takeIf { it >= 0 } ?: lastPosition
        myViewModelSupbase?.dbQuickMarkSeen(cow, object : CowRepositoryCB {
            override fun onRequestResult(result: Int) {
                //the progress of an open tour changed
                if (isAdded && result == 1) myViewModelSupbase?.tours?.dbLoadTourState()
            }
        })
        //a quick mark does not guess "with mom" (the calf is saved as without): the small choice next to the tile lets the user say that it was with its mother
        showWithMomPopup(cow)
    }

    //the small choice "with mom / without mom" that is open next to a tile
    private var withMomPopup: android.widget.PopupWindow? = null
    //the mothers that were marked as seen by a "with mom" given from the choice, by the id of the calf: when the user takes "with mom" back, her mark goes too
    //(a mother that was marked by the user herself is not touched)
    private val momMarkedByChoice = HashMap<Int, Int>()

    //the view of the tile of an animal in the grid (null when it is not on the screen)
    private fun tileViewOf(cowId: Int?): View? {
        val index = tileAdapter?.currentList?.indexOfFirst { it.id == cowId } ?: return null
        if (index < 0) return null
        return rcGrid?.findViewHolderForAdapterPosition(index)?.itemView
    }

    /**
     * a small choice next to the tile of a calf that was tapped, in the look of the choices of the plus: "with mom · 13 ’26" (the number and the year of birth of
     * its mother) and "without mom", each a label with a round button; the state now is clear and the other is faded. it is not a veil over the screen: a tap
     * anywhere else closes it (and does not mark anything), and the calf stays as it is. nothing for the other animals
     */
    private fun showWithMomPopup(cow: Cow) {
        if (cow !is Calf) return
        val ctx = context ?: return
        val anchor = tileViewOf(cow.id) ?: return
        withMomPopup?.dismiss()
        val content = LayoutInflater.from(ctx).inflate(R.layout.popup_with_mom, null)
        val mom = myViewModelSupbase?.let { com.israel.cowboyfriend.viewmodel.MotherNames.momOf(cow, it.cowsDetails.orEmpty()) }
        val withMom = cow.with_mom != null && cow.with_mom == cow.last_seen_at
        val rowWith = content.findViewById<View>(R.id.rowWithMom)
        val rowWithout = content.findViewById<View>(R.id.rowNoMom)
        //the mother is named with the year of birth, as everywhere; a calf whose mother is not known has only "with mom"
        val withLabel = content.findViewById<TextView>(R.id.tvWithMomLabel)
        val labelColor = ContextCompat.getColor(ctx, if (withMom) R.color.ww_brass_light else R.color.ww_saddle_dark)
        withLabel.text = if (mom != null) {
            //the year of birth smaller, in the color of the label, like the mothers are written everywhere
            CowLabels.styleMomYear(getString(R.string.with_mom_choice, CowLabels.cowIdLabel(mom)), labelColor)
        } else getString(R.string.status_with_mom)
        //the row of the state now is dark with a colored button; the other one is sand. nothing is see-through, so the tiles under the choice do not mix with it
        styleChoiceRow(withLabel, content.findViewById(R.id.fabWithMom), withMom, R.color.ww_turquoise)
        styleChoiceRow(content.findViewById(R.id.tvNoMomLabel), content.findViewById(R.id.fabNoMom), !withMom, R.color.ww_rust)
        val popup = android.widget.PopupWindow(content, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true)
        popup.isOutsideTouchable = true
        popup.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
        //no shadow of its own: it drew a square edge around the rows (the round buttons have their own)
        popup.elevation = 0f
        rowWith.setOnClickListener { popup.dismiss(); setWithMom(cow.id, true) }
        rowWithout.setOnClickListener { popup.dismiss(); setWithMom(cow.id, false) }
        withMomPopup = popup

        //under the tile, centered on it (above it when there is no room below), and inside the screen
        val density = resources.displayMetrics.density
        val screen = resources.displayMetrics
        val margin = (16 * density).toInt()
        val gap = (4 * density).toInt()
        val location = IntArray(2)
        anchor.getLocationOnScreen(location)
        //the offsets from the left edge of the tile (a left-to-right gravity, whatever the language is) for a window of this size
        fun offsetsFor(width: Int, height: Int): Pair<Int, Int> {
            val x = (anchor.width / 2 - width / 2).coerceIn(margin - location[0], screen.widthPixels - margin - width - location[0])
            val below = location[1] + anchor.height + gap + height < screen.heightPixels - (96 * density).toInt()
            return x to (if (below) gap else -(anchor.height + height + gap))
        }
        content.measure(
            View.MeasureSpec.makeMeasureSpec(screen.widthPixels, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(screen.heightPixels, View.MeasureSpec.AT_MOST)
        )
        val first = offsetsFor(content.measuredWidth, content.measuredHeight)
        popup.showAsDropDown(anchor, first.first, first.second, android.view.Gravity.TOP or android.view.Gravity.LEFT)
        //the real size is known only when the window is drawn (the round buttons are wider there than in the measure, and the window went out of the screen): the
        //place is worked out again with it
        content.post {
            if (!popup.isShowing) return@post
            val real = offsetsFor(content.width, content.height)
            if (real != first) popup.update(anchor, real.first, real.second, -1, -1)
        }
    }

    //a row of the small choice: the state now is a dark label with a colored round button, the other is a sand label with a sand button (both solid)
    private fun styleChoiceRow(label: TextView, button: com.google.android.material.floatingactionbutton.FloatingActionButton, selected: Boolean, colorRes: Int) {
        val ctx = label.context
        //the state now is marked with a check in front of its label (not only a darker row), so it is clear which one is chosen
        val checkSize = (16 * ctx.resources.displayMetrics.density).toInt()
        val check = if (selected) ContextCompat.getDrawable(ctx, R.drawable.ic_chip_check)?.mutate()?.apply { setBounds(0, 0, checkSize, checkSize) } else null
        label.compoundDrawablePadding = (6 * ctx.resources.displayMetrics.density).toInt()
        label.setCompoundDrawablesRelative(check, null, null, null)
        //the style of the label tints its icons dark: the check is the light brass of the label, so it can be seen on the dark row
        androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(
            label, android.content.res.ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.ww_brass_light))
        )
        if (selected) {
            label.setBackgroundResource(R.drawable.shape_ww_menu_label_bg)
            label.setTextColor(ContextCompat.getColor(ctx, R.color.ww_brass_light))
            button.backgroundTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(ctx, colorRes))
            button.imageTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.ww_parchment))
        } else {
            label.setBackgroundResource(R.drawable.shape_ww_chip_bg)
            label.setTextColor(ContextCompat.getColor(ctx, R.color.ww_saddle_dark))
            button.backgroundTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.ww_parchment_3))
            button.imageTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.ww_saddle_dark))
        }
    }

    /**
     * the user chose in the small choice: the calf was with its mother or not. the mother is not guessed: it is the user who says it. a calf that was with its
     * mother means that she was seen, so she is marked as seen if she was not (the view model does it); when the user takes it back, the mark that came from
     * this choice goes too
     */
    private fun setWithMom(calfId: Int?, withMom: Boolean) {
        //a choice in the small window is a touch too: the grid stays open for a while longer
        if (!gridLocked) restartAutoLock()
        val viewModel = myViewModelSupbase ?: return
        val id = calfId ?: return
        val calf = allCows.firstOrNull { it.id == id } as? Calf ?: return
        val now = calf.with_mom != null && calf.with_mom == calf.last_seen_at
        if (now == withMom) return
        if (withMom) {
            val mom = com.israel.cowboyfriend.viewmodel.MotherNames.momOf(calf, viewModel.cowsDetails.orEmpty())
            val momWasSeen = mom != null && isSeenToday(mom)
            viewModel.dbSetWithMom(calf, true)
            //her mark came from this choice
            if (mom != null && mom.id != null && !momWasSeen && isSeenToday(mom)) momMarkedByChoice[id] = mom.id!!
        } else {
            viewModel.dbSetWithMom(calf, false)
            val mom = momMarkedByChoice.remove(id)?.let { momId -> allCows.firstOrNull { it.id == momId } }
            if (mom != null && isSeenToday(mom) && mom.undoSeenToday()) viewModel.dbUpdateCowDetails(mom, LAST_SEEN_AT_TYPE)
        }
    }


    // ----- the ways between a mother and her calves -----

    //the view window of another animal of the list: the same card as in the list, with an "edit" button (a calf from the list of calvings or from the chip of its
    //mother, a mother from the chip of her calf). the chips on the card work as in the list: another animal replaces this window
    private fun openCowDetails(cow: Cow) {
        val ctx = context ?: return
        val content = LayoutInflater.from(ctx).inflate(R.layout.dialog_cow_view, null, false)
        val cardParent = content.findViewById<ViewGroup>(R.id.flCowViewCard)
        val cardView = LayoutInflater.from(ctx).inflate(R.layout.item_cow, cardParent, false)
        //the card has wide side margins for the list; in this window they are small, so the number and the year of birth have room on one line
        (cardView.layoutParams as? ViewGroup.MarginLayoutParams)?.let { it.marginStart = 0; it.marginEnd = 0; cardView.layoutParams = it }
        cardParent.addView(cardView)
        //the "edit" and "close" buttons are the last row of the card itself (the card is a vertical layout: the colored band, then the padded content)
        val cardContent = (cardView as ViewGroup).getChildAt(1) as ViewGroup
        //inflated with the card as its parent, so the margins of the row are kept
        val buttons = LayoutInflater.from(ctx).inflate(R.layout.view_cow_buttons, cardContent, false)
        cardContent.addView(buttons)
        val landscape = DialogSizing.isLandscape(ctx)
        val dialog = newAppDialog(ctx, content, if (landscape) 0.7f else 0.96f, if (landscape) 0.94f else null)
        val position = allCows.indexOf(cow)
        val viewListener = object : InterOnItemClickListener {
            override fun onItemClick(item: Cow, type: Int, position: Int, action: Int) {
                when (action) {
                    //the pencil or the card: the edit window
                    ACTION_EDIT_COW_TYPE -> {
                        dialog.dismiss()
                        showEditCowDialog(item, allCows.indexOf(item))
                    }
                    //another animal: its own view window replaces this one
                    ACTION_SHOW_CALVINGS_TYPE, ACTION_SHOW_CALF_TYPE, ACTION_SHOW_MOM_TYPE, ACTION_OPEN_CALF_TYPE -> {
                        dialog.dismiss()
                        cardListener.onItemClick(item, type, allCows.indexOf(item), action)
                    }
                    //the rest (the large picture, the comment, the history...) is the same as in the list
                    else -> cardListener.onItemClick(item, type, allCows.indexOf(item), action)
                }
            }
        }
        MyCowAdapter.MyViewHolder(cardView, ctx).bind(cow, viewListener, position)
        buttons.findViewById<View>(R.id.btnCowViewEdit).setOnClickListener {
            dialog.dismiss()
            showEditCowDialog(cow, position)
        }
        buttons.findViewById<View>(R.id.btnCowViewClose).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    //the list of the calvings of a mother (a tap on "calvings: N"); a row of a calf in it opens the calf
    private fun showCalvingsOf(cow: Cow) {
        val mother = cow as? Mom ?: return
        val activity = activity ?: return
        CalvingsListDialog(activity, mother, allCows) { calf -> openCowDetails(calf) }.show()
    }

    //the calf that a nursing mother raises: opened at once when it is only one, and the list of her calvings when there are more
    private fun showCalfOf(cow: Cow) {
        val mother = cow as? Mom ?: return
        val calves = allCows.filterIsInstance<Calf>().filter { it.momId == mother.id && !it.isCorpse && !it.isWeaned() }
        when {
            calves.size == 1 -> openCowDetails(calves[0])
            calves.size > 1 -> showCalvingsOf(mother)
            else -> Toast.makeText(context, R.string.calf_not_in_list, Toast.LENGTH_SHORT).show()
        }
    }

    //the mother of a calf: by the id of her row, or (a calf that has only her number) the one cow of that number that was born before the calf
    private fun showMomOf(cow: Cow) {
        var mom = cow.momId?.let { id -> allCows.firstOrNull { it.id == id } }
        if (mom == null && cow.number_mom != null) {
            val calfBorn = cow.created_at
            mom = allCows.filter {
                it.number == cow.number_mom && it is Mom && (calfBorn == null || it.created_at == null || it.created_at!! <= calfBorn)
            }.singleOrNull()
        }
        if (mom == null) {
            Toast.makeText(context, R.string.mom_not_in_list, Toast.LENGTH_SHORT).show()
            return
        }
        openCowDetails(mom)
    }

    /**
     * the edit window of a cow: the only place where a cow is edited. seen today (with / without the mother),
     * corpse, ear tag, cow type, a new location and the comment (typed or dictated). one save button writes
     * all the fields to the database in one request; cancel (or back / outside tap) drops the changes
     */
    private fun showEditCowDialog(cow: Cow, position: Int) {
        val ctx = context ?: return
        //the names of the cow types in the current language (the list of the spinner); the saved type is by position
        val types = resources.getStringArray(R.array.cow_type)

        val content = LayoutInflater.from(ctx).inflate(R.layout.dialog_cow_edit, null, false)
        content.findViewById<TextView>(R.id.tvEditTitle).text =
            getString(R.string.edit_cow_title) + " " + getString(R.string.card_cow_number, com.israel.cowboyfriend.global.CowLabels.cowIdLabel(cow))

        val cbSeen = content.findViewById<android.widget.CheckBox>(R.id.cbEditSeen)
        val cbWithMom = content.findViewById<android.widget.CheckBox>(R.id.cbEditWithMom)
        val llWithMom = content.findViewById<View>(R.id.llEditWithMom)
        val cbCorpse = content.findViewById<android.widget.CheckBox>(R.id.cbEditCorpse)
        val cbEarTag = content.findViewById<android.widget.CheckBox>(R.id.cbEditEarTag)
        val llEarTag = content.findViewById<View>(R.id.llEditEarTag)
        //number of calvings (first-cow and cow only): a minus / plus stepper; an unknown number counts as 0
        val llCalvings = content.findViewById<View>(R.id.llEditCalvings)
        //records a calf that was born dead (shown with the number of calvings, for a first-cow and a cow)
        val btnCalvingDead = content.findViewById<View>(R.id.btnEditCalvingDead)
        val tvCalvings = content.findViewById<TextView>(R.id.tvEditCalvings)
        //the number of calvings is a field of a mother ([Mom]); another animal shows 0 (the stepper is hidden for it)
        var calvings = (cow as? Mom)?.num_of_calvings ?: 0
        tvCalvings.text = calvings.toString()
        btnCalvingDead.setOnClickListener {
            showStillbirthDialog(cow) { count ->
                //the number of calvings went up in the table and in the cow: the stepper shows it, and saving the window
                //does not see it as a change
                calvings = count
                (cow as? Mom)?.num_of_calvings = count
                lastPosition = position
                tvCalvings.text = count.toString()
            }
        }
        content.findViewById<View>(R.id.btnEditCalvingsMinus).setOnClickListener {
            if (calvings > 0) calvings--
            tvCalvings.text = calvings.toString()
        }
        content.findViewById<View>(R.id.btnEditCalvingsPlus).setOnClickListener {
            if (calvings < MAX_CALVINGS) calvings++
            tvCalvings.text = calvings.toString()
        }
        val spType = content.findViewById<Spinner>(R.id.spEditCowType)
        val etComment = content.findViewById<android.widget.EditText>(R.id.etEditComment)
        val ivLocationStatus = content.findViewById<ImageView>(R.id.ivEditLocationStatus)
        val tvLocationStatus = content.findViewById<TextView>(R.id.tvEditLocationStatus)

        //the current values of the cow
        //"seen today" is locked once it was recorded today; but in an open tour a cow that was seen earlier today, before the
        //tour started, can be marked as seen again (it counts as seen in the tour)
        val tourStart = tourState.startedAtMillis
        val wasSeenToday = isSeenToday(cow) && (tourStart == null || (cow.last_seen_at ?: 0L) >= tourStart)
        //during an open tour, editing a cow means the cowboy is with it: it is marked as seen (in the tour) by itself when
        //the window opens, so saving the edit also records the visit. the checkbox can still be cleared before saving
        val seenByEditing = tourState.openTourId != null && !cow.isCorpse && !wasSeenToday
        cbSeen.isChecked = wasSeenToday || seenByEditing
        //already recorded for today: it can be taken back (see Cow.undoSeenToday; when the day before was lost it goes back to "not known", so the
        //box is never locked)
        cbSeen.isEnabled = !wasSeenToday || cow.canUndoSeenToday()
        //"with mom" belongs to a visit: a visit that starts now begins without it until the cowboy chooses it
        val withMomAt = (cow as? Calf)?.with_mom
        cbWithMom.isChecked = !seenByEditing && withMomAt != null && withMomAt == cow.last_seen_at
        cbCorpse.isChecked = cow.isCorpse
        cbEarTag.isChecked = cow.isMarkedTag == true
        etComment.setText(cow.comment?.trim().orEmpty())
        etComment.setSelection(etComment.text.length)

        //"with mom" belongs to a visit: it can be chosen only while the cow is marked as seen today
        val updateWithMomEnabled = {
            val enabled = cbSeen.isChecked
            cbWithMom.isEnabled = enabled
            llWithMom.alpha = if (enabled) 1f else 0.5f
            if (!enabled) cbWithMom.isChecked = false
        }
        cbSeen.setOnCheckedChangeListener { _, _ -> updateWithMomEnabled() }
        updateWithMomEnabled()

        //the cow type list; the rows that exist only for calves follow the selected type
        val typeAdapter = ArrayAdapter(ctx, R.layout.item_spinner_mom, types)
        typeAdapter.setDropDownViewResource(R.layout.item_spinner_mom)
        spType.adapter = typeAdapter
        spType.setSelection(CowLabels.typeIndex(cow.cowType).coerceAtLeast(0))
        //the stage of an animal is not edited here: it moves by the events (weaned, pregnancy, calving, age) and by the actions "make it a bull", "castration" and
        //"fix the status" (the menu "+ action"); the list only shows it
        spType.isEnabled = false
        spType.alpha = 0.75f
        spType.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, pos: Int, id: Long) {
                val isCalf = pos == CowLabels.TYPE_CALF
                llWithMom.visibility = if (isCalf) View.VISIBLE else View.GONE
                llEarTag.visibility = if (isCalf) View.VISIBLE else View.GONE
                //the number of calvings follows the type: a first-cow and a cow have it
                val hasCalvings = CowLabels.isFemaleBreeder(pos)
                llCalvings.visibility = if (hasCalvings) View.VISIBLE else View.GONE
                btnCalvingDead.visibility = if (hasCalvings) View.VISIBLE else View.GONE
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        }

        //location: the button asks for the current location, the result waits here until the save button
        var newLatitude: Double? = null
        var newLongitude: Double? = null
        var newLocationTime: Long? = null
        val locationReceiver = object : BroadcastReceiver() {
            override fun onReceive(arg0: Context, inn: Intent) {
                if (inn.action != GET_CURRENT_SINGLE_LOCATION_KEY) return
                val latitude = inn.extras?.getDouble(CURRENT_LOCATION_LATITUDE)
                val longitude = inn.extras?.getDouble(CURRENT_LOCATION_LONGITUDE)
                if (latitude != null && longitude != null) {
                    newLatitude = latitude
                    newLongitude = longitude
                    newLocationTime = System.currentTimeMillis()
                    ivLocationStatus.setImageResource(R.drawable.ic_location_saved)
                    tvLocationStatus.setText(R.string.edit_location_done)
                    tvLocationStatus.setTextColor(ContextCompat.getColor(ctx, R.color.ww_turquoise_dark))
                }
            }
        }
        var receiverRegistered = false
        content.findViewById<View>(R.id.btnEditLocation).setOnClickListener {
            val act = activity ?: return@setOnClickListener
            if (!receiverRegistered) {
                val filter = IntentFilter(GET_CURRENT_SINGLE_LOCATION_KEY)
                ContextCompat.registerReceiver(act, locationReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
                receiverRegistered = true
            }
            tvLocationStatus.setText(R.string.edit_location_waiting)
            tvLocationStatus.setTextColor(ContextCompat.getColor(ctx, R.color.ww_ink_soft))
            act.startForegroundService(Intent(ctx, ServiceFindSingleLocation::class.java))
        }

        val dialog = newAppDialog(ctx, content, 0.94f, if (DialogSizing.isLandscape(ctx)) 0.94f else 0.88f)

        //the keyboard must not cover the comment field: the window is not resized by the system (ADJUST_NOTHING),
        //instead the content gets a bottom padding as big as the part of the window the keyboard covers, so the
        //scrolling fields shrink above the keyboard and the buttons stay visible over it
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        //computed from the CURRENT keyboard height, so it stays right while the keyboard animates and after it opened
        val applyKeyboardPadding = {
            val imeBottom = androidx.core.view.ViewCompat.getRootWindowInsets(content)
                ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime())?.bottom ?: 0
            //the keyboard inset of a dialog window is already the part of THIS window the keyboard covers
            val covered = imeBottom
            if (content.paddingBottom != covered) {
                content.setPadding(content.paddingLeft, content.paddingTop, content.paddingRight, covered)
                if (covered > 0 && etComment.hasFocus()) {
                    //after the layout has changed, scroll the field into view
                    etComment.post {
                        etComment.requestRectangleOnScreen(android.graphics.Rect(0, 0, etComment.width, etComment.height), false)
                    }
                }
            }
        }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(content) { _, insets ->
            applyKeyboardPadding()
            insets
        }
        //the keyboard height can settle after the last insets event, so every layout pass re-checks it
        content.viewTreeObserver.addOnGlobalLayoutListener { applyKeyboardPadding() }

        //recent events and treatments: the latest three lines and the buttons that add an event or a treatment or open the history. the problems are
        //not edited here any more: an event is added and closed by its own windows, which save at once, and the lines follow the list of the cows
        //while this window is open (the observer is taken away when it closes)
        val stopFollowing = bindRecentSection(content, cow)

        //the location receiver must not stay registered after the window is gone
        dialog.setOnDismissListener {
            stopFollowing()
            if (receiverRegistered) {
                runCatching { activity?.unregisterReceiver(locationReceiver) }
                receiverRegistered = false
            }
        }

        //dictation of the comment: the recognized text is added at the end of the comment
        content.findViewById<View>(R.id.ivEditCommentMic).setOnClickListener { startCommentDictation(etComment) }
        //the small "?" opens the guide about dictating a comment
        content.findViewById<View>(R.id.btnDictationGuide).setOnClickListener { showDictationGuide() }
        //delete the animal for good: it asks first; then the window closes and the animal, its picture, its events and its calvings are gone
        content.findViewById<View>(R.id.btnEditDelete).setOnClickListener {
            val confirm = LayoutInflater.from(ctx).inflate(R.layout.dialog_confirm, null, false)
            confirm.findViewById<TextView>(R.id.tvConfirmTitle).setText(R.string.delete_cow_confirm_title)
            confirm.findViewById<TextView>(R.id.tvConfirmMessage).text =
                getString(R.string.delete_cow_confirm_message, getString(R.string.card_cow_number, com.israel.cowboyfriend.global.CowLabels.cowIdLabel(cow)))
            confirm.findViewById<TextView>(R.id.btnConfirmYes).setText(R.string.delete_cow_confirm_yes)
            confirm.findViewById<TextView>(R.id.btnConfirmNo).setText(R.string.voice_cancel)
            val confirmDialog = newAppDialog(ctx, confirm, 0.9f, null)
            confirm.findViewById<View>(R.id.btnConfirmNo).setOnClickListener { confirmDialog.dismiss() }
            confirm.findViewById<View>(R.id.btnConfirmYes).setOnClickListener {
                confirmDialog.dismiss()
                dialog.dismiss()
                myViewModelSupbase?.dbDeleteCow(cow, object : CowRepositoryCB {
                    override fun onRequestResult(result: Int) {
                        if (!isAdded) return
                        Toast.makeText(requireContext(), if (result == 1) R.string.delete_cow_done else R.string.cow_save_failed, Toast.LENGTH_SHORT).show()
                    }
                })
            }
            confirmDialog.show()
        }
        content.findViewById<View>(R.id.btnEditCancel).setOnClickListener { dialog.dismiss() }

        content.findViewById<View>(R.id.btnEditSave).setOnClickListener {
            val now = System.currentTimeMillis()
            //saved in the Hebrew text of the type, not in the text of the language of the app
            val selectedType = CowLabels.storedType(spType.selectedItemPosition) ?: cow.cowType
            val isCalf = spType.selectedItemPosition == CowLabels.TYPE_CALF

            //the type of a cow is read only: a changed type makes a new object (same id, same data, the class of the new type) that
            //takes the place of the old one in the list (see dbUpdateCowDetails); the same object when the type is the same
            val cow = cow.convertTo(selectedType)
            cow.isCorpse = cbCorpse.isChecked
            //the ear tag is a calf field: it is kept as it is for the other types
            if (isCalf) cow.isMarkedTag = cbEarTag.isChecked

            //a new visit is recorded only when "seen today" was just checked
            if (cbSeen.isChecked && !wasSeenToday) cow.markSeenNow(now)
            //"seen today" that was cleared: the animal goes back to the day it was seen before
            else if (!cbSeen.isChecked && wasSeenToday) cow.undoSeenToday(now)
            //"with mom" is a field of a calf (the cow is a Calf here when the type chosen in the window is calf)
            if (isCalf && cow is Calf) {
                if (cbWithMom.isChecked) {
                    cow.with_mom = cow.last_seen_at ?: now
                } else if (cow.with_mom != null && cow.with_mom == cow.last_seen_at) {
                    //"with mom" was removed from today's visit
                    cow.with_mom = null
                }
            }

            //the number of calvings is saved only for a first-cow / cow, and only when it was changed in the window
            val hasCalvings = CowLabels.isFemaleBreeder(spType.selectedItemPosition)
            if (hasCalvings && cow is Mom && calvings != (cow.num_of_calvings ?: 0)) {
                cow.num_of_calvings = calvings
                cow.calvingsChanged = true
            }

            //an empty comment is saved as null, so the card shows "no comment"
            cow.comment = etComment.text.toString().trim().ifEmpty { null }

            //the location is changed only when a new one was found in the window
            val lat = newLatitude
            val lon = newLongitude
            if (lat != null && lon != null) {
                cow.latitude = lat
                cow.longitude = lon
                cow.location_updated_at = newLocationTime
            }

            dialog.dismiss()
            //loading overlay and success / failure banner, like the new cow screen
            saveEditedCow(cow, position)
        }
        dialog.show()
    }

    /**
     * the window that records a calf that was born dead (it is not registered in the app): it asks how the calving went and
     * records the calving of the cow in the table calvings (without a calf), which raises her number of calvings.
     * [onRecorded] gets the new number of calvings; a failure is told in a message and the window stays open to try again
     */
    private fun showStillbirthDialog(cow: Cow, onRecorded: (Int) -> Unit) {
        val ctx = context ?: return
        val cowId = cow.id ?: return
        val content = LayoutInflater.from(ctx).inflate(R.layout.dialog_calving_dead, null, false)
        content.findViewById<TextView>(R.id.tvCalvingDeadMessage).text =
            getString(R.string.calving_dead_message, com.israel.cowboyfriend.global.CowLabels.cowIdLabel(cow))

        //one chip for every level of the difficulty (the same chip as the new cow screen); the chosen one is rust
        var difficulty = CalvingDifficulty.NONE
        val group = content.findViewById<ViewGroup>(R.id.cgCalvingDeadDifficulty)
        CalvingDifficulty.LABELS.forEachIndexed { level, labelRes ->
            val chip = TextView(ctx, null, 0, R.style.Ww_HealthChip)
            chip.setText(labelRes)
            chip.isSelected = level == difficulty
            chip.setOnClickListener {
                difficulty = level
                for (i in 0 until group.childCount) group.getChildAt(i).isSelected = i == level
            }
            group.addView(chip)
        }

        val dialog = newAppDialog(ctx, content, 0.92f, null)
        val btnSave = content.findViewById<View>(R.id.btnCalvingDeadSave)
        val btnCancel = content.findViewById<View>(R.id.btnCalvingDeadCancel)
        btnCancel.setOnClickListener { dialog.dismiss() }
        btnSave.setOnClickListener {
            //one tap records one calving: the buttons wait for the answer
            btnSave.isEnabled = false
            btnCancel.isEnabled = false
            myViewModelSupbase?.dbRecordCalvingWithoutCalf(cowId, com.israel.cowboyfriend.classes.CalvingOutcome.DEAD, difficulty) { count ->
                if (!isAdded) return@dbRecordCalvingWithoutCalf
                if (count != null) {
                    dialog.dismiss()
                    onRecorded(count)
                    Toast.makeText(ctx, R.string.calving_dead_saved, Toast.LENGTH_SHORT).show()
                } else {
                    btnSave.isEnabled = true
                    btnCancel.isEnabled = true
                    Toast.makeText(ctx, R.string.calving_dead_failed, Toast.LENGTH_LONG).show()
                }
            }
        }
        dialog.show()
    }

    /**
     * the health problems window of a cow, VIEW only: the problems as rust chips. "Edit" opens the edit window, where the
     * problems are changed
     */
    private fun showHealthDialog(cow: Cow) {
        val ctx = context ?: return
        if (cow.healthIssues.isEmpty()) return
        val content = LayoutInflater.from(ctx).inflate(R.layout.dialog_health, null, false)
        content.findViewById<TextView>(R.id.tvHealthTitle).text =
            getString(R.string.health_dialog_title) + " " + getString(R.string.card_cow_number, com.israel.cowboyfriend.global.CowLabels.cowIdLabel(cow))

        val list = content.findViewById<com.google.android.material.chip.ChipGroup>(R.id.cgHealthList)
        for (label in HealthIssues.labels(ctx, cow.healthIssues)) {
            //the same chip as in the edit window, always shown as chosen (rust) and not clickable here
            val chip = TextView(ctx, null, 0, R.style.Ww_HealthChip)
            chip.text = label
            chip.isSelected = true
            chip.isClickable = false
            list.addView(chip)
        }

        val dialog = newAppDialog(ctx, content, 0.92f, null)
        content.findViewById<View>(R.id.btnHealthClose).setOnClickListener { dialog.dismiss() }
        //the problems are not edited in the edit window any more: this window (only for an animal that has the old list of problems and no events)
        //leads to the events, where a new event also moves the old problems to events
        content.findViewById<TextView>(R.id.btnHealthEdit).apply {
            setText(R.string.card_add_event)
            setOnClickListener {
                dialog.dismiss()
                eventDialogs()?.showAddEvent(cow)
            }
        }
        dialog.show()
    }

    //the windows that add an event or a treatment to a cow (and open its history); the notes fields of them are dictated with the same voice window as the comment
    private fun eventDialogs(): CowEventDialogs? {
        val model = myViewModelSupbase ?: return null
        return CowEventDialogs(requireActivity(), model, dictate = { target -> startCommentDictation(target) })
    }

    /**
     * the section "recent events and treatments" of the edit window of [cow]: the latest three lines, and the buttons that add an event, add a
     * treatment or open the history (a dead animal has only the history). the lines are drawn again whenever the list of the cows changes, so an
     * event that was added from this window shows at once. gives back the function that stops following the list (called when the window closes)
     */
    private fun bindRecentSection(content: View, cow: Cow): () -> Unit {
        val ctx = context ?: return {}
        val lines = content.findViewById<android.view.ViewGroup>(R.id.llEditRecent)
        val dialogs = eventDialogs() ?: return {}
        val draw = { com.israel.cowboyfriend.UI.helper.CowCardEvents.fillRecent(ctx, lines, cow, System.currentTimeMillis()) { dialogs.showHistory(cow) } }
        draw()
        content.findViewById<View>(R.id.btnEditAddEvent).apply {
            visibility = if (cow.isCorpse) View.GONE else View.VISIBLE
            setOnClickListener { dialogs.showAddEvent(cow) }
        }
        content.findViewById<View>(R.id.btnEditAddTreatment).apply {
            visibility = if (cow.isCorpse) View.GONE else View.VISIBLE
            setOnClickListener { dialogs.showAddTreatment(cow) }
        }
        content.findViewById<View>(R.id.btnEditHistory).setOnClickListener { dialogs.showHistory(cow) }

        val model = myViewModelSupbase ?: return {}
        val observer = androidx.lifecycle.Observer<List<Cow>> { draw() }
        model._cowsDetails.observeForever(observer)
        return { model._cowsDetails.removeObserver(observer) }
    }

    //the guide window of the comment dictation (pauses are allowed, say "end" / "סוף" to finish)
    private fun showDictationGuide() = showGuideDialog(R.string.dictation_guide_title, R.string.dictation_guide_text, false)

    //the guide window of the voice search of cows (number, year, comma between cows, end word)
    private fun showSearchGuide() = showGuideDialog(R.string.search_guide_title, R.string.search_guide_text, true)

    //one guide window for every voice feature: a parchment card with a title, the numbered steps and a close button
    private fun showGuideDialog(titleRes: Int, textRes: Int, longText: Boolean) {
        val ctx = context ?: return
        val content = LayoutInflater.from(ctx).inflate(R.layout.dialog_dictation_guide, null, false)
        content.findViewById<TextView>(R.id.tvGuideTitle).setText(titleRes)
        content.findViewById<TextView>(R.id.tvGuideText).setText(textRes)
        //a long guide gets a plate with a limited height that scrolls, so the close button always stays on the screen
        if (longText) {
            //in landscape the screen is short, so the plate is lower
            val plateFraction = if (DialogSizing.isLandscape(ctx)) 0.4f else 0.55f
            content.findViewById<View>(R.id.svGuide).layoutParams.height = (ctx.resources.displayMetrics.heightPixels * plateFraction).toInt()
        }
        val dialog = newAppDialog(ctx, content, 0.92f, null)
        content.findViewById<View>(R.id.btnGuideClose).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    //the in-app voice dialog for a free text comment; asks for the microphone permission first when needed
    private fun startCommentDictation(target: android.widget.EditText) {
        val ctx = context ?: return
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            Toast.makeText(ctx, R.string.voice_error, Toast.LENGTH_SHORT).show()
            return
        }
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            afterMicPermission = { startCommentDictation(target) }
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        VoiceInputDialog(
            context = ctx,
            prompt = getString(R.string.voice_prompt_comment),
            freeText = true,
            biasStrings = emptyList(),
            resolve = { it.trim().takeIf { text -> text.isNotEmpty() } },
            //the dialog keeps listening (pauses are allowed) until the last word of a sentence is "end" / "סוף"; the Hebrew
            //recognizer often writes the English word "end" in Hebrew letters, so that spelling ends the dictation too
            endWords = listOf("סוף", "end", "אנד"),
            onResult = { text ->
                val old = target.text.toString().trimEnd()
                target.setText(if (old.isEmpty()) text else "$old $text")
                target.setSelection(target.text.length)
            },
            onFailed = { Toast.makeText(ctx, R.string.voice_search_not_understood, Toast.LENGTH_SHORT).show() }
        ).show()
    }

    //cancel the voice search and go back to the selected filter
    private fun clearSearch() {
        searchQueries = emptyList()
        lastPosition = null
        updateFilterChips()
        applyFilter()
    }

    //the banner timer must not fire after the view is gone
    override fun onDestroyView() {
        stopVoiceConfirmation()
        resultHandler.removeCallbacks(autoLockRunnable)
        resultHandler.removeCallbacks(hideResultRunnable)
        withMomPopup?.dismiss()
        resultHandler.removeCallbacks(recheckSyncPlate)
        super.onDestroyView()
    }

    override fun onDestroy() {
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        super.onDestroy()
    }

    var lastPosition: Int?=null

    //what every card of the list showed the last time it was drawn: the id of its cow and the text of what it shows. a cow can be
    //changed in place (by the phone, or by a change that comes from the server), so the text is kept to find the cards that changed
    private var shownKeys: List<Pair<Int?, String>> = emptyList()

    //what a tap on a card does: in the list of the cows, and on the card that the view window of a calf or a mother shows (the same card)
    private val cardListener = object : InterOnItemClickListener {


        override fun onItemClick(item: Cow, type: Int, position: Int,action:Int) {
            if(action== ACTION_UPDATE_TYPE) {
                lastPosition=position
                // delay to enable visible the progress bar
                Handler(Looper.getMainLooper()).postDelayed({
                    myViewModelSupbase?.dbUpdateCowDetails(item, type)
                }, 500)
            }else if(action == ACTION_SHOW_LARGE_TYPE){
                openLargePictureVideoByType(ACTION_PICTURE_KEY, item.image_url, item.last_seen_at, 0)
            } else if (action == ACTION_SHOW_COMMENT_TYPE) {
                //view only: the comment is shown and read aloud
                showCommentViewDialog(item)
            } else if (action == ACTION_SHOW_HEALTH_TYPE) {
                //the health problems chip of the card: the list of the problems
                showHealthDialog(item)
            } else if (action == ACTION_ADD_EVENT_TYPE) {
                //the "+ event" chip of the card: the menu (an event, a treatment, the history)
                eventDialogs()?.showActions(item)
            } else if (action == ACTION_SHOW_HISTORY_TYPE) {
                //an event chip or the last treatment chip of the card: the history of the animal
                eventDialogs()?.showHistory(item)
            } else if (action == ACTION_TAKE_PHOTO_TYPE) {
                //the small camera of the card: the window that takes a new picture (share it / replace the cow picture);
                //the row is remembered so the list refreshes it when the picture was replaced
                lastPosition = position
                requireActivity().supportFragmentManager.let { CowPhotoDialogFragment.newInstance(item).show(it, "CowPhotoDialogFragment") }
            } else if (action == ACTION_SHOW_CALVINGS_TYPE) {
                //the "calvings: N" chip of a mother: the list of her calvings, and from it a calf
                showCalvingsOf(item)
            } else if (action == ACTION_SHOW_CALF_TYPE) {
                //the "mom" chip of a nursing mother: her calf
                showCalfOf(item)
            } else if (action == ACTION_OPEN_CALF_TYPE) {
                //a "calf 90 ’26" chip of a mother: that calf (its id is the type of the call)
                allCows.firstOrNull { it.id == type }?.let { openCowDetails(it) } ?: Toast.makeText(context, R.string.calf_not_in_list, Toast.LENGTH_SHORT).show()
            } else if (action == ACTION_SHOW_MOM_TYPE) {
                //the mother chip of a calf: the details of its mother
                showMomOf(item)
            } else if (action == ACTION_EDIT_COW_TYPE) {
                //the card (or its pencil) was tapped: the edit window of the cow
                showEditCowDialog(item, position)
            }
        }
    }

    /**
     * show details of all cows
     */
    //(notifyDataSetChanged is used on purpose when cows were added, removed or moved: then every card is drawn again)
    @android.annotation.SuppressLint("NotifyDataSetChanged")
    private fun showCowsDetails(cows: ArrayList<Cow>?) {

        val activity = activity ?: return

        if(myCowsAdapter==null) {
            myCowsAdapter=MyCowAdapter(cows, activity, cardListener)
            //one column in portrait, two in landscape (R.integer.cow_list_columns)
            val columns = resources.getInteger(R.integer.cow_list_columns)
            rcShowCows?.setLayoutManager(
                if (columns > 1) androidx.recyclerview.widget.GridLayoutManager(getActivity(), columns)
                else LinearLayoutManager(getActivity())
            )
            rcShowCows?.setAdapter(myCowsAdapter)
            rcShowCows?.setHasFixedSize(true)
            //smoother scrolling: more cards are kept ready off screen and cards that left the screen are reused (a card is a heavy layout, so drawing a new one
            //while scrolling made the list jump, especially when going down)
            rcShowCows?.setItemViewCacheSize(10)
            rcShowCows?.recycledViewPool?.setMaxRecycledViews(0, 24)
            shownKeys = cows.orEmpty().map { it.id to it.displayKey() }

            //no dividing line: every cow is its own card with margins around it
        }else{
            myCowsAdapter?.setCows(cows)
            val keys = cows.orEmpty().map { it.id to it.displayKey() }
            val before = shownKeys
            if (before.size != keys.size || before.indices.any { before[it].first != keys[it].first }) {
                //cows were added, removed or moved (a new filter, a cow that was added or deleted on the server): all the cards are drawn again
                myCowsAdapter?.notifyDataSetChanged()
            } else {
                //the same cows in the same order: only the cards whose content changed are drawn again, so the list does not jump or
                //flicker when a change comes from the server while the user is scrolling or working on a cow
                for (i in keys.indices) {
                    if (before[i].second != keys[i].second) myCowsAdapter?.notifyItemChanged(i)
                }
            }
            shownKeys = keys
        }
    }

    //open fragment dialog to see a large picture or video
    private fun openLargePictureVideoByType(
        type: Int,
        imgPath: String?,
        timeInMillis: Long?,
        requestCode: Int
    ) {


        if (imgPath == null) {
            Toast.makeText(activity, resources.getString(R.string.no_photo), Toast.LENGTH_LONG)
                .show()
            return
        }

        //the screen has no constructor arguments (it survives a rotation); a video share comes back as a fragment result
        val fr=LargePictureVideoDialogFragment()
        largePictureVideoDialog = fr

        val bdl = Bundle()
        bdl.putInt(ACTION_TYPE_KEY, type)
        bdl.putString(IMAGE_PATH_KEY, imgPath)
        bdl.putString(IMAGE_TIME_KEY, timeInMillis.toString())
        fr.arguments = bdl
        val fm = activity?.supportFragmentManager
        fm?.setFragmentResultListener(LargePictureVideoDialogFragment.RESULT_SHARE_VIDEO, viewLifecycleOwner) { _, result ->
            result.getString(IMAGE_PATH_KEY)?.let { onSaveForShareVideo(it) }
        }
        fm?.let { fr.show(it, "LargePictureVideoDialogFragment") }
    }

    //called by LargePictureVideoDialogFragment when the user taps "share" on a video
    private fun onSaveForShareVideo(imgPath: String) {
        context?.let { shareVideo(imgPath, it) }
        largePictureVideoDialog?.stopProgressBar()
    }

}