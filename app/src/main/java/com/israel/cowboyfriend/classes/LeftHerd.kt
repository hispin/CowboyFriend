package com.israel.cowboyfriend.classes

/**
 * Why an animal left the herd ("exit from the herd" in the list of the tasks): the codes that are saved in the column left_reason of the table
 * CowDetails. a death is not here: an animal that died is a corpse (the event Death) and stays in the list as it did before. the codes are the same in
 * every language of the app (only the shown names are translated)
 */
object LeftHerd {
    const val SOLD = "sold"
    const val GIVEN = "given"
    const val OTHER = "other"
}
