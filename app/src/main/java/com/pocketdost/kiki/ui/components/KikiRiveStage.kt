package com.pocketdost.kiki.ui.components

import android.annotation.SuppressLint
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.rive.runtime.kotlin.RiveAnimationView
import app.rive.runtime.kotlin.core.Fit
import com.pocketdost.kiki.model.CharacterMood
import kotlinx.coroutines.delay

private const val RIVE_STATE_MACHINE = "State Machine 1"

/**
 * Production Kiki stage: uses RiveAnimationView when `res/raw/kiki.riv` is bundled,
 * or a spring-animated, blinking, mood-reactive Jetpack Compose Canvas character.
 */
@SuppressLint("DiscouragedApi")
@Composable
fun KikiRiveStage(
    mood: CharacterMood,
    isListening: Boolean,
    isSpeaking: Boolean,
    accentColor: Color,
    onPoke: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var pokePulse by remember { mutableStateOf(false) }

    val riveResId = remember(context) {
        context.resources.getIdentifier("kiki", "raw", context.packageName)
    }

    val pokeScale by animateFloatAsState(
        targetValue = if (pokePulse) 1.09f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "poke_scale",
        finishedListener = { pokePulse = false },
    )

    Box(
        modifier = modifier
            .size(164.dp)
            .scale(pokeScale)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    pokePulse = true
                    onPoke()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (riveResId != 0) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val glowColor = when {
                        isSpeaking -> Color(0xFF22C55E)
                        isListening -> accentColor
                        else -> when (mood) {
                            CharacterMood.HAPPY -> Color(0xFFFFAD85)
                            CharacterMood.EXCITED -> Color(0xFFFFD166)
                            CharacterMood.LISTENING -> Color(0xFF6FE3D5)
                            CharacterMood.THINKING -> Color(0xFFA5B4FC)
                            CharacterMood.COMFORTING -> Color(0xFFC4B5FD)
                            CharacterMood.SLEEPY -> Color(0xFF94A3B8)
                            CharacterMood.PLAYFUL -> Color(0xFFFF9671)
                        }
                    }
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(glowColor.copy(alpha = 0.28f), Color.Transparent),
                            center = center,
                            radius = size.minDimension * 0.5f,
                        ),
                    )
                    if (isListening || isSpeaking) {
                        drawCircle(
                            color = glowColor.copy(alpha = 0.45f),
                            radius = size.minDimension * 0.46f,
                            style = Stroke(width = 4f),
                        )
                    }
                }

                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        RiveAnimationView(ctx).apply {
                            setRiveResource(
                                resId = riveResId,
                                fit = Fit.CONTAIN,
                                autoplay = true,
                            )
                        }
                    },
                    update = { view ->
                        runCatching {
                            val smName = view.controller.stateMachines.firstOrNull()?.name
                                ?: RIVE_STATE_MACHINE
                            view.setNumberState(smName, "mood_index", mood.riveIndex)
                            view.setBooleanState(smName, "is_listening", isListening)
                            view.setBooleanState(smName, "is_speaking", isSpeaking)
                        }
                    },
                )
            }
        } else {
            KikiExpressiveCanvas(
                mood = mood,
                isListening = isListening,
                isSpeaking = isSpeaking,
                accentColor = accentColor,
            )
        }
    }
}

@Composable
private fun KikiExpressiveCanvas(
    mood: CharacterMood,
    isListening: Boolean,
    isSpeaking: Boolean,
    accentColor: Color,
) {
    val infinite = rememberInfiniteTransition(label = "kiki_loop")

    val bobOffset by infinite.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (mood == CharacterMood.EXCITED) 520 else 1800,
                easing = FastOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bob",
    )

    val ringPulse by infinite.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSpeaking) 320 else 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ring_pulse",
    )

    val mouthTalk by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 190),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "mouth_talk",
    )

    // Natural eye blink every ~3.8 seconds
    var isBlinking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(3600)
            isBlinking = true
            delay(130)
            isBlinking = false
        }
    }

    val targetBodyColor = when (mood) {
        CharacterMood.HAPPY -> Color(0xFFFFAD85)
        CharacterMood.EXCITED -> Color(0xFFFFD166)
        CharacterMood.LISTENING -> Color(0xFF6FE3D5)
        CharacterMood.THINKING -> Color(0xFFA5B4FC)
        CharacterMood.COMFORTING -> Color(0xFFC4B5FD)
        CharacterMood.SLEEPY -> Color(0xFF94A3B8)
        CharacterMood.PLAYFUL -> Color(0xFFFF9671)
    }

    val bodyColor by animateColorAsState(
        targetValue = targetBodyColor,
        animationSpec = tween(400),
        label = "body_color",
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f + bobOffset + 6f
        val radius = size.minDimension * 0.31f

        // Soft radial ambient glow behind Kiki
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    (if (isSpeaking) Color(0xFF22C55E) else accentColor).copy(alpha = 0.28f),
                    Color.Transparent,
                ),
                center = Offset(cx, size.height / 2f),
                radius = radius * 1.95f,
            ),
            radius = radius * 1.95f,
            center = Offset(cx, size.height / 2f),
        )

        // Outer voice-active rings
        if (isListening || isSpeaking) {
            val ringColor = if (isSpeaking) Color(0xFF22C55E) else accentColor
            drawCircle(
                color = ringColor.copy(alpha = 0.45f),
                radius = radius * 1.36f * ringPulse,
                center = Offset(cx, size.height / 2f),
                style = Stroke(width = 4.5f),
            )
            drawCircle(
                color = ringColor.copy(alpha = 0.18f),
                radius = radius * 1.56f * ringPulse,
                center = Offset(cx, size.height / 2f),
                style = Stroke(width = 2.5f),
            )
        }

        // Side puffs / ears
        drawCircle(
            color = bodyColor.copy(alpha = 0.88f),
            radius = radius * 0.26f,
            center = Offset(cx - radius * 0.96f, cy + 2f),
        )
        drawCircle(
            color = bodyColor.copy(alpha = 0.88f),
            radius = radius * 0.26f,
            center = Offset(cx + radius * 0.96f, cy + 2f),
        )

        // Sprout antenna
        drawLine(
            color = Color(0xFF6EE7B7),
            start = Offset(cx, cy - radius * 0.94f),
            end = Offset(cx, cy - radius * 1.24f),
            strokeWidth = 6.5f,
            cap = StrokeCap.Round,
        )
        drawOval(
            color = Color(0xFF6EE7B7),
            topLeft = Offset(cx - 2f, cy - radius * 1.40f),
            size = Size(radius * 0.36f, radius * 0.22f),
        )

        // Main rounded body with subtle top highlight
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(bodyColor, bodyColor.copy(alpha = 0.86f)),
                startY = cy - radius,
                endY = cy + radius,
            ),
            topLeft = Offset(cx - radius, cy - radius),
            size = Size(radius * 2f, radius * 2f),
            cornerRadius = CornerRadius(radius * 0.86f, radius * 0.86f),
        )
        drawOval(
            color = Color.White.copy(alpha = 0.22f),
            topLeft = Offset(cx - radius * 0.45f, cy - radius * 0.78f),
            size = Size(radius * 0.72f, radius * 0.28f),
        )

        // Warm cheeks
        drawOval(
            color = Color(0xFFFF5D73).copy(alpha = 0.38f),
            topLeft = Offset(cx - radius * 0.68f, cy + radius * 0.14f),
            size = Size(radius * 0.30f, radius * 0.18f),
        )
        drawOval(
            color = Color(0xFFFF5D73).copy(alpha = 0.38f),
            topLeft = Offset(cx + radius * 0.38f, cy + radius * 0.14f),
            size = Size(radius * 0.30f, radius * 0.18f),
        )

        val ink = Color(0xFF171923)
        val eyeY = cy - radius * 0.08f
        val eyeX = radius * 0.38f

        // Eyes
        if (isBlinking || mood == CharacterMood.SLEEPY) {
            drawLine(
                color = ink,
                start = Offset(cx - eyeX - 10f, eyeY),
                end = Offset(cx - eyeX + 10f, eyeY + 3f),
                strokeWidth = 5.5f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ink,
                start = Offset(cx + eyeX - 10f, eyeY + 3f),
                end = Offset(cx + eyeX + 10f, eyeY),
                strokeWidth = 5.5f,
                cap = StrokeCap.Round,
            )
        } else if (mood == CharacterMood.PLAYFUL) {
            drawCircle(ink, radius = 8.5f, center = Offset(cx - eyeX, eyeY))
            drawCircle(Color.White, radius = 3f, center = Offset(cx - eyeX + 2.8f, eyeY - 2.8f))
            val wink = Path().apply {
                moveTo(cx + eyeX - 10f, eyeY + 2f)
                quadraticTo(cx + eyeX, eyeY - 9f, cx + eyeX + 10f, eyeY + 2f)
            }
            drawPath(wink, color = ink, style = Stroke(width = 5.5f, cap = StrokeCap.Round))
        } else if (mood == CharacterMood.COMFORTING) {
            val leftArc = Path().apply {
                moveTo(cx - eyeX - 10f, eyeY + 2f)
                quadraticTo(cx - eyeX, eyeY - 8f, cx - eyeX + 10f, eyeY + 2f)
            }
            val rightArc = Path().apply {
                moveTo(cx + eyeX - 10f, eyeY + 2f)
                quadraticTo(cx + eyeX, eyeY - 8f, cx + eyeX + 10f, eyeY + 2f)
            }
            drawPath(leftArc, color = ink, style = Stroke(width = 5.5f, cap = StrokeCap.Round))
            drawPath(rightArc, color = ink, style = Stroke(width = 5.5f, cap = StrokeCap.Round))
        } else {
            val eyeR = if (mood == CharacterMood.EXCITED) 10f else 8.5f
            drawCircle(ink, radius = eyeR, center = Offset(cx - eyeX, eyeY))
            drawCircle(ink, radius = eyeR, center = Offset(cx + eyeX, eyeY))
            drawCircle(Color.White, radius = 3.2f, center = Offset(cx - eyeX + 3f, eyeY - 3f))
            drawCircle(Color.White, radius = 3.2f, center = Offset(cx + eyeX + 3f, eyeY - 3f))

            if (mood == CharacterMood.THINKING) {
                drawLine(
                    color = ink,
                    start = Offset(cx + eyeX - 9f, eyeY - 17f),
                    end = Offset(cx + eyeX + 11f, eyeY - 22f),
                    strokeWidth = 4.5f,
                    cap = StrokeCap.Round,
                )
            }
        }

        // Mouth
        val mouthY = cy + radius * 0.34f
        if (isSpeaking) {
            val h = 18f * mouthTalk
            drawOval(
                color = ink,
                topLeft = Offset(cx - 11f, mouthY - h / 2f),
                size = Size(22f, h),
            )
        } else {
            val mouthPath = Path().apply {
                moveTo(cx - 15f, mouthY - 2f)
                val ctrlY = when (mood) {
                    CharacterMood.HAPPY, CharacterMood.EXCITED, CharacterMood.PLAYFUL -> mouthY + 14f
                    CharacterMood.THINKING -> mouthY - 2f
                    else -> mouthY + 6f
                }
                quadraticTo(cx, ctrlY, cx + 15f, mouthY - 2f)
            }
            drawPath(mouthPath, color = ink, style = Stroke(width = 5.5f, cap = StrokeCap.Round))
        }
    }
}
