package com.paopao.files

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp

/**
 * 自己画的闪烁光标，包在 BasicTextField 的 decorationBox 里的 `inner()` 外面。
 *
 * Compose 自带的光标只在窗口有焦点时才画；跑跑文件装在跑跑桌面的分区里，窗口拿不到窗口焦点，
 * 字能打进去，光标却一直不出来。所以 BasicTextField 的 cursorBrush 设成透明，光标由这里画。
 * [offset] 是光标所在的字符位置（有选区时取选区末端）；[layout] 来自 BasicTextField 的 onTextLayout。
 */
@Composable
internal fun CaretBox(layout: TextLayoutResult?, offset: Int, focused: Boolean, color: Color, inner: @Composable () -> Unit) {
    if (!focused || layout == null) {
        Box { inner() }
        return
    }
    val blink = rememberInfiniteTransition(label = "caret").animateFloat(
        initialValue = 1f, targetValue = 0f, label = "caret",
        animationSpec = infiniteRepeatable(keyframes {
            durationMillis = 1000
            1f at 0
            1f at 499
            0f at 500
            0f at 999
        }),
    )
    Box(Modifier.drawWithContent {
        drawContent()
        val rect = layout.getCursorRect(offset.coerceIn(0, layout.layoutInput.text.length))
        val w = 3.dp.toPx()
        // 单行超长时 inner() 内部会横向滚动，这里拿不到滚动量；至少别画出框外。
        val x = (rect.left - w / 2).coerceIn(0f, (size.width - w).coerceAtLeast(0f))
        drawRect(color, Offset(x, rect.top), Size(w, rect.height), alpha = blink.value)
    }) { inner() }
}
