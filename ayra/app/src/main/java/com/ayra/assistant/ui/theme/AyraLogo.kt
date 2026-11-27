package com.ayra.assistant.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayra.assistant.R

/**
 * Arafat AI v3 — logo + avatar.
 * The avatar is the cute girl vector (res/drawable/avatar_arafat_ai.xml).
 * When [speaking] is true (Live listening / streaming reply) the avatar
 * gently pulses with a soft glow ring — scale + alpha only, so it stays light.
 */
@Composable
fun ArafatAiAvatar(size: Int = 44, speaking: Boolean = false) {
    val infinite = rememberInfiniteTransition(label = "avatarPulse")
    val pulse by infinite.animateFloat(
        initialValue = 1f,
        targetValue = if (speaking) 1.1f else 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "avatarScale",
    )
    val glow by infinite.animateFloat(
        initialValue = 0.25f,
        targetValue = if (speaking) 0.7f else 0.25f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "avatarGlow",
    )
    Box(
        modifier = Modifier.size(size.dp).scale(pulse),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(size.dp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFFFF7AB8).copy(alpha = glow), Color.Transparent))),
        )
        Image(
            painter = painterResource(R.drawable.avatar_arafat_ai),
            contentDescription = "Arafat AI avatar",
            modifier = Modifier.size((size - 4).dp).clip(CircleShape)
                .border(2.dp, ArafatAiColors.Gold.copy(alpha = 0.85f), CircleShape),
        )
    }
}

@Composable
fun ArafatAiWordmark(speaking: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ArafatAiAvatar(speaking = speaking)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                "Arafat AI",
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                letterSpacing = 0.5.sp,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                "Arafat AI Agent",
                fontSize = 11.sp,
                color = ArafatAiColors.Gold,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** Legacy aliases — kept so older call sites keep compiling. */
@Deprecated("Use ArafatAiAvatar", ReplaceWith("ArafatAiAvatar(size, speaking)"))
@Composable
fun AyraMark(size: Int = 44) = ArafatAiAvatar(size)

@Deprecated("Use ArafatAiWordmark", ReplaceWith("ArafatAiWordmark()"))
@Composable
fun AyraWordmark() = ArafatAiWordmark()
