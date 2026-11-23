package com.artikelduel.missions

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * One row per mission template for the CURRENT period. [resetAt] is the epoch-millis when the period ends;
 * once the clock passes it the row is replaced by a fresh one (see MissionRepository.refreshExpired).
 * type / kind are stored as enum names (no TypeConverters needed).
 */
@Entity(tableName = "missions")
data class MissionEntity(
    @PrimaryKey val id: String,
    val type: String,
    val kind: String,
    val target: Int,
    val progress: Int,
    val rewardCoins: Int,
    val rewardTickets: Int,
    val claimed: Boolean,
    val resetAt: Long,
)

@Dao
interface MissionDao {
    @Query("SELECT * FROM missions") fun observeAll(): Flow<List<MissionEntity>>
    @Query("SELECT * FROM missions") suspend fun all(): List<MissionEntity>
    @Query("SELECT * FROM missions WHERE id = :id") suspend fun find(id: String): MissionEntity?
    @Upsert suspend fun upsert(e: MissionEntity)
    @Upsert suspend fun upsertAll(list: List<MissionEntity>)
}
