package com.israel.cowboyfriend.global

import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Origin
import com.israel.cowboyfriend.classes.PurchaseInfo
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import org.json.JSONObject

/**
 * The columns of the table CowDetails that only an animal that came to the herd from outside has (herd_model.sql): where it came from, whether its
 * birth date is an estimate, from whom and when and for how much it was bought, its electronic tag, its group and how many times it calved before it
 * came. they are not in [com.israel.cowboyfriend.DB.CowDto] (so a database that does not have them yet still works): they are read from the raw row
 * and written by a separate update after the row of a new animal (see SyncEngine), and a failure of that update does not stop the animal from being saved.
 */
class CowExtras(
    val origin: String?,
    val birthDateEstimated: Boolean,
    val purchaseSeller: String?,
    //timestamptz text, as the row holds it
    val purchaseDate: String?,
    val purchasePrice: Double?,
    val electronicTag: String?,
    val groupId: String?,
    val calvingsBeforeArrival: Int?,
    //the day the animal was weaned (timestamptz text); null while it was not
    val weanedAt: String? = null,
    //the day the animal left the herd (timestamptz text) and why (a code of LeftHerd); null while it is in the herd
    val leftAt: String? = null,
    val leftReason: String? = null,
    //the grazing area of the animal (it and the group are written by changes of their own, see CowPasture and CowGroupLink, so they are not in columnsOf)
    val pastureId: String? = null,
    //the breed (breed.sql); null when it is not known or the column is not there yet
    val breed: String? = null,
    //what a weaned young one is for (weaned_for.sql); null when it has none or the column is not there yet
    val weanedFor: String? = null,
    //chosen as a replacement heifer (candidate.sql); null when never chosen or the column is not there yet
    val candidate: Boolean? = null
) {

    /** puts the columns into [cow] (what the row does not hold stays as it is on the cow) */
    fun applyTo(cow: Cow) {
        cow.origin = Origin.fromStored(origin)
        cow.birthDateEstimated = birthDateEstimated
        cow.purchase = if (purchaseSeller != null || purchaseDate != null || purchasePrice != null) {
            PurchaseInfo(seller = purchaseSeller, purchaseDate = parseTimestampMillis(purchaseDate), price = purchasePrice)
        } else null
        cow.electronicTag = electronicTag
        cow.groupId = groupId
        if (cow is Mom) cow.calvingsBeforeArrival = calvingsBeforeArrival
        cow.weanedAt = parseTimestampMillis(weanedAt)
        //a change from the server without the column does not erase what the phone knows
        cow.weanedFor = weanedFor ?: cow.weanedFor.takeIf { cow.weanedAt != null }
        cow.candidate = candidate ?: cow.candidate
        cow.leftHerdAt = parseTimestampMillis(leftAt)
        cow.leftHerdReason = leftReason
        cow.pastureId = pastureId
        cow.breed = breed
    }

    companion object {
        fun fromJson(json: JSONObject): CowExtras = CowExtras(
            origin = json.takeUnless { it.isNull("origin") }?.optString("origin")?.takeIf { it.isNotBlank() },
            birthDateEstimated = json.optBoolean("birth_date_estimated", false),
            purchaseSeller = json.takeUnless { it.isNull("purchase_seller") }?.optString("purchase_seller")?.takeIf { it.isNotBlank() },
            purchaseDate = json.takeUnless { it.isNull("purchase_date") }?.optString("purchase_date")?.takeIf { it.isNotBlank() },
            purchasePrice = if (json.isNull("purchase_price")) null else json.optDouble("purchase_price").takeUnless { it.isNaN() },
            electronicTag = json.takeUnless { it.isNull("electronic_tag") }?.optString("electronic_tag")?.takeIf { it.isNotBlank() },
            groupId = json.takeUnless { it.isNull("group_id") }?.optString("group_id")?.takeIf { it.isNotBlank() },
            calvingsBeforeArrival = if (json.isNull("calvings_before_arrival") || !json.has("calvings_before_arrival")) null else json.optInt("calvings_before_arrival"),
            weanedAt = json.takeUnless { it.isNull("weaned_at") }?.optString("weaned_at")?.takeIf { it.isNotBlank() },
            leftAt = json.takeUnless { it.isNull("left_at") }?.optString("left_at")?.takeIf { it.isNotBlank() },
            leftReason = json.takeUnless { it.isNull("left_reason") }?.optString("left_reason")?.takeIf { it.isNotBlank() },
            pastureId = json.takeUnless { it.isNull("pasture_id") }?.optString("pasture_id")?.takeIf { it.isNotBlank() },
            breed = json.takeUnless { it.isNull("breed") }?.optString("breed")?.takeIf { it.isNotBlank() },
            weanedFor = json.takeUnless { it.isNull("weaned_for") }?.optString("weaned_for")?.takeIf { it.isNotBlank() },
            candidate = if (json.isNull("candidate")) null else json.optBoolean("candidate")
        )

        //the columns of a row that came with a change from the server (realtime)
        fun fromRecord(record: JsonObject): CowExtras {
            fun text(name: String) = (record[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            return CowExtras(
                origin = text("origin"),
                birthDateEstimated = (record["birth_date_estimated"] as? JsonPrimitive)?.booleanOrNull ?: false,
                purchaseSeller = text("purchase_seller"),
                purchaseDate = text("purchase_date"),
                purchasePrice = (record["purchase_price"] as? JsonPrimitive)?.doubleOrNull,
                electronicTag = text("electronic_tag"),
                groupId = text("group_id"),
                calvingsBeforeArrival = (record["calvings_before_arrival"] as? JsonPrimitive)?.intOrNull,
                weanedAt = text("weaned_at"),
                leftAt = text("left_at"),
                leftReason = text("left_reason"),
                pastureId = text("pasture_id"),
                breed = text("breed"),
                weanedFor = text("weaned_for"),
                candidate = (record["candidate"] as? JsonPrimitive)?.booleanOrNull
            )
        }

        /** the extras of [cow] as the pairs (column, value) that are written to the row: only what has a value, so an empty field writes nothing */
        fun columnsOf(cow: Cow): Map<String, Any> {
            val columns = LinkedHashMap<String, Any>()
            cow.origin?.let { columns["origin"] = it.stored }
            if (cow.birthDateEstimated) columns["birth_date_estimated"] = true
            cow.purchase?.seller?.takeIf { it.isNotBlank() }?.let { columns["purchase_seller"] = it }
            cow.purchase?.purchaseDate?.let { columns["purchase_date"] = com.israel.cowboyfriend.offline.LocalSummary.isoOf(it) }
            cow.purchase?.price?.let { columns["purchase_price"] = it }
            cow.electronicTag?.takeIf { it.isNotBlank() }?.let { columns["electronic_tag"] = it }
            cow.breed?.takeIf { it.isNotBlank() }?.let { columns["breed"] = it }
            (cow as? Mom)?.calvingsBeforeArrival?.let { columns["calvings_before_arrival"] = it }
            return columns
        }
    }
}
