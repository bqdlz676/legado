package io.legado.app.ui.config.preview

import io.legado.app.core.host.sourcehealth.HealthEvent
import io.legado.app.core.host.sourcehealth.HealthHostState
import io.legado.app.core.host.sourcehealth.HealthRecord
import io.legado.app.core.host.sourcehealth.RankedHealth
import io.legado.app.core.host.sourcehealth.SourcehealthHost
import io.legado.app.core.host.sourcehealth.SourcehealthStats

/**
 * 书源校验 / 评分规则面板桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 只把预览面板录入的成功 / 失败次数与参考时刻翻译成 core `sourcehealth` 事件；
 *    成功率基数、新鲜度扣减、0..100 钳分与五级映射全部留在 [SourcehealthHost]，本桥不复制。
 *  - [View.appNote] 留存 app 既有健康口径说明，并排展示；本面板不改既有书源检查链路。
 *
 * 持有方式：Host 为桥内部私有字段，构造缝可在测试替换；事件单向流进 [host.accept]，
 * 快照经只读访问器回读，面板不直接改 Host 内部表。
 */
class SourceHealthScorePreviewBridge(
    private val host: SourcehealthHost = SourcehealthHost(),
) {

    /**
     * 一帧健康度评分对照视图（app 上屏模型，纯数据）。
     *
     * @param state core 显式四态；null = 尚未投递过数据（面板初始空态）。
     * @param ordered 按分数降序、等值标识码点升序的名次条目。
     * @param invalid 标识空白或次数为负的非法条目数。
     * @param reason Failed 态人读原因；常规态为 null。
     * @param stats Host 累计统计只读快照。
     * @param appNote app 既有健康口径说明（对照侧，不改既有链路）。
     */
    data class View(
        val state: HealthHostState?,
        val ordered: List<RankedHealth>,
        val invalid: Int,
        val reason: String?,
        val stats: SourcehealthStats,
        val appNote: String,
    )

    private var lastState: HealthHostState? = null

    /** 录入一批记录并按参考时刻 [nowMs] 重算；空列表落 Empty 态。 */
    fun submit(records: List<HealthRecord>, nowMs: Long): View {
        lastState = host.accept(HealthEvent.DataReady(records, nowMs)).state
        return snapshot()
    }

    /** 数据缺失：进入 Failed 终端态；后续非复位事件被 core 驳回不动。 */
    fun dataMissing(reason: String): View {
        lastState = host.accept(HealthEvent.DataMissing(reason)).state
        return snapshot()
    }

    /** 复位：记录清空，回 Empty 态。 */
    fun reset(): View {
        lastState = host.accept(HealthEvent.Reset).state
        return snapshot()
    }

    /** 当前对照视图只读快照。 */
    fun snapshot(): View {
        val ordered = when (val s = lastState) {
            is HealthHostState.Ready -> s.ordered
            is HealthHostState.Degraded -> s.ordered
            is HealthHostState.Empty -> s.ordered
            is HealthHostState.Failed, null -> emptyList()
        }
        val invalid = when (val s = lastState) {
            is HealthHostState.Ready -> s.invalid
            is HealthHostState.Degraded -> s.invalid
            is HealthHostState.Empty -> s.invalid
            is HealthHostState.Failed, null -> 0
        }
        val reason = when (val s = lastState) {
            is HealthHostState.Failed -> s.reason
            else -> null
        }
        return View(
            state = lastState,
            ordered = ordered,
            invalid = invalid,
            reason = reason,
            stats = host.stats(),
            appNote = APP_NOTE,
        )
    }

    private companion object {
        const val APP_NOTE = "app 既有口径：正常 / 异常 / 未测三计数汇总，全零占比归 0、负计数按 0 兜；" +
            "core 口径：成功率基数 = 成功 /（成功 + 失败）×100（零记录中性 50），再按最近失败时刻做" +
            "新鲜度扣减（越近扣越多，10 小时以上归零），钳到 0..100 后映射五级：优≥85 / 良≥70 / " +
            "中≥50 / 弱≥30 / 失效<30。"
    }
}
