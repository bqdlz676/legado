package io.legado.app.core.host.porcelainpillowform

/**
 * 瓷枕体形制模块的数据模型。
 * 口径：只做瓷枕工艺注记，绕开窑器、窑具、窑变等其他工艺包；
 * 输入枕长、枕宽、枕高（单位厘米），推算承枕面面积、需釉量、枕腔容积，
 * 并附长宽比、胎釉质量与枕形判定等派生量。
 */

/** 枕长上限（厘米）：传世瓷枕最长不过半米，留余量放到 120，超出即判越界。 */
const val PILLOW_LENGTH_MAX = 120.0

/** 枕宽上限（厘米）：枕面横向一般不超过 80，超出视为形制失真。 */
const val PILLOW_WIDTH_MAX = 80.0

/** 枕高上限（厘米）：枕高一般不超过 40，过高不再是枕而是器座。 */
const val PILLOW_HEIGHT_MAX = 40.0

/** 釉层平均厚度（厘米）：施釉阶常用 0.2–0.4 毫米，折算 0.03 厘米取中值。 */
const val GLAZE_LAYER_THICKNESS_CM = 0.03

/** 施釉损耗系数：刷釉、淌釉、补釉合计多备一成五，故乘 1.15。 */
const val GLAZE_WASTAGE_FACTOR = 1.15

/** 枕腔容积占外廓体积比例：扣除壁厚与枕面弧度后，空腔约占外廓的六成二。 */
const val CAVITY_RATIO = 0.62

/** 釉料密度（克每立方厘米）：烧成釉质致密，取 2.4，用于把釉体积折成釉料质量。 */
const val GLAZE_DENSITY = 2.4

/** 胎体密度（克每立方厘米）：瓷胎烧结后取 2.3，用于估算胎体质量。 */
const val BODY_DENSITY = 2.3

/** 估算壁厚（厘米）：瓷枕壁厚常见 0.6–1.0 厘米，取中值 0.8 做胎体体积扣减。 */
const val WALL_THICKNESS_CM = 0.8

/** 枕面弧度折减系数：枕面微弧，名义面积乘 0.96 得实际承托面。 */
const val FACE_CURVE_FACTOR = 0.96

/** 长宽比下限：长/宽不超过此值视为方枕。 */
const val ASPECT_SQUARE_MAX = 1.2

/** 长宽比上限：长/宽不超过此值视为长枕，超过则为扁枕。 */
const val ASPECT_LONG_MAX = 1.8

/** 错误码：0 表示有效；其余为各维度的非有限值或越界情形，宿主按码查表不抛异常。 */
const val ERR_OK = 0
const val ERR_LENGTH_NONFINITE = 1
const val ERR_WIDTH_NONFINITE = 2
const val ERR_HEIGHT_NONFINITE = 3
const val ERR_LENGTH_OUT_OF_RANGE = 4
const val ERR_WIDTH_OUT_OF_RANGE = 5
const val ERR_HEIGHT_OUT_OF_RANGE = 6

/** 烧成收缩率：瓷胎入窑后约收缩 8%，坯体需按此比例放量预留。 */
const val FIRING_SHRINKAGE = 0.08

/** 坯体放量系数：成品尺寸除以（1 减收缩率），得素坯成形时的放大倍数。 */
const val GREEN_BODY_EXPANSION = 1.0 / (1.0 - FIRING_SHRINKAGE)

/** 大枕承托面下限（平方厘米）：有效承托面达到此值归大枕。 */
const val SIZE_LARGE_AREA = 400.0

/** 中枕承托面下限（平方厘米）：未达大枕但达到此值归中枕。 */
const val SIZE_MEDIUM_AREA = 200.0

/** 枕型大小标签：按有效承托面分大枕、中枕、小枕。 */
const val SIZE_LARGE = "大枕"
const val SIZE_MEDIUM = "中枕"
const val SIZE_SMALL = "小枕"

/** 枕形判定标签：按长宽比把枕体归入方枕、长枕、扁枕三档。 */
const val SHAPE_SQUARE = "方枕"
const val SHAPE_LONG = "长枕"
const val SHAPE_FLAT = "扁枕"

/**
 * 枕体原始入参。
 * 三个维度都以厘米为单位；允许先装入非法值，由 Host 在计算前统一判定。
 */
data class PillowFormInput(
    val length: Double,
    val width: Double,
    val height: Double
)

/**
 * 枕体形制推算结果。
 * 非法入参不抛异常，各推算量回 0.0，由 [errorCode] 标明原因，[message] 留可读注记。
 *
 * @param area 名义承枕面面积（长乘宽，平方厘米）
 * @param effectiveArea 弧度折减后的实际承托面（平方厘米）
 * @param aspectRatio 长宽比（长/宽）
 * @param glazeNeeded 需釉体积（立方厘米）
 * @param glazeWeight 釉料质量（克）
 * @param cavityVolume 枕腔容积（立方厘米）
 * @param bodyVolume 胎体实体体积（立方厘米）
 * @param bodyWeight 胎体质量（克）
 * @param totalWeight 枕体估算总重（克）
 * @param shapeLabel 枕形判定标签
 * @param sideArea 两侧与两端侧表面积（平方厘米）
 * @param bottomArea 底面积（平方厘米）
 * @param greenBodyVolume 素坯放量后体积（立方厘米）
 * @param materialVolume 胎体实体加釉料的用料体积（立方厘米）
 * @param sizeLabel 大小档标签（大枕 / 中枕 / 小枕）
 */
data class PillowFormResult(
    val area: Double,
    val effectiveArea: Double,
    val aspectRatio: Double,
    val glazeNeeded: Double,
    val glazeWeight: Double,
    val cavityVolume: Double,
    val bodyVolume: Double,
    val bodyWeight: Double,
    val totalWeight: Double,
    val shapeLabel: String,
    val sideArea: Double,
    val bottomArea: Double,
    val greenBodyVolume: Double,
    val materialVolume: Double,
    val sizeLabel: String,
    val errorCode: Int,
    val message: String,
    val valid: Boolean
) {
    companion object {
        /** 构造一个非法结果：所有推算量归零，只带错误码与说明，避免空指针。 */
        fun invalid(code: Int, message: String): PillowFormResult = PillowFormResult(
            area = 0.0,
            effectiveArea = 0.0,
            aspectRatio = 0.0,
            glazeNeeded = 0.0,
            glazeWeight = 0.0,
            cavityVolume = 0.0,
            bodyVolume = 0.0,
            bodyWeight = 0.0,
            totalWeight = 0.0,
            shapeLabel = "",
            sideArea = 0.0,
            bottomArea = 0.0,
            greenBodyVolume = 0.0,
            materialVolume = 0.0,
            sizeLabel = "",
            errorCode = code,
            message = message,
            valid = false
        )

        /** 构造一个有效结果：把全部推算量一并填入。 */
        fun ok(
            area: Double,
            effectiveArea: Double,
            aspectRatio: Double,
            glazeNeeded: Double,
            glazeWeight: Double,
            cavityVolume: Double,
            bodyVolume: Double,
            bodyWeight: Double,
            totalWeight: Double,
            shapeLabel: String,
            sideArea: Double,
            bottomArea: Double,
            greenBodyVolume: Double,
            materialVolume: Double,
            sizeLabel: String
        ): PillowFormResult = PillowFormResult(
            area = area,
            effectiveArea = effectiveArea,
            aspectRatio = aspectRatio,
            glazeNeeded = glazeNeeded,
            glazeWeight = glazeWeight,
            cavityVolume = cavityVolume,
            bodyVolume = bodyVolume,
            bodyWeight = bodyWeight,
            totalWeight = totalWeight,
            shapeLabel = shapeLabel,
            sideArea = sideArea,
            bottomArea = bottomArea,
            greenBodyVolume = greenBodyVolume,
            materialVolume = materialVolume,
            sizeLabel = sizeLabel,
            errorCode = ERR_OK,
            message = "形制有效",
            valid = true
        )
    }
}
