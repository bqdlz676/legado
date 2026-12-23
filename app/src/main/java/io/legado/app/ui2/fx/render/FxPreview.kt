package io.legado.app.ui2.fx.render

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.fx.budget.BudgetGuard
import io.legado.app.ui2.fx.budget.FrameBudget
import io.legado.app.ui2.fx.particle.ParticleEmitter
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.BuiltinSkins

/**
 * 墨爆引擎三组静态采样预览：绢帛墨金 / 青瓷夜雨 / 宣纸素白，各爆发一团粒子供排版核验。
 */
@Composable
private fun FxStage() {
    val spec = LocalSkin.current
    val emitter = remember { ParticleEmitter(48).apply { burst(120f, 120f, 24, seed = 7) } }
    val guard = remember { BudgetGuard(FrameBudget(), spec.motion) }
    Box(
        Modifier
            .size(160.dp)
            .background(Color(spec.palette.paperBase))
            .inkBloom(intensity = 0.8f),
    ) {
        InkSplatCanvas(emitter = emitter, guard = guard, modifier = Modifier.size(160.dp))
    }
}

@Preview(showBackground = true, name = "绢帛墨金·暗")
@Composable
private fun SilkInkGoldFxPreview() {
    SkinProvider(skin = BuiltinSkins.silkInkGold) { FxStage() }
}

@Preview(showBackground = true, name = "青瓷夜雨·暗")
@Composable
private fun CeladonNightRainFxPreview() {
    SkinProvider(skin = BuiltinSkins.celadonNightRain) { FxStage() }
}

@Preview(showBackground = true, name = "宣纸素白·亮")
@Composable
private fun RicePaperPureFxPreview() {
    SkinProvider(skin = BuiltinSkins.ricePaperPure) { FxStage() }
}
