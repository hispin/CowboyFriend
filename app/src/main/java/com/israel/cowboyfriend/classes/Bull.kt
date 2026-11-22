package com.israel.cowboyfriend.classes

/**
 * A bull. it has no field of its own yet (it is a class of its own for the lists of fields that are only about bulls, for
 * example the calves that it sired, which are found from the [Calving]s with its id as the sire)
 */
class Bull(
    number: Int?, number_mom: Int?, gender: String?, image_url: String?, user_id: String?, comment: String?,
    latitude: Double?, longitude: Double?, location_updated_at: Long?, last_seen_at: Long?,
    cowType: String?, isMarkedTag: Boolean?
) : Cow(
    number, number_mom, gender, image_url, user_id, comment, latitude, longitude, location_updated_at, last_seen_at,
    cowType, isMarkedTag
)
