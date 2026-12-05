package com.sanchit.streakmates.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Ink = Color.White
val Mute = Color(0x8FFFFFFF)
val GlassFill = Color(0x14FFFFFF)
val GlassLine = Color(0x1FFFFFFF)
val Bad = Color(0xFFFF7A6B)
val Good = Color(0xFF7CE3C2)

const val AVATAR_COUNT = 12

private data class CharacterStyle(
    val bg: Color,
    val skin: Color,
    val hair: Color,
    val accent: Color,
    val variant: Int
)

private val CHARACTER_STYLES = listOf(
    CharacterStyle(Color(0xFFEDE9FE), Color(0xFFF3C6A5), Color(0xFF5C3A21), Color(0xFFFBBF24), 0),  // 0: Twin buns & gold earrings
    CharacterStyle(Color(0xFFE0F2FE), Color(0xFFF5D0B5), Color(0xFFE2E8F0), Color(0xFF38BDF8), 1),  // 1: Blue hat & white mustache
    CharacterStyle(Color(0xFFF3E8FF), Color(0xFFD99B72), Color(0xFF7E22CE), Color(0xFFF8FAFC), 2),  // 2: Purple hijab & white glasses
    CharacterStyle(Color(0xFFFEF3C7), Color(0xFF7C4A2D), Color(0xFF27272A), Color(0xFFFB923C), 3),  // 3: Dreadlocks & round glasses
    CharacterStyle(Color(0xFFFCE7F3), Color(0xFFF7D3BA), Color(0xFFFDE047), Color(0xFFF472B6), 4),  // 4: Blonde waves & pink shades
    CharacterStyle(Color(0xFFDCFCE7), Color(0xFFE8B48A), Color(0xFF6B4423), Color(0xFF65A30D), 5),  // 5: Brown fringe & freckles
    CharacterStyle(Color(0xFFCCFBF1), Color(0xFFF1C29B), Color(0xFF9A3412), Color(0xFF4ADE80), 6),  // 6: Auburn hair & green aviators
    CharacterStyle(Color(0xFFE2E8F0), Color(0xFFF5D5BE), Color(0xFF18181B), Color(0xFFF8FAFC), 7),  // 7: White hat & dark bob
    CharacterStyle(Color(0xFFFFEDD5), Color(0xFFF2C19D), Color(0xFF5C3A21), Color(0xFFEF4444), 8),  // 8: Red beanie & wink
    CharacterStyle(Color(0xFFFBCFE8), Color(0xFFEC4899), Color(0xFFBE185D), Color(0xFFE2E8F0), 9),  // 9: Top bun & glasses
    CharacterStyle(Color(0xFFFEF9C3), Color(0xFF9A6342), Color(0xFF18181B), Color(0xFFD4D4D8), 10), // 10: Curly hair & round shades
    CharacterStyle(Color(0xFFFEF3C7), Color(0xFFB87A4B), Color(0xFF291D16), Color(0xFFF59E0B), 11)  // 11: Saffron turban & beard
)

@Composable
fun AvatarBadge(
    username: String,
    avatarId: Int,
    sizeDp: Int = 42,
    modifier: Modifier = Modifier
) {
    val idx = ((avatarId % AVATAR_COUNT) + AVATAR_COUNT) % AVATAR_COUNT
    val st = CHARACTER_STYLES[idx]

    Canvas(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(st.bg)
            .border(1.dp, GlassLine, CircleShape)
    ) {
        drawCharacterPortrait(st)
    }
}

private fun DrawScope.drawCharacterPortrait(st: CharacterStyle) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.54f
    val headW = w * 0.48f
    val headH = h * 0.54f

    when (st.variant) {
        0 -> {
            drawCircle(st.hair, radius = w * 0.14f, center = Offset(cx - headW * 0.45f, cy - headH * 0.46f))
            drawCircle(st.hair, radius = w * 0.14f, center = Offset(cx + headW * 0.45f, cy - headH * 0.46f))
        }
        2 -> {
            drawCircle(st.hair, radius = w * 0.36f, center = Offset(cx, cy - h * 0.02f))
            drawRoundRect(
                color = st.hair,
                topLeft = Offset(cx - w * 0.28f, cy + h * 0.14f),
                size = Size(w * 0.56f, h * 0.34f),
                cornerRadius = CornerRadius(w * 0.18f, w * 0.18f)
            )
        }
        3 -> {
            for (i in -3..3) {
                drawRoundRect(
                    color = st.hair,
                    topLeft = Offset(cx + i * w * 0.095f - w * 0.045f, cy - headH * 0.58f),
                    size = Size(w * 0.09f, h * 0.68f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
                )
            }
        }
        4 -> {
            drawRoundRect(
                color = st.hair,
                topLeft = Offset(cx - w * 0.36f, cy - headH * 0.52f),
                size = Size(w * 0.72f, h * 0.76f),
                cornerRadius = CornerRadius(w * 0.32f, w * 0.32f)
            )
        }
        7 -> {
            drawRoundRect(
                color = st.hair,
                topLeft = Offset(cx - w * 0.32f, cy - headH * 0.42f),
                size = Size(w * 0.64f, h * 0.56f),
                cornerRadius = CornerRadius(w * 0.24f, w * 0.24f)
            )
        }
        9 -> {
            drawCircle(st.hair, radius = w * 0.15f, center = Offset(cx, cy - headH * 0.56f))
        }
        10 -> {
            for (angle in 0 until 8) {
                val dx = kotlin.math.cos(angle * 0.78).toFloat() * w * 0.28f
                val dy = kotlin.math.sin(angle * 0.78).toFloat() * h * 0.26f
                drawCircle(st.hair, radius = w * 0.15f, center = Offset(cx + dx, cy + dy))
            }
        }
    }

    drawRect(
        color = st.skin,
        topLeft = Offset(cx - w * 0.10f, cy + headH * 0.36f),
        size = Size(w * 0.20f, h * 0.22f)
    )

    if (st.variant != 2 && st.variant != 10) {
        drawCircle(st.skin, radius = w * 0.055f, center = Offset(cx - headW * 0.51f, cy + h * 0.01f))
        drawCircle(st.skin, radius = w * 0.055f, center = Offset(cx + headW * 0.51f, cy + h * 0.01f))
        if (st.variant == 0) {
            drawCircle(st.accent, radius = w * 0.032f, center = Offset(cx - headW * 0.53f, cy + h * 0.08f))
            drawCircle(st.accent, radius = w * 0.032f, center = Offset(cx + headW * 0.53f, cy + h * 0.08f))
        }
    }

    drawOval(
        color = st.skin,
        topLeft = Offset(cx - headW * 0.5f, cy - headH * 0.5f),
        size = Size(headW, headH)
    )

    when (st.variant) {
        1 -> {
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(cx - w * 0.12f, cy + h * 0.07f),
                size = Size(w * 0.24f, h * 0.045f),
                cornerRadius = CornerRadius(8f, 8f)
            )
        }
        3, 11 -> {
            val beardPath = Path().apply {
                moveTo(cx - headW * 0.45f, cy + h * 0.03f)
                quadraticTo(cx, cy + headH * 0.68f, cx + headW * 0.45f, cy + h * 0.03f)
                quadraticTo(cx, cy + headH * 0.38f, cx - headW * 0.45f, cy + h * 0.03f)
                close()
            }
            drawPath(beardPath, color = st.hair)
        }
    }

    val eyeY = cy - h * 0.03f
    val eyeDx = headW * 0.22f
    drawCircle(Color(0xFF1F2937), radius = w * 0.028f, center = Offset(cx - eyeDx, eyeY))
    if (st.variant == 8) {
        drawLine(
            color = Color(0xFF1F2937),
            start = Offset(cx + eyeDx - w * 0.035f, eyeY),
            end = Offset(cx + eyeDx + w * 0.035f, eyeY),
            strokeWidth = w * 0.022f,
            cap = StrokeCap.Round
        )
    } else {
        drawCircle(Color(0xFF1F2937), radius = w * 0.028f, center = Offset(cx + eyeDx, eyeY))
    }

    if (st.variant == 5) {
        listOf(-0.14f, -0.09f, 0.09f, 0.14f).forEach { fx ->
            drawCircle(Color(0xFF854D0E), radius = w * 0.01f, center = Offset(cx + w * fx, eyeY + h * 0.055f))
        }
    }

    drawArc(
        color = Color.White,
        startAngle = 15f,
        sweepAngle = 150f,
        useCenter = true,
        topLeft = Offset(cx - w * 0.09f, cy + h * 0.075f),
        size = Size(w * 0.18f, h * 0.09f)
    )

    when (st.variant) {
        1, 2, 3, 8, 9 -> {
            val frameColor = if (st.variant == 2) Color.White else if (st.variant == 3) st.accent else Color(0xFF334155)
            drawCircle(frameColor, radius = w * 0.095f, center = Offset(cx - eyeDx, eyeY), style = Stroke(w * 0.022f))
            drawCircle(frameColor, radius = w * 0.095f, center = Offset(cx + eyeDx, eyeY), style = Stroke(w * 0.022f))
            drawLine(frameColor, Offset(cx - eyeDx + w * 0.09f, eyeY), Offset(cx + eyeDx - w * 0.09f, eyeY), w * 0.02f)
        }
        4, 6, 10 -> {
            val lens = if (st.variant == 4) Color(0xFF831843) else if (st.variant == 6) Color(0xFF14532D) else Color(0xFF18181B)
            drawCircle(lens, radius = w * 0.098f, center = Offset(cx - eyeDx, eyeY))
            drawCircle(lens, radius = w * 0.098f, center = Offset(cx + eyeDx, eyeY))
            drawCircle(st.accent, radius = w * 0.098f, center = Offset(cx - eyeDx, eyeY), style = Stroke(w * 0.022f))
            drawCircle(st.accent, radius = w * 0.098f, center = Offset(cx + eyeDx, eyeY), style = Stroke(w * 0.022f))
            drawLine(st.accent, Offset(cx - eyeDx + w * 0.09f, eyeY), Offset(cx + eyeDx - w * 0.09f, eyeY), w * 0.022f)
        }
    }

    when (st.variant) {
        1 -> {
            drawRoundRect(
                color = st.accent,
                topLeft = Offset(cx - w * 0.24f, cy - headH * 0.68f),
                size = Size(w * 0.48f, h * 0.24f),
                cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
            )
            drawRoundRect(
                color = Color(0xFF0284C7),
                topLeft = Offset(cx - w * 0.34f, cy - headH * 0.42f),
                size = Size(w * 0.68f, h * 0.075f),
                cornerRadius = CornerRadius(12f, 12f)
            )
        }
        7 -> {
            drawRoundRect(
                color = st.accent,
                topLeft = Offset(cx - w * 0.24f, cy - headH * 0.68f),
                size = Size(w * 0.48f, h * 0.24f),
                cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
            )
            drawRect(
                color = Color(0xFF27272A),
                topLeft = Offset(cx - w * 0.24f, cy - headH * 0.48f),
                size = Size(w * 0.48f, h * 0.045f)
            )
            drawRoundRect(
                color = st.accent,
                topLeft = Offset(cx - w * 0.34f, cy - headH * 0.42f),
                size = Size(w * 0.68f, h * 0.07f),
                cornerRadius = CornerRadius(12f, 12f)
            )
        }
        8 -> {
            drawArc(
                color = st.accent,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(cx - headW * 0.54f, cy - headH * 0.66f),
                size = Size(headW * 1.08f, headH * 0.56f)
            )
        }
        11 -> {
            drawArc(
                color = st.accent,
                startAngle = 175f,
                sweepAngle = 190f,
                useCenter = true,
                topLeft = Offset(cx - headW * 0.58f, cy - headH * 0.68f),
                size = Size(headW * 1.16f, headH * 0.62f)
            )
            drawLine(
                color = Color(0xFFD97706),
                start = Offset(cx - headW * 0.42f, cy - headH * 0.34f),
                end = Offset(cx + headW * 0.18f, cy - headH * 0.58f),
                strokeWidth = w * 0.025f
            )
        }
        else -> {
            if (st.variant != 2) {
                drawArc(
                    color = st.hair,
                    startAngle = 185f,
                    sweepAngle = 170f,
                    useCenter = true,
                    topLeft = Offset(cx - headW * 0.51f, cy - headH * 0.54f),
                    size = Size(headW * 1.02f, headH * 0.42f)
                )
            }
        }
    }
}

@Composable
fun SmTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color.White,
            onPrimary = Color.Black,
            background = Color(0xFF050508),
            onBackground = Color.White,
            surface = Color(0xFF1E1E22),
            onSurface = Color.White
        ),
        content = content
    )
}

@Composable
fun SmBackground(content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF050508))
            .background(
                Brush.radialGradient(
                    listOf(Color(0x66B8642A), Color.Transparent),
                    center = Offset(0f, 0f),
                    radius = 1100f
                )
            )
            .background(
                Brush.radialGradient(
                    listOf(Color(0x669B2F78), Color.Transparent),
                    center = Offset(1000f, 2200f),
                    radius = 1300f
                )
            ),
        content = content
    )
}

@Composable
fun Glass(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(26.dp))
            .background(GlassFill)
            .border(1.dp, GlassLine, RoundedCornerShape(26.dp))
            .padding(16.dp),
        content = content
    )
}

@Composable
fun SmField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    caps: KeyboardCapitalization = KeyboardCapitalization.None
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = {
            Text(
                text = label,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        },
        singleLine = true,
        shape = RoundedCornerShape(50),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            capitalization = caps,
            keyboardType = if (password) KeyboardType.Password else KeyboardType.Text
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Color(0x59FFFFFF),
            unfocusedBorderColor = Color.Transparent,
            focusedContainerColor = Color(0x1FFFFFFF),
            unfocusedContainerColor = GlassFill,
            focusedTextColor = Ink,
            unfocusedTextColor = Ink,
            focusedLabelColor = Mute,
            unfocusedLabelColor = Mute,
            cursorColor = Ink
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
    )
}

@Composable
fun Seg(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(GlassFill)
            .border(1.dp, GlassLine, CircleShape)
            .padding(3.dp)
    ) {
        options.forEach { (k, t) ->
            val on = k == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(if (on) Color.White else Color.Transparent)
                    .clickable { onSelect(k) }
                    .padding(horizontal = 4.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = t,
                    color = if (on) Color.Black else Mute,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) Color.White else Color(0x26FFFFFF),
            contentColor = if (primary) Color.Black else Color.White,
            disabledContainerColor = Color(0x33FFFFFF),
            disabledContentColor = Mute
        ),
        modifier = modifier
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}