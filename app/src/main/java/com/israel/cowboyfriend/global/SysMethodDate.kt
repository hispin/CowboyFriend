package com.israel.cowboyfriend.global

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar

//the day of [calendar] as text in [format], in the language of the phone (the unused second function and the check of the Android version
//were removed: the app starts from Android 8, which always has the list of locales)
fun getStringFromCalendar(calendar: Calendar,format:String,context: Context):String{
    val locale = context.resources.configuration.locales.getFirstMatch(context.resources.assets.locales)
    val dateFormat = SimpleDateFormat(format, locale)//"kk:mm dd/MM/yy"
    return dateFormat.format(calendar.time)
}
