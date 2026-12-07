package io.legado.app.core.host.pondcourtblank

/**
 * 空态兜底模型：空园景、零水面、负廊长、全 NaN、极巨、极微六种输入各给确定对象。
 * 口径：判定只分类不抛错；recovered 字段是兜底归一后的安全场景，字段永不为 null。
 */

/** 类别码：0 正常；1 空园景；2 零水面；3 负廊长；4 全 NaN；5 极巨；6 极微。 */
object BlankCode {
    const val OK = 0
    const val EMPTY = 1
    const val ZERO_WATER = 2
    const val NEG_CORRIDOR = 3
    const val ALL_NAN = 4
    const val HUGE = 5
    const val TINY = 6
}

/** 原始场景：stones 叠石数；water 水面；corridorLength 廊长；depth 景深；stayMinutes 游时。 */
data class BlankScene(
    val stones: Int,
    val water: Double,
    val corridorLength: Double,
    val depth: Double,
    val stayMinutes: Double
)

/**
 * 兜底判定结果。
 * code 取 BlankCode；label 中文类别；recovered 归一后的安全场景；
 * note 写明命中缘由；isDefective 表示是否为需要修复的异常态。
 */
data class BlankVerdict(
    val code: Int,
    val label: String,
    val recovered: BlankScene,
    val note: String,
    val isDefective: Boolean
)

/** 回收策略：不同异常字段按不同方式归一，审计层据此说明每处改动。 */
enum class RecoveryPolicy(val label: String) {
    KEEP("保留原值"),
    ZERO_OUT("归零"),
    CAP("封顶"),
    NORMALIZE_TINY("极微归零")
}

/** 单字段审计行：记录字段名、原值、回收值与所用策略，供批量兜底后逐项核对。 */
data class FieldAudit(
    val field: String,
    val raw: String,
    val recovered: String,
    val policy: RecoveryPolicy
)

/** 类别描述：码、中文名、是否缺陷、一句话口径，集中一处避免文案散落。 */
data class CategoryDescriptor(
    val code: Int,
    val label: String,
    val defective: Boolean,
    val summary: String
)

/** 兜底阈值：极巨与极微的分界集中在此，便于按口径调整。 */
object BlankConstants {
    /** 浮点极巨阈值：达到或超过即按极巨封顶。 */
    const val HUGE_DOUBLE = 1.0e12

    /** 叠石数极巨阈值：整数口径单独设限。 */
    const val HUGE_STONES = 1_000_000_000

    /** 极微阈值：大于 0 且小于此值即按不可感知归一到 0。 */
    const val TINY_DOUBLE = 1.0e-9

    /** 归一后的零值：负、NaN、极微统一回落到它。 */
    const val SAFE_ZERO = 0.0

    /** 受兜底审计的浮点字段名，顺序与 Scene 字段一致。 */
    val DOUBLE_FIELDS = listOf("water", "corridorLength", "depth", "stayMinutes")
}
