package io.legado.app.ui2.skin.compose

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.model.SkinId
import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.skin.spec.SkinRegistry

/**
 * 皮肤切换圆点排：每个圆点填充各自 `paperRaised`、描边各自 `gold1`；
 * 选中态弹簧放大 1.15，弹簧参数取该皮肤自身 motion；无障碍描述用皮肤名。
 */
@Composable
fun SkinSwitcher(
    current: SkinId,
    onPick: (SkinId) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SkinRegistry.all.forEach { spec ->
            val selected = spec.id == current
            val scale by animateFloatAsState(
                targetValue = if (selected) 1.15f else 1f,
                animationSpec = spring(
                    stiffness = spec.motion.springStiffness,
                    dampingRatio = spec.motion.springDamping,
                ),
                label = "skin-dot-scale",
            )
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .size(28.dp)
                    .background(Color(spec.palette.paperRaised), CircleShape)
                    .border(1.dp, Color(spec.palette.gold1), CircleShape)
                    .semantics { contentDescription = spec.name }
                    .clickable { onPick(spec.id) },
            )
        }
    }
}

@Preview(showBackground = true, name = "绢帛墨金·暗")
@Composable
private fun SilkInkGoldSwitcherPreview() {
    SkinProvider(skin = BuiltinSkins.silkInkGold) {
        SkinSwitcher(current = BuiltinSkins.silkInkGold.id, onPick = {})
    }
}

@Preview(showBackground = true, name = "青瓷夜雨·暗")
@Composable
private fun CeladonNightRainSwitcherPreview() {
    SkinProvider(skin = BuiltinSkins.celadonNightRain) {
        SkinSwitcher(current = BuiltinSkins.celadonNightRain.id, onPick = {})
    }
}

@Preview(showBackground = true, name = "宣纸素白·亮")
@Composable
private fun RicePaperPureSwitcherPreview() {
    SkinProvider(skin = BuiltinSkins.ricePaperPure) {
        SkinSwitcher(current = BuiltinSkins.ricePaperPure.id, onPick = {})
    }
}
