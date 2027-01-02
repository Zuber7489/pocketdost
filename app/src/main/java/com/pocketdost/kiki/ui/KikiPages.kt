package com.pocketdost.kiki.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketdost.kiki.BuildConfig
import com.pocketdost.kiki.R
import com.pocketdost.kiki.model.CharacterProfile
import com.pocketdost.kiki.model.CharacterRegistry
import com.pocketdost.kiki.model.ChatMessage
import com.pocketdost.kiki.model.KikiTask
import com.pocketdost.kiki.model.KikiVoice

enum class KikiRoute {
    HOME,
    CHARACTERS,
    SETTINGS,
    ACCOUNT,
    HISTORY,
    TASKS,
    MEMORIES,
    VOICE,
    WAKE_PHRASE,
    API_KEY,
    CAPABILITIES,
}

fun characterThumbRes(id: String): Int = when (id.lowercase()) {
    "milo" -> R.drawable.char_milo_thumb
    "zoya" -> R.drawable.char_zoya_thumb
    "pipo" -> R.drawable.char_pipo_thumb
    else -> R.drawable.char_kiki_thumb
}

private val PageBg = Color(0xFFFAF3F2)
private val CardBg = Color.White
private val CardBorder = Color(0xFFEDE0DE)
private val ActiveTint = Color(0xFFFBE3D4)
private val ActiveBorder = Color(0xFFE89B74)
private val IconBg = Color(0xFFF5E9E6)
private val DeepInk = Color(0xFF171314)
private val MutedInk = Color(0xFF6B5E61)
private val AccentCoral = Color(0xFFCB5E58)

@Composable
private fun PageTopBar(
    title: String,
    onBack: () -> Unit,
    trailingActionText: String? = null,
    onTrailingAction: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(CardBg)
                .border(1.dp, CardBorder, CircleShape)
                .clickable { onBack() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = DeepInk,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = DeepInk,
            modifier = Modifier.weight(1f),
        )
        if (trailingActionText != null && onTrailingAction != null) {
            Text(
                text = trailingActionText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = AccentCoral,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFFF1E4E2))
                    .clickable { onTrailingAction() }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun PageGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = MutedInk,
            modifier = Modifier.padding(start = 6.dp),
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
private fun PageNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(IconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = title, tint = DeepInk, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DeepInk)
            Text(subtitle, fontSize = 12.sp, color = MutedInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MutedInk, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun PageToggleRow(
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
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(IconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = title, tint = DeepInk, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DeepInk)
            Text(subtitle, fontSize = 12.sp, color = MutedInk)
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
fun CharactersPage(
    activeCharacter: CharacterProfile,
    isLiveActive: Boolean,
    onSelectCharacter: (String) -> Unit,
    onBack: () -> Unit,
) {
    val bg = Color(activeCharacter.palette.pageBg)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .navigationBarsPadding(),
    ) {
        PageTopBar(title = "Choose Companion", onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (isLiveActive) {
                    "Tap any companion to switch live — your memories & tasks stay with you."
                } else {
                    "Each companion has their own 3D look, personality, voice, wake phrase & studio vibe."
                },
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = MutedInk,
                modifier = Modifier.padding(horizontal = 2.dp),
            )

            CharacterRegistry.all.forEach { character ->
                val selected = character.id == activeCharacter.id
                val tint = Color(character.palette.activeTint)
                val borderCol = Color(if (selected) character.palette.accent else character.palette.cardBorder)
                val deep = Color(character.palette.accentDeep)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(if (selected) tint else CardBg)
                        .border(if (selected) 2.dp else 1.dp, borderCol, RoundedCornerShape(22.dp))
                        .clickable { onSelectCharacter(character.id) }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(character.palette.upperMidTint).copy(alpha = 0.45f))
                            .border(1.5.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(characterThumbRes(character.id)),
                            contentDescription = character.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = character.displayName,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = DeepInk,
                            )
                            Text(
                                text = character.subtitle,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = deep,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.72f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        Text(
                            text = character.tagline,
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                            color = MutedInk,
                        )
                        Text(
                            text = "${character.defaultVoice.wireName} (${character.defaultVoice.vibe}) · \"${character.defaultWakePhrase}\"",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = deep.copy(alpha = 0.9f),
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Active",
                            tint = deep,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
fun SettingsPage(
    activeCharacter: CharacterProfile,
    userName: String,
    selectedVoice: KikiVoice,
    showSubtitles: Boolean,
    wakeWordEnabled: Boolean,
    wakePhrase: String,
    apiKeyMasked: String,
    memoriesCount: Int,
    messageCount: Int,
    pendingTaskCount: Int,
    onBack: () -> Unit,
    onNavigate: (KikiRoute) -> Unit,
    onToggleSubtitles: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
) {
    val charName = activeCharacter.displayName
    val bg = Color(activeCharacter.palette.pageBg)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .navigationBarsPadding(),
    ) {
        PageTopBar(title = "Settings", onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            PageGroup("COMPANION") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(KikiRoute.CHARACTERS) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(activeCharacter.palette.upperMidTint).copy(alpha = 0.45f))
                            .border(1.5.dp, Color(activeCharacter.palette.accent), RoundedCornerShape(14.dp)),
                    ) {
                        Image(
                            painter = painterResource(characterThumbRes(activeCharacter.id)),
                            contentDescription = charName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${activeCharacter.displayName} · ${activeCharacter.subtitle}",
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = DeepInk,
                        )
                        Text(
                            text = "Switch between ${CharacterRegistry.all.size} companions",
                            fontSize = 12.sp,
                            color = MutedInk,
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MutedInk, modifier = Modifier.size(20.dp))
                }
            }

            PageGroup("ACCOUNT") {
                val initial = userName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "Y"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(KikiRoute.ACCOUNT) }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(activeCharacter.palette.activeTint))
                            .border(1.5.dp, Color(activeCharacter.palette.accent), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(initial, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = DeepInk)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(userName.ifBlank { "Yaar" }, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = DeepInk)
                        Text("Edit profile & display name", fontSize = 12.sp, color = MutedInk)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MutedInk, modifier = Modifier.size(20.dp))
                }
            }

            PageGroup("ACTIVITY & DATA") {
                PageNavRow(
                    icon = Icons.Rounded.History,
                    title = "Chat History",
                    subtitle = if (messageCount == 0) "No conversations yet" else "$messageCount messages saved",
                    onClick = { onNavigate(KikiRoute.HISTORY) },
                )
                HorizontalDivider(color = CardBorder, modifier = Modifier.padding(horizontal = 14.dp))
                PageNavRow(
                    icon = Icons.Rounded.Checklist,
                    title = "Tasks & To-Dos",
                    subtitle = if (pendingTaskCount == 0) "All caught up" else "$pendingTaskCount pending",
                    badge = if (pendingTaskCount > 0) pendingTaskCount.toString() else null,
                    onClick = { onNavigate(KikiRoute.TASKS) },
                )
                HorizontalDivider(color = CardBorder, modifier = Modifier.padding(horizontal = 14.dp))
                PageNavRow(
                    icon = Icons.Rounded.Psychology,
                    title = "What $charName Remembers",
                    subtitle = if (memoriesCount == 0) "No saved facts yet" else "$memoriesCount facts saved",
                    onClick = { onNavigate(KikiRoute.MEMORIES) },
                )
            }

            PageGroup("VOICE & PREFERENCES") {
                PageNavRow(
                    icon = Icons.Rounded.RecordVoiceOver,
                    title = "$charName's Voice",
                    subtitle = "${selectedVoice.wireName} · ${selectedVoice.vibe}",
                    onClick = { onNavigate(KikiRoute.VOICE) },
                )
                HorizontalDivider(color = CardBorder, modifier = Modifier.padding(horizontal = 14.dp))
                PageToggleRow(
                    icon = Icons.Rounded.ClosedCaption,
                    title = "Live Captions",
                    subtitle = "Auto-fade after speech",
                    checked = showSubtitles,
                    onCheckedChange = onToggleSubtitles,
                )
                HorizontalDivider(color = CardBorder, modifier = Modifier.padding(horizontal = 14.dp))
                PageToggleRow(
                    icon = Icons.Rounded.Mic,
                    title = "Voice Wake Activation",
                    subtitle = if (wakeWordEnabled) "Say \"$wakePhrase\" when app is open" else "Off · tap mic to talk",
                    checked = wakeWordEnabled,
                    onCheckedChange = onToggleWakeWord,
                )
                HorizontalDivider(color = CardBorder, modifier = Modifier.padding(horizontal = 14.dp))
                PageNavRow(
                    icon = Icons.Rounded.RecordVoiceOver,
                    title = "Custom Wake Phrase",
                    subtitle = "Currently: \"$wakePhrase\"",
                    onClick = { onNavigate(KikiRoute.WAKE_PHRASE) },
                )
                HorizontalDivider(color = CardBorder, modifier = Modifier.padding(horizontal = 14.dp))
                PageNavRow(
                    icon = Icons.Rounded.Key,
                    title = "Gemini API Key",
                    subtitle = apiKeyMasked,
                    onClick = { onNavigate(KikiRoute.API_KEY) },
                )
                HorizontalDivider(color = CardBorder, modifier = Modifier.padding(horizontal = 14.dp))
                val ctx = LocalContext.current
                val overlayAllowed = remember { Settings.canDrawOverlays(ctx) }
                PageNavRow(
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    title = "Background App Launch",
                    subtitle = if (overlayAllowed) "Allowed · also enable Background pop-ups on Oppo/Realme" else "Tap to enable Display over other apps",
                    onClick = {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${ctx.packageName}"),
                        )
                        runCatching { ctx.startActivity(intent) }
                    },
                )
            }

            PageGroup("EXPLORE") {
                PageNavRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "What $charName Can Do",
                    subtitle = "Search, weather, news, timers, tasks & apps",
                    onClick = { onNavigate(KikiRoute.CAPABILITIES) },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("$charName · Pocket Dost", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MutedInk)
                Text("v${BuildConfig.VERSION_NAME}", fontSize = 12.sp, color = MutedInk.copy(alpha = 0.75f))
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun AccountPage(
    userName: String,
    isLiveActive: Boolean,
    onUserNameChange: (String) -> Unit,
    onBack: () -> Unit,
    characterName: String = "Kiki",
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PageBg)
            .navigationBarsPadding()
            .imePadding(),
    ) {
        PageTopBar(title = "Account", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            val initial = userName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "Y"
            Box(
                modifier = Modifier
                    .size(86.dp)
                    .clip(CircleShape)
                    .background(ActiveTint)
                    .border(2.dp, ActiveBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(initial, fontSize = 36.sp, fontWeight = FontWeight.Bold, color = DeepInk)
            }

            PageGroup("DISPLAY NAME") {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("What should $characterName call you?", fontSize = 12.sp, color = MutedInk)
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PageBg)
                            .border(1.dp, ActiveBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        BasicTextField(
                            value = userName,
                            onValueChange = onUserNameChange,
                            singleLine = true,
                            cursorBrush = SolidColor(ActiveBorder),
                            textStyle = TextStyle(color = DeepInk, fontSize = 16.sp, fontWeight = FontWeight.Medium),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (isLiveActive) {
                        Spacer(Modifier.height(6.dp))
                        Text("Takes effect on the next voice session.", fontSize = 11.5.sp, color = MutedInk)
                    }
                }
            }

            PageGroup("STORAGE") {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Private on-device profile", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DeepInk)
                    Text(
                        "Your name, chat history, tasks, and memories stay stored locally on your phone.",
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = MutedInk,
                    )
                }
            }
        }
    }
}

@Composable
fun HistoryPage(
    messages: List<ChatMessage>,
    onClear: () -> Unit,
    onBack: () -> Unit,
    characterName: String = "Kiki",
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.scrollToItem(messages.lastIndex)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PageBg)
            .navigationBarsPadding(),
    ) {
        PageTopBar(
            title = "Chat History",
            onBack = onBack,
            trailingActionText = if (messages.isNotEmpty()) "Clear" else null,
            onTrailingAction = if (messages.isNotEmpty()) onClear else null,
        )

        if (messages.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = MutedInk.copy(alpha = 0.5f), modifier = Modifier.size(44.dp))
                    Text("No conversations yet", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = DeepInk)
                    Text("Tap the mic or say \"$characterName\" to start talking.", fontSize = 13.sp, color = MutedInk)
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(messages, key = { it.id }) { msg ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (msg.isUser) ActiveTint else CardBg)
                            .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                    ) {
                        Text(
                            text = if (msg.isUser) "You · ${msg.timestamp}" else "$characterName · ${msg.timestamp}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MutedInk,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(text = msg.text, fontSize = 14.5.sp, lineHeight = 20.sp, color = DeepInk)
                    }
                }
                item { Spacer(Modifier.height(14.dp)) }
            }
        }
    }
}

@Composable
fun TasksPage(
    tasks: List<KikiTask>,
    onAddTask: (String) -> Unit,
    onToggleTask: (String) -> Unit,
    onDeleteTask: (String) -> Unit,
    onClearCompleted: () -> Unit,
    onBack: () -> Unit,
    characterName: String = "Kiki",
) {
    var draft by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(0) } // 0 = All, 1 = Pending, 2 = Done
    val pendingCount = remember(tasks) { tasks.count { !it.isDone } }
    val doneCount = remember(tasks) { tasks.count { it.isDone } }
    val filteredTasks = remember(tasks, filter) {
        when (filter) {
            1 -> tasks.filter { !it.isDone }
            2 -> tasks.filter { it.isDone }
            else -> tasks
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PageBg)
            .navigationBarsPadding()
            .imePadding(),
    ) {
        PageTopBar(
            title = "Tasks",
            onBack = onBack,
            trailingActionText = if (doneCount > 0) "Clean done" else null,
            onTrailingAction = if (doneCount > 0) onClearCompleted else null,
        )

        // Filter chips: All | Pending | Done
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                Triple(0, "All", tasks.size),
                Triple(1, "Pending", pendingCount),
                Triple(2, "Done", doneCount),
            ).forEach { (id, label, count) ->
                val active = filter == id
                Text(
                    text = "$label ($count)",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (active) Color.White else DeepInk,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (active) AccentCoral else CardBg)
                        .border(1.dp, if (active) AccentCoral else CardBorder, RoundedCornerShape(999.dp))
                        .clickable { filter = id }
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Manual quick add bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardBg)
                    .border(1.dp, CardBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (draft.isEmpty()) {
                    Text("Add a task or say \"Task add kar...\"", fontSize = 14.sp, color = MutedInk.copy(alpha = 0.65f))
                }
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    cursorBrush = SolidColor(ActiveBorder),
                    textStyle = TextStyle(color = DeepInk, fontSize = 14.5.sp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(AccentCoral)
                    .clickable {
                        if (draft.isNotBlank()) {
                            onAddTask(draft)
                            draft = ""
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add task", tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }

        Spacer(Modifier.height(8.dp))

        if (filteredTasks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Checklist, contentDescription = null, tint = MutedInk.copy(alpha = 0.5f), modifier = Modifier.size(44.dp))
                    Text(
                        text = when (filter) {
                            1 -> "All caught up!"
                            2 -> "No completed tasks yet"
                            else -> "No tasks yet"
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = DeepInk,
                    )
                    Text(
                        text = if (filter == 0) "Add one above or ask $characterName by voice." else "Switch tabs to view other tasks.",
                        fontSize = 13.sp,
                        color = MutedInk,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                items(filteredTasks, key = { it.id }) { task ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(CardBg)
                            .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
                            .clickable { onToggleTask(task.id) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = if (task.isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (task.isDone) Color(0xFF15803D) else MutedInk,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.text,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (task.isDone) MutedInk.copy(alpha = 0.6f) else DeepInk,
                            )
                            if (task.createdAt.isNotBlank()) {
                                Text(task.createdAt, fontSize = 11.sp, color = MutedInk.copy(alpha = 0.7f))
                            }
                        }
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete",
                            tint = MutedInk.copy(alpha = 0.7f),
                            modifier = Modifier
                                .size(20.dp)
                                .clickable { onDeleteTask(task.id) },
                        )
                    }
                }
                item { Spacer(Modifier.height(14.dp)) }
            }
        }
    }
}

@Composable
fun MemoriesPage(
    memories: List<String>,
    onDeleteMemory: (String) -> Unit,
    onClearAll: () -> Unit,
    onBack: () -> Unit,
    characterName: String = "Kiki",
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PageBg)
            .navigationBarsPadding(),
    ) {
        PageTopBar(
            title = "What $characterName Remembers",
            onBack = onBack,
            trailingActionText = if (memories.isNotEmpty()) "Clear all" else null,
            onTrailingAction = if (memories.isNotEmpty()) onClearAll else null,
        )

        if (memories.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Psychology, contentDescription = null, tint = MutedInk.copy(alpha = 0.5f), modifier = Modifier.size(44.dp))
                    Text("Nothing remembered yet", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = DeepInk)
                    Text("Share facts or preferences while talking to $characterName.", fontSize = 13.sp, color = MutedInk)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                items(memories) { fact ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(CardBg)
                            .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(fact, fontSize = 14.sp, color = DeepInk, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(10.dp))
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Forget",
                            tint = MutedInk,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable { onDeleteMemory(fact) },
                        )
                    }
                }
                item { Spacer(Modifier.height(14.dp)) }
            }
        }
    }
}

@Composable
fun VoicePage(
    selectedVoice: KikiVoice,
    previewingVoice: KikiVoice?,
    isLiveActive: Boolean,
    onSelectVoice: (KikiVoice) -> Unit,
    onBack: () -> Unit,
    characterName: String = "Kiki",
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PageBg)
            .navigationBarsPadding(),
    ) {
        PageTopBar(title = "$characterName's Voice", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (isLiveActive) "Tap a voice to switch live." else "Tap any voice to hear a preview.",
                fontSize = 13.sp,
                color = MutedInk,
            )
            KikiVoice.entries.forEach { voice ->
                val selected = voice == selectedVoice
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) ActiveTint else CardBg)
                        .border(if (selected) 1.8.dp else 1.dp, if (selected) ActiveBorder else CardBorder, RoundedCornerShape(18.dp))
                        .clickable { onSelectVoice(voice) }
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (selected) Color.White else IconBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = if (selected) AccentCoral else DeepInk, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(voice.wireName, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = DeepInk)
                        Text(
                            text = if (previewingVoice == voice) "Playing sample..." else voice.vibe,
                            fontSize = 12.5.sp,
                            color = if (previewingVoice == voice) AccentCoral else MutedInk,
                        )
                    }
                    if (selected) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = AccentCoral, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun WakePhrasePage(
    currentPhrase: String,
    onSavePhrase: (String) -> Unit,
    onBack: () -> Unit,
    characterName: String = "Kiki",
) {
    var draft by remember(currentPhrase) { mutableStateOf(currentPhrase) }
    val presets = listOf(
        "Hey $characterName",
        "Hello $characterName",
        "Oye $characterName",
        "Suno $characterName",
        characterName,
        "Hey Buddy",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PageBg)
            .navigationBarsPadding()
            .imePadding(),
    ) {
        PageTopBar(
            title = "Wake Phrase",
            onBack = onBack,
            trailingActionText = "Save",
            onTrailingAction = {
                if (draft.isNotBlank()) {
                    onSavePhrase(draft)
                    onBack()
                }
            },
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            PageGroup("CUSTOM PHRASE") {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "What should activate $characterName?",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MutedInk,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PageBg)
                            .border(1.dp, ActiveBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        if (draft.isEmpty()) {
                            Text("e.g. Hey $characterName, Hello $characterName", fontSize = 14.5.sp, color = MutedInk.copy(alpha = 0.6f))
                        }
                        BasicTextField(
                            value = draft,
                            onValueChange = { draft = it.take(24) },
                            singleLine = true,
                            cursorBrush = SolidColor(ActiveBorder),
                            textStyle = TextStyle(color = DeepInk, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(
                        text = "Tip: $characterName automatically recognizes \"Hey\", \"Hello\", \"Hi\", \"OK\", and \"Oye\" before your base name too.",
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = MutedInk,
                    )
                }
            }

            PageGroup("QUICK PRESETS") {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.chunked(2).forEach { pair ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { preset ->
                                val selected = draft.equals(preset, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) ActiveTint else PageBg)
                                        .border(if (selected) 1.5.dp else 1.dp, if (selected) ActiveBorder else CardBorder, RoundedCornerShape(12.dp))
                                        .clickable {
                                            draft = preset
                                            onSavePhrase(preset)
                                        }
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(preset, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DeepInk)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CapabilitiesPage(
    onBack: () -> Unit,
    characterName: String = "Kiki",
) {
    val items = listOf(
        Triple(Icons.Rounded.Public, "Live Weather & News", "Say: \"Aaj Indore ka weather bata\" or \"Latest news bata\""),
        Triple(Icons.Rounded.Timer, "Background Timers", "Say: \"25 min study timer laga\" — Pause, +5m & alarm notification"),
        Triple(Icons.Rounded.Checklist, "Tasks & Notes", "Say: \"Task add kar: electricity bill\" or \"Mere tasks batao\""),
        Triple(Icons.AutoMirrored.Rounded.OpenInNew, "Open Phone Apps", "Say: \"YouTube, WhatsApp, Spotify ya Settings khol do\""),
        Triple(Icons.Rounded.Videocam, "Camera Peek Vision", "During a call, tap the Camera button and show anything"),
        Triple(Icons.Rounded.AutoAwesome, "3D Reactions & Modes", "Say: \"Stethoscope pahno\", \"Coffee piyo\", \"Dance\", \"Haso\""),
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PageBg)
            .navigationBarsPadding(),
    ) {
        PageTopBar(title = "What $characterName Can Do", onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items.forEach { (icon, title, desc) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(CardBg)
                        .border(1.dp, CardBorder, RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(IconBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, contentDescription = title, tint = AccentCoral, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = DeepInk)
                        Spacer(Modifier.height(2.dp))
                        Text(desc, fontSize = 12.5.sp, lineHeight = 18.sp, color = MutedInk)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
fun ApiKeyPage(
    activeCharacter: CharacterProfile,
    apiKeyMasked: String,
    hasLocalApiKey: Boolean,
    onSaveKey: (String) -> Unit,
    onClearKey: () -> Unit,
    onBack: () -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    var reveal by remember { mutableStateOf(false) }
    val accent = Color(activeCharacter.palette.accent)
    val deep = Color(activeCharacter.palette.accentDeep)
    val bg = Color(activeCharacter.palette.pageBg)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .navigationBarsPadding()
            .imePadding(),
    ) {
        PageTopBar(
            title = "Gemini API Key",
            onBack = onBack,
            trailingActionText = if (draft.isNotBlank()) "Save" else null,
            onTrailingAction = if (draft.isNotBlank()) {
                {
                    onSaveKey(draft)
                    draft = ""
                    onBack()
                }
            } else {
                null
            },
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            PageGroup("CURRENT STATUS") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(Color(activeCharacter.palette.activeTint)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = deep,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (hasLocalApiKey) "Saved on this device" else "Key status",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DeepInk,
                        )
                        Text(
                            text = apiKeyMasked,
                            fontSize = 12.5.sp,
                            color = MutedInk,
                        )
                    }
                }
            }

            PageGroup("SET OR UPDATE KEY") {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Paste your Gemini API key below to enable live voice chat with ${activeCharacter.displayName}.",
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = MutedInk,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(bg)
                            .border(1.dp, accent, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (draft.isEmpty()) {
                                Text(
                                    text = "Paste API key here",
                                    fontSize = 14.5.sp,
                                    color = MutedInk.copy(alpha = 0.6f),
                                )
                            }
                            BasicTextField(
                                value = draft,
                                onValueChange = { draft = it.trim() },
                                singleLine = true,
                                cursorBrush = SolidColor(accent),
                                visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                                textStyle = TextStyle(color = DeepInk, fontSize = 14.5.sp, fontWeight = FontWeight.Medium),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = if (reveal) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (reveal) "Hide key" else "Show key",
                            tint = MutedInk,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable { reveal = !reveal },
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (draft.isNotBlank()) deep else Color(0xFFD9C7C5))
                                .clickable(enabled = draft.isNotBlank()) {
                                    onSaveKey(draft)
                                    draft = ""
                                    onBack()
                                }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Save on phone",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }

                        if (hasLocalApiKey) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFFEE2E2))
                                    .clickable {
                                        onClearKey()
                                        draft = ""
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Remove",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFB91C1C),
                                )
                            }
                        }
                    }
                }
            }

            PageGroup("PRIVACY") {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Stored only on your phone",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = DeepInk,
                    )
                    Text(
                        text = "Your key stays inside this app's no-backup private storage, is never baked into the APK, and is sent only directly to Google's Gemini API.",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = MutedInk,
                    )
                }
            }
        }
    }
}
