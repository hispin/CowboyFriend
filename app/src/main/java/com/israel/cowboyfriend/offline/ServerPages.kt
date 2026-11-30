package com.israel.cowboyfriend.offline

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Count
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.filter.PostgrestFilterBuilder
import io.github.jan.supabase.postgrest.result.PostgrestResult
import org.json.JSONArray

/**
 * Reads whole lists from the server. the server gives a limited number of rows in one answer (Supabase: "max rows", 1000 unless it was changed), and
 * what is above it is left out without a word; so every list that grows with the herd (animals, events, treatments, calvings, weighings, areas, groups)
 * is read page after page until all its rows are in
 */
object ServerPages {

    //how many rows are asked for in one request; the server may give fewer, then there are more requests
    const val SIZE = 1000L

    /** one answer: how many rows came in it, and how many rows the whole read has (null: the server did not say) */
    data class Answer(val rows: Int, val total: Long?)

    /**
     * asks for the rows from place to place ([ask] gets both, both included) until all of them came. the next request starts after the rows that came,
     * so it does not matter how many the server gives in one answer. without a total it ends at the first empty answer
     */
    suspend fun walk(size: Long = SIZE, ask: suspend (from: Long, to: Long) -> Answer) {
        var from = 0L
        while (true) {
            val answer = ask(from, from + size - 1)
            from += answer.rows
            val total = answer.total
            if (answer.rows == 0 || (total != null && from >= total)) return
        }
    }
}

/**
 * all the rows of [table] that [which] lets through (all of them without it), with the columns [columns], in the order of the column id: one answer of
 * the server for every page
 */
suspend fun SupabaseClient.allPages(
    table: String,
    columns: Columns = Columns.ALL,
    which: (PostgrestFilterBuilder.() -> Unit)? = null
): List<PostgrestResult> {
    val pages = ArrayList<PostgrestResult>()
    ServerPages.walk { from, to ->
        val page = this.from(table).select(columns) {
            if (which != null) filter(which)
            //a fixed order, so a row is not given twice or skipped between two pages
            order("id", Order.ASCENDING)
            count(Count.EXACT)
            range(from, to)
        }
        pages.add(page)
        ServerPages.Answer(JSONArray(page.data).length(), page.countOrNull())
    }
    return pages
}

/** like [allPages], with the rows of all the pages read as [T] */
suspend inline fun <reified T : Any> SupabaseClient.allRows(
    table: String,
    columns: Columns = Columns.ALL,
    noinline which: (PostgrestFilterBuilder.() -> Unit)? = null
): List<T> = allPages(table, columns, which).flatMap { it.decodeList<T>() }
