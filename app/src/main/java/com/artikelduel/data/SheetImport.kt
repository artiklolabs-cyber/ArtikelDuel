package com.artikelduel.data

import java.io.BufferedReader
import java.io.Reader

/** Turns a Google Sheets link into its direct CSV export endpoint. */
object SheetUrl {
    private val ID = Regex("/spreadsheets/d/([a-zA-Z0-9_-]+)")
    private val GID = Regex("[#&?]gid=(\\d+)")

    /**
     * ".../d/<id>/edit?usp=drivesdk" -> ".../d/<id>/export?format=csv" (keeps "gid=" when the link points at a tab).
     * Anything that is not a Sheets link is returned unchanged, so a plain CSV URL also works.
     */
    fun toCsvExport(url: String, format: String = "csv"): String {
        val id = ID.find(url)?.groupValues?.get(1) ?: return url
        val gid = GID.find(url)?.groupValues?.get(1)
        return "https://docs.google.com/spreadsheets/d/$id/export?format=$format" + (gid?.let { "&gid=$it" } ?: "")
    }
}

/**
 * Small RFC-4180 CSV reader: quoted fields, "" escapes, commas and newlines inside quotes, CRLF/LF, BOM.
 * Streams row by row, so the ~1 MB sheet never needs a second copy in memory.
 */
object CsvParser {
    fun parse(source: Reader, onRow: (List<String>) -> Unit) {
        val reader = if (source is BufferedReader) source else BufferedReader(source)
        val row = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var quoteSeen = false        // inside quotes: previous char was a quote (closing, or first half of "")
        var first = true

        fun endField() { row += field.toString(); field.setLength(0) }
        fun endRow() {
            endField()
            if (!(row.size == 1 && row[0].isEmpty())) onRow(ArrayList(row))   // skip blank lines
            row.clear()
        }

        var c = reader.read()
        while (c != -1) {
            val ch = c.toChar()
            if (first) {
                first = false
                if (ch == '\uFEFF') { c = reader.read(); continue }          // UTF-8 BOM
            }
            if (inQuotes) {
                if (quoteSeen) {
                    quoteSeen = false
                    if (ch == '"') { field.append('"'); c = reader.read(); continue }   // "" -> literal quote
                    inQuotes = false                                                    // it was the closing quote
                } else {
                    if (ch == '"') quoteSeen = true else field.append(ch)
                    c = reader.read(); continue
                }
            }
            when (ch) {
                '"' -> if (field.isEmpty()) inQuotes = true else field.append(ch)
                ',' -> endField()
                '\n' -> endRow()
                '\r' -> {}
                else -> field.append(ch)
            }
            c = reader.read()
        }
        if (field.isNotEmpty() || row.isNotEmpty() || quoteSeen) endRow()
    }
}

/** Header mapping: tolerant to case, spaces and common synonyms ("Bangla" vs "Bengali" Meaning, ...). */
class SheetColumns(
    val level: Int, val german: Int, val article: Int, val bengali: Int, val english: Int, val category: Int,
    val plural: Int, val icon: Int,                       // -1 = column not present
) {
    companion object {
        private val aliases = mapOf(
            "level" to listOf("level", "cefr", "cefrlevel"),
            "german" to listOf("german", "germannoun", "noun", "word", "deutsch"),
            "article" to listOf("article", "artikel"),
            "bengali" to listOf("banglameaning", "bengalimeaning", "bangla", "bengali"),
            "english" to listOf("englishmeaning", "english"),
            "category" to listOf("category", "kategorie", "topic"),
            "plural" to listOf("pluralform", "plural"),
            "icon" to listOf("categoryimage", "categoryicon", "iconkey", "icon", "image"),
        )

        private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

        /** Returns null when a required column is missing; [missing] then lists them for the error message. */
        fun from(header: List<String>, missing: MutableList<String> = mutableListOf()): SheetColumns? {
            val h = header.map(::norm)
            fun find(key: String) = aliases.getValue(key).firstNotNullOfOrNull { a -> h.indexOf(a).takeIf { it >= 0 } } ?: -1
            val keys = listOf("level", "german", "article", "bengali", "english", "category", "plural", "icon")
            val cols = IntArray(keys.size) { find(keys[it]) }
            // required: level, german, article, category
            listOf("level" to 0, "german" to 1, "article" to 2, "category" to 5).forEach { (name, i) -> if (cols[i] < 0) missing += name }
            if (missing.isNotEmpty()) return null
            return SheetColumns(cols[0], cols[1], cols[2], cols[3], cols[4], cols[5], cols[6], cols[7])
        }
    }
}

class SheetSchemaException(message: String) : Exception(message)

/** Result of parsing a whole sheet. [skipped] = rows dropped as invalid (bad article/level, blank noun...). */
data class ParsedSheet(val nouns: List<NounEntity>, val skipped: Int)

object SheetParser {
    private val LEVELS = setOf("A1", "A2", "B1", "B2")
    private val ARTICLES = setOf("der", "die", "das")

    fun parse(reader: Reader): ParsedSheet {
        var cols: SheetColumns? = null
        val byId = LinkedHashMap<Long, NounEntity>()
        var skipped = 0
        var rowNo = 0

        CsvParser.parse(reader) { r ->
            val c = cols
            if (c == null) {
                val missing = mutableListOf<String>()
                cols = SheetColumns.from(r, missing)
                    ?: throw SheetSchemaException("Missing column(s): ${missing.joinToString()}. Expected: Level, German, Article, Category (+ meanings).")
                return@parse
            }
            fun cell(i: Int) = if (i in r.indices) r[i].trim() else ""
            val level = cell(c.level).uppercase()
            val word = cell(c.german)
            val article = cell(c.article).lowercase()
            val category = cell(c.category)
            if (level !in LEVELS || word.isEmpty() || article !in ARTICLES || category.isEmpty()) { skipped++; return@parse }

            val id = stableId(level, word, article, category)
            if (id in byId) { skipped++; return@parse }                       // exact duplicate row
            val plural = cell(c.plural).takeUnless { it.isEmpty() || it.equals("no plural", ignoreCase = true) }.orEmpty()
            byId[id] = NounEntity(
                id = id, word = word, article = article, english = cell(c.english), bengali = cell(c.bengali),
                category = category, level = level, plural = plural, iconKey = cell(c.icon), rowIdx = rowNo++,
            )
        }
        if (cols == null) throw SheetSchemaException("The file is empty or has no header row.")
        return ParsedSheet(byId.values.toList(), skipped)
    }

    /**
     * FNV-1a 64-bit of "level|word|article|category": same entry => same id after every sync, so weaknesses survive.
     * The article is part of the key on purpose: e.g. "der Untertitel" and "die Untertitel" are two real, different cards.
     */
    fun stableId(level: String, word: String, article: String, category: String): Long {
        var h = -0x340d631b7bdddcdbL                    // FNV offset basis (0xcbf29ce484222325)
        for (ch in "$level|$word|$article|$category") {
            h = h xor ch.code.toLong()
            h *= 0x100000001b3L
        }
        return h and Long.MAX_VALUE
    }
}

/** Google Drive link helpers: share links -> direct image / download endpoints. */
object DriveUrl {
    private val FILE_ID = Regex("/file/d/([a-zA-Z0-9_-]+)")
    private val QUERY_ID = Regex("[?&]id=([a-zA-Z0-9_-]+)")

    fun fileId(url: String): String? = FILE_ID.find(url)?.groupValues?.get(1) ?: QUERY_ID.find(url)?.groupValues?.get(1)

    /**
     * ".../file/d/<ID>/view?usp=..." -> "https://drive.google.com/uc?export=view&id=<ID>" (what Coil can load).
     * Non-Drive links (any other https image) are returned as they are; blank stays blank.
     */
    fun toImageUrl(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return ""
        val isDrive = t.contains("drive.google.com") || t.contains("docs.google.com")
        val id = if (isDrive) fileId(t) else null
        return if (id != null) "https://drive.google.com/uc?export=view&id=$id" else t
    }

    /** Raw file download (used for the category CSV that lives in Drive). */
    fun toDownloadUrl(url: String): String {
        if (!url.contains("drive.google.com")) return url
        return fileId(url)?.let { "https://drive.google.com/uc?export=download&id=$it" } ?: url
    }
}

/** Case/space-insensitive key so "Food & Drinks" in the nouns matches "food & drinks " in the category file. */
fun categoryKey(name: String): String = name.trim().lowercase().replace(Regex("\\s+"), " ")

data class ParsedMeta(val rows: List<CategoryMetaEntity>, val skipped: Int)

/**
 * Parser for the category file: "Category | Background Image | Icon Image | Access" (header names are matched
 * loosely). Image cells may hold Drive /file/d/<ID>/view links; they are converted to direct URLs here.
 * Missing image columns are fine; Access defaults to Free.
 */
object CategoryMetaParser {
    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
    private val CATEGORY = listOf("category", "kategorie", "name")
    private val BACKGROUND = listOf("backgroundimage", "background", "bgimage", "bg", "cardbackground")
    private val ICON = listOf("iconimage", "icon", "categoryicon", "iconkey", "badge")
    private val ACCESS = listOf("access", "plan", "tier", "type")

    /** True when this header row looks like the category file (not the noun list). */
    fun looksLikeMeta(header: List<String>): Boolean {
        val h = header.map(::norm)
        return h.any { it in BACKGROUND || it in ACCESS } && h.none { it == "german" || it == "germannoun" }
    }

    fun parse(reader: Reader): ParsedMeta {
        var cat = -1; var bg = -1; var icon = -1; var acc = -1
        var header = true
        val byKey = LinkedHashMap<String, CategoryMetaEntity>()
        var skipped = 0
        CsvParser.parse(reader) { r ->
            if (header) {
                header = false
                val h = r.map(::norm)
                fun find(names: List<String>) = names.firstNotNullOfOrNull { n -> h.indexOf(n).takeIf { it >= 0 } } ?: -1
                cat = find(CATEGORY); bg = find(BACKGROUND); icon = find(ICON); acc = find(ACCESS)
                if (cat < 0) throw SheetSchemaException("The category file needs a \"Category\" column.")
                return@parse
            }
            fun cell(i: Int) = if (i in r.indices) r[i].trim() else ""
            val name = cell(cat)
            if (name.isEmpty()) { skipped++; return@parse }
            val access = when (cell(acc).lowercase()) { "premium", "paid", "pro", "vip" -> "premium" else -> "free" }
            byKey[categoryKey(name)] = CategoryMetaEntity(
                key = categoryKey(name), name = name,
                backgroundUrl = DriveUrl.toImageUrl(cell(bg)), iconUrl = DriveUrl.toImageUrl(cell(icon)),
                access = access, sortIdx = byKey.size,
            )
        }
        if (header) throw SheetSchemaException("The category file is empty.")
        return ParsedMeta(byKey.values.toList(), skipped)
    }
}
