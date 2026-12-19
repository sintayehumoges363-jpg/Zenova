package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Patterns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppLanguage
import com.example.data.DailyHabitEngine
import com.example.data.DailyPrompt
import com.example.data.EntryCategory
import com.example.data.EntryMood
import com.example.data.EntryStatus
import com.example.data.HabitInsights
import com.example.data.ImageCompressor
import com.example.data.JournalEntryEntity
import com.example.data.JournalRepository
import com.example.data.LanguagePreference
import com.example.data.PreferencesRepository
import com.example.data.StorageStats
import com.example.data.ThemeMode
import com.example.data.UserPreferences
import com.example.data.ZenovaDatabase
import com.example.data.ZenovaTab
import com.example.data.ZipBackupManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed interface ZenovaDestination {
    data object Tabs : ZenovaDestination
    data class Detail(val entryId: String) : ZenovaDestination
    data class Composer(val editingEntryId: String? = null) : ZenovaDestination
}

data class ComposerState(
    val entryId: String? = null,
    val title: String = "",
    val body: String = "",
    val category: EntryCategory = EntryCategory.GRATITUDE,
    val mood: EntryMood = EntryMood.PEACEFUL,
    val localImagePath: String? = null,
    val sampleImageKey: String? = null,
    val originalBytes: Long = 0L,
    val compressedBytes: Long = 0L,
    val isCompressing: Boolean = false,
    val existingStatus: EntryStatus? = null,
    val isBookmarked: Boolean = false,
    val originalTitle: String = "",
    val originalBody: String = "",
    val originalCategory: EntryCategory = EntryCategory.GRATITUDE,
    val originalMood: EntryMood = EntryMood.PEACEFUL,
    val originalImagePath: String? = null
) {
    val canPublish: Boolean
        get() = title.trim().isNotEmpty() && body.trim().isNotEmpty()

    val canSaveDraft: Boolean
        get() = title.trim().isNotEmpty() || body.trim().isNotEmpty() || localImagePath != null

    val isDirty: Boolean
        get() = title != originalTitle ||
            body != originalBody ||
            category != originalCategory ||
            mood != originalMood ||
            localImagePath != originalImagePath
}

data class ZenovaUiState(
    val activeTab: ZenovaTab = ZenovaTab.FEED,
    val destination: ZenovaDestination = ZenovaDestination.Tabs,
    val selectedCategory: EntryCategory = EntryCategory.ALL,
    val searchQuery: String = "",
    val allEntries: List<JournalEntryEntity> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val profileSubTab: Int = 0, // 0 = Published, 1 = Drafts
    val composer: ComposerState = ComposerState(),
    val storageStats: StorageStats = StorageStats(),
    val habitInsights: HabitInsights = HabitInsights(),
    val promptOffset: Int = 0,
    val isWorkingBackup: Boolean = false,
    val isAppLocked: Boolean = false
) {
    val todayPrompt: DailyPrompt
        get() = DailyHabitEngine.promptForToday(offset = promptOffset)

    val userPublished: List<JournalEntryEntity>
        get() = allEntries.filter { !it.isSample && it.entryStatus == EntryStatus.PUBLISHED }

    val userDrafts: List<JournalEntryEntity>
        get() = allEntries.filter { !it.isSample && it.entryStatus == EntryStatus.DRAFT }

    val savedEntries: List<JournalEntryEntity>
        get() = allEntries.filter { it.isBookmarked }

    val feedEntries: List<JournalEntryEntity>
        get() {
            val q = searchQuery.trim().lowercase()
            return allEntries
                .filter { entry ->
                    entry.entryStatus == EntryStatus.PUBLISHED &&
                        (!entry.isSample || !preferences.hideStarterGuides)
                }
                .filter { entry ->
                    selectedCategory == EntryCategory.ALL || entry.category == selectedCategory
                }
                .filter { entry ->
                    q.isEmpty() ||
                        entry.title.lowercase().contains(q) ||
                        entry.body.lowercase().contains(q) ||
                        entry.authorName.lowercase().contains(q)
                }
        }

    val selectedEntry: JournalEntryEntity?
        get() = (destination as? ZenovaDestination.Detail)?.let { detail ->
            allEntries.firstOrNull { it.id == detail.entryId }
        }
}

class ZenovaViewModel(application: Application) : AndroidViewModel(application) {

    private val database = ZenovaDatabase.getInstance(application)
    private val repository = JournalRepository(database.journalDao())
    private val prefsRepo = PreferencesRepository(application)

    private val _activeTab = MutableStateFlow(ZenovaTab.FEED)
    private val _destination = MutableStateFlow<ZenovaDestination>(ZenovaDestination.Tabs)
    private val _selectedCategory = MutableStateFlow(EntryCategory.ALL)
    private val _searchQuery = MutableStateFlow("")
    private val _profileSubTab = MutableStateFlow(0)
    private val _composer = MutableStateFlow(ComposerState())
    private val _promptOffset = MutableStateFlow(0)
    private val _isWorkingBackup = MutableStateFlow(false)
    private val _isAppLocked = MutableStateFlow(false)

    private val _snackbarEvents = MutableSharedFlow<String>()
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private var pendingNewImagePath: String? = null
    private var initialLockChecked = false

    init {
        viewModelScope.launch {
            val seeded = prefsRepo.seededOnceFlow.first()
            repository.ensureStarterGuides(seeded) {
                prefsRepo.markSeeded()
            }
            if (!initialLockChecked) {
                initialLockChecked = true
                val prefs = prefsRepo.preferencesFlow.first()
                if (prefs.appLockEnabled) {
                    _isAppLocked.value = true
                }
            }
        }
    }

    val uiState: StateFlow<ZenovaUiState> = combine(
        repository.allEntries,
        prefsRepo.preferencesFlow,
        _activeTab,
        _destination,
        _selectedCategory
    ) { entries, prefs, tab, dest, cat ->
        Quint(entries, prefs, tab, dest, cat)
    }.combine(
        combine(
            _searchQuery,
            _profileSubTab,
            _composer,
            _promptOffset,
            _isWorkingBackup
        ) { q, subTab, comp, promptOffset, busy ->
            Quint(q, subTab, comp, promptOffset, busy)
        }
    ) { first, second ->
        Pair(first, second)
    }.combine(_isAppLocked) { (first, second), locked ->
        val entries = first.first
        val prefs = first.second
        val stats = computeStorageStats(entries)
        val insights = DailyHabitEngine.computeInsights(entries)
        ZenovaUiState(
            activeTab = first.third,
            destination = first.fourth,
            selectedCategory = first.fifth,
            searchQuery = second.first,
            allEntries = entries,
            preferences = prefs,
            profileSubTab = second.second,
            composer = second.third,
            storageStats = stats,
            habitInsights = insights,
            promptOffset = second.fourth,
            isWorkingBackup = second.fifth,
            isAppLocked = locked
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ZenovaUiState()
    )

    private fun computeStorageStats(entries: List<JournalEntryEntity>): StorageStats {
        val userEntries = entries.filterNot { it.isSample }
        val mediaPaths = userEntries.mapNotNull { it.localImagePath }.distinct()
        var compressedTotal = 0L
        var originalTotal = 0L
        var fileCount = 0
        userEntries.forEach { entry ->
            if (!entry.localImagePath.isNullOrBlank()) {
                val f = File(entry.localImagePath)
                if (f.exists()) {
                    fileCount++
                    val size = entry.compressedBytes.takeIf { it > 0L } ?: f.length()
                    compressedTotal += size
                    originalTotal += entry.originalBytes.takeIf { it >= size } ?: size
                }
            }
        }
        return StorageStats(
            totalEntries = userEntries.size,
            publishedCount = userEntries.count { it.entryStatus == EntryStatus.PUBLISHED },
            draftCount = userEntries.count { it.entryStatus == EntryStatus.DRAFT },
            savedCount = entries.count { it.isBookmarked },
            mediaFileCount = mediaPaths.size.coerceAtLeast(fileCount),
            compressedMediaBytes = compressedTotal,
            originalMediaBytes = originalTotal
        )
    }

    fun selectTab(tab: ZenovaTab) {
        _activeTab.value = tab
        _destination.value = ZenovaDestination.Tabs
    }

    fun selectCategory(category: EntryCategory) {
        _selectedCategory.value = category
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearFeedFilters() {
        _selectedCategory.value = EntryCategory.ALL
        _searchQuery.value = ""
    }

    fun shufflePrompt() {
        _promptOffset.value += 1
    }

    fun selectProfileSubTab(index: Int) {
        _profileSubTab.value = index
    }

    fun openEntryDetail(entryId: String) {
        _destination.value = ZenovaDestination.Detail(entryId)
    }

    fun navigateBackToTabs() {
        pendingNewImagePath?.let { path ->
            ImageCompressor.deleteLocalFile(path)
            pendingNewImagePath = null
        }
        _destination.value = ZenovaDestination.Tabs
    }

    fun openNewComposer() {
        pendingNewImagePath = null
        _composer.value = ComposerState()
        _destination.value = ZenovaDestination.Composer(null)
    }

    fun openComposerFromPrompt(prompt: DailyPrompt, language: AppLanguage) {
        pendingNewImagePath = null
        val promptTitle = prompt.title(language)
        val promptStarter = prompt.starter(language) + " "
        _composer.value = ComposerState(
            title = promptTitle,
            body = promptStarter,
            category = prompt.category,
            mood = prompt.mood,
            originalTitle = "",
            originalBody = "",
            originalCategory = prompt.category,
            originalMood = prompt.mood
        )
        _destination.value = ZenovaDestination.Composer(null)
    }

    fun openEditComposer(entry: JournalEntryEntity) {
        pendingNewImagePath = null
        _composer.value = ComposerState(
            entryId = entry.id,
            title = entry.title,
            body = entry.body,
            category = entry.category,
            mood = entry.mood,
            localImagePath = entry.localImagePath,
            sampleImageKey = entry.sampleImageKey,
            originalBytes = entry.originalBytes,
            compressedBytes = entry.compressedBytes,
            existingStatus = entry.entryStatus,
            isBookmarked = entry.isBookmarked,
            originalTitle = entry.title,
            originalBody = entry.body,
            originalCategory = entry.category,
            originalMood = entry.mood,
            originalImagePath = entry.localImagePath
        )
        _destination.value = ZenovaDestination.Composer(entry.id)
    }

    fun updateComposerTitle(value: String) {
        _composer.value = _composer.value.copy(title = value)
    }

    fun updateComposerBody(value: String) {
        _composer.value = _composer.value.copy(body = value)
    }

    fun updateComposerCategory(category: EntryCategory) {
        _composer.value = _composer.value.copy(category = category)
    }

    fun updateComposerMood(mood: EntryMood) {
        _composer.value = _composer.value.copy(mood = mood)
    }

    fun attachPhotoFromUri(uri: Uri) {
        viewModelScope.launch {
            _composer.value = _composer.value.copy(isCompressing = true)
            val result = ImageCompressor.compressAndSave(getApplication(), uri)
            if (result != null) {
                pendingNewImagePath?.let { ImageCompressor.deleteLocalFile(it) }
                pendingNewImagePath = result.localPath
                _composer.value = _composer.value.copy(
                    localImagePath = result.localPath,
                    sampleImageKey = null,
                    originalBytes = result.originalBytes,
                    compressedBytes = result.compressedBytes,
                    isCompressing = false
                )
            } else {
                _composer.value = _composer.value.copy(isCompressing = false)
                _snackbarEvents.emit("Could not read that image. Try another photo.")
            }
        }
    }

    fun removeComposerPhoto() {
        val current = _composer.value
        if (current.localImagePath != null && current.localImagePath == pendingNewImagePath) {
            ImageCompressor.deleteLocalFile(current.localImagePath)
            pendingNewImagePath = null
        }
        _composer.value = current.copy(
            localImagePath = null,
            sampleImageKey = null,
            originalBytes = 0L,
            compressedBytes = 0L
        )
    }

    fun saveComposerEntry(targetStatus: EntryStatus) {
        val state = _composer.value
        val prefs = uiState.value.preferences
        if (targetStatus == EntryStatus.PUBLISHED && !state.canPublish) return
        if (targetStatus == EntryStatus.DRAFT && !state.canSaveDraft) return

        viewModelScope.launch {
            val existing = state.entryId?.let { repository.getById(it) }
            if (existing?.localImagePath != null && existing.localImagePath != state.localImagePath) {
                ImageCompressor.deleteLocalFile(existing.localImagePath)
            }

            val cleanTitle = state.title.trim().ifBlank { "Untitled draft" }
            val entity = JournalEntryEntity(
                id = existing?.id ?: UUID.randomUUID().toString(),
                title = cleanTitle,
                body = state.body.trim(),
                categoryKey = state.category.key,
                moodKey = state.mood.key,
                status = targetStatus.name,
                isBookmarked = existing?.isBookmarked ?: state.isBookmarked,
                isSample = false,
                localImagePath = state.localImagePath,
                sampleImageKey = state.sampleImageKey,
                originalBytes = state.originalBytes,
                compressedBytes = state.compressedBytes,
                authorName = prefs.displayName.ifBlank { "Local Writer" },
                createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            repository.upsert(entity)
            pendingNewImagePath = null

            val isAm = prefs.language == AppLanguage.AM
            val msg = when (targetStatus) {
                EntryStatus.PUBLISHED -> if (isAm) "በስልክዎ ላይ ታትሟል" else "Published locally"
                EntryStatus.DRAFT -> if (isAm) "በረቂቅ ተቀምጧል" else "Saved to Drafts"
            }
            _snackbarEvents.emit(msg)

            if (targetStatus == EntryStatus.DRAFT) {
                _profileSubTab.value = 1
                _activeTab.value = ZenovaTab.PROFILE
                _destination.value = ZenovaDestination.Tabs
            } else {
                _destination.value = ZenovaDestination.Detail(entity.id)
            }
        }
    }

    fun toggleBookmark(entry: JournalEntryEntity) {
        viewModelScope.launch {
            repository.setBookmarked(entry.id, !entry.isBookmarked)
        }
    }

    fun deleteEntry(entry: JournalEntryEntity) {
        viewModelScope.launch {
            repository.deleteEntry(entry)
            if (_destination.value is ZenovaDestination.Detail) {
                _destination.value = ZenovaDestination.Tabs
            }
            val isAm = uiState.value.preferences.language == AppLanguage.AM
            _snackbarEvents.emit(if (isAm) "ጽሑፉ ተሰርዟል" else "Entry deleted")
        }
    }

    fun saveProfile(name: String, email: String, bio: String): Boolean {
        val trimmedEmail = email.trim()
        if (trimmedEmail.isNotEmpty() && !Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches()) {
            return false
        }
        viewModelScope.launch {
            prefsRepo.updateProfile(name, trimmedEmail, bio)
            val isAm = uiState.value.preferences.language == AppLanguage.AM
            _snackbarEvents.emit(if (isAm) "መገለጫ ተዘምኗል" else "Local profile updated")
        }
        return true
    }

    fun setLanguagePreference(preference: LanguagePreference) {
        viewModelScope.launch {
            prefsRepo.setLanguagePreference(preference)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            prefsRepo.setThemeMode(mode)
        }
    }

    fun setHideStarterGuides(hidden: Boolean) {
        viewModelScope.launch {
            prefsRepo.setHideStarterGuides(hidden)
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setAppLockEnabled(enabled)
            if (!enabled) _isAppLocked.value = false
        }
    }

    fun lockIfEnabled() {
        if (uiState.value.preferences.appLockEnabled) {
            _isAppLocked.value = true
        }
    }

    fun unlockApp() {
        _isAppLocked.value = false
    }

    fun showMessage(message: String) {
        viewModelScope.launch {
            _snackbarEvents.emit(message)
        }
    }

    fun exportZipBackupToUri(uri: Uri) {
        viewModelScope.launch {
            _isWorkingBackup.value = true
            val snapshot = uiState.value
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        ZipBackupManager.writeZipBackup(
                            outputStream = out,
                            entries = snapshot.allEntries,
                            profileName = snapshot.preferences.displayName,
                            profileEmail = snapshot.preferences.email
                        )
                    } ?: throw IllegalStateException("Could not open backup file.")
                }
            }
            _isWorkingBackup.value = false
            val isAm = snapshot.preferences.language == AppLanguage.AM
            result.onSuccess { (entryCount, photoCount) ->
                prefsRepo.recordExport()
                _snackbarEvents.emit(
                    if (isAm) "$entryCount ጽሑፎች እና $photoCount ፎቶዎች ወደ ZIP ወጥተዋል"
                    else "Exported $entryCount entries & $photoCount photos to ZIP"
                )
            }.onFailure { err ->
                _snackbarEvents.emit(err.message ?: "Export failed")
            }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            _isWorkingBackup.value = true
            val isAm = uiState.value.preferences.language == AppLanguage.AM
            val readResult = withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                    ZipBackupManager.readZipOrJsonBackup(getApplication(), input)
                } ?: Result.failure(IllegalStateException("Could not open selected file."))
            }
            readResult.onSuccess { (entries, summary) ->
                repository.upsertImportedEntries(entries)
                prefsRepo.recordImport()
                val msg = if (isAm) {
                    "${summary.entriesImported} ጽሑፎች እና ${summary.photosRestored} ፎቶዎች ገብተዋል"
                } else if (summary.photosRestored > 0) {
                    "Imported ${summary.entriesImported} entries & ${summary.photosRestored} photos"
                } else {
                    "Imported ${summary.entriesImported} entries from backup"
                }
                _snackbarEvents.emit(msg)
            }.onFailure {
                _snackbarEvents.emit(
                    if (isAm) "ይህ የZENOVA ZIP/JSON ምትኬ ትክክል አይደለም"
                    else "Selected file is not a valid ZENOVA backup"
                )
            }
            _isWorkingBackup.value = false
        }
    }

    private data class Quint<A, B, C, D, E>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E
    )
}
