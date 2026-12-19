package com.pocketdost.kiki.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketdost.kiki.BuildConfig
import com.pocketdost.kiki.model.KikiVoice

private val SheetSurface = Color(0xFFFAF3F2)
private val CardBg = Color.White
private val CardBorder = Color(0xFFEDE0DE)
private val ActiveTint = Color(0xFFFBE3D4)
private val ActiveBorder = Color(0xFFE89B74)
private val IconBg = Color(0xFFF5E9E6)
private val DeepInk = Color(0xFF171314)
private val MutedInk = Color(0xFF6B5E61)
private val AccentCoral = Color(0xFFCB5E58)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KikiSettingsSheet(
    userName: String,
    selectedVoice: KikiVoice,
    previewingVoice: KikiVoice?,
    showSubtitles: Boolean,
    wakeWordEnabled: Boolean,
    memories: List<String>,
    messageCount: Int,
    pendingTaskCount: Int,
    isLiveActive: Boolean,
    onDismiss: () -> Unit,
    onUserNameChange: (String) -> Unit,
    onSelectVoice: (KikiVoice) -> Unit,
    onToggleSubtitles: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onClearAllMemories: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenTasks: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showVoicePicker by remember { mutableStateOf(false) }
    var showMemories by remember { mutableStateOf(false) }
    var editingName by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SheetSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 4.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFFD9C7C5)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Settings",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = DeepInk,
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF1E4E2))
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close settings",
                        tint = DeepInk,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // 1. Account Section
            SettingsGroup(title = "ACCOUNT") {
                val initial = userName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "Y"
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingName = !editingName }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(ActiveTint)
                                .border(1.5.dp, ActiveBorder, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = initial,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = DeepInk,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userName.ifBlank { "Yaar" },
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = DeepInk,
                            )
                            Text(
                                text = if (editingName) "Editing display name" else "Personal profile · Local device",
                                fontSize = 12.sp,
                                color = MutedInk,
                            )
                        }
                        Icon(
                            imageVector = if (editingName) Icons.Rounded.ExpandLess else Icons.Rounded.ChevronRight,
                            contentDescription = "Edit name",
                            tint = MutedInk,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    AnimatedVisibility(visible = editingName) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                        ) {
                            HorizontalDivider(color = CardBorder)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "What should Kiki call you?",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MutedInk,
                            )
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SheetSurface)
                                    .border(1.dp, ActiveBorder, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                BasicTextField(
                                    value = userName,
                                    onValueChange = onUserNameChange,
                                    singleLine = true,
                                    cursorBrush = SolidColor(ActiveBorder),
                                    textStyle = TextStyle(
                                        color = DeepInk,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            // 2. Activity & Memory Section
            SettingsGroup(title = "ACTIVITY & DATA") {
                SettingsNavRow(
                    icon = Icons.Rounded.History,
                    title = "Chat History",
                    subtitle = if (messageCount == 0) "No conversations yet" else "$messageCount messages saved",
                    onClick = {
                        onDismiss()
                        onOpenHistory()
                    },
                )
                HorizontalDivider(color = CardBorder, modifier = Modifier.padding(horizontal = 14.dp))
                SettingsNavRow(
                    icon = Icons.Rounded.Checklist,
                    title = "Tasks & To-Dos",
                    subtitle = if (pendingTaskCount == 0) "All caught up" else "$pendingTaskCount pending",
                    badge = if (pendingTaskCount > 0) pendingTaskCount.toString() else null,
                    onClick = {
                        onDismiss()
                        onOpenTasks()
                    },
                )
                HorizontalDivider(color = CardBorder, modifier = Modifier.padding(horizontal = 14.dp))
                SettingsNavRow(
                    icon = Icons.Rounded.Psychology,
                    title = "What Kiki Remembers",
                    subtitle = if (memories.isEmpty()) "No saved facts yet" else "${memories.size} facts saved",
                    trailingIcon = if (showMemories) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    onClick = { showMemories = !showMemories },
                )
                AnimatedVisibility(visible = showMemories) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HorizontalDivider(color = CardBorder)
                        if (memories.isEmpty()) {
                            Text(
                                text = "Share facts with Kiki while talking — she'll remember them automatically.",
                                fontSize = 12.sp,
                                color = MutedInk,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        } else {
                            memories.forEach { fact ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SheetSurface)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = fact,
                                        fontSize = 13.sp,
                                        color = DeepInk,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Forget",
                                        tint = MutedInk,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clickable { onDeleteMemory(fact) },
                                    )
                                }
                            }
                            Text(
                                text = "Clear all memories",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentCoral,
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .clickable { onClearAllMemories() }
                                    .padding(top = 2.dp),
                            )
                        }
                    }
                }
            }

            // 3. Voice & Experience Section
            SettingsGroup(title = "VOICE & PREFERENCES") {
                SettingsNavRow(
                    icon = Icons.Rounded.RecordVoiceOver,
                    title = "Kiki's Voice",
                    subtitle = "${selectedVoice.wireName} · ${selectedVoice.vibe}" + if (isLiveActive) " (live switch)" else "",
                    trailingIcon = if (showVoicePicker) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    onClick = { showVoicePicker = !showVoicePicker },
                )
                AnimatedVisibility(visible = showVoicePicker) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HorizontalDivider(color = CardBorder)
                        KikiVoice.entries.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                pair.forEach { voice ->
                                    val selected = voice == selectedVoice
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) ActiveTint else SheetSurface)
                                            .border(
                                                width = if (selected) 1.5.dp else 1.dp,
                                                color = if (selected) ActiveBorder else CardBorder,
                                                shape = RoundedCornerShape(12.dp),
                                            )
                                            .clickable { onSelectVoice(voice) }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                    ) {
                                        Text(
                                            text = voice.wireName,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = DeepInk,
                                        )
                                        Text(
                                            text = if (previewingVoice == voice) "Playing..." else voice.vibe,
                                            fontSize = 11.5.sp,
                                            color = if (previewingVoice == voice) AccentCoral else MutedInk,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = CardBorder, modifier = Modifier.padding(horizontal = 14.dp))
                SettingsToggleRow(
                    icon = Icons.Rounded.ClosedCaption,
                    title = "Live Captions",
                    subtitle = "Auto-fade after speech",
                    checked = showSubtitles,
                    onCheckedChange = onToggleSubtitles,
                )
                HorizontalDivider(color = CardBorder, modifier = Modifier.padding(horizontal = 14.dp))
                SettingsToggleRow(
                    icon = Icons.Rounded.Mic,
                    title = "Say \"Kiki\" to Wake",
                    subtitle = "Hands-free when app is open",
                    checked = wakeWordEnabled,
                    onCheckedChange = onToggleWakeWord,
                )
            }

            // 4. What Kiki Can Do
            SettingsGroup(title = "WHAT KIKI CAN DO") {
                CapabilityRow(Icons.Rounded.Public, "Live Web Search", "\"Aaj ka weather bata\" · news, scores")
                HorizontalDivider(color = CardBorder, modifier = Modifier.padding(horizontal = 14.dp))
                CapabilityRow(Icons.Rounded.Timer, "Timers & Reminders", "\"25 min study timer laga\" (works in background)")
                HorizontalDivider(color = CardBorder, modifier = Modifier.padding(horizontal = 14.dp))
                CapabilityRow(Icons.Rounded.Checklist, "Tasks & Notes", "\"Task add kar: electricity bill\"")
                HorizontalDivider(color = CardBorder, modifier = Modifier.padding(horizontal = 14.dp))
                CapabilityRow(Icons.Rounded.OpenInNew, "Open Phone Apps", "\"YouTube, WhatsApp, Spotify khol do\"")
                HorizontalDivider(color = CardBorder, modifier = Modifier.padding(horizontal = 14.dp))
                CapabilityRow(Icons.Rounded.Videocam, "Camera Peek Vision", "Show objects or questions during live call")
                HorizontalDivider(color = CardBorder, modifier = Modifier.padding(horizontal = 14.dp))
                CapabilityRow(Icons.Rounded.AutoAwesome, "Reactions & Modes", "\"Stethoscope pahno\", \"Coffee piyo\", \"Dance\"")
            }

            // 5. About Footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Kiki · Pocket Dost",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MutedInk,
                )
                Text(
                    text = "v${BuildConfig.VERSION_NAME}",
                    fontSize = 12.sp,
                    color = MutedInk.copy(alpha = 0.75f),
                )
            }

            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = MutedInk,
            modifier = Modifier.padding(start = 4.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(CardBg)
                .border(1.dp, CardBorder, RoundedCornerShape(18.dp)),
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String? = null,
    trailingIcon: ImageVector = Icons.Rounded.ChevronRight,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(IconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = DeepInk,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = DeepInk,
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = MutedInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (badge != null) {
            Text(
                text = badge,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier
                    .padding(end = 6.dp)
                    .clip(CircleShape)
                    .background(AccentCoral)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        Icon(
            imageVector = trailingIcon,
            contentDescription = null,
            tint = MutedInk,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(IconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = DeepInk,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = DeepInk,
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = MutedInk,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = ActiveBorder,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color(0xFFD9C7C5),
            ),
        )
    }
}

@Composable
private fun CapabilityRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(IconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = AccentCoral,
                modifier = Modifier.size(17.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = DeepInk,
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                color = MutedInk,
            )
        }
    }
}
