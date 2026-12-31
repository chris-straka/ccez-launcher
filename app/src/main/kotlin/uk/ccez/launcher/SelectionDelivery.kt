package uk.ccez.launcher

import android.net.ConnectivityManager
import android.net.Network
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import uk.ccez.keys.core.WordStatus
import uk.ccez.words.client.OfflineAnswer
import uk.ccez.words.client.OfflineWords
import uk.ccez.words.client.Reading
import uk.ccez.words.client.Selection

internal fun SentenceSelection.query() = Selection(lang, term, sentence, start, translation)
internal fun SentenceReading.expected() = Reading(word, meaning, status.name.lowercase())

// A status write can race a reconnect. Serialize delivery, never enqueue or UI updates.
private val delivery = Mutex()

/** Direct readings belong to Words. Give its signed result a chance to
 * reach the server before saving. Never invoke a model from a retry. */
internal suspend fun ReviewTools.deliver(
    edit: PendingSelection,
    sync: suspend (Selection) -> OfflineAnswer? = { OfflineWords.sync(App.instance, it) },
    invalidate: suspend (Selection, Reading) -> Unit = { query, shown ->
        OfflineWords.invalidate(App.instance, query, shown)
    },
): ReviewTools.SelectionSave? = delivery.withLock {
    if (edits.pending(edit.tap) != edit) return@withLock null
    val query = edit.tap.query()
    val synced = if (edit.direct) sync(query) else null
    val changed = synced?.source == "cache" &&
        (synced.word != edit.shown?.word || synced.meaning != edit.shown?.meaning)
    if (edits.pending(edit.tap) != edit) return@withLock null
    val result = if (changed) ReviewTools.SelectionSave(preview(edit.tap).reading, changed = true)
        else saveSelection(edit.tap, edit.target, edit.shown, edit.at)
    if (result.retryable) return@withLock result
    if (!edits.complete(edit)) return@withLock null
    if (result.changed && edit.shown != null) invalidate(query, edit.shown.expected())
    result
}

/** An edit already tried its first send. Resume after an actual network
 * transition or opening Home, without an idle timer or Internet probe. */
internal object SelectionDelivery {
    private val drain = Mutex()

    fun watch(app: App) {
        val networks = app.getSystemService(ConnectivityManager::class.java) ?: return
        runCatching {
            networks.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { retry(app) }
            })
        }
    }

    fun retry(app: App) {
        app.scope.launch {
            if (!drain.tryLock()) return@launch
            try {
                val server = (app.settings.get("words.server") as? String)?.trim()?.trimEnd('/')
                if (server.isNullOrEmpty()) return@launch
                val tools = ReviewTools(app.filesDir, app.cacheDir, server)
                var completed = false
                for (edit in tools.edits.list()) {
                    val result = tools.deliver(edit) ?: continue
                    if (result.retryable) break
                    completed = true
                }
                if (completed) {
                    WordSync.vocabularyChanged()
                    WordSync.soon(app, 0)
                }
            } finally {
                drain.unlock()
            }
        }
    }
}

internal val OfflineAnswer.confirmed: Boolean
    get() = word != null && (source == "cache" || source == "direct")

internal fun OfflineAnswer.asReading(status: WordStatus): SentenceReading? =
    if (confirmed) SentenceReading(requireNotNull(word), meaning, status) else null
