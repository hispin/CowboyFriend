package com.israel.cowboyfriend.DB

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

//one row of the table ranch_members (supabase/tours_schema.sql): a user of a farm and the role there (owner / coordinator / cowboy)
@Serializable
class FarmMemberDto(
    @SerialName("ranch_id") val ranch_id: String,
    @SerialName("user_email") val user_email: String,
    @SerialName("role") val role: String,
    @SerialName("created_at") val created_at: String? = null
)

//the name of a farm (the table ranches); legacy_email is the user of the old data, of before there were farms
@Serializable
class RanchNameDto(
    @SerialName("name") val name: String? = null,
    @SerialName("legacy_email") val legacy_email: String? = null
)
