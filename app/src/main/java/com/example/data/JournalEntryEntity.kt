package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "journal_entries")
data class JournalEntryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val body: String,
    val categoryKey: String,
    val moodKey: String,
    val status: String = EntryStatus.PUBLISHED.name,
    val isBookmarked: Boolean = false,
    val isSample: Boolean = false,
    val localImagePath: String? = null,
    val sampleImageKey: String? = null,
    val originalBytes: Long = 0L,
    val compressedBytes: Long = 0L,
    val authorName: String = "Local Writer",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val entryStatus: EntryStatus
        get() = runCatching { EntryStatus.valueOf(status) }.getOrDefault(EntryStatus.PUBLISHED)

    val category: EntryCategory
        get() = EntryCategory.fromKey(categoryKey)

    val mood: EntryMood
        get() = EntryMood.fromKey(moodKey)

    val readingMinutes: Int
        get() {
            val words = body.trim().split(Regex("\\s+")).count { it.isNotBlank() }
            return ((words / 180) + 1).coerceAtLeast(1)
        }
}
