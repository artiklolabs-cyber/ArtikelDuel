package com.artikelduel.data

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "nouns")
data class NounEntity(
    @PrimaryKey val id: Long, val word: String, val article: String,
    val english: String, val bengali: String, val category: String, val level: String,
)

/** A card the player got wrong. Removed after 3 correct answers in a row ("mastered"). */
@Entity(tableName = "weaknesses", primaryKeys = ["packId", "cardId"])
data class WeaknessEntity(
    val packId: String, val cardId: Long,
    val missCount: Int, val correctStreak: Int, val lastMissedAt: Long,
)

@Entity(tableName = "player_stats")
data class PlayerStatsEntity(
    @PrimaryKey val id: Int = 0,
    val coins: Int = 0, val xp: Int = 0, val highScore: Int = 0,
    val duels: Int = 0, val bestCombo: Int = 0,
)

/** One row per UNLOCKED hero (row present = unlocked). The starter hero is implicit, see CharacterRepository. */
@Entity(tableName = "character_progress")
data class CharacterProgressEntity(@PrimaryKey val id: String, val level: Int)

/** Single-row table (slot = 0) holding the equipped hero id. */
@Entity(tableName = "equipped_character")
data class EquippedCharacterEntity(@PrimaryKey val slot: Int = 0, val characterId: String)

@Dao interface NounDao {
    @Query("SELECT COUNT(*) FROM nouns") suspend fun count(): Int
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(items: List<NounEntity>)
    @Query("SELECT * FROM nouns WHERE (:category IS NULL OR category = :category) AND (:level IS NULL OR level = :level)")
    suspend fun filter(category: String?, level: String?): List<NounEntity>
    @Query("SELECT * FROM nouns WHERE id IN (:ids)") suspend fun byIds(ids: Collection<Long>): List<NounEntity>
    @Query("SELECT DISTINCT category FROM nouns ORDER BY category") suspend fun categories(): List<String>
}

@Dao interface WeaknessDao {
    @Query("SELECT * FROM weaknesses WHERE packId = :packId ORDER BY missCount DESC, lastMissedAt DESC")
    suspend fun all(packId: String): List<WeaknessEntity>
    @Query("SELECT COUNT(*) FROM weaknesses WHERE packId = :packId") fun count(packId: String): Flow<Int>
    @Query("SELECT * FROM weaknesses WHERE packId = :packId AND cardId = :cardId")
    suspend fun find(packId: String, cardId: Long): WeaknessEntity?
    @Upsert suspend fun upsert(w: WeaknessEntity)
    @Query("DELETE FROM weaknesses WHERE packId = :packId AND cardId = :cardId")
    suspend fun delete(packId: String, cardId: Long)
}

@Dao interface StatsDao {
    @Query("SELECT * FROM player_stats WHERE id = 0") fun observe(): Flow<PlayerStatsEntity?>
    @Query("SELECT * FROM player_stats WHERE id = 0") suspend fun get(): PlayerStatsEntity?
    @Upsert suspend fun upsert(s: PlayerStatsEntity)
}

@Dao interface CharacterDao {
    @Query("SELECT * FROM character_progress") fun observeProgress(): Flow<List<CharacterProgressEntity>>
    @Query("SELECT * FROM character_progress") suspend fun progress(): List<CharacterProgressEntity>
    @Upsert suspend fun upsert(e: CharacterProgressEntity)
    @Query("SELECT characterId FROM equipped_character WHERE slot = 0") fun observeEquipped(): Flow<String?>
    @Query("SELECT characterId FROM equipped_character WHERE slot = 0") suspend fun equipped(): String?
    @Upsert suspend fun setEquipped(e: EquippedCharacterEntity)
}

@Database(
    entities = [
        NounEntity::class, WeaknessEntity::class, PlayerStatsEntity::class,
        CharacterProgressEntity::class, EquippedCharacterEntity::class,
    ],
    version = 2, exportSchema = false,
)
abstract class DuelDatabase : RoomDatabase() {
    abstract fun nounDao(): NounDao
    abstract fun weaknessDao(): WeaknessDao
    abstract fun statsDao(): StatsDao
    abstract fun characterDao(): CharacterDao
}

/** v1 -> v2: adds hero progression. Existing coins / weaknesses / nouns are untouched. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `character_progress` (`id` TEXT NOT NULL, `level` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `equipped_character` (`slot` INTEGER NOT NULL, `characterId` TEXT NOT NULL, PRIMARY KEY(`slot`))")
    }
}
