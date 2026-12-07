package com.israel.cowboyfriend.UI

import android.view.View
import android.widget.TextView
import androidx.core.content.pm.PackageInfoCompat
import androidx.fragment.app.Fragment
import com.google.firebase.appdistribution.FirebaseAppDistribution
import com.google.firebase.appdistribution.FirebaseAppDistributionException
import com.google.firebase.appdistribution.UpdateProgress
import com.google.firebase.appdistribution.UpdateStatus
import com.israel.cowboyfriend.R

/**
 * The row of the version in the settings: the version that is installed, and on a tap a check in Firebase App Distribution for a newer release.
 * the first time the tester signs in with the Google account that was invited; when there is a newer release the window of Firebase asks to update,
 * downloads and asks Android to install. only the beta build has the code that does it (see build.gradle.kts), the other builds say so.
 */
class VersionRow(private val fragment: Fragment, view: View) {

    //the line under the version: what the check does now or how it ended
    private val tvStatus: TextView = view.findViewById(R.id.tvSettingsUpdateStatus)

    init {
        view.findViewById<TextView>(R.id.tvSettingsVersionValue).text = installedVersion()
        view.findViewById<View>(R.id.rowSettingsVersion).setOnClickListener { check() }
    }

    //"11.0 (11)": the name and the number of the version, as they are shown in App Distribution
    private fun installedVersion(): String {
        val context = fragment.requireContext()
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return "${info.versionName} (${PackageInfoCompat.getLongVersionCode(info)})"
    }

    private fun check() {
        val distribution = try {
            FirebaseAppDistribution.getInstance()
        } catch (e: IllegalStateException) {
            //the app was built without its google-services.json: there is no Firebase to ask
            show(R.string.settings_update_not_beta)
            return
        }
        show(R.string.settings_update_checking)
        if (distribution.isTesterSignedIn) {
            findNewRelease(distribution)
        } else {
            distribution.signInTester()
                .addOnSuccessListener { findNewRelease(distribution) }
                .addOnFailureListener(::showFailure)
        }
    }

    private fun findNewRelease(distribution: FirebaseAppDistribution) {
        distribution.checkForNewRelease()
            .addOnSuccessListener { release ->
                if (release == null) {
                    show(R.string.settings_update_latest)
                } else {
                    show(R.string.settings_update_found, "${release.displayVersion} (${release.versionCode})")
                    //the window of Firebase: asks to update, downloads the new version and asks to install it
                    distribution.updateIfNewReleaseAvailable()
                        .addOnProgressListener(::showProgress)
                        .addOnFailureListener(::showFailure)
                }
            }
            .addOnFailureListener(::showFailure)
    }

    private fun showProgress(progress: UpdateProgress) {
        val total = progress.apkFileTotalBytes
        if (progress.updateStatus == UpdateStatus.DOWNLOADING && total > 0) {
            show(R.string.settings_update_downloading, (progress.apkBytesDownloaded * 100 / total).toInt())
        }
    }

    private fun showFailure(error: Exception) {
        val status = (error as? FirebaseAppDistributionException)?.errorCode
        show(
            when (status) {
                FirebaseAppDistributionException.Status.NOT_IMPLEMENTED -> R.string.settings_update_not_beta
                FirebaseAppDistributionException.Status.NETWORK_FAILURE -> R.string.settings_update_no_network
                FirebaseAppDistributionException.Status.AUTHENTICATION_FAILURE,
                FirebaseAppDistributionException.Status.AUTHENTICATION_CANCELED -> R.string.settings_update_sign_in
                FirebaseAppDistributionException.Status.INSTALLATION_CANCELED -> R.string.settings_update_cancelled
                else -> R.string.settings_update_failed
            }
        )
    }

    //the answers of Firebase may come after the screen was closed: then there is nothing to write on
    private fun show(text: Int, vararg values: Any) {
        if (fragment.isAdded) tvStatus.text = fragment.getString(text, *values)
    }
}
