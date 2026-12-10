package io.legado.app.help

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import io.legado.app.core.port.ViewportMetrics
import io.legado.app.core.port.ViewportMetricsPort

/**
 * [ViewportMetricsPort] 的 Compose 生产实现。
 *
 * 与 [SystemClockPort] 同口径：端口接口面保持一次性只读 [currentMetrics]，便于在非 Compose
 * 装配位（ViewModel / 编排器官）替换；本实现只在 Composable 上下文里构造，快照在重组瞬间定版。
 *
 * 取值口径：屏宽高取 [LocalConfiguration]，密度取 [LocalDensity.current.density]，四侧安全区
 * 取根窗口 insets（系统栏 + 刘海），px 按密度折算 dp；insets 探测不到回 0，不猜默认安全值。
 * 为什么不在本实现里扣外边距：宿主卡片各自有内容 padding / 栅格间隔，扣减归宿主决策，
 * 端口只回原始视口度量。
 */
class ComposeViewportMetricsPort(
    private val snapshot: ViewportMetrics,
) : ViewportMetricsPort {

    override fun currentMetrics(): ViewportMetrics = snapshot

    companion object {

        /**
         * 在 @Composable 上下文构造当前视口度量快照端口。
         *
         * @return 持有本次重组快照的端口实例；度量变化后下次重组会重建新快照。
         */
        @Composable
        fun current(): ComposeViewportMetricsPort {
            val configuration = LocalConfiguration.current
            val density = LocalDensity.current.density
            // 根窗口 insets：与阅读页 ReadAloudControls 同一探测口径（系统栏 + 刘海）。
            val rootInsets = ViewCompat.getRootWindowInsets(LocalView.current)
            val bars = rootInsets?.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            // 密度 ≤0 不除零：兜底钳到 1f，非法度量交协商器闸位拦截。
            val safeDensity = if (density > 0f) density else 1f
            val snapshot = ViewportMetrics(
                availableWidthDp = configuration.screenWidthDp.toFloat(),
                availableHeightDp = configuration.screenHeightDp.toFloat(),
                insetLeftDp = bars?.left?.toFloat()?.div(safeDensity) ?: 0f,
                insetTopDp = bars?.top?.toFloat()?.div(safeDensity) ?: 0f,
                insetRightDp = bars?.right?.toFloat()?.div(safeDensity) ?: 0f,
                insetBottomDp = bars?.bottom?.toFloat()?.div(safeDensity) ?: 0f,
                density = density,
            )
            return ComposeViewportMetricsPort(snapshot)
        }
    }
}
