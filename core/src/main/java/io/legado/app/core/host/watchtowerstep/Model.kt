package io.legado.app.core.host.watchtowerstep

/**
 * 防御层级（watchtowerstep）模型层。
 * 围屋防御由低到高切五阶：单墙 → 双墙 → 带角楼 → 带枪眼 → 多重围。
 * 阈值、错误码、要素名称集中在此，Host 只负责按阈值落阶，Stats 只做强度派生。
 * 适用条件：纯数据结构，不依赖平台 API。
 */

/** 防御层级口径常量；阈值与边界归属理由写在注释里。 */
object StepSpec {
    /** 阶 0：单墙，只有一道外墙。 */
    const val TIER_PLAIN = 0
    /** 阶 1：双墙，外墙与内廊夹墙两道。 */
    const val TIER_DOUBLE = 1
    /** 阶 2：带角楼，转角有楼互援。 */
    const val TIER_TOWERED = 2
    /** 阶 3：带枪眼，墙面成排射击孔。 */
    const val TIER_LOOPHOLED = 3
    /** 阶 4：多重围，外墙之外再套围。 */
    const val TIER_MULTI = 4

    /** 双墙阶阈值：墙道数达到 2 即计入；1 道及以下归单墙。 */
    const val DOUBLE_WALL_MIN_LAYERS = 2
    /** 角楼阶阈值：至少 2 座转角楼才构成互援；单座归低阶。 */
    const val TOWER_MIN_COUNT = 2
    /** 枪眼阶阈值：十孔为一排火力线；恰 10 孔计入高阶，9 孔及以下归低阶。 */
    const val LOOPHOLE_MIN_COUNT = 10
    /** 多重围阈值：二重起算纵深；单重围归本体低阶。 */
    const val MULTI_RING_MIN = 2

    /** 最高阶编号，用于强度归一化分母。 */
    const val MAX_TIER = TIER_MULTI

    /** 墙道数合理上限：超出视为录入异常。 */
    const val CAP_LAYERS = 6
    /** 角楼数合理上限：超出视为录入异常。 */
    const val CAP_TOWERS = 12
    /** 枪眼数合理上限：超出视为录入异常。 */
    const val CAP_LOOPHOLES = 500
    /** 外围重数合理上限：超出视为录入异常。 */
    const val CAP_RINGS = 5
}

/** 单条边界口径描述：要素、阈值、归属方向与理由，供边界表回查。 */
data class TierBoundary(
    val element: DefenseElement,
    val threshold: Int,
    /** 归属方向说明：达到阈值计入高阶的判定口径。 */
    val attribution: String,
    /** 边界取值归属理由：为什么临界值这样归。 */
    val reason: String,
)

/** 层级判定错误码；0 成功，非零为非法入参。 */
object StepCode {
    /** 判定成功。 */
    const val OK = 0
    /** 存在负的防御要素数量。 */
    const val NEGATIVE_ELEMENT = 1
    /** 要素数量超出合理上限（录入异常）。 */
    const val ELEMENT_OVER_CAP = 2
}

/** 防御要素名称表：与输入字段一一对应，展示文案集中在此。 */
enum class DefenseElement(val code: String, val label: String) {
    /** 墙道数要素。 */
    WALL_LAYERS("layers", "墙道数"),

    /** 角楼数要素。 */
    TOWERS("towers", "角楼数"),

    /** 枪眼数要素。 */
    LOOPHOLES("loopholes", "枪眼数"),

    /** 外围重数要素。 */
    RINGS("rings", "外围重数");
}

/** 单个要素的命中情况：是否达到高阶阈值，以及距阈值还差多少。 */
data class ElementHit(
    val element: DefenseElement,
    /** 当前实际数量。 */
    val actual: Int,
    /** 是否命中对应的高阶要素。 */
    val reached: Boolean,
    /** 距阈值的缺口：已达标为 0，未达标为阈值减实际值。 */
    val gap: Int,
    /** 阈值口径，便于结果回查。 */
    val threshold: Int,
)

/** 层级判定输入：四道防御要素的数量，均为非负整数。 */
data class StepInput(
    val wallLayers: Int,
    val towers: Int,
    val loopholes: Int,
    val rings: Int,
)

/** 层级判定输出：落阶编号、阶名、各要素命中明细与错误码；非法入参也返回确定对象。 */
data class StepOutput(
    val ok: Boolean,
    val code: Int,
    val message: String,
    val tier: Int,
    val tierName: String,
    val hits: List<ElementHit>,
    val reachedElementCount: Int,
)

/** 两阶对比结果：强弱方向与阶位差，供排序与档位对照使用。 */
data class TierCompare(
    /** 本对象阶位。 */
    val selfTier: Int,
    /** 对照对象阶位。 */
    val otherTier: Int,
    /** 阶位差：本对象减对照对象，正为更强。 */
    val delta: Int,
    /** 强弱方向文案：更强 / 持平 / 更弱。 */
    val relation: String,
)
