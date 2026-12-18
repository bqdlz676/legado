package io.legado.app.core.datamigrate

import io.legado.app.core.datamigrate.model.SourceEntry
import io.legado.app.core.datamigrate.model.SourceSnapshot

/**
 * 回滚结果：源数据完好则回滚已迁目标并保留源；源数据与启动前快照不一致则中止回滚，
 * 绝不覆盖源数据（DL-MIGRATE-01 kill switch：迁移失败回滚并保留源）。
 */
sealed interface RollbackOutcome {

    /** 回滚完成：已迁目标已清空，源数据经指纹比对完好。 */
    data class RolledBack(val sourceIntact: Boolean) : RollbackOutcome

    /** 源数据校验不一致：回滚已中止，避免把损坏源覆盖；给出三要素失败口径。 */
    data class SourceCorrupt(val failure: FailureInfo) : RollbackOutcome
}

/**
 * 迁移断点：进程被杀 / 中断后可据 [migratedBytes] 从已迁字节续传，状态一并保留。
 */
data class Checkpoint(
    val migratedBytes: Long,
    val state: MigrationState,
)

/**
 * 迁移状态机内核（纯 JVM：不碰 IO / 系统时钟 / 线程 / Android 框架）。
 *
 * 职责：
 * - 进度：已迁字节 / 总字节；总字节为 0 时进度分数安全返回 0；
 * - 速率：[SpeedWindow] 滑动窗口计算 B/s；
 * - 暂停 / 恢复：保留断点偏移，恢复后从已迁字节续上；
 * - 失败 / 回滚：失败不破坏源；回滚清空已迁目标并按快照指纹核对源数据完整；
 * - 重试：从断点续，不从头重迁。
 *
 * 时间戳一律由调用方以毫秒入参；本件不读系统时钟。非法状态转移抛 [IllegalStateException]，
 * 由编排层按状态文案兜底，内核不在状态内塞静默降级。
 */
class MigrationStateMachine(
    totalBytes: Long,
    private val snapshot: SourceSnapshot,
) {

    private val totalBytes: Long = totalBytes.coerceAtLeast(0L)

    var state: MigrationState = MigrationState.IDLE
        private set

    var migratedBytes: Long = 0L
        private set

    private val speed = SpeedWindow()
    private var degraded: List<UnmigratedResource> = emptyList()
    var failure: FailureInfo? = null
        private set

    /**
     * 可从断点恢复的状态：仅准备中 / 迁移中 / 已暂停 / 降级中这类可续传阶段。
     * 终态（COMPLETED / FAILED / ROLLED_BACK）不参与断点恢复——失败口径、已清目标等
     * 侧信道信息不随 [Checkpoint] 持久化，且污染记录可能伪造终态；IDLE 为新件基底。
     * 非法 / 污染记录回落 IDLE，已迁字节保留不丢。
     */
    private val restorableStates: Set<MigrationState> = setOf(
        MigrationState.PREPARING,
        MigrationState.RUNNING,
        MigrationState.PAUSED,
        MigrationState.DEGRADED,
    )

    /** 进度分数：已迁 / 总字节；总字节为 0 时安全返回 0.0，不除零。 */
    val progressFraction: Double
        get() = if (totalBytes <= 0L) 0.0 else
            (migratedBytes.toDouble() / totalBytes).coerceIn(0.0, 1.0)

    /** 当前降级范围说明；未迁资源为空时为空降级。 */
    val degradeScope: DegradeScope
        get() = degradeScopeOf(degraded)

    /** 启动迁移；仅允许从 IDLE / PREPARING 进入 RUNNING。 */
    fun start() {
        requireState(MigrationState.IDLE, MigrationState.PREPARING)
        state = MigrationState.RUNNING
    }

    /** 暂停：保留已迁字节作为断点，恢复后从此续上。 */
    fun pause() {
        requireState(MigrationState.RUNNING, MigrationState.DEGRADED)
        state = MigrationState.PAUSED
    }

    /** 恢复：从断点续传；此前有未迁资源则回到 DEGRADED，否则回到 RUNNING。 */
    fun resume() {
        requireState(MigrationState.PAUSED)
        state = if (degraded.isEmpty()) MigrationState.RUNNING else MigrationState.DEGRADED
    }

    /**
     * 记录一段已迁字节；仅 RUNNING / DEGRADED 累计。
     * @param deltaBytes 自上次记录以来新增字节；负按 0 兜底。
     * @param nowMs 采样时间戳（毫秒）。
     */
    fun recordProgress(deltaBytes: Long, nowMs: Long) {
        requireState(MigrationState.RUNNING, MigrationState.DEGRADED)
        val delta = deltaBytes.coerceAtLeast(0L)
        migratedBytes = (migratedBytes + delta).coerceAtMost(totalBytes)
        speed.record(delta, nowMs)
    }

    /** 标记部分资源未迁：记录降级清单并进入 DEGRADED；其余资源继续迁移。 */
    fun markDegraded(resources: List<UnmigratedResource>) {
        requireState(MigrationState.RUNNING, MigrationState.DEGRADED)
        degraded = resources.toList()
        state = MigrationState.DEGRADED
    }

    /** 全部迁完：仅当已迁字节达到总字节才允许进入 COMPLETED。 */
    fun complete() {
        requireState(MigrationState.RUNNING, MigrationState.DEGRADED)
        check(migratedBytes >= totalBytes) { "已迁字节未达总字节，不能完成迁移" }
        state = MigrationState.COMPLETED
    }

    /** 迁移失败：记下三要素失败口径，目标已迁内容与源数据均不改动。 */
    fun fail(info: FailureInfo) {
        requireState(MigrationState.RUNNING, MigrationState.DEGRADED, MigrationState.PAUSED)
        failure = info
        state = MigrationState.FAILED
    }

    /**
     * 回滚：核对重读到的当前源数据与启动前快照一致；一致则清空已迁目标进入 ROLLED_BACK。
     * 源数据不一致则中止回滚、保持 FAILED，绝不覆盖源数据。
     */
    fun rollback(currentSource: List<SourceEntry>): RollbackOutcome {
        requireState(MigrationState.FAILED)
        val sourceIntact = snapshot.verify(currentSource)
        if (!sourceIntact) {
            failure = FailureInfo(
                reason = "源数据校验与启动前快照不一致，回滚已中止以避免覆盖源数据",
                action = "请重新备份本机数据后重试迁移",
                alternative = "可先阅读本机存量内容",
            )
            return RollbackOutcome.SourceCorrupt(failure!!)
        }
        state = MigrationState.ROLLED_BACK
        return RollbackOutcome.RolledBack(sourceIntact = true)
    }

    /** 重试：从断点续传，不从头重迁；清掉失败口径，保留已迁字节。 */
    fun retry() {
        requireState(MigrationState.FAILED, MigrationState.ROLLED_BACK)
        failure = null
        state = MigrationState.RUNNING
    }

    /** 当前速率 B/s；无可算样本返回 0.0。 */
    fun speedBps(nowMs: Long): Double = speed.speedBps(nowMs)

    /** 取断点：中断后可据此重建状态机并从已迁字节续传。 */
    fun checkpoint(): Checkpoint = Checkpoint(migratedBytes = migratedBytes, state = state)

    /**
     * 按断点重建：恢复已迁字节；状态须落在 [restorableStates] 白名单内，
     * 非法 / 污染记录回落 IDLE，已迁字节保留不丢，续传不从零开始。
     */
    fun restore(checkpoint: Checkpoint) {
        migratedBytes = checkpoint.migratedBytes.coerceAtLeast(0L).coerceAtMost(totalBytes)
        state = if (checkpoint.state in restorableStates) checkpoint.state else MigrationState.IDLE
    }

    private fun requireState(vararg allowed: MigrationState) {
        check(state in allowed) {
            "非法状态转移：当前 $state，允许 ${allowed.joinToString { it.name }}"
        }
    }
}
