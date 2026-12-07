package io.legado.app.core.host.omenchain

/**
 * 征应链状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 环节、链节与状态枚举，不引用其他 host 包（siblingFree）。
 *
 * 口径：把异象环节与后文征应环节按出现顺序成对连成链；前有异象后无征应、或前无异象
 * 后有征应，均落 Degraded，并在链节上指明缺的是哪一段。时间一律 nowMs: Long 入参。
 */

/**
 * 待串联的一个环节。
 *
 * @property text 环节原文。
 * @property role 环节角色：[ROLE_OMEN] 异象 / [ROLE_RESPONSE] 征应。
 */
data class ChainSegment(
    val text: String,
    val role: String,
)

/**
 * 链上的一对环节。
 *
 * @property omenText 异象原文；缺异象时为空串。
 * @property responseText 征应原文；缺征应时为空串。
 * @property omenIndex 异象环节在原始序列中的下标；缺异象记 -1。
 * @property responseIndex 征应环节在原始序列中的下标；缺征应记 -1。
 * @property missing 缺段标记：空串为完整；[MISS_RESPONSE] 缺征应；[MISS_OMEN] 缺异象。
 */
data class ChainLink(
    val omenText: String,
    val responseText: String,
    val omenIndex: Int,
    val responseIndex: Int,
    val missing: String,
)

/**
 * 征应链快照（不可变，外部只读）。
 *
 * @property links 串联后的链节，保持原始出现顺序。
 * @property linkCount 链节总数。
 * @property completeCount 两段齐全的链节数。
 * @property builtAt 本次成链时间戳（nowMs 入参原样留存）。
 */
data class ChainState(
    val links: List<ChainLink>,
    val linkCount: Int,
    val completeCount: Int,
    val builtAt: Long,
)

/** 事件封闭集合：串联侧发动作，迁移规则收口在 [OmenchainHost]。 */
sealed interface OmenchainEvent {

    /** 环节序列就绪，携带本次成链时间戳。 */
    data class ChainReady(val segments: List<ChainSegment>, val nowMs: Long) : OmenchainEvent

    /** 源序列缺失 / 无法装载，落 Failed。 */
    data class ChainMissing(val reason: String) : OmenchainEvent

    /** 复位：清空链节与统计，回 Empty。 */
    data object Reset : OmenchainEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 源缺失；[DEGRADED] 有缺段链节。 */
enum class ChainMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/**
 * 宿主四态：[Ready] 链节齐全；[Degraded] 存在缺段链节；[Empty] 零有效环节；
 * [Failed] 源缺失，携带可读原因。
 */
enum class ChainStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
