package io.legado.app.core.host.prefetchbudget

/**
 * 预取预算分配模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的档位、策略、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：按扣掉预留后的可用内存分档，决定预取章数上限与压缩策略；档位边界为
 * 整数 KB，全部用整数比较，不读系统钟、不查真实内存。
 */

/** 内存余量档位：充裕 / 正常 / 紧张 / 告急。 */
enum class MemTier {
    Abundant,
    Normal,
    Tight,
    Critical,
}

/** 压缩策略枚举：不压缩 / 轻压缩 / 强压缩。 */
enum class CompressPolicy {
    None,
    Light,
    Aggressive,
}

/**
 * 分配只读快照。
 *
 * @property freeKb 扣掉预留后的可用内存（KB）。
 * @property tier 命中的内存档位。
 * @property chapterCap 当前档位允许预取的章数上限。
 * @property policy 当前档位采用的压缩策略。
 * @property nowMs 注入的当前时间戳；不读系统钟。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class AllocateState(
    val freeKb: Int,
    val tier: MemTier,
    val chapterCap: Int,
    val policy: CompressPolicy,
    val nowMs: Long,
    val reason: String,
)

/** 处置标记：PLAIN 直出；TIERED 落入紧张 / 告急档；INVALID 输入非法。 */
enum class AllocateMark {
    PLAIN,
    TIERED,
    INVALID,
}

/** 预算分配状态机输入事件封闭集合。 */
sealed interface AllocateEvent {

    /** 按总可用内存与预留内存分配预算；nowMs 为注入时间戳。 */
    data class Allocate(val freeMemKb: Int, val reservedKb: Int, val nowMs: Long) : AllocateEvent

    /** 复位：回到无分配初始态；累计统计不清零。 */
    data object Reset : AllocateEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class AllocateStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 告急档上界：可用内存低于此值只留 0 章预取。 */
const val CRITICAL_KB: Int = 256

/** 紧张档上界：可用内存低于此值只允许 1 章预取。 */
const val TIGHT_KB: Int = 1024

/** 正常档上界：可用内存低于此值允许 3 章预取；达到及以上为充裕档。 */
const val NORMAL_KB: Int = 3072
