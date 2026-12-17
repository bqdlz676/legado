package io.legado.app.ui.book.read.ink.scroll

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.core.host.readingscrinium.ReadingscriniumEvent
import io.legado.app.core.host.readingscrinium.ReadingscriniumHost
import io.legado.app.core.host.readingscrinium.ReadingscriniumStage

/**
 * 阅读页「卷轴模式」壳层会话（纯 JVM，可离线单测）。
 *
 * 规格锚点：`docs/落文-规格切片/切片-09-阅读页竖排.md` §3.4
 * 「卷轴模式（可选）正文变成横向长卷，手指横划 = 画卷滚动展开。两侧边缘有卷轴木质纹理。」
 *
 * 〔为什么套 core 状态机〕卷轴装裱的匣位状态（进入 / 退出、卷内列数挤压、顺手度）由 core
 * [ReadingscriniumHost] 内核收口；本类只做事件翻译与持久化回调，不在壳层另写一套模式状态机。
 * 进入卷轴：先上报格位宽度（内核要求先设宽再设卷轴数，否则卷轴数事件被空态拒入），再上报卷内列数；
 * 退出卷轴：复位内核匣位。
 *
 * 〔为什么不读 Context〕持久化布尔由控制器经 [onPersist] 端口灌入，本类不起 Application 进程，
 * 普通 JVM 单测里可直接 new 出来断言，不碰 SharedPreferences / 资源。
 *
 * 〔默认口径〕缺省 `false`：阅读页默认仍是竖排，卷轴模式是可选支线，与 §3.4「可选」一致。
 */
class ScrollModeSession(
    initialEnabled: Boolean,
    private val onPersist: (Boolean) -> Unit = {},
) {
    private val host = ReadingscriniumHost()

    /** 当前是否卷轴模式；Compose 状态，翻转即触发壳层重组。 */
    private var enabled by mutableStateOf(initialEnabled)

    /** 壳层可读：是否卷轴模式。 */
    val isEnabled: Boolean get() = enabled

    /** 内核匣位阶段（Ready / Degraded / Empty / Failed），供 UI 兜底判断。 */
    val stage: ReadingscriniumStage get() = host.stage

    /** 卷内列数超过内核挤压阈值（>90）时为 true：列数过多，渲染层应收窄列宽兜底。 */
    val squeezed: Boolean get() = host.state.squeezed

    /** 抽取顺手度（内核 0..1 折算），只读回显，不参与壳层决策。 */
    val extraction: Float get() = host.state.extraction

    /**
     * 进入卷轴模式。
     *
     * @param columnCount 卷内正文列数（按章节文本折算），交内核做挤压 / 顺手度判定；越界由内核钳制。
     */
    fun enterScroll(columnCount: Int) {
        enabled = true
        onPersist(true)
        // 先设格宽再设卷轴数：内核空态下卷轴数事件被拒（见 ReadingscriniumHost.onSetScrolls）。
        host.dispatch(ReadingscriniumEvent.SetWidth(SLOT_WIDTH_PER_CELL_MM))
        host.dispatch(ReadingscriniumEvent.SetScrolls(columnCount))
    }

    /** 退出卷轴模式：复位内核匣位，回落既有竖排。 */
    fun exitScroll() {
        enabled = false
        onPersist(false)
        host.dispatch(ReadingscriniumEvent.Reset)
    }

    /**
     * 翻转卷轴 / 竖排；返回翻转后是否卷轴。
     * @param columnCount 进入卷轴时上报的卷内列数；退出时忽略。
     */
    fun toggle(columnCount: Int): Boolean {
        if (enabled) exitScroll() else enterScroll(columnCount)
        return enabled
    }

    private companion object {
        /**
         * 每格折算内核格位宽（毫米）口径：1 列字身格 ≈ 100mm 标称值；
         * 越界钳制（60..600）交内核，壳层不另写钳制分支。
         */
        const val SLOT_WIDTH_PER_CELL_MM = 100
    }
}
