package com.pocketdost.kiki.ui.components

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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketdost.kiki.model.KikiVoice
import com.pocketdost.kiki.model.SpeakerGain

private val SheetSurface = Color(0xFFFAF3F2)
private val CardBorder = Color(0xFFEDE0DE)
private val ActiveTint = Color(0xFFFBE3D4)
private val ActiveBorder = Color(0xFFE89B74)
private val DeepInk = Color(0xFF171314)
private val MutedInk = Color(0xFF6B5E61)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KikiSettingsSheet(
    userName: String,
    selectedVoice: KikiVoice,
    previewingVoice: KikiVoice?,
    speakerGain: SpeakerGain,
    showSubtitles: Boolean,
    wakeWordEnabled: Boolean,
    memories: List<String>,
    isLiveActive: Boolean,
    onDismiss: () -> Unit,
    onUserNameChange: (String) -> Unit,
    onSelectVoice: (KikiVoice) -> Unit,
    onSelectSpeakerGain: (SpeakerGain) -> Unit,
    onToggleSubtitles: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onClearAllMemories: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                .padding(horizontal = 22.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Settings",
                    fontSize = 21.sp,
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

            // 1. User Name
            SettingSection(
                title = "Your name",
                trailingHint = if (isLiveActive) "Next session" else null,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    if (userName.isEmpty()) {
                        Text(
                            text = "What should Kiki call you?",
                            fontSize = 15.sp,
                            color = MutedInk.copy(alpha = 0.65f),
                        )
                    }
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

            // 2. Kiki's Voice
            SettingSection(
                title = "Kiki's voice",
                trailingHint = if (isLiveActive) "Switches live" else null,
            ) {
                val voices = KikiVoice.entries
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    voices.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            pair.forEach { voice ->
                                val selected = voice == selectedVoice
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (selected) ActiveTint else Color.White)
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) ActiveBorder else CardBorder,
                                            shape = RoundedCornerShape(16.dp),
                                        )
                                        .clickable { onSelectVoice(voice) }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                ) {
                                    Text(
                                        text = voice.wireName,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = DeepInk,
                                    )
                                    Text(
                                        text = if (previewingVoice == voice) "Playing sample..." else voice.vibe,
                                        fontSize = 12.sp,
                                        color = if (previewingVoice == voice) ActiveBorder else MutedInk,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Speaker Volume Boost
            SettingSection(title = "Speaker volume boost") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SpeakerGain.entries.forEach { gain ->
                        val selected = gain == speakerGain
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) ActiveTint else Color.Transparent)
                                .clickable { onSelectSpeakerGain(gain) }
                                .padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = gain.label,
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = DeepInk,
                            )
                            Text(
                                text = gain.ratioLabel,
                                fontSize = 11.sp,
                                color = MutedInk,
                            )
                        }
                    }
                }
            }

            // 4. Live Subtitles Toggle
            SettingSwitchCard(
                title = "Live captions",
                subtitle = "Show spoken subtitles below Kiki",
                checked = showSubtitles,
                onCheckedChange = onToggleSubtitles,
            )

            // 5. Offline Wake Word ("Kiki") while app is open
            SettingSwitchCard(
                title = "Say \"Kiki\" to wake",
                subtitle = "Hands-free offline trigger while app is open",
                checked = wakeWordEnabled,
                onCheckedChange = onToggleWakeWord,
            )

            // 5. Memories
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "What Kiki remembers",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MutedInk,
                    )
                    if (memories.isNotEmpty()) {
                        Text(
                            text = "Clear all",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFB4534B),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onClearAllMemories() }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .border(1.dp, CardBorder, RoundedCornerShape(16.dp)),
                ) {
                    if (memories.isEmpty()) {
                        Text(
                            text = "Nothing saved yet. Kiki picks up important details naturally as you talk.",
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = MutedInk,
                            modifier = Modifier.padding(16.dp),
                        )
                    } else {
                        memories.forEachIndexed { index, fact ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 10.dp, top = 11.dp, bottom = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = fact,
                                    fontSize = 14.sp,
                                    lineHeight = 19.sp,
                                    color = DeepInk,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable { onDeleteMemory(fact) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove memory",
                                        tint = MutedInk,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            if (index < memories.lastIndex) {
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = Color(0xFFF3E8E6),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SettingSwitchCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = DeepInk,
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = MutedInk,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = ActiveBorder,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color(0xFFE0D1CF),
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

@Composable
private fun SettingSection(
    title: String,
    trailingHint: String? = null,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MutedInk,
            )
            if (trailingHint != null) {
                Text(
                    text = trailingHint,
                    fontSize = 12.sp,
                    color = ActiveBorder,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        content()
    }
}
