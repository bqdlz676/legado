package io.legado.app.ui2.typo.adjust

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 两端对齐开关：自绘一对对齐示意小方块（满行 / 参差两行），不引任何图标资源。
 * 选中态描边 `strokeStrong`、示意条 `accent`；未选中描边 `strokeHairline`、示意条 `textTertiary`。
 */
@Composable
fun JustifyToggle(
    justified: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    Row(
        modifier = modifier
            .clickable { onToggle(!justified) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(26.dp)
                .background(Color(spec.palette.paperRaised), RoundedCornerShape(6.dp))
                .border(
                    1.dp,
                    Color(if (justified) spec.palette.strokeStrong else spec.palette.strokeHairline),
                    RoundedCornerShape(6.dp),
                )
                .padding(5.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Bar(full = justified, color = spec, row = 0)
                Bar(full = justified, color = spec, row = 1)
                Bar(full = justified, color = spec, row = 2)
            }
        }
        BasicText(
            text = "两端对齐",
            style = TextStyle(color = Color(spec.palette.textSecondary)),
        )
    }
}

@Composable
private fun Bar(full: Boolean, color: SkinSpec, row: Int) {
    val barColor = Color(if (full) color.palette.accent else color.palette.textTertiary)
    val barWidth = if (full) 16.dp else RAGGED_WIDTH[row % RAGGED_WIDTH.size]
    Box(
        Modifier
            .height(2.dp)
            .width(barWidth)
            .background(barColor, RoundedCornerShape(1.dp)),
    )
}

/** 参差态三行示意宽度：模拟右缘不齐的左对齐。 */
private val RAGGED_WIDTH = listOf(16.dp, 11.dp, 14.dp)
