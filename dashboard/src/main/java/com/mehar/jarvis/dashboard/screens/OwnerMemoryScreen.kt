package com.mehar.jarvis.dashboard.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mehar.jarvis.core.security.OwnerSessionManager
import com.mehar.jarvis.dashboard.theme.MeharColors
import com.mehar.jarvis.dashboard.theme.neonGlassCard
import com.mehar.jarvis.memory.OwnerMemoryCategory
import com.mehar.jarvis.memory.OwnerMemoryItem
import com.mehar.jarvis.memory.OwnerMemoryProvider
import kotlinx.coroutines.launch

/**
 * Owner Memory management backed by the encrypted SQLCipher Room store. Renders only when
 * the central Owner session is authenticated; every store call is re-checked in the module.
 */
@Composable
fun OwnerMemoryScreen(
    ownerSessionManager: OwnerSessionManager,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val store = remember(ownerSessionManager) {
        OwnerMemoryProvider.getStoreOrNull(context.applicationContext, ownerSessionManager)
    }

    if (store == null) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .neonGlassCard(16.dp)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Encrypted Owner Memory Unavailable",
                color = MeharColors.AmberWarn,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            Text(
                text = "The SQLCipher database or secure key storage could not be opened. Nothing was read or written.",
                color = MeharColors.TextPrimary,
                fontSize = 12.sp
            )
        }
        return
    }

    val categories = OwnerMemoryCategory.entries
    val itemsFlow = remember(store) { store.observeAll() }
    val items by itemsFlow.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var categoryIndex by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .neonGlassCard(16.dp)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Encrypted Owner Memory (${items.size})",
            color = MeharColors.NeonCyan,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )
        Text(
            text = "Stored locally in a SQLCipher-encrypted Room database. Never store OTPs, passwords or financial credentials.",
            color = MeharColors.TextMuted,
            fontSize = 11.sp
        )
        Spacer(modifier = Modifier.height(2.dp))

        TextButton(
            onClick = { categoryIndex = (categoryIndex + 1) % categories.size }
        ) {
            Text(
                text = "Category: ${categories[categoryIndex].name.replace('_', ' ')} (tap to change)",
                color = MeharColors.NeonCyan,
                fontSize = 12.sp
            )
        }
        OutlinedTextField(
            value = title,
            onValueChange = { title = it.take(160) },
            label = { Text("Memory title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = content,
            onValueChange = { content = it.take(8_000) },
            label = { Text("Memory content") },
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                val cleanTitle = title.trim()
                val cleanContent = content.trim()
                if (cleanTitle.isEmpty() || cleanContent.isEmpty()) {
                    message = "Title and content are required."
                } else {
                    scope.launch {
                        val result = runCatching {
                            store.upsert(
                                OwnerMemoryItem(
                                    category = categories[categoryIndex],
                                    title = cleanTitle,
                                    content = cleanContent
                                )
                            )
                        }
                        result.onSuccess {
                            title = ""
                            content = ""
                            message = "Memory saved to encrypted storage."
                        }.onFailure { error ->
                            message = error.message ?: "Could not save memory."
                        }
                    }
                }
            },
            enabled = title.isNotBlank() && content.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Save Memory")
        }
        message?.let { text ->
            Text(text = text, color = MeharColors.TextMuted, fontSize = 11.sp)
        }

        if (items.isEmpty()) {
            Text(
                text = "No memories saved yet.",
                color = MeharColors.TextMuted,
                fontSize = 12.sp
            )
        } else {
            items.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = item.title,
                            color = MeharColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = item.category.name.replace('_', ' '),
                            color = MeharColors.NeonCyan,
                            fontSize = 10.sp
                        )
                        Text(
                            text = item.content,
                            color = MeharColors.TextMuted,
                            fontSize = 12.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = {
                            scope.launch {
                                val result = runCatching { store.delete(item.id) }
                                result.onSuccess { message = "Memory deleted." }
                                    .onFailure { error ->
                                        message = error.message ?: "Could not delete memory."
                                    }
                            }
                        }
                    ) {
                        Text("Delete", color = MeharColors.AmberWarn)
                    }
                }
            }
        }
        Text(
            text = "Encrypted .mjbk backup/restore is implemented in :owner-memory; Files screen backup UI is not wired yet.",
            color = MeharColors.TextMuted,
            fontSize = 10.sp
        )
    }
}
