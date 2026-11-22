package com.israel.cowboyfriend.offline

import android.util.Log
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.atomic.AtomicInteger

/**
 * Follows the table CowDetails on the server, so a change that is made there (by another phone of the user, or in the database)
 * reaches the list of the cows at once, while the screen is open, and not only when the list is loaded.
 *
 * it waits for the login and for a network, subscribes to the changes of the table and gives every change to the callbacks. the
 * connection comes back by itself after a break (the library joins the channel again); a change that was made during the break is
 * not sent again by the server, so every time the channel is joined again [onResync] is called and the whole list is read
 * (with afterReconnect = true). when the subscription fails (no network, the table is not enabled) it is tried again later
 */
class CowRealtime(
    private val client: () -> SupabaseClient,
    private val online: StateFlow<Boolean>,
    //a cow was added or changed on the server: the new row
    private val onUpsert: suspend (JsonObject) -> Unit,
    //a cow was deleted on the server: its id
    private val onDelete: suspend (Int) -> Unit,
    //the list may be out of date (the first join, or a join after a break): afterReconnect tells which of them it is
    private val onResync: suspend (afterReconnect: Boolean) -> Unit
) {

    //every subscription has its own channel name, so a new one never meets the leftovers of an old one
    private val channelCounter = AtomicInteger()

    /** starts following in [scope]; the job ends with the scope (or when it is cancelled) */
    fun start(scope: CoroutineScope): Job = scope.launch(Dispatchers.IO) {
        while (isActive) {
            try {
                //the changes of the table are sent only to a user that is logged in (the policy of the table), and need a network
                if (SupabaseProvider.awaitLogin()) {
                    online.first { it }
                    follow()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "the realtime connection ended", e)
            }
            delay(RETRY_MILLIS)
        }
    }

    //one subscription: runs until it is cancelled, or fails (then the caller tries again)
    private suspend fun follow(): Unit = coroutineScope {
        val supabase = client()
        val channel = supabase.channel("cow-list-" + channelCounter.incrementAndGet())
        try {
            val changes = channel.postgresChangeFlow<PostgresAction>(schema = "public") { table = "CowDetails" }
            launch {
                changes.collect { action ->
                    try {
                        when (action) {
                            is PostgresAction.Insert -> onUpsert(action.record)
                            is PostgresAction.Update -> onUpsert(action.record)
                            is PostgresAction.Delete -> action.oldRecord["id"]?.jsonPrimitive?.intOrNull?.let { onDelete(it) }
                            else -> {}
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        //one change that cannot be applied must not stop the following of the next ones
                        Log.w(TAG, "a change of a cow was not applied", e)
                    }
                }
            }
            launch {
                var joinedBefore = false
                channel.status.collect { status ->
                    if (status == RealtimeChannel.Status.SUBSCRIBED) {
                        try {
                            onResync(joinedBefore)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "the list was not read after the join", e)
                        }
                        joinedBefore = true
                    }
                }
            }
            //(withTimeoutOrNull: a timeout must not look like a cancellation of the whole following)
            withTimeoutOrNull(SUBSCRIBE_TIMEOUT_MILLIS) { channel.subscribe(blockUntilSubscribed = true) }
                ?: throw IllegalStateException("the subscription to CowDetails did not finish")
            awaitCancellation()
        } finally {
            withContext(NonCancellable) { runCatching { supabase.realtime.removeChannel(channel) } }
        }
    }

    private companion object {
        const val TAG = "CowRealtime"
        const val RETRY_MILLIS = 10_000L
        const val SUBSCRIBE_TIMEOUT_MILLIS = 30_000L
    }
}
