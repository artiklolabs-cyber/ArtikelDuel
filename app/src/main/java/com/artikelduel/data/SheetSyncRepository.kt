package com.artikelduel.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

enum class SyncState { Idle, Syncing, Synced, Offline, Error }

/** What the map header pill shows. [message] carries details ("12 invalid rows skipped", error text...). */
data class SyncStatus(
    val state: SyncState = SyncState.Idle,
    val wordCount: Int = 0,
    val lastSyncAt: Long? = null,
    val source: String = "",
    val message: String? = null,
)

/**
 * Keeps the Room `nouns` cache in step with the Google Sheet:
 *  - [autoSync] on app launch (throttled), [refresh] on demand, [importFrom] for a local CSV file,
 *  - bundled `assets/german_nouns_fallback.csv` seeds a first offline launch,
 *  - a failed / suspicious download never touches the cache, so the game always stays playable offline.
 * Plain HttpURLConnection (no extra dependency): one GET of ~1 MB.
 */
class SheetSyncRepository(
    private val context: Context,
    private val db: DuelDatabase,
    private val sheetUrl: String = DEFAULT_SHEET_URL,
    private val categoryUrl: String = DEFAULT_CATEGORY_URL,
) {
    private val seedLock = Mutex()
    private val syncLock = Mutex()
    private val _status = MutableStateFlow(SyncStatus())
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    /** Guarantees the nouns table is not empty (bundled CSV on a fresh install). Cheap when already filled. */
    suspend fun ensureSeeded(): Unit = seedLock.withLock {
        if (db.nounDao().count() > 0) return@withLock
        try {
            val parsed = withContext(Dispatchers.IO) {
                context.assets.open(ASSET_FALLBACK).bufferedReader(Charsets.UTF_8).use { SheetParser.parse(it) }
            }
            replaceAll(parsed, SOURCE_BUNDLED)
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) {
            _status.update { it.copy(state = SyncState.Error, message = "Could not load bundled words: ${e.message}") }
        }
    }

    /** App launch: seed if needed, then pull the sheet unless it was synced recently. */
    suspend fun autoSync() {
        ensureSeeded()
        syncLock.withLock {
            val meta = db.syncMetaDao().get()
            val fresh = meta != null && meta.source == SOURCE_SHEET && System.currentTimeMillis() - meta.lastSyncAt < THROTTLE_MS
            if (fresh) {
                restoreStatus(meta)
                if (db.categoryMetaDao().all().isEmpty()) syncCategoryMeta()      // category file never loaded yet
                return
            }
            if (meta != null) restoreStatus(meta)
            syncFromSheet()
        }
    }

    /** Manual refresh (map header). Returns true when the sheet was downloaded and stored. */
    suspend fun refresh(): Boolean = syncLock.withLock { syncFromSheet() }

    /**
     * Import a CSV the user picked from device storage (works fully offline). The header decides what it is:
     * the noun list (German / Article / Category ...) or the category file (Category / Background Image / Access).
     */
    suspend fun importFrom(uri: Uri): Boolean = syncLock.withLock {
        _status.update { it.copy(state = SyncState.Syncing, message = null) }
        try {
            val text = withContext(Dispatchers.IO) {
                val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open the selected file.")
                input.bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
            var firstRow: List<String> = emptyList()
            CsvParser.parse(java.io.StringReader(text.take(4_000))) { if (firstRow.isEmpty()) firstRow = it }
            if (CategoryMetaParser.looksLikeMeta(firstRow)) {
                val meta = CategoryMetaParser.parse(java.io.StringReader(text))
                if (meta.rows.isEmpty()) throw SheetSchemaException("No categories found in that file.")
                db.withTransaction { db.categoryMetaDao().deleteAll(); db.categoryMetaDao().insertAll(meta.rows) }
                prefetchImages(meta.rows)
                _status.update { it.copy(state = SyncState.Synced, message = "${meta.rows.size} categories imported") }
            } else {
                val parsed = SheetParser.parse(java.io.StringReader(text))
                if (parsed.nouns.isEmpty()) throw SheetSchemaException("No valid rows found in that file.")
                replaceAll(parsed, SOURCE_FILE)
            }
            true
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) { fail(e); false }
    }

    // ── internals ──

    private suspend fun syncFromSheet(): Boolean {
        _status.update { it.copy(state = SyncState.Syncing, message = null) }
        return try {
            val parsed = withContext(Dispatchers.IO) { download() }
            val existing = db.nounDao().count()
            if (parsed.nouns.size < MIN_ROWS || (existing > 0 && parsed.nouns.size < existing / 2)) {
                throw SheetSchemaException("The sheet returned only ${parsed.nouns.size} valid words; kept the cached ones.")
            }
            replaceAll(parsed, SOURCE_SHEET)
            syncCategoryMeta()                       // best effort: never fails the word sync
            true
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) { fail(e); false }
    }

    /**
     * Category look + access file (Drive CSV): stores direct image URLs in Room and warms Coil's disk cache so the
     * card backgrounds / icons also show offline. Problems only leave a message; the previous cache stays.
     */
    private suspend fun syncCategoryMeta() {
        try {
            val parsed = withContext(Dispatchers.IO) { openMeta { CategoryMetaParser.parse(it) } }
            if (parsed.rows.isEmpty()) return
            db.withTransaction { db.categoryMetaDao().deleteAll(); db.categoryMetaDao().insertAll(parsed.rows) }
            prefetchImages(parsed.rows)
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) {
            _status.update { it.copy(message = "Category images: ${e.message ?: e.javaClass.simpleName}") }
        }
    }

    private fun <T> openMeta(block: (java.io.Reader) -> T): T {
        val raw = categoryUrl
        val url = if (raw.contains("drive.google.com")) DriveUrl.toDownloadUrl(raw) else SheetUrl.toCsvExport(raw)
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000; conn.readTimeout = 30_000; conn.instanceFollowRedirects = true
        try {
            if (conn.responseCode !in 200..299) throw IOException("category file HTTP ${conn.responseCode}")
            if (conn.contentType.orEmpty().contains("text/html", ignoreCase = true)) {
                throw IOException("category file is not public (Anyone with the link can view)")
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use(block)
        } finally { conn.disconnect() }
    }

    /** Background + icon of every category go into Coil's disk cache (fire and forget). */
    private fun prefetchImages(rows: List<CategoryMetaEntity>) {
        val loader = context.imageLoader
        rows.flatMap { listOf(it.backgroundUrl, it.iconUrl) }.filter { it.startsWith("http") }.distinct().forEach { u ->
            loader.enqueue(ImageRequest.Builder(context).data(u).build())
        }
    }

    private fun download(): ParsedSheet {
        val conn = URL(SheetUrl.toCsvExport(sheetUrl)).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("Accept", "text/csv,*/*")
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("Sheet request failed (HTTP $code). Is link sharing on?")
            if (conn.contentType.orEmpty().contains("text/html", ignoreCase = true)) {
                throw IOException("The sheet is not public: set sharing to \"Anyone with the link can view\".")
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { SheetParser.parse(it) }
        } finally {
            conn.disconnect()
        }
    }

    /** One transaction: old words out, new words + sync stamp in. Weakness rows stay valid (stable ids). */
    private suspend fun replaceAll(p: ParsedSheet, source: String) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.nounDao().deleteAll()
            db.nounDao().insertAll(p.nouns)
            db.syncMetaDao().upsert(SyncMetaEntity(0, now, source, p.nouns.size))
        }
        _status.value = SyncStatus(
            SyncState.Synced, p.nouns.size, now, source,
            if (p.skipped > 0) "${p.skipped} invalid rows skipped" else null,
        )
    }

    private suspend fun restoreStatus(meta: SyncMetaEntity?) {
        val count = meta?.rowCount ?: db.nounDao().count()
        _status.update { it.copy(state = SyncState.Synced, wordCount = count, lastSyncAt = meta?.lastSyncAt, source = meta?.source.orEmpty(), message = null) }
    }

    /** Network problems => "Offline, using cache"; anything else => Error. The cache is never cleared on failure. */
    private suspend fun fail(e: Exception) {
        val count = db.nounDao().count()
        val meta = db.syncMetaDao().get()
        val offline = e is IOException
        _status.value = SyncStatus(
            state = if (offline) SyncState.Offline else SyncState.Error,
            wordCount = count, lastSyncAt = meta?.lastSyncAt, source = meta?.source.orEmpty(),
            message = e.message ?: e.javaClass.simpleName,
        )
    }

    companion object {
        const val DEFAULT_SHEET_URL =
            "https://docs.google.com/spreadsheets/d/1x17IQta9le6YfGngWTwq0VMlUEHclLL5WSzgpP0U9C8/edit?usp=drivesdk"
        /** Drive CSV: Category | Background Image | Icon Image | Access. (A Google Sheets link works too.) */
        const val DEFAULT_CATEGORY_URL = "https://drive.google.com/file/d/1K8pPZQNSh6526AvLVCPmc1qk92BoOW5K/view?usp=drivesdk"
        const val ASSET_FALLBACK = "german_nouns_fallback.csv"
        const val SOURCE_SHEET = "sheet"
        const val SOURCE_FILE = "file"
        const val SOURCE_BUNDLED = "bundled"
        private const val THROTTLE_MS = 6L * 60 * 60 * 1000     // auto-sync at most every 6 h
        private const val MIN_ROWS = 200                          // anything smaller is not our dataset
    }
}
