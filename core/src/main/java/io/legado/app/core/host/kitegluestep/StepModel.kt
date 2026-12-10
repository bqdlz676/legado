package io.legado.app.core.host.kitegluestep

/**
 * 风筝扎制工艺注记——扎糊分阶（kitegluestep）。
 *
 * 口径：按主骨架竹条直径，把扎制过程切为五阶：削竹 / 绑扎 / 糊面 / 绘彩 / 调重。
 * 四档直径边界把直径轴切成五段；恰落在边界上的值归属在本文件写死，
 * 不随调用方口径漂移。非法入参返回带错误码的结果对象，不抛异常、不返回 null。
 */

/** 错误码：分阶成功。 */
const val STEP_CODE_OK = 0

/** 错误码：直径非正（0 或负数），竹条不存在，无法落阶。 */
const val STEP_CODE_NON_POS = 1

/** 错误码：直径为 NaN，无法比较大小，单独成码避免污染分段判定。 */
const val STEP_CODE_NAN = 2

/** 边界一（毫米）：≥ 此值归削竹阶；竹料过粗，先经削竹工序修整。 */
const val STEP_BOUND_TOP = 8.0

/** 边界二（毫米）：≥ 此值且低于边界一归绑扎阶。 */
const val STEP_BOUND_UPPER_MID = 5.0

/** 边界三（毫米）：≥ 此值且低于边界二归糊面阶。 */
const val STEP_BOUND_LOWER_MID = 3.0

/** 边界四（毫米）：≥ 此值且低于边界三归绘彩阶；低于此值归调重阶。 */
const val STEP_BOUND_FINE = 1.5

/** 阶位一：削竹。 */
const val STEP_INDEX_CUT = 1

/** 阶位二：绑扎。 */
const val STEP_INDEX_BIND = 2

/** 阶位三：糊面。 */
const val STEP_INDEX_PASTE = 3

/** 阶位四：绘彩。 */
const val STEP_INDEX_PAINT = 4

/** 阶位五：调重。 */
const val STEP_INDEX_BALANCE = 5

/** 五阶中文名，下标与阶位对齐（下标 0 留空，方便按 1–5 直取）。 */
val STEP_NAMES = listOf("", "削竹", "绑扎", "糊面", "绘彩", "调重")

/**
 * 分阶入参。
 * @param diameterMm 主骨架竹条直径，单位毫米。
 */
data class StepParams(
    val diameterMm: Double
)

/**
 * 分阶结果。
 * @param ok 是否通过校验；false 时 [stageIndex] 为 0。
 * @param code 错误码，取值见 STEP_CODE_* 常量。
 * @param stageIndex 落阶阶位 1–5；非法时为 0。
 * @param stageName 落阶中文名；非法时为“未定阶”。
 * @param diameterMm 回显直径。
 * @param hitBoundary 是否恰好落在某条边界值上。
 * @param lowerMm 本段直径下界（含）；首段下界记为 0。
 * @param upperMm 本段直径上界（不含）；末段上界记为无穷大的占位值 [STEP_OPEN_UPPER]。
 */
data class StepResult(
    val ok: Boolean,
    val code: Int,
    val stageIndex: Int,
    val stageName: String,
    val diameterMm: Double,
    val hitBoundary: Boolean,
    val lowerMm: Double,
    val upperMm: Double
) {
    companion object {
        /** 开区间上界占位：末段（调重）没有上边界，用一个不可能触达的大数标记。 */
        const val STEP_OPEN_UPPER = Double.POSITIVE_INFINITY

        /** 失败兜底结果：阶位 0、段边界 0，避免调用方读到脏值。 */
        fun fail(code: Int, message: String, params: StepParams): StepResult =
            StepResult(
                ok = false,
                code = code,
                stageIndex = 0,
                stageName = "未定阶",
                diameterMm = params.diameterMm,
                hitBoundary = false,
                lowerMm = 0.0,
                upperMm = 0.0
            )

        /**
         * 成功分阶结果。
         * message 不入数据类字段：分阶口径固定，说明由测试与注记层补，结果体保持精简。
         */
        fun success(
            params: StepParams,
            stageIndex: Int,
            hitBoundary: Boolean,
            lowerMm: Double,
            upperMm: Double
        ): StepResult =
            StepResult(
                ok = true,
                code = STEP_CODE_OK,
                stageIndex = stageIndex,
                stageName = STEP_NAMES[stageIndex],
                diameterMm = params.diameterMm,
                hitBoundary = hitBoundary,
                lowerMm = lowerMm,
                upperMm = upperMm
            )
    }
}
