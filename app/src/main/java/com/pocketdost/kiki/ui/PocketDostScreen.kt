package com.pocketdost.kiki.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketdost.kiki.model.CharacterMood
import com.pocketdost.kiki.model.ChatMessage
import com.pocketdost.kiki.ui.components.KikiRiveStage
import com.pocketdost.kiki.ui.components.KikiSettingsSheet
import com.pocketdost.kiki.ui.theme.DostColors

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
) {
    val state by viewModel.uiState.collectAsState()
    val haptic = LocalHapticFeedback.current
    var showSettings by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showKeyboardBar by remember { mutableStateOf(false) }
    var draftText by remember { mutableStateOf("") }

    val targetOrbAccent = when (state.mood) {
        CharacterMood.COMFORTING -> Color(0xFFE6C8F8)
        CharacterMood.LISTENING -> Color(0xFFA7F3D0)
        else -> WarmApricot
    }
    val orbAccent by animateColorAsState(targetValue = targetOrbAccent, animationSpec = tween(450), label = "orb")

    Scaffold(
        containerColor = Color(0xFFF6ECEC),
        modifier = Modifier.fillMaxSize(),
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
        ) {
            // Seamless multi-radial studio lighting (no sharp Bezier polygon lines)
            PastelStudioBackdrop(isLive = state.isLiveConnected)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Clean White Top Header: kiki • on left, Frosted Gear on right
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "kiki",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.6).sp,
                            color = Color.White,
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        state.isLiveConnected -> DostColors.LiveGreen
                                        state.isLiveConnecting -> DostColors.StreakAmber
                                        else -> WarmPeach
                                    },
                                ),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.24f))
                            .border(
                                width = 1.dp,
                                color = Color.White.copy(alpha = 0.38f),
                                shape = CircleShape,
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showSettings = true
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                if (!state.hasApiKey) {
                    InlineAlertBanner("Set GEMINI_API_KEY in .env to wake Kiki.")
                }
                state.errorMessage?.let { err ->
                    InlineAlertBanner(err)
                }
                AnimatedVisibility(visible = !state.sessionNotice.isNullOrBlank()) {
                    state.sessionNotice?.let { notice ->
                        SessionNoticePill(
                            text = notice,
                            onDismiss = viewModel::dismissSessionNotice,
                        )
                    }
                }

                // Backgroundless 3D Jolly + Frosted Subtitle Card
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
                    )

                    Spacer(Modifier.height(8.dp))

                    AnimatedVisibility(
                        visible = (state.showSubtitles && state.messages.isNotEmpty()) || state.isLiveConnected || state.isLiveConnecting,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        LightStudioSubtitles(
                            isLiveConnected = state.isLiveConnected,
                            isLiveConnecting = state.isLiveConnecting,
                            isSpeaking = state.isSpeaking,
                            isQuietTextMode = state.isQuietTextMode,
                            recentMessages = if (state.showSubtitles) state.messages.takeLast(2) else emptyList(),
                            hasMoreHistory = state.messages.isNotEmpty(),
                            onExpandHistory = { showHistory = true },
                            onEndQuietSession = viewModel::endSession,
                        )
                    }
                }

                // Optional Quiet Keyboard Bar (collapsed by default so screen stays clean)
                AnimatedVisibility(visible = showKeyboardBar) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.72f))
                            .border(1.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(999.dp))
                            .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (draftText.isEmpty()) {
                                Text(
                                    text = "Type silently to Kiki...",
                                    fontSize = 14.sp,
                                    color = MutedInk.copy(alpha = 0.70f),
                                )
                            }
                            BasicTextField(
                                value = draftText,
                                onValueChange = { draftText = it },
                                singleLine = true,
                                cursorBrush = SolidColor(WarmPeach),
                                textStyle = TextStyle(color = DeepInk, fontSize = 14.sp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        if (draftText.isNotBlank()) {
                                            viewModel.sendTypedMessage(draftText)
                                            draftText = ""
                                        }
                                    },
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (draftText.isNotBlank()) WarmPeach else Color.White.copy(alpha = 0.55f))
                                .clickable {
                                    if (draftText.isNotBlank()) {
                                        viewModel.sendTypedMessage(draftText)
                                        draftText = ""
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send",
                                tint = DeepInk,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                // Bottom Voice Orb Controls
                Column(
                    modifier = Modifier.padding(bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (!state.isLiveConnected && !state.isLiveConnecting && state.isWakeWordListening && !showKeyboardBar) {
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
                            modifier = Modifier.padding(bottom = 8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .scale(dotScale)
                                    .clip(CircleShape)
                                    .background(Color(0xFFE89B74)),
                            )
                            Text(
                                text = "Say \"Kiki\" or tap mic",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MutedInk.copy(alpha = 0.85f),
                            )
                        }
                    }

                    val orbHaloScale by animateFloatAsState(
                        targetValue = if (state.isLiveConnected && !state.isQuietTextMode) 1f + (state.micAmplitude * 0.30f) else 1f,
                        animationSpec = tween(90),
                        label = "orb_halo",
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        // Balanced left spacer so Voice Orb stays centered
                        Spacer(Modifier.size(44.dp))

                        val isMicLive = (state.isLiveConnected || state.isLiveConnecting) && !state.isQuietTextMode
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(100.dp),
                        ) {
                            if (state.isLiveConnected && !state.isQuietTextMode) {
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
                                            Brush.linearGradient(listOf(orbAccent, WarmPeach))
                                        },
                                    )
                                    .border(
                                        width = 2.5.dp,
                                        color = Color.White.copy(alpha = 0.92f),
                                        shape = CircleShape,
                                    )
                                    .clickable(enabled = !state.isLiveConnecting) {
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
                                        contentDescription = if (isMicLive) "End voice" else "Talk to Kiki",
                                        tint = if (isMicLive) Color.White else DeepInk,
                                        modifier = Modifier.size(30.dp),
                                    )
                                }
                            }
                        }

                        // Quiet Keyboard Toggle Button
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = if (showKeyboardBar) 0.72f else 0.36f))
                                .border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showKeyboardBar = !showKeyboardBar
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (showKeyboardBar) Icons.Rounded.Close else Icons.Rounded.Keyboard,
                                contentDescription = if (showKeyboardBar) "Close keyboard" else "Type to Kiki",
                                tint = MutedInk,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            if (showSettings) {
                KikiSettingsSheet(
                    userName = state.userContext.userName,
                    selectedVoice = state.voice,
                    previewingVoice = state.previewingVoice,
                    speakerGain = state.speakerGain,
                    showSubtitles = state.showSubtitles,
                    wakeWordEnabled = state.wakeWordEnabled,
                    memories = state.userContext.memories,
                    isLiveActive = state.isLiveConnected || state.isLiveConnecting,
                    onDismiss = { showSettings = false },
                    onUserNameChange = viewModel::updateUserName,
                    onSelectVoice = viewModel::selectVoice,
                    onSelectSpeakerGain = viewModel::selectSpeakerGain,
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
                    onDeleteMemory = viewModel::deleteMemory,
                    onClearAllMemories = viewModel::clearAllMemories,
                )
            }

            if (showHistory) {
                ChatHistorySheet(
                    messages = state.messages,
                    onClear = viewModel::clearChatHistory,
                    onDismiss = { showHistory = false },
                )
            }
        }
    }
}

@Composable
private fun PastelStudioBackdrop(isLive: Boolean) {
    val liveGlowAlpha by animateFloatAsState(
        targetValue = if (isLive) 0.72f else 0.54f,
        animationSpec = tween(durationMillis = 450),
        label = "live_glow",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val baseBrush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xFFA78E8F),
                        0.22f to Color(0xFFDDC0B6),
                        0.50f to Color(0xFFF6E9E5),
                        0.78f to Color(0xFFFAF3F2),
                        1.0f to Color(0xFFEAD9E0),
                    ),
                )
                val peachCenter = Offset(w * 0.14f, h * 0.28f)
                val peachBrush = Brush.radialGradient(
                    colors = listOf(Color(0xFFF7CAAE).copy(alpha = 0.56f), Color.Transparent),
                    center = peachCenter,
                    radius = w * 0.92f,
                )
                val roseCenter = Offset(w * 0.86f, h * 0.36f)
                val roseBrush = Brush.radialGradient(
                    colors = listOf(Color(0xFFF4B6B2).copy(alpha = 0.52f), Color.Transparent),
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
    isLiveConnected: Boolean,
    isLiveConnecting: Boolean,
    isSpeaking: Boolean,
    isQuietTextMode: Boolean,
    recentMessages: List<ChatMessage>,
    hasMoreHistory: Boolean,
    onExpandHistory: () -> Unit,
    onEndQuietSession: () -> Unit,
) {
    val infinite = rememberInfiniteTransition(label = "wave")
    val bar1 by infinite.animateFloat(0.25f, 1.0f, infiniteRepeatable(tween(240), RepeatMode.Reverse), "b1")
    val bar2 by infinite.animateFloat(0.95f, 0.25f, infiniteRepeatable(tween(310), RepeatMode.Reverse), "b2")
    val bar3 by infinite.animateFloat(0.4f, 0.9f, infiniteRepeatable(tween(200), RepeatMode.Reverse), "b3")
    val bar4 by infinite.animateFloat(0.85f, 0.35f, infiniteRepeatable(tween(270), RepeatMode.Reverse), "b4")

    val statusColor = if (isSpeaking) Color(0xFF15803D) else MutedInk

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
            Text(
                text = if (msg.isUser) "You: ${msg.text}" else msg.text,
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
                if (isLiveConnected && !isQuietTextMode) {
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
                        isLiveConnecting -> "Waking Kiki..."
                        isSpeaking -> "Speaking"
                        isQuietTextMode -> "Quiet mode · tap mic to talk"
                        else -> "Listening"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = statusColor,
                )
                if (isLiveConnected && isQuietTextMode) {
                    Text(
                        text = "End",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = RoseCoralEnd,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.72f))
                            .clickable { onEndQuietSession() }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatHistorySheet(
    messages: List<ChatMessage>,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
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
                Text(
                    text = "Recent conversation",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = DeepInk,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (messages.isNotEmpty()) {
                        Text(
                            text = "Clear",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = RoseCoralEnd,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xFFF1E4E2))
                                .clickable {
                                    onClear()
                                    onDismiss()
                                }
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
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun InlineAlertBanner(text: String) {
    Surface(
        color = Color(0xFFFEF3C7),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 4.dp),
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
