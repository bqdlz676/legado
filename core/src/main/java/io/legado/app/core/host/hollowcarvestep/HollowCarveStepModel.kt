package io.legado.app.core.host.hollowcarvestep

/**
 * 木鱼掏膛分阶（hollowcarvestep）数据模型。
 *
 * 工艺口径：把雕制切为选木、开料、掏膛、开音孔、打磨五阶，按腹侧壁厚落阶。
 * 本包只做工序落阶注记，不读写其余乐器工艺包。
 */

/** 分阶状态码：成功落阶用 0，负数区分非法入参，返回确定对象而不抛异常。 */
object HollowCarveStepCode {
    /** 壁厚有效，已落入某一阶。 */
    const val OK = 0

    /** 壁厚为 NaN：上游空值强转浮点，先于比较拦截。 */
    const val ERR_NAN = -1

    /** 壁厚为负：料厚不可能为负，多为腹径与膛深换算错位。 */
    const val ERR_NEGATIVE = -2

    /** 维度推算无效：腹径非正，无法反推壁厚。 */
    const val ERR_DIM_INVALID = -3
}

/**
 * 掏膛五阶定义。
 *
 * @param code 阶序号，1 到 5，越早工序数字越小
 * @param label 工序名
 * @param lowerInclusive 壁厚下界（毫米），闭区间
 * @param upperExclusive 壁厚上界（毫米），开区间
 * @param craftNote 该阶工艺要点注记
 */
enum class HollowCarveStage(
    val code: Int,
    val label: String,
    val lowerInclusive: Double,
    val upperExclusive: Double,
    val craftNote: String
) {
    /** 选木：厚胎验料，尚未减薄。 */
    SELECT_WOOD(1, "选木", 40.0, Double.POSITIVE_INFINITY, "查验木纹与含水率，剔除裂节坯料"),

    /** 开料：锯出鱼形粗坯，料厚仍大。 */
    ROUGH_CUT(2, "开料", 25.0, 40.0, "按鱼线锯出粗坯，预留掏膛余量"),

    /** 掏膛：挖去腹内木料，壁厚进入中等区间。 */
    HOLLOW(3, "掏膛", 12.0, 25.0, "腹内逐层掏挖，控制两侧壁厚均匀"),

    /** 开音孔：壁厚已薄，开孔定音。 */
    SOUND_HOLE(4, "开音孔", 6.0, 12.0, "钻凿音孔，边试音边修壁厚"),

    /** 打磨：薄壁收尾，表面修光。 */
    POLISH(5, "打磨", 0.0, 6.0, "砂磨坯体与腔壁，收束外形");

    companion object {
        /**
         * 非法入参占位阶：借用枚举首项承载，真实身份由状态码判定。
         * 为什么不另建可空字段：落阶结果要保证非空可读，状态码已标明无效，
         * 上层看到 [HollowCarveStepModel.isResolved] 为假时不应取工序名。
         */
        val UNKNOWN: HollowCarveStage = SELECT_WOOD

        /** 按阶号取阶；查不到返回占位阶，保证调用方拿到非空枚举。 */
        fun byCode(code: Int): HollowCarveStage {
            return values().firstOrNull { it.code == code } ?: UNKNOWN
        }
    }
}

/** 壁厚推算允许的腹径下限（毫米）；低于此值坯料不足以成腔。 */
const val MIN_BELLY_FOR_STEP = 30.0

/** 工序注记里的标准壁厚四档边界，与枚举区间保持同一套数值。 */
object HollowCarveBoundaries {
    /** 选木与开料边界。 */
    const val BETWEEN_WOOD_AND_CUT = 40.0

    /** 开料与掏膛边界。 */
    const val BETWEEN_CUT_AND_HOLLOW = 25.0

    /** 掏膛与开音孔边界。 */
    const val BETWEEN_HOLLOW_AND_HOLE = 12.0

    /** 开音孔与打磨边界。 */
    const val BETWEEN_HOLE_AND_POLISH = 6.0
}

/**
 * 落阶结论。
 *
 * @param wallThickness 估算腹侧壁厚（毫米）
 * @param stage 落阶结果；非法时为占位阶
 * @param statusCode 状态码，取 [HollowCarveStepCode]
 * @param statusMessage 状态说明，成功为空串
 */
data class HollowCarveStepModel(
    val wallThickness: Double,
    val stage: HollowCarveStage,
    val statusCode: Int,
    val statusMessage: String
) {
    /** 是否已成功落阶；只有成功码允许进入工序推进判断。 */
    val isResolved: Boolean
        get() = statusCode == HollowCarveStepCode.OK
}
