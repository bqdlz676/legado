package io.legado.app.ui.map.inspect

import io.legado.app.core.host.battleloss.BattlelossHost
import io.legado.app.core.host.battleloss.BattlelossStage
import io.legado.app.core.host.battleloss.BattlelossState
import io.legado.app.core.host.battleloss.BattlelossStats
import io.legado.app.core.port.ClockPort

/**
 * 战损推演桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 职责：把面板收集的双方兵力 / 战力系数翻译成 core [BattlelossHost] 估算调用；平方律、
 * 胜负判定与剩余兵力开方规则全部收口在 core，本桥不重复实现第二份。Host 为桥内部私有字段，
 * 构造缝可在测试替换；时刻由 [ClockPort] 注入——生产走平台系统时钟，测试可注入固定时钟，
 * Host 自身不读墙钟。
 *
 * 口径边界：本桥只服务「查看 / 对比」面板；壳层既有 `CombatResolver` 损耗池分摊口径保留未动，
 * 两者互不替换（面板文案标注该差异）。
 */
class LossInspectBridge(
    private val clock: ClockPort,
    private val host: BattlelossHost = BattlelossHost(),
) {

    /** 估算双方交战后的剩余兵力；非法入参由 Host 判 Failed，不抛异常给上层。 */
    fun estimate(
        aForce: Int,
        bForce: Int,
        aPower: Double,
        bPower: Double,
    ): BattlelossState =
        host.estimate(aForce, bForce, aPower, bPower, clock.nowMillis())

    /** 当前状态只读副本。 */
    fun state(): BattlelossState = host.state()

    /** 当前宿主显式状态枚举。 */
    fun stage(): BattlelossStage = host.stage()

    /** 当前累计统计只读快照。 */
    fun stats(): BattlelossStats = host.stats()
}
