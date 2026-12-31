package com.israel.cowboyfriend.recorder

import android.app.Activity
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Bundle
import com.israel.cowboyfriend.MyScreensActivity

/** Debug builds only. Android creates a provider before the first screen, so this is where the button is hooked to the main screen without a change in src/main. */
class RecorderInstaller : ContentProvider() {

    override fun onCreate(): Boolean {
        //the video is written straight to the gallery, which needs Android 10
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) (context?.applicationContext as? Application)?.registerActivityLifecycleCallbacks(Hook())
        return true
    }

    private class Hook : Application.ActivityLifecycleCallbacks {
        private var button: RecorderButton? = null

        override fun onActivityResumed(activity: Activity) {
            if (activity is MyScreensActivity) button = RecorderButton(activity).also { it.attach() }
        }

        override fun onActivityPaused(activity: Activity) {
            if (activity is MyScreensActivity) {
                button?.detach()
                button = null
            }
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    //a provider has to have these; there is no data here
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<out String>?) = 0
}
