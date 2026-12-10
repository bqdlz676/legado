package io.legado.app.core.host.clothshoeform

/**
 * 鞋楦形制模块（clothshoeform）：由脚长、脚宽、楦围推算鞋面展开面积、需布层数与纳线总长。
 * 为什么只做工注记：本包只承接鞋作工艺的几何估算，不接刺绣、草编、香囊等相邻工序。
 * 适用条件：输入为毫米量体值；越界输入由 Host 转成错误码对象，Model 层不做抛异常的校验。
 */

/**
 * 鞋楦形制输入记录。
 * 为什么三项都用 Double：量体记录常含半毫米估读值，用 Int 会在裁片阶段被迫四舍五入。
 * 适用条件：脚长、脚宽、楦围均应为有限正值；合法性判定集中在 Host，Model 只做载体。
 */
data class ClothshoeformInput(
    val footLengthMm: Double,
    val footWidthMm: Double,
    val lastGirthMm: Double
)

/**
 * 形制计算结果记录。
 * 为什么错误时标量兜底为零值：调用方拿到非 ok 结果即可跳过标量使用，不允许出现 null 字段。
 * 适用条件：errorCode 为 OK 时三个标量才有工艺意义；非 OK 时标量仅作占位零值。
 */
data class ClothshoeformResult(
    val ok: Boolean,
    val errorCode: Int,
    val errorMessage: String,
    val upperAreaMm2: Double,
    val clothLayers: Int,
    val stitchTotalMm: Double
)

/**
 * 单件工艺报价记录：在形制标量之外附带码数、厚度、克重等排料参数。
 * 为什么单列报价记录：Host 主结果供判定，报价记录供备料，两类读法不混在一个对象里。
 */
data class ClothshoeformQuote(
    val sizeCode: Double,
    val thicknessMm: Double,
    val weightGram: Double,
    val bindingMm: Double,
    val fitMarginMm: Double,
    val areaPerLayerMm2: Double
)

/**
 * 错误码常量表。
 * 为什么集中成对象：Host 判定与 Stats 统计错误率时共用同一套码值，避免散落魔数导致口径漂移。
 * 适用条件：码值一经对外引用不得改号；新增错误码只能向后追加。
 */
object ClothshoeformError {
    /** 计算成功，无错误。 */
    const val OK = 0

    /** 任一标量为 NaN 或无穷大：几何换算要求有限数，非有限值直接拒收。 */
    const val ERR_NAN = 1001

    /** 脚长越出合法区间：量体缺失或误记单位时落入此码。 */
    const val ERR_LENGTH = 1002

    /** 脚宽越出合法区间：跖骨横距不可能短于下限、宽于上限。 */
    const val ERR_WIDTH = 1003

    /** 楦围越出合法区间：跖围记录异常时落入此码。 */
    const val ERR_GIRTH = 1004

    /** 楦围与脚宽不自洽：围长包不住脚掌两侧，无法成楦。 */
    const val ERR_CONSISTENCY = 1005
}

/**
 * 工艺边界与系数常量。
 * 为什么区间写死在 Model：区间是工艺口径的一部分，Host 只做判定，改口径时只改这一处。
 * 适用条件：区间覆盖童鞋到成人常规布鞋；特特号鞋需在业务层另行扩展。
 */
object ClothshoeformBounds {
    /** 脚长下限：120mm 约为幼童鞋码，再短不按成鞋工艺估算。 */
    const val LENGTH_MIN = 120.0

    /** 脚长上限：320mm 覆盖超大号男鞋，超出视为量体误记。 */
    const val LENGTH_MAX = 320.0

    /** 脚宽下限：50mm 为最窄脚掌横距参考。 */
    const val WIDTH_MIN = 50.0

    /** 脚宽上限：140mm 覆盖宽脚与高脚背场景。 */
    const val WIDTH_MAX = 140.0

    /** 楦围下限：150mm 对应最薄跖围。 */
    const val GIRTH_MIN = 150.0

    /** 楦围上限：380mm 覆盖超高脚背。 */
    const val GIRTH_MAX = 380.0

    /** 袼褙层数下限：薄底至少三层布叠压才不透底。 */
    const val LAYER_MIN = 3

    /** 袼褙层数上限：十层已属厚底靴范畴，再多纳线扎不透。 */
    const val LAYER_MAX = 10

    /** 纳线针距：手工纳底常见 3mm 一针；针距越小越牢但越费工，本包取工艺常值。 */
    const val STITCH_PITCH_MM = 3.0

    /** 鞋面展开系数：平面布片隆起成拱弧需放出的余量比例，1.28 即放 28% 弧面余料。 */
    const val OPEN_FACTOR = 1.28

    /** 层数折算基数：每累加 60mm 的脚长加楦围之和，袼褙多叠一层。 */
    const val LAYER_BASE_MM = 60.0

    /** 单层袼褙压实厚度：干压后每层约 1.2mm，用于推算鞋底总厚。 */
    const val LAYER_THICKNESS_MM = 1.2

    /** 面料面密度：每 1mm² 布面约 0.00018g，折算鞋面用布克重。 */
    const val CLOTH_DENSITY = 0.00018

    /** 沿条周长系数：帮口沿条长取投影长加宽之和的两倍。 */
    const val BINDING_FACTOR = 2.0

    /** 厚底层数阈值：层数达到即判厚底，需单独拣出绱帮定型。 */
    const val THICK_SOLE_LAYER = 6

    /** 排料损耗比例：净面积之外按此比例估裁剪边料损耗。 */
    const val WASTE_RATIO = 0.08

    /** 一双鞋的帮面裁片片数：左右脚各一片。 */
    const val PAIR_PIECES = 2
}
