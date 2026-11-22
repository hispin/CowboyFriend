package com.israel.cowboyfriend.classes

/**
 * The death of an animal: the last event, so it is closed when it is made (on the day of the death). it holds the day, the cause, the place
 * and the picture of the animal that died (Ofer: the place where bones were found, with a date and a picture); the animal itself is out of
 * the herd but stays in the archive. for now the column corpse of the animal is still what the list and the map use, and a death that is
 * recorded has to set it in the same save
 */
class Death(
    animalId: Int? = null,
    //the day of the death
    diedAt: Long = System.currentTimeMillis(),
    //why it died, as it is written
    var cause: String? = null,
    //the url of the picture of the animal or of the bones
    var photoUrl: String? = null
) : Event(null, animalId, diedAt) {

    init {
        //a death does not go on: it is over when it is recorded
        close(diedAt)
    }
}
