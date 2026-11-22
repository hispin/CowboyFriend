package com.israel.cowboyfriend.classes

/**
 * A calf: the animal that is born in the herd and is with its mother. it holds what is only about being a calf: when it was
 * seen with its mother, and how its birth went (until the calving is recorded). the link to the mother is in [Cow] (momId)
 */
class Calf(
    number: Int?, number_mom: Int?, gender: String?, image_url: String?, user_id: String?, comment: String?,
    latitude: Double?, longitude: Double?, location_updated_at: Long?, last_seen_at: Long?,
    cowType: String?, isMarkedTag: Boolean?,
    //the time the calf was seen together with its mother: when it is equal to last_seen_at, the calf was with her at its last visit
    var with_mom: Long?
) : Cow(
    number, number_mom, gender, image_url, user_id, comment, latitude, longitude, location_updated_at, last_seen_at,
    cowType, isMarkedTag
) {
    //how the calving of this new calf went (CalvingDifficulty), written to the table calvings when the calf is saved (never saved
    //with the cow; later it moves to the Calving that is recorded with the calf)
    var calvingDifficulty: Int = CalvingDifficulty.NONE

    //the day the calf was weaned (it stopped raising with its mother), milliseconds; null while it is not weaned. the state of its mother
    //"raising a calf" ends with it (see Mom.nursingMotherIds), so no flag is kept for the mother. there is no column for it in the table yet,
    //so it is kept on the phone only
    var weanedAt: Long? = null

    //true when the calf was weaned
    fun isWeaned(): Boolean = weanedAt != null

    override fun copyOwnFieldsFrom(other: Cow) {
        if (other !is Calf) return
        with_mom = other.with_mom
        calvingDifficulty = other.calvingDifficulty
        weanedAt = other.weanedAt
    }

    override fun ownFieldsEqual(other: Cow): Boolean = other is Calf && with_mom == other.with_mom

    override fun ownFieldsHash(): Int = with_mom.hashCode()
}
