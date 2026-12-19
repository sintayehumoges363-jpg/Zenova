package com.example.data

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class JournalRepository(private val dao: JournalDao) {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val backupAdapter = moshi.adapter(ZenovaBackupPayload::class.java).indent("  ")

    val allEntries: Flow<List<JournalEntryEntity>> = dao.observeAllEntries()

    suspend fun ensureStarterGuides(alreadySeeded: Boolean, markSeeded: suspend () -> Unit) {
        if (!alreadySeeded) {
            if (dao.countAll() == 0) {
                dao.upsertEntries(StarterGuides.build())
            }
            markSeeded()
        }
    }

    suspend fun upsert(entry: JournalEntryEntity) {
        dao.upsertEntry(entry.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun upsertImportedEntries(entries: List<JournalEntryEntity>) {
        if (entries.isNotEmpty()) {
            dao.upsertEntries(entries)
        }
    }

    suspend fun setBookmarked(id: String, bookmarked: Boolean) {
        dao.setBookmarked(id, bookmarked)
    }

    suspend fun deleteEntry(entry: JournalEntryEntity) {
        ImageCompressor.deleteLocalFile(entry.localImagePath)
        dao.deleteById(entry.id)
    }

    suspend fun getById(id: String): JournalEntryEntity? = dao.getEntryById(id)

    suspend fun buildExportJson(
        entries: List<JournalEntryEntity>,
        profileName: String,
        profileEmail: String
    ): String = withContext(Dispatchers.Default) {
        val dtos = entries
            .filterNot { it.isSample }
            .map { entry ->
                BackupEntryDto(
                    id = entry.id,
                    title = entry.title,
                    body = entry.body,
                    categoryKey = entry.categoryKey,
                    moodKey = entry.moodKey,
                    status = entry.status,
                    isBookmarked = entry.isBookmarked,
                    isSample = false,
                    sampleImageKey = entry.sampleImageKey,
                    authorName = entry.authorName,
                    createdAt = entry.createdAt,
                    updatedAt = entry.updatedAt
                )
            }
        val payload = ZenovaBackupPayload(
            exportedAt = System.currentTimeMillis(),
            profileName = profileName,
            profileEmail = profileEmail,
            entries = dtos
        )
        backupAdapter.toJson(payload)
    }

    suspend fun importFromJson(json: String): Result<Int> = withContext(Dispatchers.Default) {
        runCatching {
            val payload = backupAdapter.fromJson(json)
                ?: throw IllegalArgumentException("Empty or unreadable backup file.")
            val imported = payload.entries.mapNotNull { dto ->
                if (dto.title.isBlank() && dto.body.isBlank()) return@mapNotNull null
                JournalEntryEntity(
                    id = dto.id.ifBlank { java.util.UUID.randomUUID().toString() },
                    title = dto.title.trim(),
                    body = dto.body.trim(),
                    categoryKey = EntryCategory.fromKey(dto.categoryKey).key,
                    moodKey = EntryMood.fromKey(dto.moodKey).key,
                    status = if (dto.status == EntryStatus.DRAFT.name) {
                        EntryStatus.DRAFT.name
                    } else {
                        EntryStatus.PUBLISHED.name
                    },
                    isBookmarked = dto.isBookmarked,
                    isSample = false,
                    localImagePath = null,
                    sampleImageKey = dto.sampleImageKey,
                    authorName = dto.authorName.ifBlank { "Local Writer" },
                    createdAt = if (dto.createdAt > 0L) dto.createdAt else System.currentTimeMillis(),
                    updatedAt = if (dto.updatedAt > 0L) dto.updatedAt else System.currentTimeMillis()
                )
            }
            if (imported.isNotEmpty()) {
                dao.upsertEntries(imported)
            }
            imported.size
        }
    }
}
