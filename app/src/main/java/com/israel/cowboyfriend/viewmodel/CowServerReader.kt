package com.israel.cowboyfriend.viewmodel

import android.util.Log
import androidx.core.text.isDigitsOnly
import com.israel.cowboyfriend.DB.CalvingRowDto
import com.israel.cowboyfriend.DB.CowDto
import com.israel.cowboyfriend.DB.EventRowDto
import com.israel.cowboyfriend.DB.TreatmentRowDto
import com.israel.cowboyfriend.classes.CalvingDifficulty
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.FarmAccess
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.PregnancyCheck
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.global.CowExtras
import com.israel.cowboyfriend.global.parseTimestampMillis
import com.israel.cowboyfriend.global.toCalving
import com.israel.cowboyfriend.global.toEvent
import com.israel.cowboyfriend.global.toTreatment
import com.israel.cowboyfriend.offline.EventJson
import com.israel.cowboyfriend.offline.FarmScope
import com.israel.cowboyfriend.offline.OfflineHub
import com.israel.cowboyfriend.offline.SupabaseProvider
import com.israel.cowboyfriend.offline.SyncEngine
import com.israel.cowboyfriend.offline.TreatmentJson
import com.israel.cowboyfriend.offline.allRows
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.json.JSONArray

/**
 * what is read from the server about the cows (it was inside the view model): the rows of the table CowDetails turned into cows (one place for the
 * list and for a change that comes from the server), the calvings, the events and the treatments. it holds no list of its own: the caller decides
 * what to do with what was read
 */
class CowServerReader {

    private val db get() = OfflineHub.db
    private val supabase get() = SupabaseProvider.get()

    //how the rows that come from the server are read (the table has more columns than the app uses)
    private val rowJson = Json { ignoreUnknownKeys = true }

    /**
     * reads the cows that [email] sees with [access] from the table (the whole herd of the farm for an owner or a coordinator, see FarmScope) and gives
     * them back as cows (not sorted, the animals that left the herd are in)
     */
    suspend fun fetchCows(email: String, access: FarmAccess?): List<Cow> {
        val results = FarmScope.cowRows(supabase, email, access)

        //get the identity ids for each row and the add it to main array (the rows of all the answers, in their order)
        val jsonArray = JSONArray()
        for (result in results) {
            val rows = JSONArray(result.data)
            for (i in 0 until rows.length()) jsonArray.put(rows.getJSONObject(i))
        }
        val strArr = ArrayList<String>()
        //the created_at column (the birth date) of each row, in the same order
        val createdArr = ArrayList<String?>()
        //the health problems (column health_issues, a json array of codes) of each row, in the same order; read from the
        //raw json so the app also works before the column exists
        val healthArr = ArrayList<List<String>>()
        val momIdArr = ArrayList<Int?>()
        //the columns of an animal that came from outside (where it came from, the purchase...), read from the raw json for the same reason
        val extrasArr = ArrayList<CowExtras>()
        for (i in 0 until jsonArray.length()) {
            val jsonObject = jsonArray.getJSONObject(i)
            val id = jsonObject.getString("id")
            strArr.add(id)
            extrasArr.add(CowExtras.fromJson(jsonObject))
            createdArr.add(if (jsonObject.isNull("created_at")) null else jsonObject.getString("created_at"))
            val health = jsonObject.optJSONArray("health_issues")
            healthArr.add(if (health == null) emptyList() else (0 until health.length()).map { health.getString(it) })
            //the id of the mother of a calf (column mom_id), read from the raw json so the app also works before the column exists
            momIdArr.add(if (jsonObject.isNull("mom_id")) null else jsonObject.optInt("mom_id", -1).takeIf { it >= 0 })
        }

        val fresh = ArrayList<Cow>()
        for ((idx, item) in results.flatMap { it.decodeList<CowDto>() }.withIndex()) {
            //a row is turned into a cow in one place (buildCow), the same way as when a change comes from the server
            fresh.add(
                buildCow(item, strArr[idx], createdArr.getOrNull(idx), healthArr.getOrNull(idx).orEmpty(), momIdArr.getOrNull(idx))
                    .also { extrasArr.getOrNull(idx)?.applyTo(it) }
            )
        }
        //a grazing area and a group that were chosen on the phone and did not reach the server stay
        com.israel.cowboyfriend.offline.CowPasture.overlay(db, fresh)
        com.israel.cowboyfriend.offline.CowGroupLink.overlay(db, fresh)
        com.israel.cowboyfriend.offline.CowWeaning.overlay(db, fresh)
        com.israel.cowboyfriend.offline.CowCandidate.overlay(db, fresh)
        return fresh
    }

    /**
     * reads the events of the ranch (the table events, see supabase/events.sql) and gives every animal in [cows] its events, the latest
     * first. all of them are read at once, in one request, like the calvings. an animal without an event gets an empty list; an event of a
     * kind that this version does not know is skipped
     */
    suspend fun loadEvents(cows: List<Cow>) {
        val rows = supabase.allRows<EventRowDto>("events")
        Log.d("Events", "the events were read: ${rows.size} rows")
        val byAnimal = rows.mapNotNull { it.toEvent() }.groupBy { it.animalId }
        for (cow in cows) cow.events = byAnimal[cow.id]?.sortedByDescending { it.openedAt } ?: emptyList()
        keepWaitingChecks(cows)
    }

    //a pregnancy check that did not reach the server (for example pregnancy_check.sql was not run yet) stays on its animal
    private fun keepWaitingChecks(cows: List<Cow>) {
        val byId = cows.associateBy { it.id }
        for (op in db.ops(withFailed = true).filter { it.type == SyncEngine.OP_EVENT_SAVE }) {
            val check = runCatching { EventJson.fromJson(op.payload.getJSONObject("event")) }.getOrNull() as? PregnancyCheck ?: continue
            val of = op.payload.optInt("cowId")
            val cow = byId[db.resolveId(of) ?: of] ?: continue
            if (cow.events.none { it.id == check.id }) cow.events = (cow.events + check).sortedByDescending { it.openedAt }
        }
    }

    /**
     * reads the treatments of the ranch (the table treatments), keeps them on the phone and gives them back; they are one list for the whole ranch,
     * because a treatment that was given to a group belongs to all the animals of it
     */
    suspend fun loadTreatments(): List<Treatment> {
        //the animals and the events of every treatment are read with it (the tables treatment_animals and treatment_events, embedded: one request);
        //without those tables (herd_model_v2.sql was not run) the treatments are read with the arrays that they hold
        val rows = runCatching {
            supabase.allRows<TreatmentRowDto>("treatments", Columns.raw(TREATMENTS_WITH_LINKS))
        }.getOrElse {
            Log.w("Events", "the treatments with their links were not read, the arrays are read", it)
            supabase.allRows<TreatmentRowDto>("treatments")
        }
        val fromServer = rows.map { it.toTreatment() }
        //a treatment that was added on the phone and is not on the server (it waits to be sent, or the server did not take it yet) stays, and the phone's copy
        //wins over the server's
        val waiting = db.ops(withFailed = true).filter { it.type == SyncEngine.OP_TREATMENT_SAVE }.mapNotNull { op ->
            runCatching { TreatmentJson.fromJson(op.payload.getJSONObject("treatment")) }.getOrNull()
        }
        //a treatment that was taken back and whose removal still waits does not come back from the server
        val removed = db.ops().filter { it.type == com.israel.cowboyfriend.offline.TreatmentRemoval.OP_DELETE }.map { it.payload.optString("treatmentId") }
        val treatments = waiting + fromServer.filter { server -> server.id !in removed && waiting.none { it.id == server.id } }
        db.kvSet("treatments", TreatmentJson.listToText(treatments))
        return treatments
    }

    /**
     * reads the calvings of the ranch and gives every mother in [cows] the day and the difficulty of her last calving and the
     * number of her hard calvings (see [CalvingDifficulty.isHard]); a cow without a calving is left as it is
     */
    suspend fun loadCalvings(cows: List<Cow>) {
        //the calvings are read together with their calves (the table calving_calves, embedded: one request) and all the columns of the new
        //model. when the database does not have them yet (herd_model.sql / herd_model_v2.sql were not run) the columns of before are read, and
        //when even one of those is missing the three columns of the last calving, as before, so the last calving is still shown
        val rows = runCatching {
            supabase.allRows<CalvingRowDto>("calvings", Columns.raw(CALVINGS_WITH_MILK))
        }.recoverCatching {
            //a database without the milk (calving_milk.sql was not run)
            Log.w("Calvings", "the calvings were not read with the milk, they are read without it", it)
            supabase.allRows<CalvingRowDto>("calvings", Columns.raw(CALVINGS_WITH_CALVES))
        }.getOrElse { first ->
            Log.w("Calvings", "the calvings with their calves were not read, the columns of before are read", first)
            runCatching {
                supabase.allRows<CalvingRowDto>(
                    "calvings", Columns.list("id", "mother_id", "calf_id", "calved_at", "difficulty", "calf_outcome", "recorded_by", "created_at")
                )
            }.getOrElse {
                Log.w("Calvings", "the full columns of the calvings were not read, only the last calving is read", it)
                supabase.allRows<CalvingRowDto>("calvings", Columns.list("mother_id", "calved_at", "difficulty"))
            }
        }
        val byMother = rows.groupBy { it.mother_id }
        for (cow in cows) {
            //only a mother has calvings
            if (cow !is Mom) continue
            val own = byMother[cow.id] ?: continue
            //the list of the calvings of the mother (the last calving, the hard ones and her calves are worked out from it by the day)
            cow.calvings = own.map { it.toCalving() }
            //an abortion is in the list but it is not a calving: it is not the last calving and not a hard one
            val calved = own.filter { CalvingOutcome.fromStored(it.calf_outcome) != CalvingOutcome.ABORTED }
            val last = calved.maxByOrNull { parseTimestampMillis(it.calved_at) ?: 0L } ?: continue
            cow.lastCalvingAt = parseTimestampMillis(last.calved_at)
            cow.lastCalvingDifficulty = last.difficulty
            cow.hardCalvings = calved.count { CalvingDifficulty.isHard(it.difficulty) }
        }
    }

    /**
     * a cow, from the columns of its row: [item] holds the usual columns, the others are read from the raw row (they are not in
     * the dto, so the app also works before they exist). one place for the list that is read from the server and for a change that
     * comes from it
     */
    private fun buildCow(item: CowDto, idText: String?, createdText: String?, health: List<String>, momId: Int?): Cow {
        val cow = Cow.create(
            number = item.number,
            number_mom = item.number_mom,
            gender = item.gender,
            image_url = item.image_url,
            user_id = item.user_id,
            comment = item.comment,
            latitude = item.latitude,
            longitude = item.longitude,
            location_updated_at = item.location_updated_at,
            last_seen_at = item.last_seen_at,
            cowType = item.cow_type,
            with_mom = item.with_mom,
            isMarkedTag = item.marked_tag
        )
        if (idText != null && idText.isDigitsOnly()) {
            cow.id = idText.toInt()
        }
        if (item.corpse != null) {
            cow.isCorpse = item.corpse
        }
        if (item.marked_tag != null) {
            cow.isMarkedTag = item.marked_tag
        }
        //the number of calvings is a field of a mother only
        if (cow is Mom) cow.num_of_calvings = item.num_of_calvings
        cow.created_at = parseTimestampMillis(createdText)
        cow.mirroredHealthIssues = health
        cow.momId = momId
        return cow
    }

    //a cow from a row that came with a change from the server, or null when the row cannot be read
    fun cowFromRecord(record: JsonObject): Cow? {
        val item = runCatching { rowJson.decodeFromJsonElement(CowDto.serializer(), record) }
            .onFailure { Log.w("Realtime", "a row of a cow was not read", it) }
            .getOrNull() ?: return null
        //the health problems are a json array of codes (as text when the column is sent as text)
        val health = when (val element = record["health_issues"]) {
            is JsonArray -> element.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            is JsonPrimitive -> runCatching {
                (rowJson.parseToJsonElement(element.content) as JsonArray).mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            }.getOrDefault(emptyList())
            else -> emptyList()
        }
        return buildCow(
            item,
            record["id"]?.jsonPrimitive?.contentOrNull,
            record["created_at"]?.jsonPrimitive?.contentOrNull,
            health,
            record["mom_id"]?.jsonPrimitive?.intOrNull
        ).also {
            CowExtras.fromRecord(record).applyTo(it)
            com.israel.cowboyfriend.offline.CowPasture.overlay(db, listOf(it))
            com.israel.cowboyfriend.offline.CowGroupLink.overlay(db, listOf(it))
            com.israel.cowboyfriend.offline.CowWeaning.overlay(db, listOf(it))
            com.israel.cowboyfriend.offline.CowCandidate.overlay(db, listOf(it))
        }
    }

    companion object {
        //what is read of the calvings and of the treatments: all the columns that the classes use, and the rows of the link tables (a calving with its
        //calves, a treatment with its animals and its events) in the same request: PostgREST finds the link table by its foreign key
        private const val CALVINGS_WITH_CALVES =
            "id,mother_id,calf_id,calved_at,difficulty,calf_outcome,recorded_by,created_at,sire_id,litter_size,latitude,longitude,notes," +
                "calving_calves(calf_id)"
        private const val CALVINGS_WITH_MILK = "milk_score,$CALVINGS_WITH_CALVES"
        private const val TREATMENTS_WITH_LINKS = "*,treatment_animals(animal_id),treatment_events(event_id)"

        //a read of the calvings or the events that failed (for example without a network) does not wipe them: the ones of the list that was
        //shown before stay on the animals of the new list (found by id)
        fun keepCalvingsFromPrevious(fresh: List<Cow>, previousList: List<Cow>?) {
            val previous = previousList?.associateBy { it.id } ?: return
            for (cow in fresh) {
                val old = previous[cow.id]
                if (cow is Mom && old is Mom) {
                    cow.calvings = old.calvings
                    cow.lastCalvingAt = old.lastCalvingAt
                    cow.lastCalvingDifficulty = old.lastCalvingDifficulty
                    cow.hardCalvings = old.hardCalvings
                }
            }
        }

        fun keepEventsFromPrevious(fresh: List<Cow>, previousList: List<Cow>?) {
            val previous = previousList?.associateBy { it.id } ?: return
            for (cow in fresh) previous[cow.id]?.let { cow.events = it.events }
        }
    }
}
