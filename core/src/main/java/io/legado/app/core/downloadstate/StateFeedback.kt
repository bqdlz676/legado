package io.legado.app.core.downloadstate

/**
 * 反馈状态类别（FEED-STATE-01，P0-D）。
 *
 * 下载 / 缓存 / 清理 / 同步 / 自动播放五类共用同一套状态描述，不再各写一套文案格式。
 */
enum class FeedbackKind {
    /** 下载任务。 */
    DOWNLOAD,

    /** 缓存条目。 */
    CACHE,

    /** 缓存清理流程。 */
    CLEAN,

    /** 内容 / 设置同步。 */
    SYNC,

    /** 自动播放 / 续播。 */
    AUTOPLAY,
}

/**
 * 统一状态描述（FEED-STATE-01）。
 *
 * @param kind 反馈类别
 * @param phase 可读阶段标签（如「下载中」「已暂停」「校验中」）
 * @param message 状态文案；失败态为三要素成文
 * @param canRetry 是否可重试；未知态恒为 true
 * @param placeholder 占位文案；未知态必须给内置占位，不留空白屏
 * @param notice 失败三要素；非失败态为 null
 */
data class FeedbackSnapshot(
    val kind: FeedbackKind,
    val phase: String,
    val message: String,
    val canRetry: Boolean,
    val placeholder: String,
    val notice: FailureNotice?,
)

/**
 * 单一状态与反馈层：五类状态走同一接口，失败文案三要素齐全，kill switch 状态未知
 * 显示占位与重试（规格 §6.0 FEED-STATE-01）。
 */
object StateFeedback {

    /** 内置占位：任何未知 / 缺数据态都先给这句，禁止空屏。 */
    const val DEFAULT_PLACEHOLDER: String = "内容暂未就绪"

    /**
     * 直接构造一份状态描述。
     *
     * @param placeholder 为空时回落到 [DEFAULT_PLACEHOLDER]
     */
    fun describe(
        kind: FeedbackKind,
        phase: String,
        message: String,
        canRetry: Boolean,
        placeholder: String = DEFAULT_PLACEHOLDER,
        notice: FailureNotice? = null,
    ): FeedbackSnapshot = FeedbackSnapshot(
        kind = kind,
        phase = phase,
        message = message,
        canRetry = canRetry,
        placeholder = placeholder.ifBlank { DEFAULT_PLACEHOLDER },
        notice = notice,
    )

    /**
     * 失败态描述：三要素成文，允许重试。
     *
     * @param phase 阶段标签（如「下载失败」「清理失败」）
     */
    fun fromNotice(kind: FeedbackKind, phase: String, notice: FailureNotice): FeedbackSnapshot =
        describe(
            kind = kind,
            phase = phase,
            message = notice.message(),
            canRetry = true,
            notice = notice,
        )

    /**
     * kill switch 未知态：状态读不出来时给内置占位 + 可重试，不空白、不假装成功。
     *
     * @param phase 未知阶段标签；缺省「未知」
     */
    fun unknown(kind: FeedbackKind, phase: String = "未知"): FeedbackSnapshot {
        val notice = FailureNotice.unknown()
        return describe(
            kind = kind,
            phase = phase,
            message = notice.message(),
            canRetry = true,
            notice = notice,
        )
    }

    /**
     * 从下载状态机快照出一份反馈描述。
     *
     * 失败 / 回滚态可重试；已完成 / 空闲不可重试；其余活动态按进行中展示。
     */
    fun fromMachine(kind: FeedbackKind, machine: DownloadStateMachine): FeedbackSnapshot {
        val phaseLabel = when (machine.phase) {
            DownloadPhase.IDLE -> "空闲"
            DownloadPhase.QUEUED -> "排队中"
            DownloadPhase.DOWNLOADING -> "下载中"
            DownloadPhase.PAUSED -> "已暂停"
            DownloadPhase.VERIFYING -> "校验中"
            DownloadPhase.INSTALLED -> "已完成"
            DownloadPhase.FAILED -> "下载失败"
            DownloadPhase.ROLLBACK -> "回滚中"
        }
        val notice = machine.failure
        if (notice != null) return fromNotice(kind, phaseLabel, notice)

        val progress = if (machine.totalBytes > 0L) {
            "，进度 ${machine.bytesDone}/${machine.totalBytes}"
        } else {
            ""
        }
        val canRetry = machine.phase == DownloadPhase.FAILED || machine.phase == DownloadPhase.ROLLBACK
        return describe(
            kind = kind,
            phase = phaseLabel,
            message = "$phaseLabel$progress",
            canRetry = canRetry,
        )
    }
}
