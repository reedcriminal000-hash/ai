package com.jeetan.malara

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Ink = Color(0xFFF4F5F7)
val Soft = Color(0xFFCDD0D8)
val DarkInk = Color(0xFF191B20)
val PrimaryBrush = Brush.linearGradient(listOf(Color.White, Color(0xFFC3C7D0)))
val GlassBrush = Brush.linearGradient(listOf(Color(0x20FFFFFF), Color(0x0AFFFFFF)))
val DialogBrush = Brush.linearGradient(listOf(Color(0xF250535C), Color(0xF5222429)))
val AppBg = Brush.verticalGradient(listOf(Color(0xFF383B43), Color(0xFF131417)))

fun Modifier.glass(shape: Shape, brush: Brush = GlassBrush): Modifier =
    this.clip(shape).background(brush, shape).border(BorderStroke(1.dp, Color(0x2BFFFFFF)), shape)

@Composable
fun AppBackground(content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().background(AppBg).drawBehind {
            drawRect(Brush.radialGradient(listOf(Color(0x778B909B), Color.Transparent),
                center = Offset(size.width * 0.1f, size.height * 0.05f), radius = size.height * 0.5f))
            drawRect(Brush.radialGradient(listOf(Color(0x66656A75), Color.Transparent),
                center = Offset(size.width * 0.95f, size.height * 0.4f), radius = size.height * 0.45f))
            drawRect(Brush.radialGradient(listOf(Color(0x666F747F), Color.Transparent),
                center = Offset(size.width * 0.3f, size.height), radius = size.height * 0.5f))
        },
        content = content
    )
}

@Composable
fun Pill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    size: Float = 13.5f,
    padH: Int = 14,
    padV: Int = 8,
    align: Alignment = Alignment.Center,
    ellipsize: Boolean = false
) {
    val shape = CircleShape
    val bg = if (primary) Modifier.background(PrimaryBrush, shape) else Modifier.background(Color(0x12FFFFFF), shape)
    Box(
        modifier.clip(shape).then(bg).border(BorderStroke(1.dp, Color(0x24FFFFFF)), shape)
            .clickable(onClick = onClick).padding(PaddingValues(horizontal = padH.dp, vertical = padV.dp)),
        contentAlignment = align
    ) {
        Text(
            label, color = if (primary) DarkInk else Ink, fontSize = size.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1, overflow = if (ellipsize) TextOverflow.Ellipsis else TextOverflow.Clip
        )
    }
}

@Composable
fun Lbl(text: String) {
    Text(text, color = Soft, fontSize = 12.5f.sp, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
}

@Composable
fun GlassInput(
    value: String,
    onValue: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = Int.MAX_VALUE,
    fs: Float = 15f,
    plain: Boolean = false,
    pill: Boolean = false
) {
    val shape = if (pill) CircleShape else RoundedCornerShape(16.dp)
    val frame = if (plain) Modifier else Modifier.clip(shape).background(Color(0x30000000)).border(BorderStroke(1.dp, Color(0x22FFFFFF)), shape)
    BasicTextField(
        value = value, onValueChange = onValue, modifier = modifier,
        singleLine = singleLine, minLines = minLines, maxLines = maxLines,
        textStyle = TextStyle(color = Ink, fontSize = fs.sp),
        cursorBrush = SolidColor(Color.White),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        decorationBox = { inner ->
            Box(frame.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (value.isEmpty()) Text(placeholder, color = Color(0xFFC6C9D1), fontSize = fs.sp)
                inner()
            }
        }
    )
}
