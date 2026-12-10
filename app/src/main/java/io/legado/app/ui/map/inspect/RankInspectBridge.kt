package io.legado.app.ui.map.inspect

import io.legado.app.core.host.battlerank.BattlerankHost
import io.legado.app.core.host.battlerank.BattlerankStage
import io.legado.app.core.host.battlerank.BattlerankState
import io.legado.app.core.host.battlerank.BattlerankStats
import io.legado.app.core.host.battlerank.RankEntry
import io.legado.app.core.port.ClockPort

/**
 * 战功排序桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 职责：把面板收集的战功原始记录翻译成 core [BattlerankHost] 排序调用；加权分值、同分破平
 * 次序、名次编号与 32 行截断规则全部收口在 core，本桥不重复实现第二份。Host 为桥内部私有字段，
 * 构造缝可在测试替换；时刻由 [ClockPort] 注入；Host 自身不读墙钟。
 */
class RankInspectBridge(
    private val clock: ClockPort,
    private val host: BattlerankHost = BattlerankHost(),
) {

    /** 对一批战功记录排名；非法入参由 Host 判 Failed，不抛异常给上层。 */
    fun rank(entries: List<RankEntry>): BattlerankState =
        host.rank(entries, clock.nowMillis())

    /** 当前状态只读副本。 */
    fun state(): BattlerankState = host.state()

    /** 当前宿主显式状态枚举。 */
    fun stage(): BattlerankStage = host.stage()

    /** 当前累计统计只读快照。 */
    fun stats(): BattlerankStats = host.stats()
}
