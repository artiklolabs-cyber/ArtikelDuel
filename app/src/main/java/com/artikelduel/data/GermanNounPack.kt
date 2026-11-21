package com.artikelduel.data

import com.artikelduel.domain.Choice
import com.artikelduel.domain.ContentPack
import com.artikelduel.domain.DuelCard

/**
 * German article pack backed by the `nouns` table, which [SheetSyncRepository] fills from the Google Sheet
 * (or the bundled CSV on a first offline launch). [ensureSeeded] runs before the first read, so the table is never empty.
 */
class GermanNounPack(
    private val dao: NounDao,
    private val ensureSeeded: suspend () -> Unit = {},
) : ContentPack {
    override val id = "de-articles"
    override val title = "Artikel Duel: Der Die Das"
    override val speechLocale = "de-DE"
    override val choices = listOf(
        Choice("der", "der", "der"), Choice("die", "die", "die"), Choice("das", "das", "das"),
    )

    override suspend fun categories(): List<String> { ensureSeeded(); return dao.categories() }
    override suspend fun levels() = listOf("A1", "A2", "B1", "B2")
    override suspend fun cards(category: String?, level: String?): List<DuelCard> {
        ensureSeeded(); return dao.filter(category, level).map { it.toCard() }
    }
    override suspend fun cardsByIds(ids: Collection<Long>): List<DuelCard> {
        ensureSeeded(); return if (ids.isEmpty()) emptyList() else dao.byIds(ids).map { it.toCard() }
    }

    private fun NounEntity.toCard() = DuelCard(
        id = id, packId = this@GermanNounPack.id, prompt = word, correctChoiceId = article,
        hints = buildMap {
            if (english.isNotEmpty()) put("en", english)
            if (bengali.isNotEmpty()) put("bn", bengali)
            if (plural.isNotEmpty()) put("plural", plural)
        },
        category = category, level = level, iconKey = iconKey,
    )
}
