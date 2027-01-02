package com.pocketdost.kiki.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketdost.kiki.model.CharacterMood
import com.pocketdost.kiki.model.CharacterPalette
import com.pocketdost.kiki.model.CharacterProfile
import com.pocketdost.kiki.model.CharacterRegistry
import com.pocketdost.kiki.model.ChatMessage
import com.pocketdost.kiki.model.KikiTask
import com.pocketdost.kiki.ui.components.CameraPeekOverlay
import com.pocketdost.kiki.ui.components.KikiRiveStage
import com.pocketdost.kiki.ui.components.KikiSettingsSheet
import com.pocketdost.kiki.ui.theme.DostColors
import kotlinx.coroutines.delay
import java.util.Calendar

private val WarmApricot = Color(0xFFFAD0B0)
private val WarmPeach = Color(0xFFF3B391)
private val RoseCoralStart = Color(0xFFE58278)
private val RoseCoralEnd = Color(0xFFCB5E58)
private val DeepInk = Color(0xFF171314)
private val MutedInk = Color(0xFF63585B)

/**
 * Dreamy Pastel Studio Voice-First UI with multi-radial mesh backdrop (zero hard edges),
 * harmonized coral-rose live call controls, quiet keyboard toggle, and expandable chat log.
 */
@Composable
fun PocketDostScreen(
    viewModel: PocketDostViewModel,
    onRequestMicPermission: (onGranted: () -> Unit) -> Unit,
    onRequestCameraPermission: (onGranted: () -> Unit) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    val haptic = LocalHapticFeedback.current
    var currentRoute by remember { mutableStateOf(KikiRoute.HOME) }
    var showCharacterSheet by remember { mutableStateOf(false) }
    val pendingTaskCount = remember(state.tasks) { state.tasks.count { !it.isDone } }
    val activeChar = state.activeCharacter
    val charName = activeChar.displayName
    val palette = activeChar.palette

    BackHandler(enabled = currentRoute != KikiRoute.HOME) {
        currentRoute = when (currentRoute) {
            KikiRoute.SETTINGS, KikiRoute.CHARACTERS, KikiRoute.HOME -> KikiRoute.HOME
            else -> KikiRoute.SETTINGS
        }
    }
    val hourNow = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val isNightHeader = hourNow >= 21 || hourNow < 5
    val headerInk = if (isNightHeader) Color.White else Color(0xFF2B2123)
    val headerChipBg = if (isNightHeader) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.56f)
    val headerChipBorder = if (isNightHeader) Color.White.copy(alpha = 0.38f) else Color.White.copy(alpha = 0.85f)

    val targetOrbAccent = when (state.mood) {
        CharacterMood.COMFORTING -> Color(0xFFE6C8F8)
        CharacterMood.LISTENING -> Color(0xFFA7F3D0)
        else -> Color(palette.orbStart)
    }
    val orbAccent by animateColorAsState(targetValue = targetOrbAccent, animationSpec = tween(450), label = "orb")
    val orbEnd by animateColorAsState(targetValue = Color(palette.orbEnd), animationSpec = tween(450), label = "orbEnd")
    val accentDeep by animateColorAsState(targetValue = Color(palette.accentDeep), animationSpec = tween(450), label = "accentDeep")

    Scaffold(
        containerColor = Color(palette.baseLow),
        modifier = Modifier.fillMaxSize(),
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
        ) {
            // Seamless multi-radial studio lighting tinted for the active companion
            PastelStudioBackdrop(isLive = state.isLiveConnected, palette = palette)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Top Header: Switchable Companion Pill on left, Tasks & Gear on right
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(headerChipBg)
                            .border(1.dp, headerChipBorder, RoundedCornerShape(999.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showCharacterSheet = true
                            }
                            .padding(start = 6.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            painter = painterResource(characterThumbRes(activeChar.id)),
                            contentDescription = charName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = charName.lowercase(),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                            color = headerInk,
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        state.isLiveConnected -> DostColors.LiveGreen
                                        state.isLiveConnecting -> DostColors.StreakAmber
                                        else -> Color(palette.accent)
                                    },
                                ),
                        )
                        Spacer(Modifier.width(3.dp))
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Switch companion",
                            tint = headerInk.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(headerChipBg)
                                .border(
                                    width = 1.dp,
                                    color = headerChipBorder,
                                    shape = CircleShape,
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    currentRoute = KikiRoute.TASKS
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Checklist,
                                contentDescription = "Tasks",
                                tint = headerInk,
                                modifier = Modifier.size(21.dp),
                            )
                            if (pendingTaskCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 2.dp, end = 2.dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(RoseCoralEnd),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (pendingTaskCount > 9) "9+" else pendingTaskCount.toString(),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(headerChipBg)
                                .border(
                                    width = 1.dp,
                                    color = headerChipBorder,
                                    shape = CircleShape,
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    currentRoute = KikiRoute.SETTINGS
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Settings",
                                tint = headerInk,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                if (!state.hasApiKey) {
                    InlineAlertBanner(
                        text = "Tap to add your Gemini API key and wake $charName.",
                        onClick = { currentRoute = KikiRoute.API_KEY },
                    )
                }
                state.errorMessage?.let { err ->
                    InlineAlertBanner(err)
                }
                AnimatedVisibility(visible = state.activeTimerRemainingSec > 0) {
                    TimerCountdownPill(
                        label = state.activeTimerLabel ?: "Timer",
                        remainingSec = state.activeTimerRemainingSec,
                        isPaused = state.isTimerPaused,
                        onPauseResume = viewModel::pauseOrResumeTimer,
                        onExtend = { viewModel.extendTimer(5) },
                        onCancel = viewModel::cancelTimer,
                    )
                }
                AnimatedVisibility(visible = !state.sessionNotice.isNullOrBlank()) {
                    state.sessionNotice?.let { notice ->
                        SessionNoticePill(
                            text = notice,
                            onDismiss = viewModel::dismissSessionNotice,
                        )
                    }
                }

                // Backgroundless 3D Companion Stage + Frosted Subtitle Card
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    KikiRiveStage(
                        mood = state.mood,
                        isListening = state.isLiveConnected,
                        isSpeaking = state.isSpeaking,
                        accentColor = orbAccent,
                        onPoke = viewModel::pokeKiki,
                        stageSize = 330.dp,
                        voiceAmplitude = state.voiceAmplitude,
                        micAmplitude = state.micAmplitude,
                        activeMode = state.userContext.activeMode,
                        reaction = state.reaction,
                        reactionSeq = state.reactionSeq,
                        characterId = activeChar.id,
                    )

                    Spacer(Modifier.height(8.dp))

                    val showCaptionCard = (state.showSubtitles && state.captionsVisible && state.messages.isNotEmpty()) ||
                        state.isLiveConnected ||
                        state.isLiveConnecting

                    AnimatedVisibility(
                        visible = showCaptionCard,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        LightStudioSubtitles(
                            characterName = charName,
                            isLiveConnected = state.isLiveConnected,
                            isLiveConnecting = state.isLiveConnecting,
                            isSpeaking = state.isSpeaking,
                            isMicMuted = state.isMicMuted,
                            recentMessages = if (state.showSubtitles && state.captionsVisible) state.messages.takeLast(2) else emptyList(),
                            hasMoreHistory = state.messages.isNotEmpty(),
                            onExpandHistory = { currentRoute = KikiRoute.HISTORY },
                        )
                    }
                }

                // Bottom Voice Orb Controls
                Column(
                    modifier = Modifier.padding(bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (!state.isLiveConnected && !state.isLiveConnecting) {
                        val hints = remember {
                            listOf(
                                "Try: \"25 min study timer laga\"",
                                "Try: \"Task add kar: electricity bill\"",
                                "Try: \"Aaj ka weather bata\"",
                                "Try: \"Stethoscope pahno\"",
                                "Try: \"YouTube khol do\"",
                            )
                        }
                        var hintIndex by remember { mutableStateOf(0) }
                        LaunchedEffect(Unit) {
                            while (true) {
                                delay(3800L)
                                hintIndex = (hintIndex + 1) % hints.size
                            }
                        }

                        if (state.isWakeWordListening) {
                            val wakePulse = rememberInfiniteTransition(label = "wake_pulse")
                            val dotScale by wakePulse.animateFloat(
                                initialValue = 0.75f,
                                targetValue = 1.25f,
                                animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                                label = "wake_dot",
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier.padding(bottom = 4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .scale(dotScale)
                                        .clip(CircleShape)
                                        .background(Color(0xFFE89B74)),
                                )
                                Text(
                                    text = "Say \"${state.wakePhrase}\" or tap mic",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MutedInk.copy(alpha = 0.85f),
                                )
                            }
                        }
                        Text(
                            text = hints[hintIndex],
                            fontSize = 11.5.sp,
                            color = MutedInk.copy(alpha = 0.65f),
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }

                    val orbHaloScale by animateFloatAsState(
                        targetValue = if (state.isLiveConnected && !state.isMicMuted) 1f + (state.micAmplitude * 0.30f) else 1f,
                        animationSpec = tween(90),
                        label = "orb_halo",
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        if (state.isLiveConnected) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (state.isVisionActive) Color(0xFFDCFCE7) else Color.White.copy(alpha = 0.56f),
                                    )
                                    .border(
                                        1.dp,
                                        if (state.isVisionActive) Color(0xFF86EFAC) else Color.White.copy(alpha = 0.78f),
                                        CircleShape,
                                    )
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (state.isVisionActive) {
                                            viewModel.toggleVision(false)
                                        } else {
                                            onRequestCameraPermission { viewModel.toggleVision(true) }
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (state.isVisionActive) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                    contentDescription = if (state.isVisionActive) "Turn off camera peek" else "Turn on camera peek",
                                    tint = if (state.isVisionActive) Color(0xFF15803D) else DeepInk,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }

                        val isMicLive = state.isLiveConnected || state.isLiveConnecting
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(100.dp),
                        ) {
                            if (state.isLiveConnected && !state.isMicMuted) {
                                Box(
                                    modifier = Modifier
                                        .size(80.dp)
                                        .scale(orbHaloScale)
                                        .clip(CircleShape)
                                        .background(RoseCoralStart.copy(alpha = 0.24f + state.micAmplitude * 0.24f)),
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isMicLive) {
                                            Brush.linearGradient(listOf(RoseCoralStart, RoseCoralEnd))
                                        } else {
                                            Brush.linearGradient(listOf(orbAccent, orbEnd))
                                        },
                                    )
                                    .border(
                                        width = 2.5.dp,
                                        color = Color.White.copy(alpha = 0.92f),
                                        shape = CircleShape,
                                    )
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (isMicLive) {
                                            viewModel.toggleLiveVoice()
                                        } else {
                                            onRequestMicPermission { viewModel.toggleLiveVoice() }
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (state.isLiveConnecting) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.5.dp,
                                        color = DeepInk,
                                        modifier = Modifier.size(26.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (isMicLive) Icons.Rounded.CallEnd else Icons.Rounded.Mic,
                                        contentDescription = if (isMicLive) "End voice" else "Talk to $charName",
                                        tint = if (isMicLive) Color.White else DeepInk,
                                        modifier = Modifier.size(30.dp),
                                    )
                                }
                            }
                        }

                        if (state.isLiveConnected) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (state.isMicMuted) Color(0xFFFEE2E2) else Color.White.copy(alpha = 0.56f),
                                    )
                                    .border(
                                        1.dp,
                                        if (state.isMicMuted) Color(0xFFFCA5A5) else Color.White.copy(alpha = 0.78f),
                                        CircleShape,
                                    )
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.toggleMicMute()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (state.isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                    contentDescription = if (state.isMicMuted) "Unmute mic" else "Mute mic",
                                    tint = if (state.isMicMuted) Color(0xFFB91C1C) else DeepInk,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (state.isLiveConnected && state.isVisionActive) {
                CameraPeekOverlay(
                    onFrameCaptured = viewModel::sendCameraFrame,
                    onClose = { viewModel.toggleVision(false) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 104.dp, end = 20.dp),
                )
            }

            if (showCharacterSheet) {
                CharacterPickerSheet(
                    activeCharacter = activeChar,
                    isLiveActive = state.isLiveConnected || state.isLiveConnecting,
                    onSelectCharacter = { id ->
                        viewModel.selectCharacter(id)
                        showCharacterSheet = false
                    },
                    onDismiss = { showCharacterSheet = false },
                )
            }

            if (currentRoute != KikiRoute.HOME) {
                AnimatedContent(
                    targetState = currentRoute,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "kiki_route",
                ) { route ->
                    when (route) {
                        KikiRoute.CHARACTERS -> CharactersPage(
                            activeCharacter = activeChar,
                            isLiveActive = state.isLiveConnected || state.isLiveConnecting,
                            onSelectCharacter = { id ->
                                viewModel.selectCharacter(id)
                                currentRoute = KikiRoute.HOME
                            },
                            onBack = { currentRoute = KikiRoute.SETTINGS },
                        )
                        KikiRoute.SETTINGS -> SettingsPage(
                            activeCharacter = activeChar,
                            userName = state.userContext.userName,
                            selectedVoice = state.voice,
                            showSubtitles = state.showSubtitles,
                            wakeWordEnabled = state.wakeWordEnabled,
                            wakePhrase = state.wakePhrase,
                            apiKeyMasked = state.apiKeyMasked,
                            memoriesCount = state.userContext.memories.size,
                            messageCount = state.messages.size,
                            pendingTaskCount = pendingTaskCount,
                            onBack = { currentRoute = KikiRoute.HOME },
                            onNavigate = { currentRoute = it },
                            onToggleSubtitles = viewModel::setShowSubtitles,
                            onToggleWakeWord = { enabled ->
                                if (enabled) {
                                    onRequestMicPermission {
                                        viewModel.setWakeWordEnabled(enabled = true, micGranted = true)
                                    }
                                } else {
                                    viewModel.setWakeWordEnabled(enabled = false, micGranted = false)
                                }
                            },
                        )
                        KikiRoute.ACCOUNT -> AccountPage(
                            userName = state.userContext.userName,
                            isLiveActive = state.isLiveConnected || state.isLiveConnecting,
                            onUserNameChange = viewModel::updateUserName,
                            onBack = { currentRoute = KikiRoute.SETTINGS },
                            characterName = charName,
                        )
                        KikiRoute.HISTORY -> HistoryPage(
                            messages = state.messages,
                            onClear = viewModel::clearChatHistory,
                            onBack = { currentRoute = KikiRoute.SETTINGS },
                            characterName = charName,
                        )
                        KikiRoute.TASKS -> TasksPage(
                            tasks = state.tasks,
                            onAddTask = viewModel::addTask,
                            onToggleTask = viewModel::toggleTask,
                            onDeleteTask = viewModel::deleteTask,
                            onClearCompleted = viewModel::clearCompletedTasks,
                            onBack = { currentRoute = KikiRoute.HOME },
                            characterName = charName,
                        )
                        KikiRoute.MEMORIES -> MemoriesPage(
                            memories = state.userContext.memories,
                            onDeleteMemory = viewModel::deleteMemory,
                            onClearAll = viewModel::clearAllMemories,
                            onBack = { currentRoute = KikiRoute.SETTINGS },
                            characterName = charName,
                        )
                        KikiRoute.VOICE -> VoicePage(
                            selectedVoice = state.voice,
                            previewingVoice = state.previewingVoice,
                            isLiveActive = state.isLiveConnected || state.isLiveConnecting,
                            onSelectVoice = viewModel::selectVoice,
                            onBack = { currentRoute = KikiRoute.SETTINGS },
                            characterName = charName,
                        )
                        KikiRoute.WAKE_PHRASE -> WakePhrasePage(
                            currentPhrase = state.wakePhrase,
                            onSavePhrase = viewModel::updateWakePhrase,
                            onBack = { currentRoute = KikiRoute.SETTINGS },
                            characterName = charName,
                        )
                        KikiRoute.API_KEY -> ApiKeyPage(
                            activeCharacter = activeChar,
                            apiKeyMasked = state.apiKeyMasked,
                            hasLocalApiKey = state.hasLocalApiKey,
                            onSaveKey = viewModel::saveApiKey,
                            onClearKey = viewModel::clearLocalApiKey,
                            onBack = {
                                currentRoute = if (state.hasApiKey) KikiRoute.SETTINGS else KikiRoute.HOME
                            },
                        )
                        KikiRoute.CAPABILITIES -> CapabilitiesPage(
                            onBack = { currentRoute = KikiRoute.SETTINGS },
                            characterName = charName,
                        )
                        KikiRoute.HOME -> Unit
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CharacterPickerSheet(
    activeCharacter: CharacterProfile,
    isLiveActive: Boolean,
    onSelectCharacter: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(activeCharacter.palette.pageBg),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "Pick your Pocket Dost",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = DeepInk,
                    )
                    Text(
                        text = if (isLiveActive) "Switches live — memories stay shared" else "Each buddy has a unique look, voice & vibe",
                        fontSize = 12.sp,
                        color = MutedInk,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.8f))
                        .border(1.dp, Color(activeCharacter.palette.cardBorder), CircleShape)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = DeepInk, modifier = Modifier.size(17.dp))
                }
            }

            CharacterRegistry.all.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { character ->
                        val selected = character.id == activeCharacter.id
                        val deep = Color(character.palette.accentDeep)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(22.dp))
                                .background(if (selected) Color(character.palette.activeTint) else Color.White)
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) Color(character.palette.accent) else Color(character.palette.cardBorder),
                                    shape = RoundedCornerShape(22.dp),
                                )
                                .clickable { onSelectCharacter(character.id) }
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(character.palette.upperMidTint).copy(alpha = 0.42f)),
                            ) {
                                Image(
                                    painter = painterResource(characterThumbRes(character.id)),
                                    contentDescription = character.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = deep,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(22.dp)
                                            .background(Color.White, CircleShape),
                                    )
                                }
                            }
                            Text(
                                text = character.displayName,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = DeepInk,
                            )
                            Text(
                                text = "${character.subtitle} · ${character.defaultVoice.vibe}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = deep,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun PastelStudioBackdrop(
    isLive: Boolean,
    palette: CharacterPalette = CharacterRegistry.default.palette,
) {
    val liveGlowAlpha by animateFloatAsState(
        targetValue = if (isLive) 0.72f else 0.54f,
        animationSpec = tween(durationMillis = 450),
        label = "live_glow",
    )
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val isNight = hour >= 21 || hour < 5
    val isEvening = hour in 17..20

    val topTintTarget = when {
        isNight -> Color(0xFF8C829B)
        isEvening -> Color(palette.topTint).copy(alpha = 0.94f)
        else -> Color(palette.topTint)
    }
    val upperMidTarget = if (isNight) Color(0xFFC2B7D0) else Color(palette.upperMidTint)
    val bottomTarget = if (isNight) Color(0xFFE6DFEE) else Color(palette.bottomTint)
    val leftBloomTarget = if (isNight) Color(0xFFCBBCE4) else Color(palette.leftBloom)
    val rightBloomTarget = if (isNight) Color(0xFFE1B8CE) else Color(palette.rightBloom)
    val baseMidTarget = if (isNight) Color(0xFFEDE8F4) else Color(palette.baseMid)
    val baseLowTarget = if (isNight) Color(0xFFF6F2FA) else Color(palette.baseLow)

    val topTint by animateColorAsState(topTintTarget, tween(520), label = "topTint")
    val upperMidTint by animateColorAsState(upperMidTarget, tween(520), label = "upperMid")
    val bottomTint by animateColorAsState(bottomTarget, tween(520), label = "bottom")
    val leftBloom by animateColorAsState(leftBloomTarget, tween(520), label = "leftBloom")
    val rightBloom by animateColorAsState(rightBloomTarget, tween(520), label = "rightBloom")
    val baseMid by animateColorAsState(baseMidTarget, tween(520), label = "baseMid")
    val baseLow by animateColorAsState(baseLowTarget, tween(520), label = "baseLow")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val baseBrush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to topTint,
                        0.22f to upperMidTint,
                        0.50f to baseMid,
                        0.78f to baseLow,
                        1.0f to bottomTint,
                    ),
                )
                val peachCenter = Offset(w * 0.14f, h * 0.28f)
                val peachBrush = Brush.radialGradient(
                    colors = listOf(leftBloom.copy(alpha = 0.56f), Color.Transparent),
                    center = peachCenter,
                    radius = w * 0.92f,
                )
                val roseCenter = Offset(w * 0.86f, h * 0.36f)
                val roseBrush = Brush.radialGradient(
                    colors = listOf(rightBloom.copy(alpha = 0.52f), Color.Transparent),
                    center = roseCenter,
                    radius = w * 0.96f,
                )
                val centerSpot = Offset(w * 0.5f, h * 0.48f)
                onDrawBehind {
                    drawRect(brush = baseBrush)
                    drawCircle(brush = peachBrush, radius = w * 0.92f, center = peachCenter)
                    drawCircle(brush = roseBrush, radius = w * 0.96f, center = roseCenter)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = liveGlowAlpha), Color.Transparent),
                            center = centerSpot,
                            radius = w * 0.72f,
                        ),
                        radius = w * 0.72f,
                        center = centerSpot,
                    )
                }
            },
    )
}

@Composable
private fun LightStudioSubtitles(
    characterName: String,
    isLiveConnected: Boolean,
    isLiveConnecting: Boolean,
    isSpeaking: Boolean,
    isMicMuted: Boolean,
    recentMessages: List<ChatMessage>,
    hasMoreHistory: Boolean,
    onExpandHistory: () -> Unit,
) {
    val infinite = rememberInfiniteTransition(label = "wave")
    val bar1 by infinite.animateFloat(0.25f, 1.0f, infiniteRepeatable(tween(240), RepeatMode.Reverse), "b1")
    val bar2 by infinite.animateFloat(0.95f, 0.25f, infiniteRepeatable(tween(310), RepeatMode.Reverse), "b2")
    val bar3 by infinite.animateFloat(0.4f, 0.9f, infiniteRepeatable(tween(200), RepeatMode.Reverse), "b3")
    val bar4 by infinite.animateFloat(0.85f, 0.35f, infiniteRepeatable(tween(270), RepeatMode.Reverse), "b4")

    val statusColor = when {
        isSpeaking -> Color(0xFF15803D)
        isMicMuted -> Color(0xFFB91C1C)
        else -> MutedInk
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                if (recentMessages.isNotEmpty()) Color.White.copy(alpha = 0.48f) else Color.Transparent,
            )
            .then(
                if (recentMessages.isNotEmpty()) {
                    Modifier.border(1.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
                } else {
                    Modifier
                },
            )
            .clickable(enabled = hasMoreHistory) { onExpandHistory() }
            .padding(horizontal = 16.dp, vertical = if (recentMessages.isNotEmpty()) 12.dp else 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        recentMessages.forEachIndexed { idx, msg ->
            val isLatest = idx == recentMessages.lastIndex
            val richText = remember(msg.text, msg.isUser, isLatest) {
                highlightLiveTranscript(
                    raw = msg.text,
                    isUser = msg.isUser,
                    isLatest = isLatest,
                )
            }
            Text(
                text = richText,
                color = if (isLatest) DeepInk else MutedInk,
                fontSize = if (isLatest) 16.sp else 13.5.sp,
                lineHeight = 22.sp,
                fontWeight = if (isLatest && !msg.isUser) FontWeight.SemiBold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            if (!isLatest) Spacer(Modifier.height(6.dp))
        }

        if (isLiveConnected || isLiveConnecting) {
            if (recentMessages.isNotEmpty()) Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                if (isLiveConnected && !isMicMuted) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.height(14.dp),
                    ) {
                        listOf(bar1, bar2, bar3, bar4).forEach { level ->
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .height((13 * level).dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(statusColor),
                            )
                        }
                    }
                }
                Text(
                    text = when {
                        isLiveConnecting -> "Waking $characterName..."
                        isSpeaking -> "Speaking"
                        isMicMuted -> "Mic muted"
                        else -> "Listening"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = statusColor,
                )
            }
        }
    }
}

private val HighlightNumberRegex = Regex(
    """\b\d{1,2}:\d{2}(?:\s?[ap]m)?\b|\b\d+(?:\.\d+)?\s?(?:°[cCfF]|min(?:ute)?s?|sec(?:ond)?s?|hr(?:s)?|hour(?:s)?|km|kg|%|k|K)\b|₹\s?\d+(?:,\d+)*|\b\d{1,4}\b""",
    RegexOption.IGNORE_CASE,
)

private val HighlightKeywordRegex = Regex(
    """\b(timer|alarm|clock|ghadi|task|tasks|todo|to-do|reminder|weather|mausam|news|headlines|youtube|whatsapp|spotify|instagram|insta|chrome|maps|camera|calculator|calc|calendar|gallery|photos|gmail|telegram|paytm|phonepe|settings|music|dance|coffee|chai|stethoscope|doctor|study|focus|work)\b""",
    RegexOption.IGNORE_CASE,
)

private fun pickCaptionEmoji(text: String): String? {
    // Skip if text already contains a surrogate-pair/symbol emoji
    if (text.any { it.code in 0x2600..0x27BF || it.isHighSurrogate() }) return null
    val lower = text.lowercase()
    return when {
        listOf("weather", "mausam", "rain", "barish", "°c", "temp").any { it in lower } -> "🌤️"
        listOf("timer", "alarm", "clock", "reminder").any { it in lower } -> "⏱️"
        listOf("task", "todo", "to-do", "done", "saved").any { it in lower } -> "✅"
        listOf("music", "song", "dance", "spotify").any { it in lower } -> "🎵"
        listOf("coffee", "chai", "latte").any { it in lower } -> "☕"
        listOf("doctor", "stethoscope", "fever", "health", "checkup").any { it in lower } -> "🩺"
        listOf("news", "headline", "breaking", "score", "cricket").any { it in lower } -> "📰"
        listOf("haha", "hehe", "lol", "funny", "laugh").any { it in lower } -> "😄"
        listOf("sleep", "neend", "goodnight", "so ja").any { it in lower } -> "😴"
        listOf("love", "heart", "pyaar", "hug").any { it in lower } -> "❤️"
        listOf("youtube", "whatsapp", "instagram", "chrome", "calculator", "gallery", "camera").any { it in lower } -> "📱"
        else -> null
    }
}

private fun highlightLiveTranscript(
    raw: String,
    isUser: Boolean,
    isLatest: Boolean,
) = buildAnnotatedString {
    if (isUser) {
        withStyle(SpanStyle(color = MutedInk, fontWeight = FontWeight.Medium)) {
            append("You: ")
        }
    }

    val numColor = if (isLatest) Color(0xFFC2410C) else Color(0xFFC2410C).copy(alpha = 0.72f)
    val kwColor = if (isLatest) Color(0xFF0F766E) else Color(0xFF0F766E).copy(alpha = 0.72f)

    // Collect non-overlapping highlight spans
    val spans = mutableListOf<Triple<Int, Int, SpanStyle>>()
    HighlightNumberRegex.findAll(raw).forEach { m ->
        spans.add(
            Triple(
                m.range.first,
                m.range.last + 1,
                SpanStyle(
                    color = numColor,
                    fontWeight = FontWeight.Bold,
                    background = Color(0xFFFFEDD5).copy(alpha = if (isLatest) 0.85f else 0.45f),
                ),
            ),
        )
    }
    HighlightKeywordRegex.findAll(raw).forEach { m ->
        val start = m.range.first
        val end = m.range.last + 1
        if (spans.none { start < it.second && end > it.first }) {
            spans.add(
                Triple(
                    start,
                    end,
                    SpanStyle(
                        color = kwColor,
                        fontWeight = FontWeight.Bold,
                        background = Color(0xFFCCFBF1).copy(alpha = if (isLatest) 0.80f else 0.40f),
                    ),
                ),
            )
        }
    }
    spans.sortBy { it.first }

    var cursor = 0
    for ((start, end, style) in spans) {
        if (start > cursor) {
            append(raw.substring(cursor, start))
        }
        withStyle(style) {
            append(raw.substring(start, end))
        }
        cursor = end
    }
    if (cursor < raw.length) {
        append(raw.substring(cursor))
    }

    if (!isUser && isLatest) {
        pickCaptionEmoji(raw)?.let { emoji ->
            append(" ")
            withStyle(SpanStyle(fontSize = 17.sp)) {
                append(emoji)
            }
        }
    }
}

@Composable
private fun TimerCountdownPill(
    label: String,
    remainingSec: Int,
    isPaused: Boolean,
    onPauseResume: () -> Unit,
    onExtend: () -> Unit,
    onCancel: () -> Unit,
) {
    val mins = remainingSec / 60
    val secs = remainingSec % 60
    val formatted = String.format("%02d:%02d", mins, secs)
    Row(
        modifier = Modifier
            .padding(horizontal = 24.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Color.White.copy(alpha = 0.78f))
            .border(1.dp, Color.White.copy(alpha = 0.92f), RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Timer,
            contentDescription = "Timer",
            tint = if (isPaused) MutedInk else RoseCoralEnd,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = if (isPaused) "$formatted · Paused" else "$formatted · $label",
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = DeepInk,
        )
        Icon(
            imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
            contentDescription = if (isPaused) "Resume timer" else "Pause timer",
            tint = DeepInk,
            modifier = Modifier
                .size(18.dp)
                .clickable { onPauseResume() },
        )
        Text(
            text = "+5m",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = RoseCoralEnd,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xFFFBE3D4))
                .clickable { onExtend() }
                .padding(horizontal = 7.dp, vertical = 2.dp),
        )
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Cancel timer",
            tint = MutedInk,
            modifier = Modifier
                .size(16.dp)
                .clickable { onCancel() },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatHistorySheet(
    messages: List<ChatMessage>,
    tasks: List<KikiTask>,
    initialTab: Int = 0,
    onClearChats: () -> Unit,
    onToggleTask: (String) -> Unit,
    onDeleteTask: (String) -> Unit,
    onClearCompletedTasks: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) } // 0 = Chats, 1 = Tasks
    LaunchedEffect(messages.size, selectedTab) {
        if (selectedTab == 0 && messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex)
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFFFAF3F2),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val tabItems = listOf("Chats", "Tasks (${tasks.count { !it.isDone }})")
                    tabItems.forEachIndexed { idx, label ->
                        val active = selectedTab == idx
                        Text(
                            text = label,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) Color.White else DeepInk,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (active) RoseCoralEnd else Color(0xFFF1E4E2))
                                .clickable { selectedTab = idx }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (selectedTab == 0 && messages.isNotEmpty()) {
                        Text(
                            text = "Clear",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = RoseCoralEnd,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xFFF1E4E2))
                                .clickable {
                                    onClearChats()
                                    onDismiss()
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    } else if (selectedTab == 1 && tasks.any { it.isDone }) {
                        Text(
                            text = "Clean done",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = RoseCoralEnd,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xFFF1E4E2))
                                .clickable { onClearCompletedTasks() }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF1E4E2))
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = DeepInk, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (selectedTab == 0) {
                if (messages.isEmpty()) {
                    Text(
                        text = "No chats yet — tap the mic or say \"Kiki\"!",
                        fontSize = 13.5.sp,
                        color = MutedInk,
                        modifier = Modifier.padding(vertical = 28.dp),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (msg.isUser) Color(0xFFFBE3D4) else Color.White)
                                    .border(1.dp, Color(0xFFEDE0DE), RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = if (msg.isUser) "You · ${msg.timestamp}" else "Kiki · ${msg.timestamp}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MutedInk,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = msg.text,
                                    fontSize = 14.5.sp,
                                    lineHeight = 20.sp,
                                    color = DeepInk,
                                )
                            }
                        }
                    }
                }
            } else {
                if (tasks.isEmpty()) {
                    Text(
                        text = "No tasks yet — just say \"Task add kar: ...\"",
                        fontSize = 13.5.sp,
                        color = MutedInk,
                        modifier = Modifier.padding(vertical = 28.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(tasks, key = { it.id }) { task ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White)
                                    .border(1.dp, Color(0xFFEDE0DE), RoundedCornerShape(16.dp))
                                    .clickable { onToggleTask(task.id) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = if (task.isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = if (task.isDone) "Completed" else "Pending",
                                    tint = if (task.isDone) Color(0xFF15803D) else MutedInk,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.text,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (task.isDone) MutedInk.copy(alpha = 0.65f) else DeepInk,
                                    )
                                    if (task.createdAt.isNotBlank()) {
                                        Text(
                                            text = task.createdAt,
                                            fontSize = 10.5.sp,
                                            color = MutedInk.copy(alpha = 0.7f),
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete task",
                                    tint = MutedInk.copy(alpha = 0.7f),
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clickable { onDeleteTask(task.id) },
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun InlineAlertBanner(
    text: String,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        color = Color(0xFFFEF3C7),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 4.dp)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
    ) {
        Text(
            text = text,
            color = Color(0xFF92400E),
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun SessionNoticePill(
    text: String,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .padding(horizontal = 24.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Color.White.copy(alpha = 0.68f))
            .border(1.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(999.dp))
            .clickable { onDismiss() }
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = MutedInk,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}
