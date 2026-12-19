package com.example.data

import java.util.Calendar
import java.util.Locale

data class DailyPrompt(
    val id: Int,
    val titleEn: String,
    val starterEn: String,
    val titleAm: String,
    val starterAm: String,
    val category: EntryCategory,
    val mood: EntryMood
) {
    fun title(lang: AppLanguage): String = if (lang == AppLanguage.AM) titleAm else titleEn
    fun starter(lang: AppLanguage): String = if (lang == AppLanguage.AM) starterAm else starterEn
}

data class DayRhythm(
    val dayLabel: String,
    val hasEntry: Boolean,
    val isToday: Boolean
)

data class MoodCount(
    val mood: EntryMood,
    val count: Int,
    val fraction: Float
)

data class HabitInsights(
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val entriesThisWeek: Int = 0,
    val totalWords: Int = 0,
    val last7Days: List<DayRhythm> = emptyList(),
    val moodBreakdown: List<MoodCount> = emptyList(),
    val dominantMood: EntryMood? = null
)

object DailyHabitEngine {

    val prompts: List<DailyPrompt> = listOf(
        DailyPrompt(
            id = 0,
            titleEn = "One quiet win from today",
            starterEn = "Today, something small that went well was...",
            titleAm = "የዛሬ አንድ ጸጥ ያለ ድል",
            starterAm = "ዛሬ በጥሩ ሁኔታ ያለፈ አንድ ትንሽ ነገር...",
            category = EntryCategory.GRATITUDE,
            mood = EntryMood.GRATEFUL
        ),
        DailyPrompt(
            id = 1,
            titleEn = "What deserves less worry right now?",
            starterEn = "One thing I can gently set down for tonight is...",
            titleAm = "አሁን ትንሽ ጭንቀት የሚያስፈልገው ምንድን ነው?",
            starterAm = "ለዛሬ ማታ በእርጋታ መተው የምችለው አንድ ነገር...",
            category = EntryCategory.MINDFULNESS,
            mood = EntryMood.PEACEFUL
        ),
        DailyPrompt(
            id = 2,
            titleEn = "A sound, light, or scent I noticed",
            starterEn = "When I paused for a moment today, I noticed...",
            titleAm = "ዛሬ ያስተዋልኩት ድምፅ፣ ብርሃን ወይም ጠረን",
            starterAm = "ለአፍታ ቆም ብዬ ስመለከት ያስተዋልኩት...",
            category = EntryCategory.NATURE,
            mood = EntryMood.RESTED
        ),
        DailyPrompt(
            id = 3,
            titleEn = "My clearest intention for tomorrow",
            starterEn = "Tomorrow feels lighter if I focus on just one thing:",
            titleAm = "ለነገ ያለኝ ግልጽ ሀሳብ",
            starterAm = "ነገ ቀላል እንዲሆን ትኩረት የማደርግበት አንድ ነገር:",
            category = EntryCategory.GOALS,
            mood = EntryMood.FOCUSED
        ),
        DailyPrompt(
            id = 4,
            titleEn = "Someone who made this week kinder",
            starterEn = "I want to remember a kind moment from...",
            titleAm = "ይህን ሳምንት ደግ ያደረገው ሰው",
            starterAm = "በዚህ ሳምንት የማስታውሰው የደግነት ጊዜ...",
            category = EntryCategory.GRATITUDE,
            mood = EntryMood.GRATEFUL
        ),
        DailyPrompt(
            id = 5,
            titleEn = "Three honest lines about my energy",
            starterEn = "Right now my mind feels ___, my body feels ___, and what would help most is...",
            titleAm = "ስለ ጉልበቴና ስሜቴ ሦስት ግልጽ መስመሮች",
            starterAm = "አሁን አእምሮዬ ___ ይሰማዋል፣ ሰውነቴ ___ ይሰማዋል፣ የሚረዳኝም...",
            category = EntryCategory.REFLECTION,
            mood = EntryMood.RESTED
        ),
        DailyPrompt(
            id = 6,
            titleEn = "A small lesson I am keeping",
            starterEn = "Looking back at the past few days, I learned that...",
            titleAm = "የማስቀምጠው አንድ ትንሽ ትምህርት",
            starterAm = "ባለፉት ጥቂት ቀናት ውስጥ የተማርኩት...",
            category = EntryCategory.REFLECTION,
            mood = EntryMood.HOPEFUL
        ),
        DailyPrompt(
            id = 7,
            titleEn = "Something simple I am looking forward to",
            starterEn = "Over the next few days, I am quietly looking forward to...",
            titleAm = "በቀላሉ የምጠባበቀው ነገር",
            starterAm = "በሚቀጥሉት ጥቂት ቀናት ውስጥ በደስታ የምጠባበቀው...",
            category = EntryCategory.DAILY_NOTE,
            mood = EntryMood.HOPEFUL
        ),
        DailyPrompt(
            id = 8,
            titleEn = "Where I felt most at ease today",
            starterEn = "The moment today when I felt most calm was...",
            titleAm = "ዛሬ በጣም እረፍት የተሰማኝ ጊዜ",
            starterAm = "ዛሬ በጣም ሰላምና እረፍት የተሰማኝ ጊዜ...",
            category = EntryCategory.MINDFULNESS,
            mood = EntryMood.PEACEFUL
        ),
        DailyPrompt(
            id = 9,
            titleEn = "One habit I want to protect",
            starterEn = "A small daily ritual that truly steadies me is...",
            titleAm = "ልጠብቀው የምፈልገው አንድ ልማድ",
            starterAm = "በየቀኑ የሚያረጋጋኝ አንድ ትንሽ ልማድ...",
            category = EntryCategory.GOALS,
            mood = EntryMood.FOCUSED
        )
    )

    fun promptForToday(offset: Int = 0, nowMs: Long = System.currentTimeMillis()): DailyPrompt {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val daySeed = cal.get(Calendar.YEAR) * 366 + cal.get(Calendar.DAY_OF_YEAR)
        val idx = ((daySeed + offset) % prompts.size + prompts.size) % prompts.size
        return prompts[idx]
    }

    fun computeInsights(
        entries: List<JournalEntryEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): HabitInsights {
        val userEntries = entries.filterNot { it.isSample }
        if (userEntries.isEmpty()) {
            return HabitInsights(last7Days = buildLast7Days(emptySet(), nowMs))
        }

        val activeDays = userEntries.map { dayKey(it.createdAt) }.toSet()
        val todayKey = dayKey(nowMs)
        val yesterdayKey = dayKey(nowMs - DAY_MS)

        // Current streak (keeps active if user wrote today OR yesterday)
        val currentStreak = when {
            activeDays.contains(todayKey) -> countConsecutiveBackwards(activeDays, nowMs)
            activeDays.contains(yesterdayKey) -> countConsecutiveBackwards(activeDays, nowMs - DAY_MS)
            else -> 0
        }

        // Longest streak across all recorded days
        val sortedDays = activeDays.sorted()
        var longest = 1
        var run = 1
        for (i in 1 until sortedDays.size) {
            if (isNextDay(sortedDays[i - 1], sortedDays[i])) {
                run++
                if (run > longest) longest = run
            } else {
                run = 1
            }
        }

        val weekAgoKey = dayKey(nowMs - 6L * DAY_MS)
        val entriesThisWeek = userEntries.count { dayKey(it.createdAt) >= weekAgoKey }

        val totalWords = userEntries.sumOf { entry ->
            entry.body.trim().split(Regex("\\s+")).count { it.isNotBlank() }
        }

        val grouped = userEntries.groupingBy { it.mood }.eachCount()
        val maxCount = grouped.values.maxOrNull()?.coerceAtLeast(1) ?: 1
        val moodBreakdown = EntryMood.entries
            .map { mood ->
                val count = grouped[mood] ?: 0
                MoodCount(
                    mood = mood,
                    count = count,
                    fraction = count.toFloat() / maxCount.toFloat()
                )
            }
            .sortedByDescending { it.count }

        val dominant = moodBreakdown.firstOrNull { it.count > 0 }?.mood

        return HabitInsights(
            currentStreak = currentStreak,
            longestStreak = longest.coerceAtLeast(currentStreak),
            entriesThisWeek = entriesThisWeek,
            totalWords = totalWords,
            last7Days = buildLast7Days(activeDays, nowMs),
            moodBreakdown = moodBreakdown,
            dominantMood = dominant
        )
    }

    private fun buildLast7Days(activeDays: Set<Int>, nowMs: Long): List<DayRhythm> {
        val locale = Locale.getDefault()
        return (6 downTo 0).map { daysAgo ->
            val ts = nowMs - daysAgo.toLong() * DAY_MS
            val cal = Calendar.getInstance().apply { timeInMillis = ts }
            val shortLabel = cal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, locale)
                ?.take(1)
                ?.uppercase(locale)
                ?: "•"
            DayRhythm(
                dayLabel = shortLabel,
                hasEntry = activeDays.contains(dayKey(ts)),
                isToday = daysAgo == 0
            )
        }
    }

    private fun countConsecutiveBackwards(activeDays: Set<Int>, startMs: Long): Int {
        var streak = 0
        var cursor = startMs
        while (activeDays.contains(dayKey(cursor))) {
            streak++
            cursor -= DAY_MS
        }
        return streak
    }

    private fun dayKey(timestamp: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
        return cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    }

    private fun isNextDay(prevKey: Int, nextKey: Int): Boolean {
        val prevYear = prevKey / 1000
        val prevDay = prevKey % 1000
        val nextYear = nextKey / 1000
        val nextDay = nextKey % 1000
        if (prevYear == nextYear) return nextDay - prevDay == 1
        if (nextYear - prevYear == 1 && nextDay == 1) {
            val cal = Calendar.getInstance().apply { set(Calendar.YEAR, prevYear) }
            val maxDays = cal.getActualMaximum(Calendar.DAY_OF_YEAR)
            return prevDay == maxDays
        }
        return false
    }

    private const val DAY_MS = 86_400_000L
}
