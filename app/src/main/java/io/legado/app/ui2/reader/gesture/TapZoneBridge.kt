package io.legado.app.ui2.reader.gesture

import io.legado.app.core.host.tapzone.TapConfig
import io.legado.app.core.host.tapzone.TapZoneEvent
import io.legado.app.core.host.tapzone.TapZoneHost
import io.legado.app.core.host.tapzone.TapZoneStats
import io.legado.app.core.host.tapzone.TapMark
import io.legado.app.core.host.tapzone.TapStage
import io.legado.app.core.host.tapzone.Zone

/**
 * 触控分区 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 口径适配（差异全部收口在本桥，core 与 app 可见行为均不改）：
 * - 分区模型：app 横向三带 Left / Center / Right，edgeRatio 夹在 0f..0.5f；core 九宫分区
 *   （左右列各上中下 + 中栏菜单），比例 (0,1) 校验左右和 / 上下和。桥把 app 单边边带
 *   比例映射为 core [TapConfig] 左右列比例；上下列比例取 core 默认 0.25。
 * - 校验键：非法配置由 core 回落 [TapConfig.Default] 并计 invalid；桥不另写第二套校验。
 * - 枚举翻译：core 九宫 [Zone] 映射回 app 三带 [TapZone]，中栏无论纵向落点一律归 Center。
 *
 * 持有方式：桥实例由手势意图裁决侧持有；Host 为桥内部私有字段。
 */
class TapZoneBridge(
    private val host: TapZoneHost = TapZoneHost(),
) {

    /** 下发分区配置；非法配置回落默认并计 invalid。 */
    fun setConfig(edgeRatio: Float) {
        val ratio = edgeRatio.coerceIn(0f, 0.5f)
        host.dispatch(
            TapZoneEvent.SetConfig(
                TapConfig(
                    leftRatio = ratio,
                    rightRatio = ratio,
                    topRatio = TapConfig.Default.topRatio,
                    bottomRatio = TapConfig.Default.bottomRatio,
                ),
            ),
        )
    }

    /** 一次点击；坐标 / 尺寸 / 时刻全部由入参携带。 */
    fun tap(x: Float, y: Float, w: Float, h: Float, atMs: Long) {
        host.dispatch(TapZoneEvent.Tap(x, y, w, h, atMs))
    }

    /** 外部显式双击：消费既有挂起点击，无挂起则计 rejected。 */
    fun doubleTap() {
        host.dispatch(TapZoneEvent.DoubleTap)
    }

    /** 挂起超时清理；超过 300ms 窗口消费既有挂起。 */
    fun expirePending(atMs: Long) {
        host.expirePending(atMs)
    }

    /** 复位到初始快照；累计统计不清零。 */
    fun reset() {
        host.dispatch(TapZoneEvent.Reset)
    }

    /** 最近一次判定分区（core 九宫原枚举）。 */
    fun lastZone(): Zone? = host.state.lastZone

    /** 最近判定映射回 app 三带；尚无点击为 null。 */
    fun appZone(): TapZone? = when (host.state.lastZone) {
        Zone.LEFT_TOP, Zone.LEFT_MID, Zone.LEFT_BOTTOM -> TapZone.Left
        Zone.CENTER -> TapZone.Center
        Zone.RIGHT_TOP, Zone.RIGHT_MID, Zone.RIGHT_BOTTOM -> TapZone.Right
        null -> null
    }

    /** 是否存在挂起待二次确认的点击。 */
    fun pending(): Boolean = host.pending

    /** 宿主四态。 */
    fun stage(): TapStage = host.stage

    /** 非法 / 拒收可读原因；常规为 null。 */
    fun reason(): String? = host.reason

    /** 最近一次处置标记。 */
    fun lastMark(): TapMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): TapZoneStats = host.stats
}
