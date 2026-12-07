package com.israel.cowboyfriend.offline

import com.israel.cowboyfriend.DB.CowCalvingsDto
import com.israel.cowboyfriend.classes.Cow
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns

/**
 * A new animal without a picture has no address of a picture to be found by after its insert. so before the insert it is looked for by its owner,
 * number and birth time: a second try (the first reached the server and only the answer was lost) does not add it twice. an animal without a number
 * or a birth date cannot be told apart, so it is not looked for
 */
object CowWithoutPhoto {

    suspend fun findId(client: SupabaseClient, cow: Cow): Int? {
        val number = cow.number ?: return null
        val born = cow.created_at ?: return null
        return client.from("CowDetails").select(Columns.list("id")) {
            filter {
                eq("number", number)
                eq("created_at", LocalSummary.isoOf(born))
                cow.user_id?.let { eq("user_id", it) }
                exact("image_url", null)
            }
        }.decodeList<CowCalvingsDto>().firstOrNull()?.id
    }
}
