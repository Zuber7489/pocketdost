package com.pocketdost.kiki.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketdost.kiki.model.ActiveMode
import com.pocketdost.kiki.model.ChatMessage
import com.pocketdost.kiki.model.StudyPhase
import com.pocketdost.kiki.ui.components.KikiRiveStage
import com.pocketdost.kiki.ui.theme.DostColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PocketDostScreen(
    viewModel: PocketDostViewModel,
    onRequestMicPermission: (onGranted: () -> Unit) -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val haptic = LocalHapticFeedback.current
    var inputText by remember { mutableStateOf("") }
    var showContextSheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val targetAccent = when (state.userContext.activeMode) {
        ActiveMode.CHITCHAT -> DostColors.AccentChitchat
        ActiveMode.VENT -> DostColors.AccentVent
        ActiveMode.STUDY_BUDDY -> DostColors.AccentStudy
    }
    val accentColor by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(350),
        label = "mode_accent",
    )

    LaunchedEffect(state.messages.size, state.isSendingText) {
        val total = state.messages.size + if (state.isSendingText) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Scaffold(
        containerColor = DostColors.BgDeep,
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.14f),
                            DostColors.BgDeep,
                            DostColors.BgDeep,
                        ),
                    ),
                )
                .padding(innerPadding),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Flagship Top Header
                TopAppHeader(
                    isLive = state.isLiveConnected,
                    isConnecting = state.isLiveConnecting,
                    streakDays = state.userContext.streakDays,
                    accentColor = accentColor,
                    onOpenSettings = { showContextSheet = true },
                )

                // Segmented Mode Switcher
                ModeSegmentedBar(
                    activeMode = state.userContext.activeMode,
                    accentColor = accentColor,
                    onSelect = { mode ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.selectMode(mode)
                    },
                )

                // Hero Kiki Stage
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    KikiRiveStage(
                        mood = state.mood,
                        isListening = state.isLiveConnected,
                        isSpeaking = state.isSpeaking,
                        accentColor = accentColor,
                        onPoke = viewModel::pokeKiki,
                    )

                    Surface(
                        color = DostColors.SurfaceCard.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.border(1.dp, DostColors.BorderHairline, RoundedCornerShape(999.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(accentColor),
                            )
                            Text(
                                text = "Kiki is ${state.mood.wireName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = DostColors.TextPrimary,
                            )
                        }
                    }
                }

                // Live Voice Call Active Banner
                AnimatedVisibility(
                    visible = state.isLiveConnected,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    LiveVoiceBanner(
                        isSpeaking = state.isSpeaking,
                        accentColor = accentColor,
                        onEndCall = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.toggleLiveVoice()
                        },
                    )
                }

                // Study Buddy Focus Card
                if (state.userContext.activeMode == ActiveMode.STUDY_BUDDY) {
                    StudyBuddyCard(
                        secondsLeft = state.studySecondsLeft,
                        phase = state.userContext.studyPhase,
                        running = state.studyRunning,
                        accentColor = accentColor,
                        onToggle = viewModel::toggleStudyTimer,
                        onSwitch = viewModel::switchStudyPhase,
                    )
                }

                if (!state.hasApiKey) {
                    InlineAlertBanner("Set GEMINI_API_KEY in .env and sync Gradle to talk with Kiki.")
                }
                state.errorMessage?.let { err ->
                    InlineAlertBanner(err)
                }

                // Chat Feed or Quick Starters
                if (state.messages.isEmpty() && !state.isSendingText) {
                    EmptyChatStarters(
                        activeMode = state.userContext.activeMode,
                        accentColor = accentColor,
                        onStarterClick = { starter ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.sendTextMessage(starter)
                        },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(state.messages, key = { it.id }) { msg ->
                            ChatBubbleItem(
                                message = msg,
                                userName = state.userContext.userName,
                                accentColor = accentColor,
                            )
                        }
                        if (state.isSendingText) {
                            item(key = "typing_indicator") {
                                TypingIndicatorBubble()
                            }
                        }
                    }
                }

                // Floating Pill Composer Dock
                ComposerDock(
                    text = inputText,
                    onTextChange = { inputText = it },
                    isLiveConnected = state.isLiveConnected,
                    isLiveConnecting = state.isLiveConnecting,
                    isSendingText = state.isSendingText,
                    accentColor = accentColor,
                    onMicClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (state.isLiveConnected || state.isLiveConnecting) {
                            viewModel.toggleLiveVoice()
                        } else {
                            onRequestMicPermission { viewModel.toggleLiveVoice() }
                        }
                    },
                    onSend = {
                        if (inputText.isNotBlank()) {
                            viewModel.sendTextMessage(inputText)
                            inputText = ""
                        }
                    },
                )
            }
        }
    }

    if (showContextSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var newMemory by remember { mutableStateOf("") }
        var showPromptInspector by remember { mutableStateOf(false) }
        val ctx = state.userContext

        ModalBottomSheet(
            onDismissRequest = { showContextSheet = false },
            sheetState = sheetState,
            containerColor = DostColors.SurfaceElevated,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Dost Profile & Memory", style = MaterialTheme.typography.titleLarge)

                Surface(
                    color = DostColors.SurfaceCard,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, DostColors.BorderHairline, RoundedCornerShape(16.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = ctx.userName,
                            onValueChange = { name -> viewModel.updateUserContext { it.copy(userName = name) } },
                            label = { Text("Your Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        OutlinedTextField(
                            value = ctx.streakDays.toString(),
                            onValueChange = { v ->
                                val parsed = v.filter { it.isDigit() }.toIntOrNull() ?: 0
                                viewModel.updateUserContext { it.copy(streakDays = parsed) }
                            },
                            label = { Text("Streak Days") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Text("Shared Memories", style = MaterialTheme.typography.titleMedium)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ctx.memories.forEachIndexed { idx, mem ->
                        Surface(
                            color = DostColors.SurfaceCard,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, DostColors.BorderHairline, RoundedCornerShape(14.dp)),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = mem,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = {
                                        viewModel.updateUserContext {
                                            it.copy(memories = it.memories.filterIndexed { i, _ -> i != idx })
                                        }
                                    },
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remove memory",
                                        tint = DostColors.TextSecondary,
                                    )
                                }
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newMemory,
                        onValueChange = { newMemory = it },
                        placeholder = { Text("Add a memory (e.g. Exam on Friday)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = accentColor,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .clickable {
                                val trimmed = newMemory.trim()
                                if (trimmed.isNotEmpty()) {
                                    viewModel.updateUserContext { it.copy(memories = it.memories + trimmed) }
                                    newMemory = ""
                                }
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add", tint = DostColors.BgDeep)
                        }
                    }
                }

                // Collapsible System Prompt Inspector
                Surface(
                    color = DostColors.SurfaceCard,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, DostColors.BorderHairline, RoundedCornerShape(14.dp))
                        .clickable { showPromptInspector = !showPromptInspector },
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("System Prompt Inspector", style = MaterialTheme.typography.labelMedium)
                            Icon(
                                imageVector = if (showPromptInspector) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = DostColors.TextSecondary,
                            )
                        }
                        if (showPromptInspector) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = viewModel.renderedPromptPreview(),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = DostColors.TextSecondary,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun TopAppHeader(
    isLive: Boolean,
    isConnecting: Boolean,
    streakDays: Int,
    accentColor: Color,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.16f))
                    .border(1.dp, accentColor.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isLive -> DostColors.LiveGreen
                                isConnecting -> DostColors.StreakAmber
                                else -> accentColor
                            },
                        ),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Pocket Dost", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = when {
                        isLive -> "Live voice active"
                        isConnecting -> "Connecting Kiki..."
                        else -> "Kiki · Online"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isLive) DostColors.LiveGreen else DostColors.TextSecondary,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                color = DostColors.StreakAmber.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.border(
                    1.dp,
                    DostColors.StreakAmber.copy(alpha = 0.30f),
                    RoundedCornerShape(999.dp),
                ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = "Streak",
                        tint = DostColors.StreakAmber,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${streakDays}d",
                        color = DostColors.StreakAmber,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Surface(
                color = DostColors.SurfaceCard,
                shape = CircleShape,
                modifier = Modifier
                    .size(38.dp)
                    .border(1.dp, DostColors.BorderHairline, CircleShape)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenSettings),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Dost settings",
                        tint = DostColors.TextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeSegmentedBar(
    activeMode: ActiveMode,
    accentColor: Color,
    onSelect: (ActiveMode) -> Unit,
) {
    Surface(
        color = DostColors.SurfaceElevated,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .border(1.dp, DostColors.BorderHairline, RoundedCornerShape(16.dp)),
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ActiveMode.entries.forEach { mode ->
                val selected = mode == activeMode
                val bg by animateColorAsState(
                    targetValue = if (selected) accentColor.copy(alpha = 0.22f) else Color.Transparent,
                    animationSpec = tween(220),
                    label = "pill_bg",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bg)
                        .then(
                            if (selected) {
                                Modifier.border(
                                    1.dp,
                                    accentColor.copy(alpha = 0.45f),
                                    RoundedCornerShape(12.dp),
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clickable { onSelect(mode) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = mode.label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) DostColors.TextPrimary else DostColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveVoiceBanner(
    isSpeaking: Boolean,
    accentColor: Color,
    onEndCall: () -> Unit,
) {
    val infinite = rememberInfiniteTransition(label = "wave")
    val bar1 by infinite.animateFloat(
        initialValue = 0.3f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(280), RepeatMode.Reverse),
        label = "b1",
    )
    val bar2 by infinite.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(340), RepeatMode.Reverse),
        label = "b2",
    )
    val bar3 by infinite.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(240), RepeatMode.Reverse),
        label = "b3",
    )

    val activeColor = if (isSpeaking) DostColors.LiveGreen else accentColor

    Surface(
        color = activeColor.copy(alpha = 0.14f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .border(1.dp, activeColor.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(18.dp),
                ) {
                    listOf(bar1, bar2, bar3).forEach { level ->
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height((16 * level).dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(activeColor),
                        )
                    }
                }
                Text(
                    text = if (isSpeaking) "Kiki bol rahi hai..." else "Kiki sun rahi hai — bolo yaar",
                    style = MaterialTheme.typography.labelMedium,
                    color = DostColors.TextPrimary,
                )
            }

            Surface(
                color = DostColors.LiveRed,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onEndCall),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.Rounded.CallEnd,
                        contentDescription = "End voice",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp),
                    )
                    Text("End", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun StudyBuddyCard(
    secondsLeft: Int,
    phase: StudyPhase,
    running: Boolean,
    accentColor: Color,
    onToggle: () -> Unit,
    onSwitch: () -> Unit,
) {
    val totalSeconds = if (phase == StudyPhase.BREAK) 5 * 60f else 25 * 60f
    val progress = (secondsLeft / totalSeconds).coerceIn(0f, 1f)
    val mins = secondsLeft / 60
    val secs = secondsLeft % 60
    val phaseLabel = if (phase == StudyPhase.BREAK) "Recharge Break" else "Deep Focus"

    Surface(
        color = DostColors.SurfaceCard,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .border(1.dp, accentColor.copy(alpha = 0.28f), RoundedCornerShape(16.dp)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp)) {
                    CircularProgressIndicator(
                        progress = { progress },
                        strokeWidth = 3.5.dp,
                        color = accentColor,
                        trackColor = accentColor.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(phaseLabel, style = MaterialTheme.typography.labelSmall, color = accentColor)
                    Text(
                        text = "%02d:%02d".format(mins, secs),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = DostColors.TextPrimary,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    color = accentColor.copy(alpha = 0.18f),
                    shape = CircleShape,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggle),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (running) "Pause" else "Start",
                            tint = accentColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Surface(
                    color = DostColors.SurfaceElevated,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(36.dp)
                        .border(1.dp, DostColors.BorderHairline, CircleShape)
                        .clip(CircleShape)
                        .clickable(onClick = onSwitch),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Switch phase",
                            tint = DostColors.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyChatStarters(
    activeMode: ActiveMode,
    accentColor: Color,
    onStarterClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val starters = when (activeMode) {
        ActiveMode.CHITCHAT -> listOf(
            "Oye Kiki, kya scene hai aaj?",
            "Aaj ka din kaafi crazy tha yaar",
            "Chai break chal raha hai, kuch suna!",
        )
        ActiveMode.VENT -> listOf(
            "Yaar aaj dimaag thak gaya hai",
            "Bas sun le thodi der, kuch advice mat dena",
            "Kuch samajh nahi aa raha kya karun",
        )
        ActiveMode.STUDY_BUDDY -> listOf(
            "25 min focus block start karein?",
            "Break me thoda recharge karate hain",
            "Aaj syllabus niptana hai yaar",
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Tap the mic to talk live, or pick a vibe",
            style = MaterialTheme.typography.bodyMedium,
            color = DostColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            starters.forEach { prompt ->
                Surface(
                    color = DostColors.SurfaceCard,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .border(1.dp, accentColor.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onStarterClick(prompt) },
                ) {
                    Text(
                        text = prompt,
                        fontSize = 12.sp,
                        color = DostColors.TextPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatBubbleItem(
    message: ChatMessage,
    userName: String,
    accentColor: Color,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.isUser) Alignment.End else Alignment.Start,
    ) {
        Surface(
            color = if (message.isUser) accentColor.copy(alpha = 0.22f) else DostColors.SurfaceBubbleKiki,
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (message.isUser) 20.dp else 6.dp,
                bottomEnd = if (message.isUser) 6.dp else 20.dp,
            ),
            modifier = Modifier
                .widthIn(max = 296.dp)
                .border(
                    1.dp,
                    if (message.isUser) accentColor.copy(alpha = 0.35f) else DostColors.BorderHairline,
                    RoundedCornerShape(
                        topStart = 20.dp,
                        topEnd = 20.dp,
                        bottomStart = if (message.isUser) 20.dp else 6.dp,
                        bottomEnd = if (message.isUser) 6.dp else 20.dp,
                    ),
                ),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = DostColors.TextPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${if (message.isUser) userName.ifBlank { "You" } else "Kiki"} · ${message.timestamp}",
                    fontSize = 10.sp,
                    color = DostColors.TextMuted,
                )
            }
        }
    }
}

@Composable
private fun TypingIndicatorBubble() {
    val infinite = rememberInfiniteTransition(label = "typing")
    val a1 by infinite.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(450, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "d1",
    )
    val a2 by infinite.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(450, delayMillis = 140, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "d2",
    )
    val a3 by infinite.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(450, delayMillis = 280, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "d3",
    )

    Surface(
        color = DostColors.SurfaceBubbleKiki,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 6.dp),
        modifier = Modifier.border(1.dp, DostColors.BorderHairline, RoundedCornerShape(20.dp)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(a1, a2, a3).forEach { alpha ->
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(DostColors.TextSecondary.copy(alpha = alpha)),
                )
            }
        }
    }
}

@Composable
private fun ComposerDock(
    text: String,
    onTextChange: (String) -> Unit,
    isLiveConnected: Boolean,
    isLiveConnecting: Boolean,
    isSendingText: Boolean,
    accentColor: Color,
    onMicClick: () -> Unit,
    onSend: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(DostColors.BgDeep.copy(alpha = 0.94f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Voice Call CTA Button
        Surface(
            color = when {
                isLiveConnected -> DostColors.LiveRed
                isLiveConnecting -> accentColor.copy(alpha = 0.3f)
                else -> DostColors.SurfaceCard
            },
            shape = CircleShape,
            modifier = Modifier
                .size(48.dp)
                .border(
                    1.dp,
                    if (isLiveConnected) DostColors.LiveRed else DostColors.BorderHairline,
                    CircleShape,
                )
                .clip(CircleShape)
                .clickable(enabled = !isLiveConnecting, onClick = onMicClick),
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isLiveConnecting) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = accentColor,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Icon(
                        imageVector = if (isLiveConnected) Icons.Rounded.CallEnd else Icons.Rounded.Mic,
                        contentDescription = if (isLiveConnected) "End voice" else "Start live voice",
                        tint = if (isLiveConnected) Color.White else accentColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }

        // Floating Pill Input
        Surface(
            color = DostColors.SurfaceCard,
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier
                .weight(1f)
                .border(1.dp, DostColors.BorderHairline, RoundedCornerShape(26.dp)),
        ) {
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (text.isEmpty()) {
                        Text(
                            text = if (isLiveConnected) "Speaking live... or type" else "Bol yaar, kya chal raha hai?",
                            color = DostColors.TextMuted,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = onTextChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = DostColors.TextPrimary),
                        cursorBrush = SolidColor(accentColor),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(Modifier.width(6.dp))

                val canSend = text.isNotBlank() && !isSendingText
                Surface(
                    color = if (canSend) accentColor else DostColors.SurfaceElevated,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(enabled = canSend, onClick = onSend),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send",
                            tint = if (canSend) DostColors.BgDeep else DostColors.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineAlertBanner(text: String) {
    Surface(
        color = DostColors.StreakAmber.copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .border(1.dp, DostColors.StreakAmber.copy(alpha = 0.28f), RoundedCornerShape(12.dp)),
    ) {
        Text(
            text = text,
            color = Color(0xFFFCD34D),
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}
