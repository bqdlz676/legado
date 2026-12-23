package io.legado.app.ui2.typo.render

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.typo.metric.TypeKind
import io.legado.app.ui2.typo.metric.typeFor

/**
 * 首字下沉：占 [lines] 行高，字号按正文行高倍数折算（不下沉到负行）。
 * 墨色取 `ink1`；暗皮反转取 `ink5`（浅墨浮于绢底），组件内不硬编码色值。
 */
@Composable
fun DropCap(
    char: Char,
    lines: Int = 2,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val body = typeFor(TypeKind.Body, spec)
    val capLines = lines.coerceAtLeast(1)
    // 字号 ≈ 单行字号 × 行高倍率 × 下沉行数留半行余量，避免压到下一行正文。
    val fontSizeSp = body.fontSizeSp * body.lineHeightMultiplier * (capLines - 0.35f)
    val ink = if (spec.isDark) Color(spec.palette.ink5) else Color(spec.palette.ink1)

    BasicText(
        text = char.toString(),
        modifier = modifier,
        style = TextStyle(
            color = ink,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * body.lineHeightMultiplier).sp,
            fontWeight = FontWeight(spec.type.displayWeight),
        ),
    )
}
