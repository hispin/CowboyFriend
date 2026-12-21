package com.israel.cowboyfriend.DB

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
class CowDto (
    //@SerialName("id") val id: Int?,
    @SerialName("number") val number: Int?,
    @SerialName("number_mom") val number_mom: Int?,
    @SerialName("gender") val gender: String?,
    @SerialName("image_url") val image_url: String?,
    @SerialName("user_id") val user_id: String?,
    @SerialName("comment") val comment: String?,
    @SerialName("latitude") val latitude: Double?,
    @SerialName("longitude") val longitude: Double?,
    @SerialName("location_updated_at") val location_updated_at: Long?,
    @SerialName("corpse") val corpse: Boolean?,
    @SerialName("last_seen_at") val last_seen_at: Long?,
    @SerialName("cow_type") val cow_type: String?,
    @SerialName("with_mom") val with_mom: Long?,
    @SerialName("marked_tag") val marked_tag: Boolean?,
    @SerialName("num_of_calvings") val num_of_calvings: Int? = null,
    //birth date (timestamptz text): sent on insert from the date chosen on the new cow screen, read only from the raw json when listing
    @SerialName("created_at") val created_at: String? = null)

//the columns needed to find the mother of a new calf and raise her number of calvings
@Serializable
class CowCalvingsDto(
    @SerialName("id") val id: Int,
    @SerialName("cow_type") val cow_type: String? = null,
    @SerialName("corpse") val corpse: Boolean? = null,
    @SerialName("num_of_calvings") val num_of_calvings: Int? = null
)

//a row of the table calvings that is read: the mother, the day of the birth and how the calving went. the other columns have a
//default, so a read of only the first three columns (the fallback of loadCalvings) is read too
@Serializable
class CalvingRowDto(
    @SerialName("mother_id") val mother_id: Int,
    @SerialName("calved_at") val calved_at: String? = null,
    @SerialName("difficulty") val difficulty: Int = 0,
    //the id of the calving (a uuid), the calf of the calving (empty for a calf born dead), how it ended ('alive' / 'dead'),
    //and who recorded it and when
    @SerialName("id") val id: String? = null,
    @SerialName("calf_id") val calf_id: Int? = null,
    @SerialName("calf_outcome") val calf_outcome: String? = null,
    @SerialName("recorded_by") val recorded_by: String? = null,
    @SerialName("created_at") val created_at: String? = null,
    //the columns of herd_model.sql: the father, how many were born, the place and a note
    @SerialName("sire_id") val sire_id: Int? = null,
    @SerialName("litter_size") val litter_size: Int? = null,
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("notes") val notes: String? = null,
    //the milk of the mother, 1 to 5 (calving_milk.sql)
    @SerialName("milk_score") val milk_score: Int? = null,
    //the calves of the calving (the table calving_calves of herd_model_v2.sql, read together with the calving): a calving with twins has two
    @SerialName("calving_calves") val calving_calves: List<CalfLinkDto> = emptyList()
)

//one calf of a calving, as the table calving_calves holds it (embedded in the row of the calving)
@Serializable
class CalfLinkDto(@SerialName("calf_id") val calf_id: Int)

//one calf that is added to a calving that is saved already (a twin): a row of calving_calves. the ranch is filled by the database
@Serializable
class CalvingCalfInsertDto(
    @SerialName("calving_id") val calving_id: String,
    @SerialName("calf_id") val calf_id: Int
)

//the id of a calving (the one column that is read to find the calving of a day)
@Serializable
class CalvingIdDto(@SerialName("id") val id: String)

//a calving that is written to the table calvings (the ranch and the writer are filled by the database)
@Serializable
class CalvingInsertDto(
    @SerialName("mother_id") val mother_id: Int,
    @SerialName("calf_id") val calf_id: Int?,
    @SerialName("calved_at") val calved_at: String,
    @SerialName("difficulty") val difficulty: Int,
    //"dead" for a calf that was born dead (it is not registered); the usual "alive" is the default of the table and is not sent
    @SerialName("calf_outcome") val calf_outcome: String = "alive"
)

//only the picture of a cow (the one column read when the picture is replaced)
@Serializable
class CowImageUrlDto(@SerialName("image_url") val image_url: String? = null)
//a row of the table events that is read: one kind of event for one animal. the fields that only one kind has are in data (see
//supabase/events.sql and EventJson.kt). the dates are timestamptz texts
@Serializable
class EventRowDto(
    @SerialName("id") val id: String? = null,
    @SerialName("animal_id") val animal_id: Int,
    @SerialName("type") val type: String,
    @SerialName("status") val status: String? = null,
    @SerialName("opened_at") val opened_at: String? = null,
    @SerialName("closed_at") val closed_at: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("data") val data: JsonObject? = null,
    @SerialName("recorded_by") val recorded_by: String? = null,
    @SerialName("created_at") val created_at: String? = null
)

//a row of the table treatments that is read: a treatment is one row, also when it was given to a whole group (the animals and the
//events that it treats are arrays of ids)
@Serializable
class TreatmentRowDto(
    @SerialName("id") val id: String? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("treated_at") val treated_at: String? = null,
    @SerialName("product_name") val product_name: String? = null,
    @SerialName("dose") val dose: String? = null,
    @SerialName("batch_number") val batch_number: String? = null,
    @SerialName("animal_ids") val animal_ids: List<Int> = emptyList(),
    @SerialName("group_id") val group_id: String? = null,
    @SerialName("reason") val reason: String? = null,
    @SerialName("health_issue_code") val health_issue_code: String? = null,
    @SerialName("event_ids") val event_ids: List<String> = emptyList(),
    @SerialName("administered_by") val administered_by: String? = null,
    @SerialName("treated_until") val treated_until: String? = null,
    @SerialName("next_dose_date") val next_dose_date: String? = null,
    @SerialName("reminder_days_before") val reminder_days_before: Int? = null,
    @SerialName("milk_withdrawal_until") val milk_withdrawal_until: String? = null,
    @SerialName("meat_withdrawal_until") val meat_withdrawal_until: String? = null,
    @SerialName("cost") val cost: Double? = null,
    @SerialName("notes") val notes: String? = null,
    //where the animal was when it was treated (the column exists after supabase/treatments_location.sql was run; before it nothing is read)
    @SerialName("location") val location: String? = null,
    @SerialName("recorded_by") val recorded_by: String? = null,
    @SerialName("created_at") val created_at: String? = null,
    //the animals and the events of the treatment as the tables of herd_model_v2.sql hold them (read together with the treatment). the arrays
    //above are the older way and are kept in step with them, so both are read and put together
    @SerialName("treatment_animals") val treatment_animals: List<AnimalLinkDto> = emptyList(),
    @SerialName("treatment_events") val treatment_events: List<EventLinkDto> = emptyList()
)

//one animal / one event of a treatment, as the link tables hold them (embedded in the row of the treatment)
@Serializable
class AnimalLinkDto(@SerialName("animal_id") val animal_id: Int)

@Serializable
class EventLinkDto(@SerialName("event_id") val event_id: String)
