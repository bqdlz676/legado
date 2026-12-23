package io.legado.app.core.host.dictionarypopup

/**
 * 词典弹窗状态机模型（阅读器长按查词弹窗）。
 *
 * 边界：本包只产出状态快照与事件封闭集合，纯 JVM 纯数据，不持有任何平台 / Compose /
 * UI 类型；视觉侧只消费当前相位与结果，迁移规则收口在 [DictionaryPopupHost]。
 * 三包互不 import，本包类型均在包内独立声明。
 */

/** 弹窗五相位：空闲 / 加载中 / 释义就绪 / 未查到 / 失败。 */
enum class PopupPhase {
    IDLE,
    LOADING,
    READY,
    NOT_FOUND,
    FAILED,
}

/**
 * 词典查询结果快照。
 *
 * @property word 命中词形；与当前查询词不一致的结果按 stale 丢弃。
 * @property phonetic 音标；无音标源时为 null。
 * @property definitions 释义列表；为空按未查到处理，不算失败。
 * @property source 释义来源标识（词典名 / 站点名）。
 */
data class DictResult(
    val word: String,
    val phonetic: String?,
    val definitions: List<String>,
    val source: String,
)

/**
 * 事件封闭集合：视觉侧只发动作，Host 只认这一集合，外部不得就地改状态。
 */
sealed interface DictionaryEvent {
    /** 查询某个词。 */
    data class Query(val word: String) : DictionaryEvent

    /** 数据源回送一条释义结果。 */
    data class Result(val res: DictResult) : DictionaryEvent

    /** 本次查询超时。 */
    data object Timeout : DictionaryEvent

    /** 失败后重试当前词。 */
    data object Retry : DictionaryEvent

    /** 收起弹窗；本地缓存保留不清。 */
    data object Dismiss : DictionaryEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 常规通过；[REJECTED] 空词被拒；[DEDUP] 同词加载中重复查询未重发；
 * [STALE] 结果词与当前查询词不符被丢弃；[CACHED] 命中本地缓存直接就绪；[INVALID] 落点非法。
 */
enum class DictMark {
    PLAIN,
    REJECTED,
    DEDUP,
    STALE,
    CACHED,
    INVALID,
}

/**
 * 宿主四态：必须显式落态。
 * [Ready] 常规；[Degraded] 曾有 stale 结果被丢弃；[Empty] 空闲无词；[Failed] 查询超时失败。
 */
enum class DictStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
