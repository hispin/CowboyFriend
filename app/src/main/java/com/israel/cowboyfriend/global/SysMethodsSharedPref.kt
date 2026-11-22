package com.israel.cowboyfriend.global

import android.content.Context


//write String to share preference (the other readers and writers of the preferences were not used, and were removed)
fun setStringInPreference(context: Context?, key: String, value: String?) {
    if (context == null) {
        return
    }
    val pref=context.getSharedPreferences(SHARED_PREF_FILE_NAME, Context.MODE_PRIVATE)
    val edit=pref.edit()
    edit.putString(key, value)
    edit.apply()
}
