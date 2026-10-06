package com.example.callrecorder.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordingDao {

    @Insert
    suspend fun insert(recording: Recording): Long

    @Query("SELECT * FROM recordings ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<Recording>>

    @Query("SELECT * FROM recordings WHERE sourceType = :type ORDER BY startedAt DESC")
    fun observeBySource(type: SourceType): Flow<List<Recording>>

    @Query("SELECT * FROM recordings")
    suspend fun getAll(): List<Recording>

    @Query("SELECT * FROM recordings WHERE startedAt < :cutoff")
    suspend fun getOlderThan(cutoff: Long): List<Recording>

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM recordings WHERE startedAt < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long): Int

    @Query("DELETE FROM recordings")
    suspend fun deleteAll()
}
