package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.JournalEntryEntity
import com.example.ui.ZenovaUiState
import com.example.ui.components.JournalEntryCard
import com.example.ui.components.ZenovaEmptyStateCard
import com.example.ui.i18n.LocalZenovaStrings

@Composable
fun SavedScreen(
    uiState: ZenovaUiState,
    onOpenEntry: (String) -> Unit,
    onToggleBookmark: (JournalEntryEntity) -> Unit,
    onGoToFeed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalZenovaStrings.current
    val saved = uiState.savedEntries

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.savedTitle,
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = "${saved.size}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = strings.savedSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (saved.isEmpty()) {
            item(key = "empty_saved") {
                ZenovaEmptyStateCard(
                    title = strings.emptySavedTitle,
                    body = strings.emptySavedBody,
                    actionLabel = strings.navFeed,
                    onAction = onGoToFeed
                )
            }
        } else {
            items(saved, key = { it.id }) { entry ->
                JournalEntryCard(
                    entry = entry,
                    onClick = { onOpenEntry(entry.id) },
                    onToggleBookmark = { onToggleBookmark(entry) }
                )
            }
        }
    }
}
