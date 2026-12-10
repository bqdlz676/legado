package io.legado.app.core.host.shardblank

// 模型层：空态分类枚举、严重度、入参与四态状态。
// 为什么分类优先级写死：六种坏输入可能互相重叠（如负拱高同时是零拱边界），
// 靠前先命中，避免同一输入被两个标签重复认领。

/** 空态类别：六种兜底输入加一种正常路径，枚举即标签，不另起字符串。 */
enum class BlankKind {
    /** 空尺寸：三尺寸全零，窑室未成形。 */
    EMPTY,

    /** 零拱高：长宽为正而拱高为零，拱顶退化成平顶。 */
    ZERO_ARCH,

    /** 负尺寸：任一项小于零，图纸方向错误。 */
    NEGATIVE,

    /** 全 NaN：三尺寸均非有限值，记录丢失。 */
    ALL_NAN,

    /** 极巨：任一尺寸越过工程上限，量级失真。 */
    HUGE,

    /** 极微：任一正数尺寸低于砌筑下限。 */
    TINY,

    /** 正常路径：尺寸齐全且在上下限之内。 */
    VALID
}

/** 兜底严重度：致命类必须退回补录，护栏类可保守出值，正常路径不拦截。 */
enum class BlankSeverity(val label: String) {
    /** 致命：负值或非有限，不能进几何计算。 */
    FATAL("致命"),

    /** 护栏：零拱、极巨、极微，可出保守零值并提示复核。 */
    GUARD("护栏"),

    /** 正常：尺寸在可用区间。 */
    OK("正常")
}

/** 入参：长 / 宽 / 拱高，原样接收，Host 分类时不做修改。 */
data class ShardBlankSpec(
    val length: Double,
    val width: Double,
    val arch: Double
)

/** 四态密封类：空态与失败路径也回传统计默认件，字段全非 null。 */
sealed class ShardBlankState {

    /** 就绪：正常路径，快照带几何派生量。 */
    data class Ready(val stats: ShardBlankStats) : ShardBlankState()

    /** 降级：可兜底但属坏输入（零拱/极巨/极微），快照取保守零值。 */
    data class Degraded(val stats: ShardBlankStats, val note: String) : ShardBlankState()

    /** 空态：三尺寸全零。 */
    object Empty : ShardBlankState()

    /** 失败：负尺寸或全 NaN，kind 对应类别，reason 写明命中项。 */
    data class Failed(val kind: BlankKind, val reason: String) : ShardBlankState()
}
