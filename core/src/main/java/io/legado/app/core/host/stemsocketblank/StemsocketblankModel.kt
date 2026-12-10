package io.legado.app.core.host.stemsocketblank

/**
 * 绢花兜底注记——数据模型与口径常量（纯 JVM，无平台依赖、不做 IO）。
 *
 * 工艺背景：形制与分阶链路遇到残缺入参时，不能空白态、不能崩溃，
 * 六种典型坏输入各返一个确定的兜底对象。本包只做收口兜底，不算料、不排序。
 */

/**
 * 六种兜底场景。
 * 顺序与 Host 判定优先级对应：先判空在不在，再判全 NaN，再逐类坏值。
 */
enum class BlankKind(val label: String) {
    /** 空花头：整朵花头缺录，对象本身未送达。 */
    EMPTY_HEAD("空花头"),

    /** 零瓣径：瓣径录成 0，几何上不成瓣。 */
    ZERO_DIAMETER("零瓣径"),

    /** 负瓣数：瓣数录成负值，属录入错误。 */
    NEGATIVE_COUNT("负瓣数"),

    /** 参数全 NaN：瓣径、瓣数、层数全部非有限值。 */
    ALL_NAN("参数全NaN"),

    /** 极巨：瓣径超工艺上限。 */
    OVERSIZE("极巨"),

    /** 极微：瓣径低于工艺下限但非零。 */
    UNDERSIZE("极微"),

    /** 正常入参：无需兜底，原样放行。 */
    PASSTHROUGH("正常")
}

/**
 * 兜底处置码。
 * RECOVERED 为给了可用默认值；CLAMPED 为夹回边界；REJECTED_DEFAULT 为拒绝并留默认。
 */
enum class BlankCode {
    RECOVERED,
    CLAMPED,
    REJECTED_DEFAULT,
}

/**
 * 兜底输入。瓣数、层数用 Double 承接，以便全 NaN 场景一并表达；
 * 收口转整型时再夹回合法区间。
 */
data class BlankInput(
    val present: Boolean,
    val diameterMm: Double,
    val petalCount: Double,
    val layerCount: Double,
)

/**
 * 兜底结果：字段类型全部非空，禁止 null 逃逸。
 * @param kind 命中的兜底场景
 * @param code 处置码
 * @param handled 是否已完成收口（正常单也记 true）
 * @param safeDiameterMm 收口后瓣径，mm
 * @param safePetalCount 收口后瓣数
 * @param safeLayerCount 收口后层数
 * @param note 处置说明，记录原值问题与收口口径
 */
data class BlankResult(
    val kind: BlankKind,
    val code: BlankCode,
    val handled: Boolean,
    val safeDiameterMm: Double,
    val safePetalCount: Int,
    val safeLayerCount: Int,
    val note: String,
) {
    /** 便捷判据：收口结果可进下游工序。 */
    val isSafe: Boolean
        get() = handled && safePetalCount > 0 && safeLayerCount > 0
}

/** 兜底口径常量：与形制包区间一致，避免两处口径打架。 */
object BlankSpec {

    const val MIN_DIAMETER_MM = 1.0
    const val MAX_DIAMETER_MM = 300.0

    const val MIN_PETAL_COUNT = 1
    const val MAX_PETAL_COUNT = 200

    const val MIN_LAYER = 1
    const val MAX_LAYER = 12

    /** 默认瓣径：兜底取工艺下限，保证可裁可看。 */
    const val DEFAULT_DIAMETER_MM = MIN_DIAMETER_MM

    /** 默认瓣数：独头一朵，最保守可用值。 */
    const val DEFAULT_COUNT = 1

    /** 默认层数：单层，不叠厚。 */
    const val DEFAULT_LAYER = 1
}

/**
 * 兜底处置策略说明行：处置码加中文释义，供台账列展示。
 * @param code 处置码
 * @param text 释义
 */
data class PolicyNote(val code: BlankCode, val text: String)

/** 兜底策略口径集中处：说明文案与默认输入只在此定义。 */
object BlankPolicy {

    /** 三种处置码的释义对照，顺序与枚举一致。 */
    fun notes(): List<PolicyNote> = listOf(
        PolicyNote(BlankCode.RECOVERED, "给可用默认值收口"),
        PolicyNote(BlankCode.CLAMPED, "夹回工艺边界"),
        PolicyNote(BlankCode.REJECTED_DEFAULT, "拒绝用料并留默认")
    )

    /** 合法默认输入：与兜底结果的安全值一一对应。 */
    fun defaultInput(): BlankInput = BlankInput(
        present = true,
        diameterMm = BlankSpec.DEFAULT_DIAMETER_MM,
        petalCount = BlankSpec.DEFAULT_COUNT.toDouble(),
        layerCount = BlankSpec.DEFAULT_LAYER.toDouble()
    )
}

/**
 * 单字段收口约束：字段名、上下限与兜底值，供录入侧对照展示。
 * @param field 字段中文名
 * @param min 下限（含）
 * @param max 上限（含）
 * @param fallback 非有限值时的兜底值
 */
data class BlankConstraint(
    val field: String,
    val min: Double,
    val max: Double,
    val fallback: Double,
)

/** 三字段约束对照表：与 Host 收口口径同源，避免两处限值打架。 */
object BlankConstraints {

    /** 瓣径约束。 */
    fun diameter(): BlankConstraint = BlankConstraint(
        "瓣径", BlankSpec.MIN_DIAMETER_MM, BlankSpec.MAX_DIAMETER_MM, BlankSpec.DEFAULT_DIAMETER_MM
    )

    /** 瓣数约束。 */
    fun count(): BlankConstraint = BlankConstraint(
        "瓣数", BlankSpec.MIN_PETAL_COUNT.toDouble(), BlankSpec.MAX_PETAL_COUNT.toDouble(),
        BlankSpec.DEFAULT_COUNT.toDouble()
    )

    /** 层数约束。 */
    fun layer(): BlankConstraint = BlankConstraint(
        "层数", BlankSpec.MIN_LAYER.toDouble(), BlankSpec.MAX_LAYER.toDouble(),
        BlankSpec.DEFAULT_LAYER.toDouble()
    )
}
