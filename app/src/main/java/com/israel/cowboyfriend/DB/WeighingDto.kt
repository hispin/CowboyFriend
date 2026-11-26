package com.israel.cowboyfriend.DB

import com.israel.cowboyfriend.classes.Weighing
import com.israel.cowboyfriend.classes.WeighingKind
import com.israel.cowboyfriend.global.parseTimestampMillis
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

//a row of the table weighings, as it is read (the columns that the server fills by itself, like the ranch, are not read)
@Serializable
class WeighingRowDto(
    @SerialName("id") val id: String,
    @SerialName("animal_id") val animal_id: Int,
    @SerialName("weighed_at") val weighed_at: String? = null,
    @SerialName("weight_kg") val weight_kg: Double,
    @SerialName("kind") val kind: String? = null,
    @SerialName("recorded_by") val recorded_by: String? = null,
    @SerialName("created_at") val created_at: String? = null
) {
    //the row as a weighing of the app; a day that cannot be read is 0 (the table does not allow it empty)
    fun toWeighing() = Weighing(
        id = id, animalId = animal_id, weighedAt = parseTimestampMillis(weighed_at) ?: 0L, weightKg = weight_kg,
        kind = WeighingKind.fromStored(kind), recordedBy = recorded_by, recordedAt = parseTimestampMillis(created_at)
    )
}

//a row that is written: the ranch, who recorded it and when are filled by the database
@Serializable
class WeighingUpsertDto(
    @SerialName("id") val id: String,
    @SerialName("animal_id") val animal_id: Int,
    @SerialName("weighed_at") val weighed_at: String,
    @SerialName("weight_kg") val weight_kg: Double,
    @SerialName("kind") val kind: String
)
