package io.legado.app.ui.main.bookshelf

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.material.MaterialTokens
import io.legado.app.ui.components.material.paperGrain
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 书架页 Mica 背景（R-S-1685）。
 *
 * 规格口径：Mica 材质走 `DwmExtendFrameIntoClientArea` + `DWM_SYSTEMBACKDROP_TYPE`，
 * 书架页背景透桌面壁纸（Windows 原生 DWM 通道）。Android 无系统 backdrop 通道，本件不伪造
 * 桌面壁纸透底，按 FrostMaterial 同口径做磨砂近似层：纸白底 + 暖金磨砂染 + 顶部斜照受光 + 纸面颗粒，
 * 三层叠在墨粉场 / 卡片之下。
 *
 * 边界：
 *  - 真 Mica 的「透壁纸」只在桌面端 JNI/JNA 接 DWM 时成立；本件在移动端是材质观感近似，
 *    不宣称拿到了系统背景通道；
 *  - 颗粒层复用 [paperGrain] 种子化噪点，失败静默跳过，不崩帧；
 *  - 色值全部回 [ComponentTokens] / [LocalSkin] 当前皮肤色板，透明度系数回 [MaterialTokens]，
 *    不在此内联裸色值。
 *
 * 动效口径：本件是静态背板层，无点击 / 入场动效节点，不挂 ripple；后续若叠加转场动效，
 * 一律走 InkMotion 具名弹簧 / 补间档，不另填阻尼刚度。
 */
@Composable
fun ShelfMicaBackdrop(modifier: Modifier = Modifier) {
    // 当前皮肤色板：纸面底随皮肤 paperBase 槽切换，屏内不另造裸色值
    val palette = LocalSkin.current.palette
    Box(
        modifier = modifier
            .fillMaxSize()
            // 绢帛纸底：取皮肤色板 paperBase 槽，作为磨砂暖染与受光的承托面
            .background(Color(palette.paperBase))
            // 纸面颗粒：种子化噪点叠层，强度走 MaterialTokens 单源；种子 / 平铺块沿用默认档，密度不减
            .paperGrain(alpha = MaterialTokens.PAPER_GRAIN_ALPHA),
    ) {
        // 磨砂暖染：暖金 8% 压在绢帛底上，一层暖雾（FROST_WASH_ALPHA 单源；暖染层独立保留，不并层）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ComponentTokens.brandGold.copy(alpha = MaterialTokens.FROST_WASH_ALPHA)),
        )
        // 顶部受光：白 6% 线性渐变到中部消失，模拟案上斜照（FROST_SHEEN_ALPHA 单源；渐变起止 0 → 55% 高度保留）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val sheen = Color.White.copy(alpha = MaterialTokens.FROST_SHEEN_ALPHA)
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(sheen, Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.55f,
                        ),
                    )
                },
        )
    }
}
