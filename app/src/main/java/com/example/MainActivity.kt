package com.example

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DynamicFeed
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.EntryStatus
import com.example.data.ThemeMode
import com.example.data.ZenovaTab
import com.example.ui.ZenovaDestination
import com.example.ui.ZenovaUiState
import com.example.ui.ZenovaViewModel
import com.example.ui.components.DeviceLockHelper
import com.example.ui.components.ZenovaLockScreen
import com.example.ui.i18n.LocalZenovaStrings
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.FeedScreen
import com.example.ui.screens.NewEntryScreen
import com.example.ui.screens.PostDetailScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SavedScreen
import com.example.ui.screens.SyncScreen
import com.example.ui.theme.ZenovaTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ZenovaViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val darkTheme = when (uiState.preferences.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            val strings = remember(uiState.preferences.language) {
                stringsFor(uiState.preferences.language)
            }

            CompositionLocalProvider(LocalZenovaStrings provides strings) {
                ZenovaTheme(darkTheme = darkTheme) {
                    ZenovaApp(
                        uiState = uiState,
                        viewModel = viewModel
                    )
                }
            }
        }
    }
}

private data class ZenovaNavItem(
    val tab: ZenovaTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
private fun ZenovaApp(
    uiState: ZenovaUiState,
    viewModel: ZenovaViewModel
) {
    val strings = LocalZenovaStrings.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    var lockErrorText by remember { mutableStateOf<String?>(null) }
    var skipNextStopLock by remember { mutableStateOf(false) }

    // Re-lock app when returning from background (unless an internal picker/SAF was opened)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (!skipNextStopLock) {
                        viewModel.lockIfEnabled()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    skipNextStopLock = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    @Suppress("DEPRECATION")
    val keyguardFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            lockErrorText = null
            viewModel.unlockApp()
        } else {
            lockErrorText = ""
        }
    }

    val requestUnlock = {
        lockErrorText = null
        val started = DeviceLockHelper.authenticateWithBiometricPrompt(
            context = context,
            title = strings.lockScreenTitle,
            subtitle = strings.lockScreenSubtitle,
            onSuccess = {
                lockErrorText = null
                viewModel.unlockApp()
            },
            onError = { err ->
                lockErrorText = err
            }
        )
        if (!started) {
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            @Suppress("DEPRECATION")
            val intent = km?.createConfirmDeviceCredentialIntent(
                strings.lockScreenTitle,
                strings.lockScreenSubtitle
            )
            if (intent != null) {
                skipNextStopLock = true
                keyguardFallbackLauncher.launch(intent)
            } else {
                viewModel.unlockApp()
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    if (uiState.isAppLocked) {
        ZenovaLockScreen(
            onUnlockClick = requestUnlock,
            errorText = lockErrorText
        )
        return
    }

    val navItems = remember(strings) {
        listOf(
            ZenovaNavItem(
                tab = ZenovaTab.FEED,
                label = strings.navFeed,
                selectedIcon = Icons.Filled.DynamicFeed,
                unselectedIcon = Icons.Outlined.DynamicFeed
            ),
            ZenovaNavItem(
                tab = ZenovaTab.SAVED,
                label = strings.navSaved,
                selectedIcon = Icons.Filled.Bookmark,
                unselectedIcon = Icons.Outlined.BookmarkBorder
            ),
            ZenovaNavItem(
                tab = ZenovaTab.SYNC,
                label = strings.navSync,
                selectedIcon = Icons.Filled.Sync,
                unselectedIcon = Icons.Outlined.Sync
            ),
            ZenovaNavItem(
                tab = ZenovaTab.PROFILE,
                label = strings.navProfile,
                selectedIcon = Icons.Filled.Person,
                unselectedIcon = Icons.Outlined.Person
            )
        )
    }

    val isTabsDestination = uiState.destination is ZenovaDestination.Tabs

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        when (val dest = uiState.destination) {
            is ZenovaDestination.Composer -> {
                NewEntryScreen(
                    composer = uiState.composer,
                    onTitleChange = viewModel::updateComposerTitle,
                    onBodyChange = viewModel::updateComposerBody,
                    onCategoryChange = viewModel::updateComposerCategory,
                    onMoodChange = viewModel::updateComposerMood,
                    onBeforeExternalPicker = { skipNextStopLock = true },
                    onPhotoPicked = viewModel::attachPhotoFromUri,
                    onRemovePhoto = viewModel::removeComposerPhoto,
                    onSaveDraft = { viewModel.saveComposerEntry(EntryStatus.DRAFT) },
                    onPublish = { viewModel.saveComposerEntry(EntryStatus.PUBLISHED) },
                    onNavigateBack = viewModel::navigateBackToTabs
                )
            }

            is ZenovaDestination.Detail -> {
                val entry = uiState.selectedEntry
                if (entry != null) {
                    PostDetailScreen(
                        entry = entry,
                        onBack = viewModel::navigateBackToTabs,
                        onToggleBookmark = { viewModel.toggleBookmark(entry) },
                        onEdit = { viewModel.openEditComposer(entry) },
                        onDelete = { viewModel.deleteEntry(entry) }
                    )
                } else {
                    LaunchedEffect(dest.entryId) {
                        viewModel.navigateBackToTabs()
                    }
                }
            }

            is ZenovaDestination.Tabs -> {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    floatingActionButton = {
                        if (isTabsDestination && uiState.activeTab != ZenovaTab.SYNC) {
                            ExtendedFloatingActionButton(
                                onClick = viewModel::openNewComposer,
                                icon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = null
                                    )
                                },
                                text = {
                                    Text(
                                        text = strings.newEntry,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.testTag("fab_new_entry")
                            )
                        }
                    },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                tonalElevation = 2.dp,
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                navItems.forEach { item ->
                                    val selected = uiState.activeTab == item.tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(item.tab) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) {
                                                    item.selectedIcon
                                                } else {
                                                    item.unselectedIcon
                                                },
                                                contentDescription = item.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = item.label,
                                                maxLines = 1,
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag("nav_${item.tab.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .windowInsetsPadding(WindowInsets.navigationBars)
                            ) {
                                navItems.forEach { item ->
                                    val selected = uiState.activeTab == item.tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(item.tab) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) {
                                                    item.selectedIcon
                                                } else {
                                                    item.unselectedIcon
                                                },
                                                contentDescription = item.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = item.label,
                                                maxLines = 1,
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                        ),
                                        modifier = Modifier.testTag("rail_${item.tab.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Crossfade(
                                targetState = uiState.activeTab,
                                animationSpec = tween(durationMillis = 180),
                                label = "tab_crossfade",
                                modifier = Modifier.widthIn(max = 720.dp)
                            ) { tab ->
                                when (tab) {
                                    ZenovaTab.FEED -> FeedScreen(
                                        uiState = uiState,
                                        onSearchChange = viewModel::updateSearchQuery,
                                        onSelectCategory = viewModel::selectCategory,
                                        onClearFilters = viewModel::clearFeedFilters,
                                        onShufflePrompt = viewModel::shufflePrompt,
                                        onWriteFromPrompt = { prompt ->
                                            viewModel.openComposerFromPrompt(prompt, strings.language)
                                        },
                                        onOpenEntry = viewModel::openEntryDetail,
                                        onToggleBookmark = viewModel::toggleBookmark,
                                        onNewEntry = viewModel::openNewComposer
                                    )

                                    ZenovaTab.SAVED -> SavedScreen(
                                        uiState = uiState,
                                        onOpenEntry = viewModel::openEntryDetail,
                                        onToggleBookmark = viewModel::toggleBookmark,
                                        onGoToFeed = { viewModel.selectTab(ZenovaTab.FEED) }
                                    )

                                    ZenovaTab.SYNC -> SyncScreen(
                                        uiState = uiState,
                                        onBeforeExternalPicker = { skipNextStopLock = true },
                                        onExportZipBackup = viewModel::exportZipBackupToUri,
                                        onImportBackup = viewModel::importBackupFromUri
                                    )

                                    ZenovaTab.PROFILE -> ProfileScreen(
                                        uiState = uiState,
                                        onSelectSubTab = viewModel::selectProfileSubTab,
                                        onSaveProfile = viewModel::saveProfile,
                                        onSelectLanguagePreference = viewModel::setLanguagePreference,
                                        onSelectThemeMode = viewModel::setThemeMode,
                                        onToggleStarterGuides = viewModel::setHideStarterGuides,
                                        onToggleAppLock = viewModel::setAppLockEnabled,
                                        onShowMessage = viewModel::showMessage,
                                        onOpenEntry = viewModel::openEntryDetail,
                                        onToggleBookmark = viewModel::toggleBookmark,
                                        onNewEntry = viewModel::openNewComposer
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
