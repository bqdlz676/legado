package io.legado.app.core.host.importcheck

/** 单条校验结论：通过 / 带提示通过 / 不通过。 */
enum class ImportcheckVerdict {
    /** 扩展名、字节数、首字节全部合规。 */
    PASS,

    /** 可放行但带降级提示（如无扩展名但首字节像可读文本）。 */
    WARN,

    /** 不通过，附原因码与建议动作。 */
    FAIL,
}

/** 校验原因码封闭集合。 */
enum class ImportcheckReason {
    /** 合规通过。 */
    OK,

    /** 扩展名不在白名单内。 */
    EXT_UNKNOWN,

    /** 文件字节数为 0。 */
    EMPTY_FILE,

    /** 字节数超过容量上限。 */
    TOO_LARGE,

    /** 首字节像乱码 / 异常编码，疑似编码损坏。 */
    SUSPECT_ENCODING,

    /** 入参本身非法（负字节数、首字节越界）。 */
    INVALID_INPUT,
}

/** 一条校验结论（只读，供历史观测与对账）。 */
data class ImportcheckResult(
    val verdict: ImportcheckVerdict,
    val reason: ImportcheckReason,
    val reasonKey: String,
    val retryable: Boolean,
    val action: String,
    val fileName: String,
    val byteCount: Long,
    val firstByte: Int,
    val checkedAtMs: Long,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class ImportcheckHostState {
    /** 最近一次校验通过。 */
    Ready,

    /** 最近一次为提示通过，或曾失败但最近一次已放行。 */
    Degraded,

    /** 尚未做过任何校验。 */
    Empty,

    /** 最近一次为不可重试的不通过。 */
    Failed,
}

/** 事件封闭集合：调度侧只翻译事件，校验规则收口在 Host。 */
sealed interface ImportcheckEvent {

    /** 发起一次校验：文件名 / 字节数 / 首字节；时间由 nowMs 携带。 */
    data class Check(
        val fileName: String,
        val byteCount: Long,
        val firstByte: Int,
        val nowMs: Long,
    ) : ImportcheckEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : ImportcheckEvent
}

/**
 * 不可变状态快照（外部只读）。
 *
 * 尚未校验时 latest 取一条全零占位结果，不做 null 兜底。
 */
data class ImportcheckState(
    val latest: ImportcheckResult,
    val history: List<ImportcheckResult>,
)
