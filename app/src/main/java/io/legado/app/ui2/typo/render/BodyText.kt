package io.legado.app.ui2.typo.render

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.typo.metric.firstLineIndent
import io.legado.app.ui2.typo.metric.TypeKind
import io.legado.app.ui2.typo.metric.typeFor
import io.legado.app.ui2.typo.typeface.TypographyTokens

/**
 * 排印正文：层级字号 / 行高倍率 / 字距全部来自皮肤阶梯 [typeFor]，组件内不写死行高与字距。
 * 首行缩进走 [firstLineIndent]：标题、对话顶格，正文按段落缩进。
 *
 * @param kind 排印层级，默认 [TypeKind.Body]。
 */
@Composable
fun BodyText(
    text: String,
    kind: TypeKind = TypeKind.Body,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val metrics = typeFor(kind, spec)
    val density = LocalDensity.current

    val indentEm = firstLineIndent(text, metrics.paragraphIndentEm)
    val indentSp = metrics.fontSizeSp * indentEm
    val indentDp = with(density) { indentSp.sp.toDp() }

    val color = when (kind) {
        TypeKind.Title, TypeKind.Body -> Color(spec.palette.textPrimary)
        TypeKind.Caption -> Color(spec.palette.textTertiary)
        TypeKind.Annotation, TypeKind.Rubric -> Color(spec.palette.textSecondary)
    }
    val weight = if (kind == TypeKind.Title) {
        FontWeight(spec.type.displayWeight)
    } else {
        FontWeight(spec.type.bodyWeight)
    }
    // 族走五角色 token：标题 / 正文分别取 TITLE / BODY 槽位，其余层级沿用默认族。
    val family = when (kind) {
        TypeKind.Title -> TypographyTokens.resolveFamily(TypographyTokens.TITLE)
        TypeKind.Body -> TypographyTokens.resolveFamily(TypographyTokens.BODY)
        else -> null
    }

    BasicText(
        text = text,
        modifier = modifier.padding(start = indentDp),
        style = TextStyle(
            color = color,
            fontSize = metrics.fontSizeSp.sp,
            lineHeight = (metrics.fontSizeSp * metrics.lineHeightMultiplier).sp,
            letterSpacing = (metrics.fontSizeSp * metrics.letterSpacingEm).sp,
            fontWeight = weight,
            fontFamily = family,
        ),
    )
}
