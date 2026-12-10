package io.legado.app.core.host.arrowfletchblank

/**
 * 脏输入兜底的数据契约（blank 包）。
 * 口径：空弓臂、零弦长、负反曲、全 NaN、极巨、极微六种输入，各返回确定对象；
 * 字段不允许 null，流程不允许崩溃。
 */

/**
 * 六种脏输入类别。类别互斥，路由优先级在 [BlankHost] 写死。
 */
enum class BlankKind(val label: String) {
    /** 空弓臂：弓臂长记 0 或缺失占位 */
    EMPTY_LIMB("空弓臂"),

    /** 零弦长：弦长记 0，未上弦 */
    ZERO_STRING("零弦长"),

    /** 负反曲：反曲量为负，装配方向失真 */
    NEGATIVE_REFLEX("负反曲"),

    /** 全 NaN：入参含非数值，四则运算不可用 */
    ALL_NAN("全NaN"),

    /** 极巨：数值超过器物量级上限，含正负无穷 */
    HUGE_VALUE("极巨"),

    /** 极微：数值大于 0 但低于可测量下限 */
    TINY_VALUE("极微")
}

/**
 * 兜底处置状态。
 */
enum class BlankStatus {
    /** 直接采用安全默认值，原数值不可用 */
    SAFE_DEFAULT,

    /** 原值可夹回合法区间，按夹回值参与估算 */
    CLAMPED,

    /** 器物要件缺失，只出注记不出数值估算 */
    REJECTED
}

/**
 * 原始脏输入。字段允许 NaN、无穷、0、负值；本层负责辨认并兜底。
 */
data class BlankRaw(
    val limbLengthCm: Double,
    val reflexCm: Double,
    val stringLengthCm: Double
)

/**
 * 兜底输出。任何分支都返回完整对象；数值不可用时回退 0.0 或安全默认，note 留痕。
 */
data class BlankOutcome(
    val kind: BlankKind,
    val status: BlankStatus,
    val tensionKgf: Double,
    val storedEnergyJ: Double,
    val effectiveRangeM: Double,
    val note: String
)

/**
 * 兜底常量。默认值取传统单人弓常见量级，仅用于台账占位估算，不作器物鉴定。
 */
object BlankSpec {

    /** 安全默认弓臂长（厘米） */
    const val DEFAULT_LIMB_CM = 70.0

    /** 安全默认反曲量（厘米） */
    const val DEFAULT_REFLEX_CM = 5.0

    /** 安全默认弦长（厘米） */
    const val DEFAULT_STRING_CM = 65.0

    /** 极巨阈值：超过此值视为量级失真 */
    const val HUGE_THRESHOLD = 1e12

    /** 极微阈值：大于 0 小于此值视为测量不可见 */
    const val TINY_THRESHOLD = 1e-9

    /** 兜底张力系数 */
    const val TENSION_K = 0.08

    /** 兜底蓄能系数 */
    const val ENERGY_K = 0.5

    /** 兜底射程系数 */
    const val RANGE_K = 2.0

    /** 兜底射程上限（米） */
    const val RANGE_MAX_M = 120.0
}
