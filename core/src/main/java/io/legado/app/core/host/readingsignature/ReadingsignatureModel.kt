package io.legado.app.core.host.readingsignature

/**
 * 跨章连续阅读的页序签名模型：判定翻页方向、是否跨章、是否回到缓存页。纯 JVM，不引用其他 host 包。
 */

/** 一个被访问页的签名定位；[chapterIndex] / [pageOffset] 必须 >= 0，[seq] 访问序号单调递增。 */
data class PageMark(
    val chapterIndex: Int,
    val pageOffset: Int,
    val seq: Int,
)

/** 翻页方向：[Forward] 向后；[Backward] 向前；[None] 同位；[Unknown] 尚无对照页。 */
enum class FlipDirection {
    None,
    Forward,
    Backward,
    Unknown,
}

/** 签名快照（不可变，外部只读）。 */
data class SignatureState(
    val current: PageMark?,
    val history: List<PageMark>,
    val direction: FlipDirection,
    val crossChapter: Boolean,
    val cachedHit: Boolean,
)

/** 事件封闭集合：翻页侧发动作，收口规则在 [ReadingsignatureHost]。 */
sealed interface SignatureEvent {

    /** 进入一页；[nowMs] 为调用方给定时刻戳，本包不读系统钟。 */
    data class EnterPage(
        val chapterIndex: Int,
        val pageOffset: Int,
        val nowMs: Long,
    ) : SignatureEvent

    /** 回到缓存页；签名必须已在历史中，否则记 INVALID。 */
    data class ReplayCached(
        val chapterIndex: Int,
        val pageOffset: Int,
        val nowMs: Long,
    ) : SignatureEvent

    /** 签名数据缺失，落 Failed。 */
    data class SignatureMissing(val reason: String) : SignatureEvent

    /** 复位：清空当前页与历史。 */
    data object Reset : SignatureEvent
}

/** 收口标记：[PLAIN] 常规；[INVALID] 下标越界或缓存未命中；[DEGRADED] 本包无降级支路。 */
enum class SignatureMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/** 宿主四态：[Ready] 已有访问页；[Degraded] 本包无降级支路；[Empty] 尚无访问页；[Failed] 数据缺失。 */
sealed interface ReadingsignatureStage {
    data object Ready : ReadingsignatureStage
    data object Degraded : ReadingsignatureStage
    data object Empty : ReadingsignatureStage
    data object Failed : ReadingsignatureStage
}
