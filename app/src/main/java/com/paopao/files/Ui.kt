package com.paopao.files

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 深空灰 × 亮蓝，与跑跑三分屏一致；只有深色。尺寸按车机那一档（行 132、按钮 72）。 */
object C {
    val Bg = Color(0xFF0E1013)
    val Side = Color(0xFF121519)
    val Line = Color(0xFF1C2128)
    val LineHi = Color(0xFF232831)
    val Card = Color(0xFF14171C)
    val Dialog = Color(0xFF181C22)
    val Ib = Color(0xFF1B1F26)
    val IbLine = Color(0xFF2A3039)
    val Sec = Color(0xFF222731)
    val SecLine = Color(0xFF333A46)
    val Text = Color(0xFFE8EBF0)
    val TextHi = Color(0xFFEEF1F5)
    val TextLo = Color(0xFF8F98A8)
    val TextMid = Color(0xFFA9B2C1)
    val Accent = Color(0xFF3D7EFF)
    val AccentSoft = Color(0xFF1B2A47)
    val AccentText = Color(0xFF8FB5FF)
    val Selected = Color(0xFF16223A)
    val Danger = Color(0xFFFF8A7A)
    val Ok = Color(0xFF3CCF91)
    val Warn = Color(0xFFFFC46B)
    val PrimaryBrush = Brush.verticalGradient(listOf(Color(0xFF4A88FF), Color(0xFF336FE8)))
    val DangerBrush = Brush.verticalGradient(listOf(Color(0xFFFF6A55), Color(0xFFE0503C)))
}

@Composable
fun IconBtn(icon: ImageVector, label: String, onClick: () -> Unit, size: Dp = 72.dp, active: Boolean = false) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(20.dp))
            .background(if (active) C.AccentSoft else C.Ib)
            .border(1.dp, if (active) Color(0xFF2F4F8F) else C.IbLine, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (active) C.AccentText else Color(0xFFD5DAE3), modifier = Modifier.size(size * 0.46f))
    }
}

enum class BtnStyle { Primary, Secondary, Danger }

@Composable
fun Btn(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: BtnStyle = BtnStyle.Secondary,
    enabled: Boolean = true,
    height: Dp = 72.dp,
    icon: ImageVector? = null,
    textColor: Color? = null,
) {
    val shape = RoundedCornerShape(22.dp)
    val base = modifier.height(height).clip(shape)
    val bg = when {
        !enabled && style != BtnStyle.Secondary -> base.background(Color(0xFF26324A))
        style == BtnStyle.Primary -> base.background(C.PrimaryBrush)
        style == BtnStyle.Danger -> base.background(C.DangerBrush)
        else -> base.background(C.Sec).border(BorderStroke(1.dp, C.SecLine), shape)
    }
    Row(
        bg.clickable(enabled = enabled, onClick = onClick).padding(horizontal = 30.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = textColor ?: when {
            !enabled -> Color(0xFF7E8AA3)
            style == BtnStyle.Secondary -> C.Text
            else -> Color.White
        }
        if (icon != null) Icon(icon, null, tint = color, modifier = Modifier.size(30.dp))
        Text(text, color = color, fontSize = (height.value * 0.34f).sp, maxLines = 1)
    }
}

/** 文件左边那块色块：文件夹是图标，文件是扩展名。 */
@Composable
fun TypeTile(e: Entry, size: Dp = 84.dp) {
    val kind = FileKind.of(e.ext)
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.24f))
            .background(if (e.dir) C.AccentSoft else kind.color),
        contentAlignment = Alignment.Center,
    ) {
        if (e.dir) Icon(Icons.Rounded.Folder, null, tint = Color(0xFF6EA0FF), modifier = Modifier.size(size * 0.56f))
        else Text(e.badge(), color = Color.White, fontSize = (size.value * 0.24f).sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}

@Composable
fun Pill(text: String, bg: Color, fg: Color) {
    Box(Modifier.clip(RoundedCornerShape(20.dp)).background(bg).padding(PaddingValues(horizontal = 16.dp, vertical = 6.dp))) {
        Text(text, color = fg, fontSize = 18.sp, maxLines = 1)
    }
}

@Composable
fun RowScope.Spacer1() = Box(Modifier.weight(1f))
