package com.israel.cowboyfriend.UI.groups

import androidx.lifecycle.ViewModel
import com.israel.cowboyfriend.UI.CowFilter

/** what the user chose in the screen of a group and did not save yet; it stays when the screen is made again (the phone was turned) */
class GroupDraft : ViewModel() {
    //false until the draft was filled from the group
    var started = false
    var name = ""
    //the kind and the season are not asked any more; a group that has them keeps them
    var kind = ""
    var color = ""
    var pastureId: String? = null
    var season: Int? = null
    var search = ""
    //which animals the list shows, null for all
    var filter: CowFilter? = null
    //or the animals of another group, to move them from it to this one (its id); null when the list is not of a group
    var fromGroup: String? = null
    var selection: GroupSelection? = null
}
