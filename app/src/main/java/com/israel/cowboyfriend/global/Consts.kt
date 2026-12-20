package com.israel.cowboyfriend.global


   const val baseUrl= "https://ymgsasxfgfyagppltvdy.supabase.co/storage/v1/object/public/"
   const val GET_CURRENT_SINGLE_LOCATION_KEY = "handle.get.current.single.location"
   const val CURRENT_LOCATION_LATITUDE = "currentLocationLatitude"
   const val CURRENT_LOCATION_LONGITUDE = "currentLocationLongitude"
   const val SHARED_PREF_FILE_NAME = "CowboyPref"
   const val CURRENT_LATITUDE_PREF = "currentLatitudePref"
   const val CURRENT_LONGTUDE_PREF = "currentLongtudePref"
   const val PERMISSIONS_REQUEST_ACCESS_FINE_LOCATION = 0
   //the tabs of the main screen: the cattle tour, the map and the login
   const val MAIN_MENU_NUM_ITEM = 3
   const val NONE_TYPE= -1
   const val CORPSE_TYPE= 0
   const val LAST_SEEN_AT_TYPE= 1
   const val TYPE_COW = 2
   //update of the ear tag mark of a cow (checkbox + save on the cow card)
   const val MARKED_TAG_TYPE = 3
   //update of the comment of a cow (editing window of the cow card)
   const val COMMENT_TYPE = 4
   //update of all the editable fields of the edit window in one request
   const val ALL_FIELDS_TYPE = 5
   //update of the day a calf was weaned (the action "weaned" of the menu of the card)
   const val WEANED_TYPE = 6
   //update of an animal that left the herd: the day and why (the action "exit from the herd" of the menu of the card)
   const val LEFT_HERD_TYPE = 7
   //the place of an animal was taken off the map (a long press on its pin): the latitude, the longitude and the day of the place are cleared (the animal stays)
   const val CLEAR_LOCATION_TYPE = 12
   const val ACTION_UPDATE_TYPE = 0
   const val ACTION_SHOW_LARGE_TYPE = 1
   //tap on the comment mark of a cow card: open the comment window and read it aloud
   const val ACTION_SHOW_COMMENT_TYPE = 2
   //tap on the pencil badge of a cow card: open the edit window of the cow
   const val ACTION_EDIT_COW_TYPE = 3
   //tap on the health problems chip of a cow card: open the window with the list of the problems
   const val ACTION_SHOW_HEALTH_TYPE = 4
   //tap on the small camera of a cow card: open the window that takes a new picture of the cow
   const val ACTION_TAKE_PHOTO_TYPE = 5
   //tap on the "+ event" chip of a cow card: open the menu of what can be added (an event, a treatment) and the history
   const val ACTION_ADD_EVENT_TYPE = 6
   //tap on an event chip or on the last treatment chip of a cow card: open the history of the animal
   const val ACTION_SHOW_HISTORY_TYPE = 7
   //tap on the "calvings: N" chip of a mother: the list of her calvings, and from it the details of a calf
   const val ACTION_SHOW_CALVINGS_TYPE = 8
   //tap on the mother chip of a calf: the details of its mother
   const val ACTION_SHOW_MOM_TYPE = 9
   //tap on the "mom" chip of a nursing mother: the details of her calf (the list of her calves when she has more than one)
   const val ACTION_SHOW_CALF_TYPE = 10
   //tap on a "calf 90 ’26" chip of a mother: the calf is opened (its id is given as the type of the call)
   const val ACTION_OPEN_CALF_TYPE = 11
   //tap on a cow card: the card screen of the animal in an app that has one (see AnimalCardScreen), otherwise the edit window
   const val ACTION_OPEN_CARD_TYPE = 12
   //the storage bucket that holds the pictures of the cows (the part after "object/public/" in baseUrl)
   const val COW_IMAGES_BUCKET = "CowsAndCalf"
   const val ACTION_TYPE_KEY = "actionType"
   const val ACTION_PICTURE_KEY = 1
   const val ACTION_VIDEO_KEY = 2
const val IMAGE_PATH_KEY = "imagePathKey"
const val IMAGE_TIME_KEY = "imageTimeKey"

