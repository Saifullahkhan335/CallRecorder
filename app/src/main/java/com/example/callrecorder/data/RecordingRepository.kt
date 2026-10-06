package com.example.callrecorder.data

import com.example.callrecorder.recorder.RecorderState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/** Single source of truth for recordings: Room rows + the .m4a files they point to. */
class RecordingRepository(
    private val dao: RecordingDao,
    val recordingsDir: File,
) {

    /** [type] null = all sources. Newest first. */
    fun observe(type: SourceType?): Flow<List<Recording>> =
        if (type == null) dao.observeAll() else dao.observeBySource(type)

    suspend fun add(recording: Recording): Long = dao.insert(recording)

    suspend fun delete(recording: Recording) = withContext(Dispatchers.IO) {
        File(recording.filePath).delete()
        dao.deleteById(recording.id)
    }

    /** Deletes every recording and file, except one that is being written right now. */
    suspend fun clearAll() = withContext(Dispatchers.IO) {
        val active = RecorderState.state.value.filePath
        dao.getAll().forEach { File(it.filePath).delete() }
        dao.deleteAll()
        recordingsDir.listFiles()?.filter { it.absolutePath != active }?.forEach { it.delete() }
    }

    /**
     * 30-day retention: removes rows + files older than the cutoff, plus any orphaned
     * files (e.g. left behind by a crash mid-recording) that are older than the cutoff.
     * @return number of database rows removed.
     */
    suspend fun purgeExpired(now: Long = System.currentTimeMillis()): Int =
        withContext(Dispatchers.IO) {
            val cutoff = now - RETENTION_MS
            dao.getOlderThan(cutoff).forEach { File(it.filePath).delete() }
            val removed = dao.deleteOlderThan(cutoff)
            recordingsDir.listFiles()
                ?.filter { it.isFile && it.lastModified() < cutoff }
                ?.forEach { it.delete() }
            removed
        }

    companion object {
        const val RETENTION_DAYS = 30
        val RETENTION_MS: Long = TimeUnit.DAYS.toMillis(RETENTION_DAYS.toLong())
    }
}
