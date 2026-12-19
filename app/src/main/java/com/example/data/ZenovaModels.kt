package com.example.data

import com.squareup.moshi.JsonClass

enum class ZenovaTab {
    FEED,
    SAVED,
    SYNC,
    PROFILE
}

enum class EntryStatus {
    PUBLISHED,
    DRAFT
}

enum class EntryCategory(val key: String) {
    ALL("all"),
    GRATITUDE("gratitude"),
    MINDFULNESS("mindfulness"),
    REFLECTION("reflection"),
    DAILY_NOTE("daily_note"),
    NATURE("nature"),
    GOALS("goals");

    companion object {
        fun fromKey(key: String): EntryCategory =
            entries.firstOrNull { it.key == key } ?: REFLECTION

        val selectable: List<EntryCategory> =
            entries.filter { it != ALL }
    }
}

enum class EntryMood(val key: String) {
    PEACEFUL("peaceful"),
    GRATEFUL("grateful"),
    HOPEFUL("hopeful"),
    FOCUSED("focused"),
    RESTED("rested");

    companion object {
        fun fromKey(key: String): EntryMood =
            entries.firstOrNull { it.key == key } ?: PEACEFUL
    }
}

enum class AppLanguage(val code: String, val label: String) {
    EN("en", "English"),
    AM("am", "አማርኛ");

    companion object {
        fun fromCode(code: String): AppLanguage =
            entries.firstOrNull { it.code == code } ?: EN
    }
}

enum class LanguagePreference(val code: String) {
    AUTO("auto"),
    EN("en"),
    AM("am");

    fun resolve(deviceLanguageCode: String): AppLanguage = when (this) {
        EN -> AppLanguage.EN
        AM -> AppLanguage.AM
        AUTO -> if (deviceLanguageCode.startsWith("am", ignoreCase = true)) {
            AppLanguage.AM
        } else {
            AppLanguage.EN
        }
    }

    companion object {
        fun fromCode(code: String): LanguagePreference =
            entries.firstOrNull { it.code == code } ?: AUTO
    }
}

enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(key: String): ThemeMode =
            entries.firstOrNull { it.key == key } ?: LIGHT
    }
}

@JsonClass(generateAdapter = true)
data class BackupEntryDto(
    val id: String,
    val title: String,
    val body: String,
    val categoryKey: String,
    val moodKey: String,
    val status: String,
    val isBookmarked: Boolean,
    val isSample: Boolean,
    val sampleImageKey: String?,
    val mediaFileName: String? = null,
    val originalBytes: Long = 0L,
    val compressedBytes: Long = 0L,
    val authorName: String,
    val createdAt: Long,
    val updatedAt: Long
)

@JsonClass(generateAdapter = true)
data class ZenovaBackupPayload(
    val app: String = "ZENOVA",
    val schemaVersion: Int = 1,
    val exportedAt: Long,
    val profileName: String,
    val profileEmail: String,
    val entries: List<BackupEntryDto>
)

data class StorageStats(
    val totalEntries: Int = 0,
    val publishedCount: Int = 0,
    val draftCount: Int = 0,
    val savedCount: Int = 0,
    val mediaFileCount: Int = 0,
    val compressedMediaBytes: Long = 0L,
    val originalMediaBytes: Long = 0L
) {
    val savedBytes: Long
        get() = (originalMediaBytes - compressedMediaBytes).coerceAtLeast(0L)

    val savingsPercent: Int
        get() = if (originalMediaBytes > 0L) {
            ((savedBytes.toDouble() / originalMediaBytes.toDouble()) * 100.0).toInt().coerceIn(0, 99)
        } else 0
}
