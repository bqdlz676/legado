package io.legado.app.core.host.glazeinjectstep

/**
 * 施釉分阶模块的数据模型。
 * 口径：按釉层厚度（毫米）把瓷枕归入五道工序阶——制坯、素烧、施釉、釉烧、出窑；
 * 四档边界把五阶切开，边界值归属在 Host 中写死。
 */

/** 边界一（毫米）：未施釉与素烧之间；恰等于此值归素烧。 */
const val BOUNDARY_BISQUE = 0.10

/** 边界二（毫米）：素烧与施釉之间；恰等于此值归施釉。 */
const val BOUNDARY_GLAZE = 0.30

/** 边界三（毫米）：施釉与釉烧之间；恰等于此值归釉烧。 */
const val BOUNDARY_GLOST = 0.80

/** 边界四（毫米）：釉烧与出窑之间；恰等于此值归出窑。 */
const val BOUNDARY_FINISHED = 1.50

/** 五道工序阶总数：进度归一化的分母，阶序从 0 起，故分母为阶数减一。 */
const val STAGE_COUNT = 5

/** 错误码：0 有效；1 非有限值；2 厚度为负。 */
const val STEP_OK = 0
const val STEP_NONFINITE = 1
const val STEP_NEGATIVE = 2

/**
 * 工序阶定义。
 * @param index 阶序（0–4）
 * @param stageName 工序名
 * @param bandLow 区间下限（毫米，含）
 * @param bandHigh 区间上限（毫米，不含；末阶为无穷）
 * @param note 该阶工艺注记
 */
enum class GlazeStage(
    val index: Int,
    val stageName: String,
    val bandLow: Double,
    val bandHigh: Double,
    val note: String
) {
    /** 制坯：尚未上釉，厚度近零，胎体待素烧。 */
    GREEN_BODY(0, "制坯", 0.0, BOUNDARY_BISQUE, "胎体成形，未施釉"),

    /** 素烧：胎体烧结但仅薄衣护胎，厚度低于施釉档。 */
    BISQUE(1, "素烧", BOUNDARY_BISQUE, BOUNDARY_GLAZE, "胎体素烧，薄衣护胎"),

    /** 施釉：釉层已挂上但尚未入釉烧窑。 */
    GLAZING(2, "施釉", BOUNDARY_GLAZE, BOUNDARY_GLOST, "釉层挂胎，待入釉烧"),

    /** 釉烧：釉层经高温熔融，厚度进入厚釉区间。 */
    GLOST(3, "釉烧", BOUNDARY_GLOST, BOUNDARY_FINISHED, "釉层熔融，厚釉成形"),

    /** 出窑：烧成完成，厚度达到成品厚釉档。 */
    FINISHED(4, "出窑", BOUNDARY_FINISHED, Double.POSITIVE_INFINITY, "烧成完成，成品出窑")
}

/**
 * 分阶判定结果。
 *
 * @param thickness 原始厚度（毫米）
 * @param stageIndex 阶序；非法厚度回 -1
 * @param stageName 工序名
 * @param bandLabel 区间注记
 * @param boundaryHit 是否压在边界值上
 * @param nextStageName 下一阶工序名；末阶为空串
 * @param distanceToNext 到下一阶下限的厚度余量（毫米）；末阶为无穷
 * @param progress 工序进度（0–1），按阶序在五阶中的位置折算
 * @param bandMidpoint 所在区间厚度中值（毫米）
 * @param note 工序工艺注记
 * @param errorCode 错误码
 * @param valid 是否有效
 */
data class StepResult(
    val thickness: Double,
    val stageIndex: Int,
    val stageName: String,
    val bandLabel: String,
    val boundaryHit: Boolean,
    val nextStageName: String,
    val distanceToNext: Double,
    val progress: Double,
    val bandMidpoint: Double,
    val note: String,
    val errorCode: Int,
    val valid: Boolean
) {
    companion object {
        /** 非法结果：阶序 -1，不带任何工序归属。 */
        fun invalid(thickness: Double, code: Int, message: String): StepResult = StepResult(
            thickness = thickness,
            stageIndex = -1,
            stageName = message,
            bandLabel = "",
            boundaryHit = false,
            nextStageName = "",
            distanceToNext = Double.NaN,
            progress = 0.0,
            bandMidpoint = Double.NaN,
            note = "",
            errorCode = code,
            valid = false
        )

        /** 有效结果：填入阶序、阶名、区间注记、边界命中与进度派生量。 */
        fun ok(
            thickness: Double,
            stage: GlazeStage,
            boundaryHit: Boolean,
            nextStageName: String,
            distanceToNext: Double,
            progress: Double,
            bandMidpoint: Double,
            note: String
        ): StepResult = StepResult(
            thickness = thickness,
            stageIndex = stage.index,
            stageName = stage.stageName,
            bandLabel = "${stage.bandLow}–${stage.bandHigh}",
            boundaryHit = boundaryHit,
            nextStageName = nextStageName,
            distanceToNext = distanceToNext,
            progress = progress,
            bandMidpoint = bandMidpoint,
            note = note,
            errorCode = STEP_OK,
            valid = true
        )
    }
}

/**
 * 相邻工序跃迁记录。
 * @param fromIndex 跃迁前阶序
 * @param toIndex 跃迁后阶序
 * @param fromName 跃迁前工序名
 * @param toName 跃迁后工序名
 * @param thickness 跃迁当件厚度（毫米）
 * @param direction 跃迁方向：升阶 / 降阶
 */
data class StageTransition(
    val fromIndex: Int,
    val toIndex: Int,
    val fromName: String,
    val toName: String,
    val thickness: Double,
    val direction: String
)
