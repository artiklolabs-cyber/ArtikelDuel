package com.artikelduel.data

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import com.artikelduel.missions.MissionDao
import com.artikelduel.missions.MissionEntity

/**
 * One noun from the sheet. [id] is a stable hash of level+word+article+category (see SheetImport), so weaknesses
 * survive a re-sync. [rowIdx] = position in the sheet (keeps the author's category order on the map).
 */
@Entity(tableName = "nouns")
data class NounEntity(
    @PrimaryKey val id: Long, val word: String, val article: String,
    val english: String, val bengali: String, val category: String, val level: String,
    val plural: String, val iconKey: String, val rowIdx: Int,
)

/**
 * Category look & access, from the "Category | Background Image | Icon Image | Access" file.
 * [key] = normalised category name (case/space-insensitive match with the nouns); image URLs are already
 * converted to direct links (see DriveUrl); [access] is "free" or "premium".
 */
@Entity(tableName = "category_meta")
data class CategoryMetaEntity(
    @PrimaryKey val key: String, val name: String,
    val backgroundUrl: String, val iconUrl: String, val access: String, val sortIdx: Int,
) {
    val isPremium: Boolean get() = access.equals("premium", ignoreCase = true)
}

/** Best result per Journey node. Unlock state is derived from these (>= 1 star opens the next node). */
@Entity(tableName = "journey_progress")
data class JourneyProgressEntity(
    @PrimaryKey val nodeId: String,
    val stars: Int, val bestAccuracy: Int, val completedAt: Long,
)

/** Single row (id = 0): when the noun table was last replaced, from where, and how many rows. */
@Entity(tableName = "sync_meta")
data class SyncMetaEntity(
    @PrimaryKey val id: Int = 0,
    val lastSyncAt: Long, val source: String, val rowCount: Int,
)

/** Result row of the (level, category) aggregation behind the Journey Map. */
data class CategoryCountRow(val level: String, val category: String, val cnt: Int, val firstRow: Int, val iconKey: String)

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
    @ColumnInfo(defaultValue = "0") val eventTickets: Int = 0,      // Weekend PvP tickets (mission rewards)
    @ColumnInfo(defaultValue = "0") val diamonds: Int = 0,          // 1 per new Journey star (x CEFR multiplier)
)

/** One row per ability: level 0..5 and the diamond-bought stock of extra charges. */
@Entity(tableName = "ability_progress")
data class AbilityProgressEntity(@PrimaryKey val id: String, val level: Int, val diamondCharges: Int)

@Dao
interface AbilityDao {
    @Query("SELECT * FROM ability_progress") fun observeAll(): Flow<List<AbilityProgressEntity>>
    @Query("SELECT * FROM ability_progress") suspend fun all(): List<AbilityProgressEntity>
    @Query("SELECT * FROM ability_progress WHERE id = :id") suspend fun find(id: String): AbilityProgressEntity?
    @Upsert suspend fun upsert(e: AbilityProgressEntity)
}

/** One row per UNLOCKED hero (row present = unlocked). The starter hero is implicit, see CharacterRepository. */
@Entity(tableName = "character_progress")
data class CharacterProgressEntity(@PrimaryKey val id: String, val level: Int)

/** Single-row table (slot = 0) holding the equipped hero id. */
@Entity(tableName = "equipped_character")
data class EquippedCharacterEntity(@PrimaryKey val slot: Int = 0, val characterId: String)

@Dao interface NounDao {
    @Query("SELECT COUNT(*) FROM nouns") suspend fun count(): Int
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(items: List<NounEntity>)
    @Query("SELECT * FROM nouns WHERE (:category IS NULL OR category = :category) AND (:level IS NULL OR level = :level) ORDER BY rowIdx")
    suspend fun filter(category: String?, level: String?): List<NounEntity>
    @Query("SELECT * FROM nouns WHERE id IN (:ids)") suspend fun byIds(ids: Collection<Long>): List<NounEntity>
    @Query("SELECT DISTINCT category FROM nouns ORDER BY category") suspend fun categories(): List<String>
    @Query("DELETE FROM nouns") suspend fun deleteAll()
    @Query("SELECT level, category, COUNT(*) AS cnt, MIN(rowIdx) AS firstRow, MIN(iconKey) AS iconKey FROM nouns GROUP BY level, category")
    fun observeCategoryCounts(): Flow<List<CategoryCountRow>>
    @Query("SELECT level, category, COUNT(*) AS cnt, MIN(rowIdx) AS firstRow, MIN(iconKey) AS iconKey FROM nouns GROUP BY level, category")
    suspend fun categoryCounts(): List<CategoryCountRow>
}

@Dao interface CategoryMetaDao {
    @Query("SELECT * FROM category_meta ORDER BY sortIdx") fun observeAll(): Flow<List<CategoryMetaEntity>>
    @Query("SELECT * FROM category_meta ORDER BY sortIdx") suspend fun all(): List<CategoryMetaEntity>
    @Query("DELETE FROM category_meta") suspend fun deleteAll()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(rows: List<CategoryMetaEntity>)
}

@Dao interface JourneyDao {
    @Query("SELECT * FROM journey_progress") fun observe(): Flow<List<JourneyProgressEntity>>
    @Query("SELECT * FROM journey_progress") suspend fun all(): List<JourneyProgressEntity>
    @Query("SELECT * FROM journey_progress WHERE nodeId = :id") suspend fun find(id: String): JourneyProgressEntity?
    @Upsert suspend fun upsert(e: JourneyProgressEntity)
}

@Dao interface SyncMetaDao {
    @Query("SELECT * FROM sync_meta WHERE id = 0") suspend fun get(): SyncMetaEntity?
    @Upsert suspend fun upsert(e: SyncMetaEntity)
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
        JourneyProgressEntity::class, SyncMetaEntity::class, CategoryMetaEntity::class,
        MissionEntity::class, AbilityProgressEntity::class,
    ],
    version = 6, exportSchema = false,
)
abstract class DuelDatabase : RoomDatabase() {
    abstract fun nounDao(): NounDao
    abstract fun weaknessDao(): WeaknessDao
    abstract fun statsDao(): StatsDao
    abstract fun characterDao(): CharacterDao
    abstract fun journeyDao(): JourneyDao
    abstract fun syncMetaDao(): SyncMetaDao
    abstract fun categoryMetaDao(): CategoryMetaDao
    abstract fun missionDao(): MissionDao
    abstract fun abilityDao(): AbilityDao
}

/** v1 -> v2: adds hero progression. Existing coins / weaknesses / nouns are untouched. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `character_progress` (`id` TEXT NOT NULL, `level` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `equipped_character` (`slot` INTEGER NOT NULL, `characterId` TEXT NOT NULL, PRIMARY KEY(`slot`))")
    }
}

/**
 * v2 -> v3: the noun table becomes a sheet cache (new columns, stable ids) and the journey tables appear.
 * Old demo nouns are dropped (they are re-imported from the bundled/synced sheet) and the weakness list is
 * cleared because its card ids referred to those demo rows. Coins, XP and heroes are untouched.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE IF EXISTS `nouns`")
        db.execSQL("CREATE TABLE IF NOT EXISTS `nouns` (`id` INTEGER NOT NULL, `word` TEXT NOT NULL, `article` TEXT NOT NULL, `english` TEXT NOT NULL, `bengali` TEXT NOT NULL, `category` TEXT NOT NULL, `level` TEXT NOT NULL, `plural` TEXT NOT NULL, `iconKey` TEXT NOT NULL, `rowIdx` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("DELETE FROM `weaknesses`")
        db.execSQL("CREATE TABLE IF NOT EXISTS `journey_progress` (`nodeId` TEXT NOT NULL, `stars` INTEGER NOT NULL, `bestAccuracy` INTEGER NOT NULL, `completedAt` INTEGER NOT NULL, PRIMARY KEY(`nodeId`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `sync_meta` (`id` INTEGER NOT NULL, `lastSyncAt` INTEGER NOT NULL, `source` TEXT NOT NULL, `rowCount` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    }
}

/**
 * v3 -> v4: category look/access table. Journey node ids gained a "_p<N>" part suffix for the multi-part
 * stages of A2 / B1 / B2 (A1 keeps its ids), so existing stars on those zones move to part 1.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `category_meta` (`key` TEXT NOT NULL, `name` TEXT NOT NULL, `backgroundUrl` TEXT NOT NULL, `iconUrl` TEXT NOT NULL, `access` TEXT NOT NULL, `sortIdx` INTEGER NOT NULL, PRIMARY KEY(`key`))")
        db.execSQL("UPDATE `journey_progress` SET `nodeId` = `nodeId` || '_p1' WHERE `nodeId` NOT LIKE 'A1\\_%' ESCAPE '\\' AND `nodeId` NOT LIKE '%\\_boss' ESCAPE '\\'")
    }
}

/**
 * v4 -> v5: Daily / Weekly missions table and the Event Ticket balance (new column on player_stats, 0 for everyone).
 * Coins, XP, heroes and journey stars are untouched.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `missions` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `kind` TEXT NOT NULL, `target` INTEGER NOT NULL, `progress` INTEGER NOT NULL, `rewardCoins` INTEGER NOT NULL, `rewardTickets` INTEGER NOT NULL, `claimed` INTEGER NOT NULL, `resetAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("ALTER TABLE `player_stats` ADD COLUMN `eventTickets` INTEGER NOT NULL DEFAULT 0")
    }
}

/** v5 -> v6: diamonds balance + ability levels / diamond charges. Everything else is untouched. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `player_stats` ADD COLUMN `diamonds` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE TABLE IF NOT EXISTS `ability_progress` (`id` TEXT NOT NULL, `level` INTEGER NOT NULL, `diamondCharges` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    }
}
