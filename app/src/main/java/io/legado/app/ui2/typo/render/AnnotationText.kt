package io.legado.app.ui2.typo.render

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.typo.metric.TypeKind
import io.legado.app.ui2.typo.metric.typeFor

/**
 * 夹批：双行小字右对齐，左侧竖线取 `strokeHairline`；字号走 [TypeKind.Rubric] 阶梯，
 * 行高留余量，小字号下批语行间不重叠。文本按 `\n` 拆行；无换行时按单行渲染。
 */
@Composable
fun AnnotationText(
    text: String,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val rubric = typeFor(TypeKind.Rubric, spec)
    val lines = text.split('\n').filter { it.isNotEmpty() }

    Row(
        modifier = modifier
            .height(IntrinsicSize.Min)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(Color(spec.palette.strokeHairline)),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            lines.forEach { line ->
                BasicText(
                    text = line,
                    style = TextStyle(
                        color = Color(spec.palette.textSecondary),
                        fontSize = rubric.fontSizeSp.sp,
                        lineHeight = (rubric.fontSizeSp * rubric.lineHeightMultiplier).sp,
                        textAlign = TextAlign.End,
                    ),
                )
            }
        }
    }
}
