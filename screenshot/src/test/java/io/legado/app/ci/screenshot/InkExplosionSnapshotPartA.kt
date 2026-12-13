package io.legado.app.ci.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.effect.InkExplosionConfig
import io.legado.app.ui.components.effect.InkExplosionFrame
import org.junit.Rule
import org.junit.Test

/**
 * 墨爆粒子三帧（起爆初期 / 扩散峰值 / 消散末尾）。
 *
 * 出帧口径：三帧分别钉在固定进度 0.10 / 0.42 / 0.88，挂载固定进度组件 [InkExplosionFrame]；
 * 组件不挂动画时序，直接把进度交给生产侧唯一绘制实现 `drawInkExplosionFrame`，与动画在该进度下
 * 逐像素同源一致。粒子几何由固定种子 [InkExplosionConfig.seed]（4102517L）一次性构建，同一
 * 种子复合同一序列，Paparazzi 帧可复现比对。帧只挂纸白底 + 组件本体，不起 ViewModel /
 * 网络 / 路由 / Context。
 *
 * 帧进度：
 * - [inkExplosionBurstEarly] = 0.10f（起爆初期：冲击环外扩、墨团初显）；
 * - [inkExplosionSpreadPeak] = 0.42f（扩散峰值：碎点飞散、墨团铺开）；
 * - [inkExplosionDissipateTail] = 0.88f（消散末尾：整体渐隐、余点收束）。
 */
class InkExplosionSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** 起爆初期 · 固定进度 0.10。 */
    @Test
    fun inkExplosionBurstEarly() = snap(progress = 0.10f)

    /** 扩散峰值 · 固定进度 0.42。 */
    @Test
    fun inkExplosionSpreadPeak() = snap(progress = 0.42f)

    /** 消散末尾 · 固定进度 0.88。 */
    @Test
    fun inkExplosionDissipateTail() = snap(progress = 0.88f)

    private fun snap(progress: Float) {
        paparazzi.snapshot {
            Frame(progress = progress)
        }
    }

    @Composable
    private fun Frame(progress: Float) {
        val config = InkExplosionConfig()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ComponentTokens.bgPage),
        ) {
            InkExplosionFrame(
                progress = progress,
                config = config,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
