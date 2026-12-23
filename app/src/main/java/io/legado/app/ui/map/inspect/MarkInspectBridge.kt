package io.legado.app.ui.map.inspect

import io.legado.app.core.host.astromark.AstromarkEvent
import io.legado.app.core.host.astromark.AstromarkHost
import io.legado.app.core.host.astromark.AstromarkStats
import io.legado.app.core.host.astromark.MarkMark
import io.legado.app.core.host.astromark.MarkStage
import io.legado.app.core.host.astromark.MarkState
import io.legado.app.core.host.astromark.StarSource

/**
 * 星等外观对照桥（纯 JVM，无容器 / Dispatcher / 时钟依赖）。
 *
 * 职责：把面板收集的星标清单翻译成 core [AstromarkHost] 事件；可见性判定、半径 / 透明度
 * 夹紧与区间拒收规则全部收口在 core，本桥不重复实现第二份。Host 为桥内部私有字段，构造缝
 * 可在测试替换；事件单向流进 [host.dispatch]，快照经只读访问器回读，面板不直接改 Host 内部表。
 *
 * 口径边界：本桥只服务「查看 / 对比」面板，不接壳层渲染管线；壳层既有 `SkyParams` /
 * `SkyStarSpritePainter` 公式保留未动。
 */
class MarkInspectBridge(
    private val host: AstromarkHost = AstromarkHost(),
) {

    /** 全量星标就绪：先拒收空 id / 星等越界条目，再逐条映射半径与透明度。 */
    fun dataReady(stars: List<StarSource>): MarkState =
        host.dispatch(AstromarkEvent.DataReady(stars))

    /** 星表缺失 / 无法装载：落 Failed，携带可读原因。 */
    fun dataMissing(reason: String): MarkState =
        host.dispatch(AstromarkEvent.DataMissing(reason))

    /** 复位：清空条目与处置标记，回 Empty；累计统计不清零。 */
    fun reset(): MarkState = host.dispatch(AstromarkEvent.Reset)

    /** 当前映射快照只读副本。 */
    fun state(): MarkState = host.state

    /** 当前宿主显式状态枚举。 */
    fun stage(): MarkStage = host.stage

    /** Empty / Failed 携带的可读原因；常规态为 null。 */
    fun reason(): String? = host.reason

    /** 最近一次事件处置标记。 */
    fun lastMark(): MarkMark = host.lastMark

    /** 当前累计统计只读快照。 */
    fun stats(): AstromarkStats = host.stats
}
