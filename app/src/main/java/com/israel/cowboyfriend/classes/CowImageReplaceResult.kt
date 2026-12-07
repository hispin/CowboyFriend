package com.israel.cowboyfriend.classes

import android.util.Log

/**
 * The answer of replacing the picture of a cow: [ok] = the new picture is saved for the cow, and [oldDeleted] = the previous
 * picture is gone from the storage (false when it could not be deleted, for example because the storage does not allow it).
 * when [ok] is false, [reason] says why (one of the REASON_ values) and [detail] is the short technical text of the error, shown to the user so a
 * failure can be told to the developer
 */
class CowImageReplaceResult(val ok: Boolean, val oldDeleted: Boolean, val reason: Int = REASON_NONE, val detail: String? = null) {
    companion object {
        const val REASON_NONE = 0
        //the cow is not in the list of the phone nor in its saved data
        const val REASON_COW_NOT_FOUND = 1
        //the new picture could not be copied into the folder of the app
        const val REASON_COPY_FAILED = 2

        //a failure because the cow is not known (written to the log, so it can be found)
        fun noCow(cowId: Int, listSize: Int?): CowImageReplaceResult {
            Log.e("Offline", "the picture was not replaced: the cow $cowId is not in the list ($listSize cows) nor on the phone")
            return CowImageReplaceResult(ok = false, oldDeleted = false, reason = REASON_COW_NOT_FOUND, detail = "cow $cowId")
        }

        //a failure because the picture could not be copied; the short text of the error is told to the user
        fun copyFailed(error: Throwable) = CowImageReplaceResult(
            ok = false, oldDeleted = false, reason = REASON_COPY_FAILED, detail = error.javaClass.simpleName + ": " + error.message
        )
    }
}
