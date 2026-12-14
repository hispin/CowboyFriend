package com.israel.cowboyfriend.UI

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.israel.cowboyfriend.MyScreensActivity
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.global.AppLanguage
import com.israel.cowboyfriend.global.AppSettings
import com.israel.cowboyfriend.global.DialogSizing
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/**
 * The settings tab: the login (its screen opens over this one), the language, how many days a closed event stays on the card of an animal, and the
 * installed version with the check for a newer one (VersionRow). the login used to be a tab of its own and the language button was in the tab bar; both are here now. when nobody is logged in the login screen
 * opens by itself (the main screen selects this tab), and after a good login it goes back to the list of the cows.
 */
class SettingsFragment : Fragment() {

    private var viewModel: MyViewModelSupbase? = null
    private var loginHost: View? = null
    private var tvLoginValue: TextView? = null
    private var tvLanguageValue: TextView? = null
    private var tvClosedDays: TextView? = null
    private var tvGridLockValue: TextView? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_settings, container, false)
        viewModel = ViewModelProvider(requireActivity())[MyViewModelSupbase::class.java]
        loginHost = view.findViewById(R.id.flLoginHost)
        tvLoginValue = view.findViewById(R.id.tvSettingsLoginValue)
        tvLanguageValue = view.findViewById(R.id.tvSettingsLanguageValue)
        tvClosedDays = view.findViewById(R.id.tvClosedDays)
        tvGridLockValue = view.findViewById(R.id.tvSettingsGridLockValue)

        view.findViewById<View>(R.id.rowSettingsLogin).setOnClickListener { showLogin() }
        view.findViewById<View>(R.id.rowSettingsLanguage).setOnClickListener { showLanguageDialog() }
        view.findViewById<View>(R.id.rowSettingsGridLock).setOnClickListener { showGridLockDialog() }
        view.findViewById<View>(R.id.btnLoginBack).setOnClickListener { hideLogin() }
        view.findViewById<View>(R.id.rowSettingsSearchGuide).setOnClickListener { GuideDialogs.search(requireContext()) }
        view.findViewById<View>(R.id.btnClosedDaysMinus).setOnClickListener { changeClosedDays(-1) }
        view.findViewById<View>(R.id.btnClosedDaysPlus).setOnClickListener { changeClosedDays(+1) }
        //the installed version, and the check for a newer one
        VersionRow(this, view)

        //a good login in the login screen: it goes back to the settings for a moment (the message of the login is seen), then to the list of the cows
        childFragmentManager.setFragmentResultListener(LoginFragment.RESULT_LOGIN_OK, viewLifecycleOwner) { _, _ ->
            handler.postDelayed({
                if (!isAdded) return@postDelayed
                hideLogin()
                (activity as? MyScreensActivity)?.tabs?.getTabAt(0)?.select()
            }, LOGIN_DONE_DELAY_MILLIS)
        }

        //nobody is logged in (the saved login is not valid, or there was none): the login screen opens by itself
        viewModel?.needLogin?.observe(viewLifecycleOwner) { if (it == true) showLogin() }
        viewModel?.checkSession { hasSession -> if (!hasSession && isAdded) showLogin() }
        //after a rotation the login fragment is still there: its place is shown again
        if (childFragmentManager.findFragmentByTag(LOGIN_TAG) != null) loginHost?.visibility = View.VISIBLE

        showValues()
        return view
    }

    override fun onResume() {
        super.onResume()
        showValues()
    }

    override fun onDestroyView() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroyView()
    }

    //the values under the names of the rows
    private fun showValues() {
        val email = viewModel?.currentEmail()
        tvLoginValue?.text = if (email.isNullOrBlank()) getString(R.string.settings_not_logged_in) else email
        tvLanguageValue?.text = AppLanguage.current().nativeName
        tvGridLockValue?.text = gridLockLabel(AppSettings.gridLockMillis(requireContext()))
        showClosedDays()
    }

    // ----- the lock of the grid -----

    //the name of a choice of the time of the lock
    private fun gridLockLabel(millis: Long): String = getString(
        when (millis) {
            30_000L -> R.string.grid_lock_30s
            90_000L -> R.string.grid_lock_90s
            120_000L -> R.string.grid_lock_120s
            else -> R.string.grid_lock_60s
        }
    )

    /**
     * the window of the time after which the grid of the quick mark locks again: a row for each choice (30 seconds, 1 minute, 1.5 minutes, 2 minutes), a check
     * on the one in use. it is the window of the languages with another title. the choice is saved at once
     */
    private fun showGridLockDialog() {
        val context = requireContext()
        val content = LayoutInflater.from(context).inflate(R.layout.dialog_language, null, false)
        content.findViewById<TextView>(R.id.tvLanguageDialogTitle).setText(R.string.settings_grid_lock_dialog_title)
        val list = content.findViewById<LinearLayout>(R.id.llLanguages)
        val current = AppSettings.gridLockMillis(context)

        val dialog = android.app.Dialog(context).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(content)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            DialogSizing.apply(this, 0.86f)
            window?.setDimAmount(0.55f)
        }
        for (millis in AppSettings.GRID_LOCK_CHOICES_MILLIS) {
            val row = LayoutInflater.from(context).inflate(R.layout.item_language_option, list, false)
            row.findViewById<TextView>(R.id.tvLanguageName).text = gridLockLabel(millis)
            row.findViewById<View>(R.id.ivLanguageCheck).visibility = if (millis == current) View.VISIBLE else View.INVISIBLE
            row.setOnClickListener {
                dialog.dismiss()
                AppSettings.setGridLockMillis(context, millis)
                showValues()
            }
            list.addView(row)
        }
        content.findViewById<View>(R.id.btnLanguageCancel).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    // ----- the login -----

    private fun showLogin() {
        if (!isAdded) return
        if (childFragmentManager.findFragmentByTag(LOGIN_TAG) == null) {
            childFragmentManager.beginTransaction().replace(R.id.flLoginContainer, LoginFragment(), LOGIN_TAG).commitAllowingStateLoss()
        }
        loginHost?.visibility = View.VISIBLE
    }

    private fun hideLogin() {
        loginHost?.visibility = View.GONE
        showValues()
    }

    // ----- the language -----

    /**
     * the language window: a row for every language of the app. choosing another language changes the texts, the direction of the screens and the
     * language of the voice, and AppCompat recreates the screen in the new language
     */
    private fun showLanguageDialog() {
        val context = requireContext()
        val content = LayoutInflater.from(context).inflate(R.layout.dialog_language, null, false)
        val list = content.findViewById<LinearLayout>(R.id.llLanguages)
        val current = AppLanguage.current()

        val dialog = android.app.Dialog(context).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(content)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            DialogSizing.apply(this, 0.86f)
            window?.setDimAmount(0.55f)
        }

        for (language in AppLanguage.SUPPORTED) {
            val row = LayoutInflater.from(context).inflate(R.layout.item_language_option, list, false)
            row.findViewById<TextView>(R.id.tvLanguageName).text = language.nativeName
            row.findViewById<View>(R.id.ivLanguageCheck).visibility = if (language.tag == current.tag) View.VISIBLE else View.INVISIBLE
            row.setOnClickListener {
                dialog.dismiss()
                if (language.tag != current.tag) AppLanguage.set(language)
            }
            list.addView(row)
        }
        content.findViewById<View>(R.id.btnLanguageCancel).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    // ----- the days of the closed events -----

    //one day more or less, saved at once; the cards show the new window the next time the list is drawn (when the list tab is opened)
    private fun changeClosedDays(step: Int) {
        val context = context ?: return
        AppSettings.setClosedEventsDays(context, AppSettings.closedEventsDays(context) + step)
        showClosedDays()
    }

    private fun showClosedDays() {
        val context = context ?: return
        val days = AppSettings.closedEventsDays(context)
        tvClosedDays?.text = if (days == 1) getString(R.string.settings_closed_days_one) else getString(R.string.settings_closed_days_many, days)
    }

    companion object {
        private const val LOGIN_TAG = "login"
        //how long the settings stay on the screen after a good login, so the message of the login is seen
        private const val LOGIN_DONE_DELAY_MILLIS = 1600L
    }
}
