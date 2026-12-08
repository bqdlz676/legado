package io.legado.app.core.host.sealcarveform

/**
 * 印面形制注记模型：只承载规格、结果与事件，不含计算副作用。
 * 适用条件：篆刻工艺阶段的印面排字测算；纯 JVM，不依赖平台时钟、随机数与 IO。
 * 边界立场：所有几何量在宿主侧校验后才进入布局对象，模型自身不做除零保护之外的推断。
 */

/** 印面边长下限（毫米）。为什么是 5：小于此线单字已无法落刀，属料损而非形制。 */
const val FORM_SIDE_MIN_MM = 5.0

/** 印面边长上限（毫米）。为什么是 120：超出随身闲章与寻常压角章尺度，转入多面印口径。 */
const val FORM_SIDE_MAX_MM = 120.0

/** 印台高下限（毫米）。为什么是 2：低于此线受刀即崩，无法持钤。 */
const val FORM_PLINTH_MIN_MM = 2.0

/** 印台高上限（毫米）。为什么是 60：高过此线握持重心偏移，钤印易走。 */
const val FORM_PLINTH_MAX_MM = 60.0

/** 字数下限：一方印面至少一字。 */
const val FORM_CHARS_MIN = 1

/** 字数上限：边框与章法所能容纳的排字上限，超出归多面印。 */
const val FORM_CHARS_MAX = 120

/** 名章字数上限：≤2 字为名章。 */
const val FORM_NAME_CHARS_MAX = 2

/** 闲章字数上限：≤6 字为闲章。 */
const val FORM_LEISURE_CHARS_MAX = 6

/** 压角章字数上限：≤12 字为压角章，超出归丛印。 */
const val FORM_CORNER_CHARS_MAX = 12

/** 边框宽占边长的基准比例。为什么取 0.08：汉印边框约为字面宽的一成，留出章法呼吸。 */
const val FORM_BORDER_RATIO = 0.08

/** 边框宽下限（毫米），防止小印边框被比例压成发丝线。 */
const val FORM_BORDER_MIN_MM = 0.6

/** 边框宽上限（毫米），防止大印边框虚胀吞掉字面。 */
const val FORM_BORDER_MAX_MM = 4.0

/** 单字格边长下限（毫米）。低于此线刻刀无法收笔，排版上视为不容字。 */
const val FORM_CELL_MIN_MM = 1.2

/** 备料损耗比例：石料毛坯相对净印面需多留的修磨余量。 */
const val FORM_WASTAGE_RATIO = 0.12

/**
 * 形制错误码：越界一律返回错误码，不抛异常。
 * 为什么分这么细：调用方需要按码分流补救（补料、改字、退单），粗码无法区分。
 */
enum class FormErrorCode {
    EMPTY_SIDE,
    INVALID_SIDE,
    INVALID_PLINTH,
    INVALID_CHARS,
    NOT_A_NUMBER,
    OVERSIZE,
    UNDERSIZE
}

/**
 * 印章体裁分类：按字数与用途口径粗分，供排单时选择章法参照。
 * 适用条件：仅作注记标签，不反推几何尺寸。
 */
enum class FormGrade {
    NAME_SEAL,
    LEISURE_SEAL,
    CORNER_SEAL,
    CLUSTER_SEAL
}

/** 输入规格：印面边长（正方形，毫米）、印台高（毫米）、拟刻字数。 */
data class FormSpec(
    val sideMm: Double,
    val plinthMm: Double,
    val chars: Int
)

/** 方阵排版方案：行数、列数与单字格边长；行列尽量贴近方形，避免长蛇排法。 */
data class GridPlan(
    val rows: Int,
    val cols: Int,
    val cellMm: Double
)

/**
 * 排算后的印面布局。
 * innerSideMm：扣去双侧边框后的内膛边长；charCellMm：单字方格边长（按字数开方取方阵）。
 * stoneVolumeMm3：所需石料毛体积；borderWidthMm：夹逼后的边框宽。
 */
data class SealFaceLayout(
    val sideMm: Double,
    val plinthMm: Double,
    val chars: Int,
    val innerSideMm: Double,
    val charCellMm: Double,
    val stoneVolumeMm3: Double,
    val wastageVolumeMm3: Double,
    val borderWidthMm: Double,
    val grade: FormGrade,
    val grid: GridPlan
)

/** 排版容字结论：单字格是否达到落刀下限，余量多少毫米。 */
data class FitReport(
    val fits: Boolean,
    val cellMm: Double,
    val marginMm: Double
)

/** 结果密封：成功带布局，失败带错误码与说明；两态字段都不允许 null 逃逸。 */
sealed class FormResult {

    /** 成功态：布局已通过全部校验，几何量可直接用于排字与备料。 */
    data class Success(val layout: SealFaceLayout) : FormResult()

    /** 失败态：code 供机器分流，message 供人工排障；message 不得为空串。 */
    data class Failure(val code: FormErrorCode, val message: String) : FormResult()
}

/** 事件流注记：供宿主侧回溯本次测算的生命周期，便于统计与离线回放。 */
sealed class FormEvent {

    /** 规格被送入宿主。 */
    data class SpecSet(val spec: FormSpec) : FormEvent()

    /** 计算请求发出；与 SpecSet 分开记，便于区分重复测算与首次测算。 */
    object ComputeRequested : FormEvent()

    /** 结果对外发出；result 为密封态，消费方按密封分支解包。 */
    data class ResultEmitted(val result: FormResult) : FormEvent()
}
