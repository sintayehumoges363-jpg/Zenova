package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [JournalEntryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ZenovaDatabase : RoomDatabase() {
    abstract fun journalDao(): JournalDao

    companion object {
        @Volatile
        private var INSTANCE: ZenovaDatabase? = null

        fun getInstance(context: Context): ZenovaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ZenovaDatabase::class.java,
                    "zenova_offline.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

object StarterGuides {
    fun build(): List<JournalEntryEntity> {
        val now = System.currentTimeMillis()
        return listOf(
            JournalEntryEntity(
                id = "guide_gratitude_morning",
                title = "Three Quiet Things Before the Day Begins",
                body = "Even on busy mornings, pausing for two minutes before opening messages changes the tone of the day.\n\nTry naming three small, ordinary anchors: the warmth of a morning cup, a familiar voice, or light resting across the table. Gratitude does not need grand moments — it works best when it stays specific and honest.\n\nBecause ZENOVA stores everything locally on your device, your reflections stay available anywhere, even on slow or offline connections.",
                categoryKey = EntryCategory.GRATITUDE.key,
                moodKey = EntryMood.GRATEFUL.key,
                status = EntryStatus.PUBLISHED.name,
                isBookmarked = false,
                isSample = true,
                sampleImageKey = "gratitude",
                authorName = "ZENOVA Guide",
                createdAt = now - 86_400_000L * 2,
                updatedAt = now - 86_400_000L * 2
            ),
            JournalEntryEntity(
                id = "guide_mindfulness_walk",
                title = "Walking Slowly Without Counting Steps",
                body = "Most days ask us to measure speed, distance, and output. A mindful walk removes the scoreboard.\n\nNotice the rhythm of your breath for ten steps. Feel the texture of the path beneath your shoes, the temperature of the air, and the sounds in the distance. When a thought about tomorrow appears, label it softly as a plan and return to the next step.\n\nWhen you return, write two unhurried sentences while the quiet is still fresh.",
                categoryKey = EntryCategory.MINDFULNESS.key,
                moodKey = EntryMood.PEACEFUL.key,
                status = EntryStatus.PUBLISHED.name,
                isBookmarked = false,
                isSample = true,
                sampleImageKey = "mindfulness",
                authorName = "ZENOVA Guide",
                createdAt = now - 86_400_000L * 5,
                updatedAt = now - 86_400_000L * 5
            )
        )
    }
}
