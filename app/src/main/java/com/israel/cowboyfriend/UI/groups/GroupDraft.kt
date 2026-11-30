package com.israel.cowboyfriend.UI.groups

import androidx.lifecycle.ViewModel

/** what the user chose in the screen of a group and did not save yet; it stays when the screen is made again (the phone was turned) */
class GroupDraft : ViewModel() {
    //false until the draft was filled from the group
    var started = false
    var name = ""
    var kind = ""
    var color = ""
    var pastureId: String? = null
    var season: Int? = null
    var search = ""
    var selection: GroupSelection? = null
}
