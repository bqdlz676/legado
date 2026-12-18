package io.legado.app.core.downloadstate

/**
 * 下载生命周期状态（DL-STATE-01，P0-D）。
 *
 * 口径对齐规格 §6.6：等待 → 下载中(进度/速率) → 暂停 → 校验 → 完成 / 失败 / 超时；
 * 校验失败自动回滚上一完整包，不损坏现有书籍与阅读进度。
 */
enum class DownloadPhase {
    /** 初始空态：任务尚未入队。 */
    IDLE,

    /** 已入队，等待调度器派发。 */
    QUEUED,

    /** 下载中：携带已完成字节与总字节。 */
    DOWNLOADING,

    /** 已暂停：进度保留，不丢失已下载分片。 */
    PAUSED,

    /** 校验中：比对摘要 / 字节数，尚未挂载。 */
    VERIFYING,

    /** 完成：包已校验并挂载。 */
    INSTALLED,

    /** 失败：携带三要素 [FailureNotice]。 */
    FAILED,

    /** 回滚中：校验失败后退回上一完整包。 */
    ROLLBACK,
}

/** 状态机内部事件；对外方法名与事件一一对应。 */
internal enum class DlEvent {
    ENQUEUE, START, PROGRESS, PAUSE, RESUME, VERIFY, VERIFY_OK, VERIFY_FAIL,
    FAIL, ROLLBACK_DONE, RETRY, RESET, KILL_SWITCH,
}

/**
 * 一次迁移的封闭结论：合法迁移落 [Accepted]；非法迁移落 [Rejected]，带诊断文案，
 * 不抛异常穿透（规格 §4.2：边界兜底不崩）。
 */
sealed interface TransitionOutcome {

    /** 合法迁移已生效。 */
    data class Accepted(val phase: DownloadPhase) : TransitionOutcome

    /**
     * 非法迁移被拒绝。
     *
     * @param phase 拒绝时所处状态
     * @param event 被拒事件名
     * @param diagnostic 可读诊断：当前态为何不收该事件
     * @param allowed 该态当前允许的事件名，供提示与回源
     */
    data class Rejected(
        val phase: DownloadPhase,
        val event: String,
        val diagnostic: String,
        val allowed: List<String>,
    ) : TransitionOutcome
}

/**
 * 统一下载状态机：单任务一份实例，纯 JVM 内核，零平台依赖。
 *
 * 判定口径：
 * - 迁移合法性只看内置迁移表；表外事件一律拒绝并给诊断，不改状态、不清进度。
 * - 暂停 / 恢复保留 [bytesDone]，恢复后从断点继续。
 * - kill switch（[onMalfunction]）：状态机异常时把活动任务退到暂停态，保留已下载文件，
 *   不继续下载、不删已有分片。
 *
 * @param taskId 任务标识，仅用于诊断文案回源；状态机本身不持久化。
 */
class DownloadStateMachine(private val taskId: String) {

    /** 当前生命周期态；对外只读。 */
    var phase: DownloadPhase = DownloadPhase.IDLE
        private set

    /** 已下载字节；暂停 / 失败 / 回滚都不清零。 */
    var bytesDone: Long = 0L
        private set

    /** 任务总字节；0 表示大小未知（首包尚未回报长度）。 */
    var totalBytes: Long = 0L
        private set

    /** 最近一次失败三要素；无失败为 null。 */
    var failure: FailureNotice? = null
        private set

    /** kill switch 保留口径：异常时已下载分片按字节留存，不参与删除。 */
    var protectedBytes: Long = 0L
        private set

    // 迁移表：源态 → (事件 → 目标态)。RESET / KILL_SWITCH 的收口在方法内单独处理。
    private val transitions: Map<DownloadPhase, Map<DlEvent, DownloadPhase>> = mapOf(
        DownloadPhase.IDLE to mapOf(DlEvent.ENQUEUE to DownloadPhase.QUEUED),
        DownloadPhase.QUEUED to mapOf(
            DlEvent.START to DownloadPhase.DOWNLOADING,
            DlEvent.PAUSE to DownloadPhase.PAUSED,
        ),
        DownloadPhase.DOWNLOADING to mapOf(
            DlEvent.PROGRESS to DownloadPhase.DOWNLOADING,
            DlEvent.PAUSE to DownloadPhase.PAUSED,
            DlEvent.VERIFY to DownloadPhase.VERIFYING,
            DlEvent.FAIL to DownloadPhase.FAILED,
        ),
        DownloadPhase.PAUSED to mapOf(
            DlEvent.RESUME to DownloadPhase.DOWNLOADING,
            DlEvent.FAIL to DownloadPhase.FAILED,
            DlEvent.RETRY to DownloadPhase.QUEUED,
        ),
        DownloadPhase.VERIFYING to mapOf(
            DlEvent.VERIFY_OK to DownloadPhase.INSTALLED,
            DlEvent.VERIFY_FAIL to DownloadPhase.ROLLBACK,
            DlEvent.FAIL to DownloadPhase.FAILED,
        ),
        DownloadPhase.INSTALLED to emptyMap(),
        DownloadPhase.FAILED to mapOf(DlEvent.RETRY to DownloadPhase.QUEUED),
        DownloadPhase.ROLLBACK to mapOf(
            DlEvent.ROLLBACK_DONE to DownloadPhase.IDLE,
            DlEvent.RETRY to DownloadPhase.QUEUED,
        ),
    )

    private fun allowedEvents(phase: DownloadPhase): List<DlEvent> =
        transitions[phase].orEmpty().keys + listOf(DlEvent.RESET, DlEvent.KILL_SWITCH)

    private fun reject(event: DlEvent): TransitionOutcome.Rejected {
        val allowed = allowedEvents(phase).map { it.name.lowercase() }
        return TransitionOutcome.Rejected(
            phase = phase,
            event = event.name.lowercase(),
            diagnostic = "任务 $taskId 当前处于 ${phase.label()}，不接受事件 ${event.name.lowercase()}",
            allowed = allowed,
        )
    }

    private fun apply(event: DlEvent, target: DownloadPhase): TransitionOutcome {
        phase = target
        return TransitionOutcome.Accepted(target)
    }

    /** 入队：IDLE → QUEUED。 */
    fun enqueue(): TransitionOutcome =
        transitions[phase]?.get(DlEvent.ENQUEUE)?.let { apply(DlEvent.ENQUEUE, it) } ?: reject(DlEvent.ENQUEUE)

    /** 开始下载：QUEUED → DOWNLOADING。 */
    fun start(): TransitionOutcome =
        transitions[phase]?.get(DlEvent.START)?.let { apply(DlEvent.START, it) } ?: reject(DlEvent.START)

    /**
     * 进度回报：DOWNLOADING → DOWNLOADING，只更新进度不清状态。
     *
     * @param done 已完成字节，负数按 0 收口
     * @param total 总字节，0 表示未知；小于 done 时按 done 收口
     */
    fun progress(done: Long, total: Long): TransitionOutcome {
        if (phase != DownloadPhase.DOWNLOADING) return reject(DlEvent.PROGRESS)
        bytesDone = done.coerceAtLeast(0L)
        totalBytes = total.coerceAtLeast(bytesDone)
        return TransitionOutcome.Accepted(phase)
    }

    /** 暂停：DOWNLOADING / QUEUED → PAUSED，进度保留。 */
    fun pause(): TransitionOutcome =
        transitions[phase]?.get(DlEvent.PAUSE)?.let { apply(DlEvent.PAUSE, it) } ?: reject(DlEvent.PAUSE)

    /** 恢复：PAUSED → DOWNLOADING，从 [bytesDone] 断点继续。 */
    fun resume(): TransitionOutcome =
        transitions[phase]?.get(DlEvent.RESUME)?.let { apply(DlEvent.RESUME, it) } ?: reject(DlEvent.RESUME)

    /** 进入校验：DOWNLOADING → VERIFYING。 */
    fun verify(): TransitionOutcome =
        transitions[phase]?.get(DlEvent.VERIFY)?.let { apply(DlEvent.VERIFY, it) } ?: reject(DlEvent.VERIFY)

    /** 校验通过：VERIFYING → INSTALLED。 */
    fun verifyOk(): TransitionOutcome =
        transitions[phase]?.get(DlEvent.VERIFY_OK)?.let { apply(DlEvent.VERIFY_OK, it) } ?: reject(DlEvent.VERIFY_OK)

    /** 校验失败：VERIFYING → ROLLBACK，回滚上一完整包。 */
    fun verifyFail(notice: FailureNotice): TransitionOutcome {
        if (phase != DownloadPhase.VERIFYING) return reject(DlEvent.VERIFY_FAIL)
        failure = notice
        return apply(DlEvent.VERIFY_FAIL, DownloadPhase.ROLLBACK)
    }

    /** 失败：活动态 → FAILED，挂三要素通知。 */
    fun fail(notice: FailureNotice): TransitionOutcome {
        if (transitions[phase]?.get(DlEvent.FAIL) == null) return reject(DlEvent.FAIL)
        failure = notice
        return apply(DlEvent.FAIL, DownloadPhase.FAILED)
    }

    /** 回滚完成：ROLLBACK → IDLE，上一完整包已恢复。 */
    fun rollbackDone(): TransitionOutcome =
        transitions[phase]?.get(DlEvent.ROLLBACK_DONE)?.let { apply(DlEvent.ROLLBACK_DONE, it) }
            ?: reject(DlEvent.ROLLBACK_DONE)

    /** 重试：FAILED / PAUSED / ROLLBACK → QUEUED，重新排队。 */
    fun retry(): TransitionOutcome =
        transitions[phase]?.get(DlEvent.RETRY)?.let { apply(DlEvent.RETRY, it) } ?: reject(DlEvent.RETRY)

    /** 复位：任意态 → IDLE，清空进度与失败记录。 */
    fun reset(): TransitionOutcome {
        phase = DownloadPhase.IDLE
        bytesDone = 0L
        totalBytes = 0L
        failure = null
        protectedBytes = 0L
        return TransitionOutcome.Accepted(phase)
    }

    /**
     * kill switch：状态机异常暂停所有下载并保留已下载文件。
     *
     * 活动态（QUEUED / DOWNLOADING / VERIFYING）退到 PAUSED；已完成态保持 INSTALLED；
     * 已下载字节按 [protectedBytes] 留存口径，供清理层识别为保护项。
     */
    fun onMalfunction(notice: FailureNotice): TransitionOutcome {
        failure = notice
        protectedBytes = bytesDone
        when (phase) {
            DownloadPhase.QUEUED, DownloadPhase.DOWNLOADING, DownloadPhase.VERIFYING ->
                phase = DownloadPhase.PAUSED
            DownloadPhase.INSTALLED, DownloadPhase.FAILED, DownloadPhase.ROLLBACK,
            DownloadPhase.PAUSED, DownloadPhase.IDLE -> Unit
        }
        return TransitionOutcome.Accepted(phase)
    }

    private fun DownloadPhase.label(): String = when (this) {
        DownloadPhase.IDLE -> "空闲"
        DownloadPhase.QUEUED -> "排队中"
        DownloadPhase.DOWNLOADING -> "下载中"
        DownloadPhase.PAUSED -> "已暂停"
        DownloadPhase.VERIFYING -> "校验中"
        DownloadPhase.INSTALLED -> "已完成"
        DownloadPhase.FAILED -> "失败"
        DownloadPhase.ROLLBACK -> "回滚中"
    }
}
