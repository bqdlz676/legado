package io.legado.app.core.host.skeltonblank

/**
 * 跳过骨架的判定理由枚举。
 *
 * FastLoad 极速加载；CacheHit 缓存命中；Offline 离线读本地；Borderline 临界带；
 * None 正常展示骨架。
 */
enum class SkipReason {

    FastLoad,
    CacheHit,
    Offline,
    Borderline,
    None,
}

/**
 * 跳过判定只读快照：是否跳过骨架、理由码、文案键、本次耗时、回执时刻。
 *
 * @param skip true 表示本次不渲染骨架，直接给内容
 * @param reasonCode 理由码（fast_load / cache_hit / offline / borderline / show_skeleton）
 * @param copyKey 引导文案键；无需文案时为空串
 * @param durationMs 本次数据就绪耗时（毫秒）；入参原样留痕
 * @param nowMs 回执时刻入参；本包不读系统钟，只原样留痕
 */
data class BlankSkipState(
    val skip: Boolean,
    val reasonCode: String,
    val copyKey: String,
    val durationMs: Long,
    val nowMs: Long,
)

/**
 * 跳过骨架判定状态机输入事件封闭集合。
 *
 * 视觉层只把就绪耗时、缓存与离线标记翻译成这些事件；跳过口径全部收口在
 * [SkeltonblankHost]，渲染层不得自行决定撤不撤骨架。
 */
sealed interface BlankSkipEvent {

    /** 综合耗时、缓存命中、离线标记给出跳过判定。 */
    data class Evaluate(
        val durationMs: Long,
        val cacheHit: Boolean,
        val offline: Boolean,
        val nowMs: Long,
    ) : BlankSkipEvent

    /** 复位：回到空闲态；累计统计不清零。 */
    data object Reset : BlankSkipEvent
}
