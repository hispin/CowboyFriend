package com.israel.cowboyfriend.classes

import com.israel.cowboyfriend.global.CowLabels

/**
 * An animal of the herd. the class model: Cow (this class) holds what all the animals share, and three classes inherit from it,
 * each in its own file: [Mom] (a first-cow or a cow: the number of calvings and the last calving), [Calf] (with mom, the
 * difficulty of its birth) and [Bull]. the class is chosen from the saved type text ([cowType], the Hebrew text of the table
 * CowDetails, which did not change) by [create] and by [convertTo]; nobody calls a constructor of a subclass directly.
 *
 * the type of an animal changes in its life (a calf becomes a cow or a bull), and an object cannot change its class, so
 * [cowType] is read only: a change of the type is [convertTo], which makes a new object with the same id and the same data,
 * and the caller replaces the old object with it (the list of the phone is searched by id). the fields of the old class that
 * the new class does not have are dropped (a cow that becomes a calf has no number of calvings).
 *
 * the mother of an animal ([number_mom], [momId], [momLabel]) is here in the base class and not in [Calf], because an animal that
 * was born in the herd keeps the link to its mother for its whole life, also when it is a cow or a bull
 */
sealed class Cow(
    var number: Int?,
    var number_mom: Int?,
    var gender: String?,
    var image_url: String?,
    var user_id: String?,
    var comment: String?,
    var latitude: Double?,
    var longitude: Double?,
    var location_updated_at: Long?,
    var last_seen_at: Long?,
    //the saved type text (see CowLabels), read only: use convertTo to change it
    val cowType: String?,
    var isMarkedTag: Boolean?
) {
    var isCorpse: Boolean=false
    //birth date of the cow: the created_at column of the table (milliseconds), null when unknown
    var created_at: Long?=null
    var id: Int?=null
    //the column health_issues of the table, read as it is: a copy of the problems that is kept in step with the events (it is written when the
    //events change, so the view cow_status of the server and the older versions of the app still see the problems). it is the answer of
    //[healthIssues] only for an animal that has no events yet (a row that was not moved to events)
    var mirroredHealthIssues: List<String> = emptyList()
    //the health problems of the cow as codes of HealthIssues (empty = none), worked out from the events: the codes of its open medical problems,
    //and "pregnant" while a pregnancy is open. an animal with no events yet gives the column health_issues ([mirroredHealthIssues]). nothing sets it:
    //the problems are changed by adding and closing events (the view model keeps the column in step with them, see HealthEvents)
    val healthIssues: List<String>
        get() = if (events.isEmpty()) mirroredHealthIssues else HealthEvents.codesOf(events)
    //the mother of the animal: the id of her row (column mom_id, empty for the calves saved before it existed) and how she is named
    //("12 ’24", see CowLabels.momLabel); the name is worked out when the list is loaded and is never saved
    var momId: Int? = null
    var momLabel: String? = null
    //the grazing area the animal is in: the id of the area (column pasture_id, see Pasture); null when it was not chosen
    var pastureId: String? = null
    //the day the animal was weaned (column weaned_at), milliseconds; null while it was not. it stays with the animal when it grows up (a heifer, a
    //breeding calf...), so the history shows it. for an animal that is a calf it means that it is weaned (see Calf.isWeaned)
    var weanedAt: Long? = null
    //what a weaned one that stays young is for (see WeanedFor)
    var weanedFor: String? = null
    //chosen as a replacement heifer (see Replacement); null: never chosen
    var candidate: Boolean? = null
    //true while this mother is raising a calf (she calved and a living calf of hers is not weaned yet): worked out for the whole list when it is loaded
    //(see Mom.nursingMotherIds) and never saved. the card shows "calving mother" and the filter "nursing" uses it
    var isNursing: Boolean = false
    //a calf whose mother was seen today while the calf was not (the card shows "mom seen, calf not"), and the mother of such a calf ("calf not seen"): worked
    //out for the whole list when it is loaded (see nameTheMothers) and never saved, like [isNursing]
    var momSeenCalfNot: Boolean = false
    var calfNotSeen: Boolean = false
    //the opposite: a calf that was seen today while its mother was not (the card of the calf says "calf seen, mom not"), and the mother of such a calf; worked
    //out like the two above and never saved
    var calfSeenMomNot: Boolean = false
    var momNotSeen: Boolean = false
    //the calves a mother is raising now (alive, not weaned, not dead, in the herd): the id and the name ("90 ’26") of each, for the chips of her card.
    //worked out for the whole list when it is loaded (see nameTheMothers) and never saved
    var nursingCalves: List<Pair<Int, String>> = emptyList()
    //the animal left the herd (sold, given away...): the day, and why (a code of [LeftHerd]). an animal that left is not in the list of the cows any more
    //(it stays in the table, so its history is kept); null while it is in the herd
    var leftHerdAt: Long? = null
    var leftHerdReason: String? = null
    //offline: true while a change of this cow waits on the phone to be sent to the database (the card shows a small mark)
    var pendingSync: Boolean = false
    //offline: when this cow was added on this phone (a new calf), used by the summary of a tour that is made on the phone
    var createdLocallyAt: Long? = null
    //undo of "seen today": when the animal is marked as seen today, the day it was seen before is kept here (null with [prevSeenKnown] = it was never seen), so the
    //mark can be taken back from the edit window. kept on the phone only (not a column of the table)
    var prevSeenKnown: Boolean = false
    var prevSeenAt: Long? = null

    /** marks the animal as seen at [now]: the way every screen records a sighting, so the previous day is kept for the undo (kept as it is when it was already seen today) */
    fun markSeenNow(now: Long = System.currentTimeMillis()) {
        if (!com.israel.cowboyfriend.global.CowIssues.isSeenToday(this, now)) {
            prevSeenKnown = true
            prevSeenAt = last_seen_at
        }
        last_seen_at = now
    }

    /** true when "seen today" can be taken back: whenever the animal is marked as seen today (when the day before was lost, it goes back to "not known", see [undoSeenToday]) */
    fun canUndoSeenToday(now: Long = System.currentTimeMillis()): Boolean =
        com.israel.cowboyfriend.global.CowIssues.isSeenToday(this, now)

    /**
     * takes back "seen today": the animal goes back to the day it was seen before, and a "with mom" of today goes with it; false when it was not seen today.
     * when the day before was not kept (the mark came from another phone, or the copy was overwritten by the server) it goes back to "never seen" and
     * is not locked in "seen today" (a mark could not be cleared before)
     */
    fun undoSeenToday(now: Long = System.currentTimeMillis()): Boolean {
        if (!canUndoSeenToday(now)) return false
        val today = last_seen_at
        last_seen_at = if (prevSeenKnown) prevSeenAt else null
        if (this is Calf && with_mom != null && with_mom == today) with_mom = null
        prevSeenKnown = false
        prevSeenAt = null
        return true
    }

    //the fields of the screen "add an existing or a bought cow" (lists of fields for Ofer and for Binyamin). there are no columns for
    //them in the table yet, so they are kept on the phone only and are not sent: the next stage adds the columns
    //how the animal came to the herd; null = not known (the animals that were in the app before this field)
    var origin: Origin? = null
    //true when the birth date (created_at) is an estimate of the age and not a known day
    var birthDateEstimated: Boolean = false
    //from whom, when and for how much it was bought; null when it was not bought
    var purchase: PurchaseInfo? = null
    //the electronic tag (the chip) of the animal, written as it is read; null when it has none
    var electronicTag: String? = null
    //the breed of the animal, as it is saved (the Hebrew name, see the array breed_stored); null when it is not known. only the sheep app asks for it
    var breed: String? = null
    //the group of the animal now: the id of the group as text (the Group class does not exist yet)
    var groupId: String? = null
    //the events of the animal (a medical problem, an injury, a pregnancy...), the ones that belong to it. there is no table for them yet, so
    //the list is empty and is not saved on the phone; the next stages load and save it and then it replaces healthIssues
    var events: List<Event> = emptyList()

    //the weighings of the animal, the latest first (the table weighings, see Weighing.kt)
    var weighings: List<Weighing> = emptyList()

    //the treatments that point to this animal or to one of its events: the shared treatments of the ranch ([Treatment] objects, not copies of
    //them) that the view model picked for it when it linked them. it is worked out and never saved, and it is how an event is known to be treated
    var treatments: List<Treatment> = emptyList()

    //true when the animal has a health problem that needs attention: an open problem event that is not treated (a pregnancy is not a problem),
    //or, for an animal with no events yet, a problem in the column health_issues
    @JvmOverloads
    fun hasHealthProblem(treatments: List<Treatment> = this.treatments): Boolean =
        if (events.isEmpty()) HealthIssues.hasProblem(mirroredHealthIssues)
        else events.any { it.isProblem() && it.needsAttention(treatments) }

    //the events that are still going on
    fun openEvents(): List<Event> = events.filter { it.isOpen() }

    //true when an event of the animal makes it need attention now (a problem that is not treated, a suspected abortion); [treatments] are
    //the treatments of the animal, to know which of its events are treated
    fun needsEventAttention(treatments: List<Treatment> = this.treatments): Boolean = events.any { it.needsAttention(treatments) }

    //true when the animal was bought: the origin says so, or the details of a purchase are known
    fun isPurchased(): Boolean = origin == Origin.PURCHASED || purchase != null

    /**
     * the same animal with another type: a new object of the class of [newType], with the same id and a copy of every field
     * (the fields of the own class are copied only when the new object is of the same class, see [copyOwnFieldsFrom]). when the
     * type text did not change this same object is given back (nothing to replace). the caller must replace the old object in
     * the list with the new one (the old one is not changed)
     */
    fun convertTo(newType: String?): Cow {
        if (newType == cowType) return this
        val converted = create(
            number, number_mom, gender, image_url, user_id, comment, latitude, longitude, location_updated_at, last_seen_at,
            newType, null, isMarkedTag
        )
        converted.isCorpse = isCorpse
        converted.created_at = created_at
        converted.id = id
        converted.mirroredHealthIssues = mirroredHealthIssues
        converted.momId = momId
        converted.momLabel = momLabel
        converted.pastureId = pastureId
        //an animal that is made a calf again is not weaned
        converted.weanedAt = if (converted is Calf && this !is Calf) null else weanedAt
        converted.weanedFor = if (converted.weanedAt == null) null else weanedFor
        converted.candidate = candidate
        converted.pendingSync = pendingSync
        converted.createdLocallyAt = createdLocallyAt
        converted.prevSeenKnown = prevSeenKnown
        converted.prevSeenAt = prevSeenAt
        converted.leftHerdAt = leftHerdAt
        converted.leftHerdReason = leftHerdReason
        converted.origin = origin
        converted.birthDateEstimated = birthDateEstimated
        converted.purchase = purchase
        converted.electronicTag = electronicTag
        converted.breed = breed
        converted.groupId = groupId
        converted.events = events
        converted.weighings = weighings
        converted.treatments = treatments
        converted.copyOwnFieldsFrom(this)
        return converted
    }

    //the subclasses with fields of their own: they copy them from [other] when it is of their class (nothing otherwise)
    protected open fun copyOwnFieldsFrom(other: Cow) {}
    //...and they count them in equals / hashCode
    protected open fun ownFieldsEqual(other: Cow): Boolean = true
    protected open fun ownFieldsHash(): Int = 0

    //the animal was a data class before, and the code compares cows with ==, so equals / hashCode count the same fields as the
    //data class did (the fields of the constructor: the 12 here and with mom of a calf; see also serverKey / displayKey in CowChanges.kt)
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as Cow
        return number == other.number && number_mom == other.number_mom && gender == other.gender &&
            image_url == other.image_url && user_id == other.user_id && comment == other.comment &&
            latitude == other.latitude && longitude == other.longitude && location_updated_at == other.location_updated_at &&
            last_seen_at == other.last_seen_at && cowType == other.cowType && isMarkedTag == other.isMarkedTag &&
            ownFieldsEqual(other)
    }

    override fun hashCode(): Int = listOf(
        number, number_mom, gender, image_url, user_id, comment, latitude, longitude, location_updated_at, last_seen_at,
        cowType, isMarkedTag, ownFieldsHash()
    ).hashCode()

    override fun toString(): String = "${javaClass.simpleName}(id=$id, number=$number, type=$cowType)"

    companion object {

        /**
         * the one place that makes an animal: the class is chosen from the saved type text. a first-cow and a cow are a [Mom]
         * (a first-cow is a Mom that has not calved yet), a calf is a [Calf], a bull is a [Bull]. a text that is empty or not
         * a known type (the rows saved long ago) is a Bull when the gender is male and a Mom otherwise; the text itself is
         * kept as it is, so saving the animal does not change the row. [with_mom] is kept only by a calf (the other classes
         * have no such field)
         */
        fun create(
            number: Int?, number_mom: Int?, gender: String?, image_url: String?, user_id: String?, comment: String?,
            latitude: Double?, longitude: Double?, location_updated_at: Long?, last_seen_at: Long?,
            cowType: String?, with_mom: Long?, isMarkedTag: Boolean?
        ): Cow = when (CowLabels.typeIndex(cowType)) {
            CowLabels.TYPE_CALF -> Calf(
                number, number_mom, gender, image_url, user_id, comment, latitude, longitude, location_updated_at,
                last_seen_at, cowType, isMarkedTag, with_mom
            )
            //a breeding calf, a bull and a steer are the males that are not calves
            CowLabels.TYPE_BULL, CowLabels.TYPE_STEER, CowLabels.TYPE_BREEDING_CALF -> Bull(
                number, number_mom, gender, image_url, user_id, comment, latitude, longitude, location_updated_at,
                last_seen_at, cowType, isMarkedTag
            )
            //a heifer, a first-cow and a cow are the females that can calve
            CowLabels.TYPE_FIRST_COW, CowLabels.TYPE_COW, CowLabels.TYPE_HEIFER -> Mom(
                number, number_mom, gender, image_url, user_id, comment, latitude, longitude, location_updated_at,
                last_seen_at, cowType, isMarkedTag
            )
            else ->
                if (CowLabels.genderIndex(gender) == MALE_GENDER) Bull(
                    number, number_mom, gender, image_url, user_id, comment, latitude, longitude, location_updated_at,
                    last_seen_at, cowType, isMarkedTag
                ) else Mom(
                    number, number_mom, gender, image_url, user_id, comment, latitude, longitude, location_updated_at,
                    last_seen_at, cowType, isMarkedTag
                )
        }

        //the position of the male gender in CowLabels (0 male, 1 female)
        private const val MALE_GENDER = 0
    }
}
