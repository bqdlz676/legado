package io.legado.app.ui.main.bookshelf

import io.legado.app.core.host.shelfdivider.DividerSpec
import io.legado.app.core.host.shelfdivider.DividerState
import io.legado.app.core.host.shelfdivider.ShelfdividerEvent
import io.legado.app.core.host.shelfdivider.ShelfdividerHost
import io.legado.app.core.host.shelfdivider.ShelfdividerRole
import io.legado.app.core.host.shelfdivider.ShelfdividerStage
import io.legado.app.core.host.shelfdivider.ShelfdividerStats

/**
 * 书架隔板 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher / 时钟依赖）。
 *
 * 职责：把书架隔板刻度宿主的分组提案翻译成 core [ShelfdividerHost] 事件；越界丢弃、
 * 厚度钳制、重复去重、折叠减薄与四态迁移规则全部收口在 core，本桥不重复实现第二份。
 *
 * 持有方式：桥实例由宿主持有；Host 为桥内部私有字段，构造缝可在测试替换。事件单向流进
 * [host.dispatch]，快照经只读访问器回读，宿主不直接改 Host 内部表。
 *
 * 确定性口径：同一组入参经桥推进两次，快照与处置标记一致；桥内不取系统时钟、不建随机源。
 */
class ShelfdividerBridge(
    private val host: ShelfdividerHost = ShelfdividerHost(),
) {

    /**
     * 分组 facet 转译：afterIndex 取 facet 顺位；厚度基础档由 core 钳到 [2, 12]。
     * 本层只做顺位与基础档映射，越界 / 去重 / 折叠折算规则不在此重复。
     */
    fun specsOf(facets: List<ShelfGroupFacet>): List<DividerSpec> =
        facets.mapIndexed { index, _ ->
            DividerSpec(afterIndex = index, thicknessDp = BASE_THICKNESS_DP)
        }

    /** 上报分组隔板提案；≤1 组不放隔板，计 rejected。 */
    fun dataReady(groups: List<DividerSpec>): DividerState =
        host.dispatch(ShelfdividerEvent.DataReady(groups))

    /** 切换折叠态；折叠态现存隔板厚度 ×0.5，计 thinned。 */
    fun setCollapsed(flag: Boolean): DividerState =
        host.dispatch(ShelfdividerEvent.SetCollapsed(flag))

    /** 复位到无分组空态；累计统计不清零。 */
    fun reset(): DividerState =
        host.dispatch(ShelfdividerEvent.Reset)

    /** 当前隔板只读快照。 */
    fun snapshot(): DividerState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): ShelfdividerStage = host.stage

    /** 最近一次事件处置标记。 */
    fun lastMark(): ShelfdividerRole = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): ShelfdividerStats = host.stats

    private companion object {
        /** 隔板厚度基础档（dp）；core 入参钳制区间 [2, 12]，本档落区间中段。 */
        const val BASE_THICKNESS_DP: Float = 6f
    }
}
