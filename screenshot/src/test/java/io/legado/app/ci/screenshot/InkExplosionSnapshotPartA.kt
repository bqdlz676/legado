package io.legado.app.ci.screenshot

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.effect.InkExplosionConfig
import io.legado.app.ui.components.effect.InkExplosionDraw
import io.legado.app.ui.components.effect.InkExplosionModel
import org.junit.Rule
import org.junit.Test

/**
 * 墨爆粒子三帧（起爆初期 / 扩散峰值 / 消散末尾）。
 *
 * 出帧口径：进度直接灌确定值，不经动画时钟；粒子几何由固定种子 [InkExplosionConfig.seed]
 * （4102517L）一次性构建，同一种子复合同一序列，Paparazzi 帧可复现比对。
 * 帧只挂纸白底 + 纯绘制，不起 ViewModel / 网络 / 路由 / Context；组件公共形参仍只有
 * 触发信号 / 配置 / 完成回调，本类直连纯绘制层是为了把三帧钉在固定进度上。
 *
 * 三段进度取值：
 * - 起爆初期 0.10：墨团炸开、冲击环外扩、碎点刚离芯；
 * - 扩散峰值 0.42：墨团铺到最大、碎点飞散途中、金点夹杂；
 * - 消散末尾 0.88：整体 alpha 已压到渐隐段，只留淡墨残晕。
 */
class InkExplosionSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    @Test
    fun inkExplosionBurstEarly() = snap(0.10f)

    @Test
    fun inkExplosionSpreadPeak() = snap(0.42f)

    @Test
    fun inkExplosionDissipateTail() = snap(0.88f)

    private fun snap(progress: Float) {
        paparazzi.snapshot {
            Frame(progress)
        }
    }

    @Composable
    private fun Frame(progress: Float) {
        val config = InkExplosionConfig()
        val model = remember(config) { InkExplosionModel.build(config) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ComponentTokens.bgPage),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                InkExplosionDraw.draw(progress, config, model)
            }
        }
    }
}
