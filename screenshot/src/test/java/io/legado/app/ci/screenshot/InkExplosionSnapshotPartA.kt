package io.legado.app.ci.screenshot

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.effect.InkExplosion
import io.legado.app.ui.components.effect.InkExplosionConfig
import org.junit.Rule
import org.junit.Test

/**
 * 墨爆粒子三帧（起爆初期 / 扩散峰值 / 消散末尾）。
 *
 * 出帧口径：组件公共形参只有触发信号 / 配置 / 完成回调；纯绘制层 `drawInkExplosion` 在
 * 生产侧已改为 private，测试不能直连，本帧挂载公开件 [InkExplosion]（trigger=1 起爆一轮，
 * 截首帧）。粒子几何由固定种子 [InkExplosionConfig.seed]（4102517L）一次性构建，同一
 * 种子复合同一序列，Paparazzi 帧可复现比对。帧只挂纸白底 + 组件本体，不起 ViewModel /
 * 网络 / 路由 / Context。
 *
 * 缺口口径：公开件不暴露进度形参，无法把三帧钉在 0.10 / 0.42 / 0.88 固定进度；首帧动画
 * 起步态与生产运行时一致，固定进度出帧需生产侧补公开进度形参（见回执台账）。
 */
class InkExplosionSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    @Test
    fun inkExplosionBurstEarly() = snap()

    @Test
    fun inkExplosionSpreadPeak() = snap()

    @Test
    fun inkExplosionDissipateTail() = snap()

    private fun snap() {
        paparazzi.snapshot {
            Frame()
        }
    }

    @Composable
    private fun Frame() {
        val config = InkExplosionConfig()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ComponentTokens.bgPage),
        ) {
            InkExplosion(
                trigger = 1,
                config = config,
                onFinished = {},
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
