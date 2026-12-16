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
 * 注音上标：[ruby] 居上、取注音角色设计字号（10sp，独立角色）、`textTertiary`；[base] 居下。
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
    // 注音字号固定走 LABEL 角色设计字号；正文极小时经 [resolveRubySizeSp] 兜底不放大到超过正文。
    val rubySizeSp = resolveRubySizeSp(body.fontSizeSp, TypographyTokens.LABEL.designSizeSp)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (ruby.isNotBlank()) {
            BasicText(
                text = ruby,
                // 注音小字角色：sans Light 族 / 字重 / 字距取自 LABEL token；字号兜底经 resolveRubySizeSp。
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

/**
 * 解析注音字号：默认取注音角色设计字号；兜底两条——
 * 1. 正文极小时注音不放大到超过正文（`[labelSizeSp]` 封顶为正文大小）；
 * 2. 可读性下限 [RUBY_MIN_SIZE_SP]（8sp），低于此值托底。
 */
internal fun resolveRubySizeSp(bodySizeSp: Float, labelSizeSp: Float): Float {
    val capped = labelSizeSp.coerceAtMost(bodySizeSp)
    return capped.coerceAtLeast(RUBY_MIN_SIZE_SP)
}

private const val RUBY_MIN_SIZE_SP = 8f
private const val RUBY_LINE_HEIGHT = 1.2f
