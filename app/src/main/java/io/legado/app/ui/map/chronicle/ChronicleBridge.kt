package io.legado.app.ui.map.chronicle

import io.legado.app.core.host.chronoscan.ChronoscanEvent
import io.legado.app.core.host.chronoscan.ChronoscanHost
import io.legado.app.core.host.chronoscan.ChronoscanStats
import io.legado.app.core.host.chronoscan.ScanEvent
import io.legado.app.core.host.chronoscan.ScanStage
import io.legado.app.core.host.chronoscan.ScanState
import io.legado.app.core.host.omenread.OmenreadEvent
import io.legado.app.core.host.omenread.OmenreadHost
import io.legado.app.core.host.omenread.OmenreadStats
import io.legado.app.core.host.omenread.ReadStage
import io.legado.app.core.host.omenread.ReadState
import io.legado.app.core.port.ClockPort

/**
 * 天象 / 谶兆编年查阅桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 职责：把面板收集的编年事件 / 异象段落翻译成 core [ChronoscanHost] / [OmenreadHost] 事件；
 * 排布、拒收、去重、命中消解与四态迁移规则全部收口在 core，本桥不重复实现第二套状态机。
 * Host 为桥内部私有字段，构造缝可在测试替换；时刻由 [ClockPort] 注入——生产走平台系统时钟，
 * 测试可注入固定时钟，Host 自身不读墙钟。
 *
 * 口径边界：本桥只服务「查看 / 对比」面板；壳层既有地球仪 / 战役结算口径保留未动，互不替换。
 */
class ChronicleBridge(
    private val clock: ClockPort,
    private val chronicleHost: ChronoscanHost = ChronoscanHost(),
    private val omenHost: OmenreadHost = OmenreadHost(),
) {

    /** 全量编年事件就绪：先去重、再拒收非法项，最后排布。 */
    fun chronicleDataReady(events: List<ScanEvent>): ScanState =
        chronicleHost.dispatch(ChronoscanEvent.DataReady(events))

    /** 编年事件源缺失 / 无法装载：落 Failed，携带可读原因。 */
    fun chronicleMissing(reason: String): ScanState =
        chronicleHost.dispatch(ChronoscanEvent.DataMissing(reason))

    /** 复位编年侧：清空事件与处置标记，回 Empty；累计统计不清零。 */
    fun chronicleReset(): ScanState = chronicleHost.dispatch(ChronoscanEvent.Reset)

    /** 当前编年扫描快照只读副本。 */
    fun chronicleState(): ScanState = chronicleHost.state

    /** 当前编年宿主显式状态枚举。 */
    fun chronicleStage(): ScanStage = chronicleHost.stage

    /** Empty / Failed 携带的可读原因；常规态为 null。 */
    fun chronicleReason(): String? = chronicleHost.reason

    /** 当前编年累计统计只读快照。 */
    fun chronicleStats(): ChronoscanStats = chronicleHost.stats

    /** 段落文本就绪：按内置征兆词表识别命中，时刻由注入时钟携带。 */
    fun analyze(text: String): ReadState =
        omenHost.dispatch(OmenreadEvent.Analyze(text, clock.nowMillis()))

    /** 征兆词表缺失 / 无法装载：落 Failed。 */
    fun omenMissing(reason: String): ReadState =
        omenHost.dispatch(OmenreadEvent.LexiconMissing(reason))

    /** 复位谶兆侧：清空命中与标记，回 Empty。 */
    fun omenReset(): ReadState = omenHost.dispatch(OmenreadEvent.Reset)

    /** 当前异象识别快照只读副本。 */
    fun omenState(): ReadState = omenHost.state

    /** 当前谶兆宿主显式状态枚举。 */
    fun omenStage(): ReadStage = omenHost.stage

    /** Empty / Failed 携带的可读原因；常规态为空串。 */
    fun omenReason(): String = omenHost.reason

    /** 当前谶兆累计统计只读快照。 */
    fun omenStats(): OmenreadStats = omenHost.stats
}
