package io.legado.app.core.host.errorclass

/** 错误五分类：网络 / 源规则 / 解析 / 文件 / 未知。 */
enum class FaultKind {
    /** 网络抖动、离线、服务端错误。 */
    NETWORK,

    /** 书源规则缺失、选择器或正则失效。 */
    SOURCE_RULE,

    /** 正文解码或结构解析失败。 */
    PARSE,

    /** 本地文件截断、缺失或权限不足。 */
    FILE,

    /** 错误码与消息关键词均未命中，兜底归类。 */
    UNKNOWN,
}

/** 置信档：错误码直录最高，消息关键词命中次之，全落空最低。 */
enum class Confidence {
    /** 错误码在登记映射表内直中。 */
    HIGH,

    /** 错误码未登记，按消息关键词归类。 */
    MEDIUM,

    /** 错误码与关键词均未命中。 */
    LOW,
}

/** 一条分类记录（只读，供历史观测与对账）。 */
data class ClassRecord(
    val code: String,
    val message: String,
    val kind: FaultKind,
    val confidence: Confidence,
    val matchedKey: String,
    val atMs: Long,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class ErrorclassHostState {
    /** 最近分类结果已被人工忽略（Dismiss），历史保留。 */
    Ready,

    /** 最近一条落到可继续观察的非未知类。 */
    Degraded,

    /** 尚未分类任何错误。 */
    Empty,

    /** 最近一条兜底到未知类。 */
    Failed,
}

/** 事件封闭集合：调度侧只翻译事件，归类规则收口在 Host。 */
sealed interface ErrorclassEvent {

    /** 分类一条错误；code 为错误码，message 为原始消息，时间由 nowMs 携带。 */
    data class Classify(
        val code: String,
        val message: String,
        val nowMs: Long,
    ) : ErrorclassEvent

    /** 人工忽略当前分类；不抹除历史，宿主回到 Ready。 */
    data object Dismiss : ErrorclassEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : ErrorclassEvent
}

/**
 * 不可变状态快照（外部只读）。
 *
 * 尚无分类记录时 latest 取一条空串占位记录，不做 null 兜底。
 */
data class ErrorclassState(
    val latest: ClassRecord,
    val history: List<ClassRecord>,
)
