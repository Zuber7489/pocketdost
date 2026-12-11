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
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketdost.kiki.model.CharacterMood
import com.pocketdost.kiki.ui.components.KikiRiveStage
import com.pocketdost.kiki.ui.components.KikiSettingsSheet
import com.pocketdost.kiki.ui.theme.DostColors

private val WarmApricot = Color(0xFFFAD0B0)
private val WarmPeach = Color(0xFFF3B391)
private val DeepInk = Color(0xFF171314)
private val MutedInk = Color(0xFF63585B)

/**
 * Dreamy Pastel Studio Voice-First UI matching user reference:
 * Warm peach/rose/ivory flowing studio waves, backgroundless 3D Jolly on the floor,
 * crisp dark-ink live subtitles, minimal white 'kiki •' + frosted Gear icon, and white-rimmed Voice Orb.
 */
@Composable
fun PocketDostScreen(
    viewModel: PocketDostViewModel,
    onRequestMicPermission: (onGranted: () -> Unit) -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val haptic = LocalHapticFeedback.current
    var showSettings by remember { mutableStateOf(false) }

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
        Box(modifier = Modifier.fillMaxSize()) {
            // Dreamy Flowing Pastel Studio Backdrop
            PastelStudioBackdrop(isLive = state.isLiveConnected)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Clean White Top Header: kiki • on left, Frosted Float pill on right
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

                // Backgroundless 3D Jolly standing on the pastel floor + Dark-Ink Subtitles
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

                    Spacer(Modifier.height(10.dp))

                    AnimatedVisibility(
                        visible = (state.showSubtitles && state.messages.isNotEmpty()) || state.isLiveConnected || state.isLiveConnecting,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        LightStudioSubtitles(
                            isLiveConnected = state.isLiveConnected,
                            isLiveConnecting = state.isLiveConnecting,
                            isSpeaking = state.isSpeaking,
                            recentMessages = if (state.showSubtitles) state.messages.takeLast(2) else emptyList(),
                        )
                    }
                }

                // Single Warm Peach Voice Orb with Crisp White Rim + Live Mic Pulse Halo
                Column(
                    modifier = Modifier.padding(bottom = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (!state.isLiveConnected && !state.isLiveConnecting && state.isWakeWordListening) {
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
                            modifier = Modifier.padding(bottom = 10.dp),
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
                        targetValue = if (state.isLiveConnected) 1f + (state.micAmplitude * 0.30f) else 1f,
                        animationSpec = tween(90),
                        label = "orb_halo",
                    )

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(104.dp),
                    ) {
                        if (state.isLiveConnected) {
                            Box(
                                modifier = Modifier
                                    .size(82.dp)
                                    .scale(orbHaloScale)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFB7185).copy(alpha = 0.24f + state.micAmplitude * 0.24f)),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(78.dp)
                                .clip(CircleShape)
                                .background(
                                    if (state.isLiveConnected) {
                                        Brush.linearGradient(listOf(Color(0xFFEF4444), Color(0xFFFB7185)))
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
                                    if (state.isLiveConnected || state.isLiveConnecting) {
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
                                    imageVector = if (state.isLiveConnected) Icons.Rounded.CallEnd else Icons.Rounded.Mic,
                                    contentDescription = if (state.isLiveConnected) "End voice" else "Talk to Kiki",
                                    tint = if (state.isLiveConnected) Color.White else DeepInk,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (showSettings) {
                KikiSettingsSheet(
                    userName = state.userContext.userName,
                    selectedVoice = state.voice,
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
        }
    }
}

@Composable
private fun PastelStudioBackdrop(isLive: Boolean) {
    val infinite = rememberInfiniteTransition(label = "silk_waves")
    val sway by infinite.animateFloat(
        initialValue = -0.04f,
        targetValue = 0.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "sway",
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Base dusty-rose top -> soft ivory-peach center -> rose-lavender bottom
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xFF9C8486),
                    0.18f to Color(0xFFDAB7AC),
                    0.44f to Color(0xFFF6E7E3),
                    0.70f to Color(0xFFFAF3F2),
                    1.0f to Color(0xFFE7D3DC),
                ),
            ),
        )

        // Sweeping left warm apricot silk wave
        val leftWave = Path().apply {
            moveTo(0f, h * 0.14f)
            quadraticTo(w * (0.48f + sway), h * 0.24f, w * 0.34f, h * 0.60f)
            lineTo(0f, h * 0.65f)
            close()
        }
        drawPath(
            path = leftWave,
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFF5C9AE).copy(alpha = 0.72f), Color.Transparent),
                center = Offset(w * 0.15f, h * 0.36f),
                radius = w * 0.85f,
            ),
        )

        // Sweeping right rose-blush silk wave
        val rightWave = Path().apply {
            moveTo(w, h * 0.16f)
            quadraticTo(w * (0.45f - sway), h * 0.32f, w * 0.62f, h * 0.68f)
            lineTo(w, h * 0.72f)
            close()
        }
        drawPath(
            path = rightWave,
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFF4B6B0).copy(alpha = 0.75f), Color.Transparent),
                center = Offset(w * 0.85f, h * 0.40f),
                radius = w * 0.90f,
            ),
        )

        // Soft warm luminous studio floor halo behind Jolly
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isLive) 0.72f else 0.56f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.5f, h * 0.48f),
                radius = w * 0.68f,
            ),
            radius = w * 0.68f,
            center = Offset(w * 0.5f, h * 0.48f),
        )
    }
}

@Composable
private fun LightStudioSubtitles(
    isLiveConnected: Boolean,
    isLiveConnecting: Boolean,
    isSpeaking: Boolean,
    recentMessages: List<com.pocketdost.kiki.model.ChatMessage>,
) {
    val infinite = rememberInfiniteTransition(label = "wave")
    val bar1 by infinite.animateFloat(0.25f, 1.0f, infiniteRepeatable(tween(240), RepeatMode.Reverse), "b1")
    val bar2 by infinite.animateFloat(0.95f, 0.25f, infiniteRepeatable(tween(310), RepeatMode.Reverse), "b2")
    val bar3 by infinite.animateFloat(0.4f, 0.9f, infiniteRepeatable(tween(200), RepeatMode.Reverse), "b3")
    val bar4 by infinite.animateFloat(0.85f, 0.35f, infiniteRepeatable(tween(270), RepeatMode.Reverse), "b4")

    val statusColor = if (isSpeaking) Color(0xFF15803D) else MutedInk

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        recentMessages.forEachIndexed { idx, msg ->
            val isLatest = idx == recentMessages.lastIndex
            Text(
                text = if (msg.isUser) "You: ${msg.text}" else msg.text,
                color = if (isLatest) DeepInk else MutedInk,
                fontSize = if (isLatest) 17.sp else 14.sp,
                lineHeight = 23.sp,
                fontWeight = if (isLatest && !msg.isUser) FontWeight.SemiBold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            if (!isLatest) Spacer(Modifier.height(8.dp))
        }

        if (isLiveConnected || isLiveConnecting) {
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                if (isLiveConnected) {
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
