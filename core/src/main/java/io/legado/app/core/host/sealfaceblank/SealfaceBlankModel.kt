package io.legado.app.core.host.sealfaceblank

/**
 * 印面兜底模型：六种异常输入各归一个确定兜底对象，只承载输入、兜底结论与事件。
 * 适用条件：篆刻工艺注记的坏参数兜底；纯 JVM，不依赖平台时钟、随机数与 IO。
 * 口径立场：兜底只修出可继续流转的确定值，不伪装成合法成品；valid 标记是否原样合规。
 */

/** 兜底判定沿用的边长下限（毫米），低于此线记极微。 */
const val BLANK_SIDE_MIN_MM = 5.0

/** 兜底判定沿用的边长上限（毫米），高于此线记极巨。 */
const val BLANK_SIDE_MAX_MM = 120.0

/** 兜底判定沿用的印台高下限（毫米）。 */
const val BLANK_PLINTH_MIN_MM = 2.0

/** 兜底判定沿用的印台高上限（毫米）。 */
const val BLANK_PLINTH_MAX_MM = 60.0

/** 兜底修复默认边长（毫米）：取寻常闲章尺度，保证下游可排字。 */
const val BLANK_DEFAULT_SIDE_MM = 20.0

/** 兜底修复默认印台高（毫米）：持钤稳固的常用高度。 */
const val BLANK_DEFAULT_PLINTH_MM = 8.0

/** 兜底修复默认字数：四字匀整方阵。 */
const val BLANK_DEFAULT_CHARS = 4

/**
 * 兜底类别。
 * NONE 为原样合规直通；其余六种对应规格列出的坏输入，类别不可新增别名。
 */
enum class BlankKind(val label: String) {
    NONE("合规直通"),
    EMPTY_FACE("空印面"),
    ZERO_PLINTH("零印台高"),
    NEGATIVE_CHARS("负字数"),
    ALL_NAN("参数全 NaN"),
    OVERSIZE("极巨"),
    UNDERSIZE("极微")
}

/** 兜底输入：印面边长、印台高、字数；允许携带坏值，由宿主分类修复。 */
data class BlankInput(
    val sideMm: Double,
    val plinthMm: Double,
    val chars: Int
)

/**
 * 兜底结论：类别、人话原因、修复后的确定尺度与合规标记。
 * 为什么修复值也带字段：下游拿到结论即可继续流转，不需要再回坏参数上猜默认值。
 */
data class BlankFallback(
    val kind: BlankKind,
    val reason: String,
    val repairedSideMm: Double,
    val repairedPlinthMm: Double,
    val repairedChars: Int,
    val valid: Boolean
)

/** 事件流注记：供宿主侧回溯本次兜底的生命周期。 */
sealed class BlankEvent {

    /** 输入被送入宿主。 */
    data class InputSet(val input: BlankInput) : BlankEvent()

    /** 兜底请求发出；与 InputSet 分开记，区分重复兜底与首次兜底。 */
    object RepairRequested : BlankEvent()

    /** 兜底结论对外发出；结论对象本身即密封态，消费方按 kind 分支解包。 */
    data class ResultEmitted(val fallback: BlankFallback) : BlankEvent()
}
