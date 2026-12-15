package io.legado.app.ui2.typo.render

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.typo.metric.TypeKind
import io.legado.app.ui2.typo.metric.typeFor
import io.legado.app.ui2.typo.typeface.TypographyTokens

/**
 * 注音上标：[ruby] 居上、字号为正文 0.5 倍、`textTertiary`；[base] 居下。
 * 注音行高按 1.2 倍字号留余量，小字号下也不与正文叠字；[ruby] 为空时只画正文。
 */
@Composable
fun RubyText(
    base: String,
    ruby: String,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val body = typeFor(TypeKind.Body, spec)
    val rubySizeSp = body.fontSizeSp * RUBY_SCALE

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (ruby.isNotBlank()) {
            BasicText(
                text = ruby,
                // 注音小字角色：sans Light 族 / 字重取自 LABEL token（设计字号 10sp）。
                style = TypographyTokens.toTextStyle(
                    TypographyTokens.LABEL,
                    Color(spec.palette.textTertiary),
                    sizeSp = rubySizeSp,
                ).copy(
                    // 注音行高留 1.2 倍余量，防止上标与正文互相压字。
                    lineHeight = (rubySizeSp * RUBY_LINE_HEIGHT).sp,
                ),
            )
        }
        BasicText(
            text = base,
            style = TextStyle(
                color = Color(spec.palette.textPrimary),
                fontSize = body.fontSizeSp.sp,
                lineHeight = (body.fontSizeSp * body.lineHeightMultiplier).sp,
            ),
        )
    }
}

private const val RUBY_SCALE = 0.5f
private const val RUBY_LINE_HEIGHT = 1.2f
