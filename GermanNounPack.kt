package com.artikelduel.data

import com.artikelduel.domain.Choice
import com.artikelduel.domain.ContentPack
import com.artikelduel.domain.DuelCard

/**
 * German article pack backed by our own `nouns` table (seeded on first use).
 * When embedding in the existing app, replace the DAO calls with your existing
 * noun repository and delete SeedData: the engine never sees the difference.
 */
class GermanNounPack(private val dao: NounDao) : ContentPack {
    override val id = "de-articles"
    override val title = "Artikel Duel: Der Die Das"
    override val speechLocale = "de-DE"
    override val choices = listOf(
        Choice("der", "der", "der"), Choice("die", "die", "die"), Choice("das", "das", "das"),
    )

    override suspend fun categories(): List<String> { seed(); return dao.categories() }
    override suspend fun levels() = listOf("A1", "A2", "B1", "B2")
    override suspend fun cards(category: String?, level: String?): List<DuelCard> {
        seed(); return dao.filter(category, level).map { it.toCard() }
    }
    override suspend fun cardsByIds(ids: Collection<Long>): List<DuelCard> {
        seed(); return if (ids.isEmpty()) emptyList() else dao.byIds(ids).map { it.toCard() }
    }

    private suspend fun seed() { if (dao.count() == 0) dao.insertAll(SeedData.nouns) }

    private fun NounEntity.toCard() = DuelCard(
        id = id, packId = this@GermanNounPack.id, prompt = word, correctChoiceId = article,
        hints = mapOf("en" to english, "bn" to bengali), category = category, level = level,
    )
}

object SeedData {
    private fun n(id: Long, w: String, a: String, en: String, bn: String, c: String, l: String) =
        NounEntity(id, w, a, en, bn, c, l)

    val nouns = listOf(
        n(1, "Apfel", "der", "apple", "আপেল", "Food & Drink", "A1"),
        n(2, "Kaffee", "der", "coffee", "কফি", "Food & Drink", "A1"),
        n(3, "Käse", "der", "cheese", "পনির", "Food & Drink", "A1"),
        n(4, "Reis", "der", "rice", "ভাত", "Food & Drink", "A1"),
        n(5, "Milch", "die", "milk", "দুধ", "Food & Drink", "A1"),
        n(6, "Brot", "das", "bread", "রুটি", "Food & Drink", "A1"),
        n(7, "Wasser", "das", "water", "পানি", "Food & Drink", "A1"),
        n(8, "Gemüse", "das", "vegetables", "সবজি", "Food & Drink", "A2"),
        n(9, "Tisch", "der", "table", "টেবিল", "Home", "A1"),
        n(10, "Schlüssel", "der", "key", "চাবি", "Home", "A1"),
        n(11, "Küche", "die", "kitchen", "রান্নাঘর", "Home", "A1"),
        n(12, "Tasche", "die", "bag", "ব্যাগ", "Home", "A1"),
        n(13, "Haus", "das", "house", "বাড়ি", "Home", "A1"),
        n(14, "Schule", "die", "school", "স্কুল", "Daily Life", "A1"),
        n(15, "Zeit", "die", "time", "সময়", "Daily Life", "A1"),
        n(16, "Familie", "die", "family", "পরিবার", "Daily Life", "A1"),
        n(17, "Kind", "das", "child", "শিশু", "Daily Life", "A1"),
        n(18, "Wetter", "das", "weather", "আবহাওয়া", "Daily Life", "A2"),
        n(19, "Erfahrung", "die", "experience", "অভিজ্ঞতা", "Daily Life", "B1"),
        n(20, "Vorteil", "der", "advantage", "সুবিধা", "Daily Life", "B1"),
        n(21, "Ergebnis", "das", "result", "ফলাফল", "Daily Life", "B1"),
        n(22, "Entwicklung", "die", "development", "উন্নয়ন", "Daily Life", "B2"),
        n(23, "Bahnhof", "der", "train station", "রেলস্টেশন", "Travel", "A1"),
        n(24, "Straße", "die", "street", "রাস্তা", "Travel", "A1"),
        n(25, "Arzt", "der", "doctor", "ডাক্তার", "Health", "A1"),
        n(26, "Gesundheit", "die", "health", "স্বাস্থ্য", "Health", "A2"),
        n(27, "Übergewicht", "das", "overweight", "অতিরিক্ত ওজন", "Health", "B2"),
        n(28, "Hund", "der", "dog", "কুকুর", "Nature", "A1"),
        n(29, "Katze", "die", "cat", "বিড়াল", "Nature", "A1"),
        n(30, "Umwelt", "die", "environment", "পরিবেশ", "Nature", "B1"),
    )
}
