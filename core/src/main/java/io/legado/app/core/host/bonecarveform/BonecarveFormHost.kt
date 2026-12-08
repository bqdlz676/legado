package io.legado.app.core.host.bonecarveform

import kotlin.math.max

/**
 * 坯料形制计算 Host。
 * 纯函数实现：同一输入多次调用结果一致，不持有可变状态，便于流水线幂等复用。
 */
class BonecarveFormHost {

    companion object {
        /** 单维度上限（毫米）：骨角原料天然尺寸有限，超此值视为录入错误而非巨料。 */
        const val MAX_DIM: Double = BonecarveFormLimits.MAX_DIM
        /** 单维度下限（毫米）：低于此值连握持余量都不够，交由 blank 包兜底。 */
        const val MIN_DIM: Double = BonecarveFormLimits.MIN_DIM
    }

    /** 入口重载：直接吃三件原始尺寸，省去调用方先拼 Input 的步骤；复用同一校验路径，避免两套口径漂移。 */
    fun evaluateRaw(length: Double, width: Double, wallThickness: Double): BonecarveFormResult {
        return evaluate(BonecarveFormInput(length, width, wallThickness))
    }

    /**
     * 形制主算路。
     * 校验顺序写死：先非有限值，再逐字段非正，最后超上限；顺序固定是为了错误码可复现、可回源。
     */
    fun evaluate(input: BonecarveFormInput): BonecarveFormResult {
        val length = input.length
        val width = input.width
        val wall = input.wallThickness

        val finiteCode = checkFinite(length, width, wall)
        if (finiteCode != null) {
            return fail(finiteCode, "坯料含 NaN 或无穷大，不参与形制计算")
        }
        if (length <= 0.0) {
            return fail(BonecarveFormCode.INVALID_LENGTH, "坯长必须为正数")
        }
        if (width <= 0.0) {
            return fail(BonecarveFormCode.INVALID_WIDTH, "坯宽必须为正数")
        }
        if (wall <= 0.0) {
            return fail(BonecarveFormCode.INVALID_WALL, "壁厚必须为正数")
        }
        if (length > MAX_DIM || width > MAX_DIM || wall > MAX_DIM) {
            return fail(BonecarveFormCode.OVER_LIMIT, "任一维度超过 $MAX_DIM 毫米上限")
        }

        val faceArea = calcFaceArea(length, width, wall)
        val removableVolume = calcRemovableVolume(length, width, wall)
        val yieldRate = calcYieldRate(length, width, wall)
        return BonecarveFormResult(
            status = BonecarveFormCode.OK,
            faceArea = faceArea,
            removableVolume = removableVolume,
            yieldRate = yieldRate,
            message = "形制可用"
        )
    }

    /** 带面积拆解的算路：主算路结果与正反面/侧沿拆解一并返回，供工艺台账分面记账。 */
    fun evaluateWithBreakdown(input: BonecarveFormInput): Pair<BonecarveFormResult, BonecarveAreaBreakdown> {
        val result = evaluate(input)
        val breakdown = if (result.isValid) {
            calcBreakdown(input.length, input.width, input.wallThickness)
        } else {
            BonecarveAreaBreakdown(0.0, 0.0, 0.0)
        }
        return result to breakdown
    }

    /**
     * 可用刻面面积 = 正反双主刻面 + 四周壁厚侧沿。
     * 为什么这样算：骨角雕的刻工集中在正反板面与边沿断面，侧沿虽窄但要走阴刻线，故计入可刻面。
     * 适用条件：坯料为实心板状；管状镂空料不在本包口径内。
     */
    private fun calcFaceArea(length: Double, width: Double, wall: Double): Double {
        return calcBreakdown(length, width, wall).totalArea
    }

    /** 面积拆解内部实现：双正面与侧沿分别算出，合计即总刻面。 */
    private fun calcBreakdown(length: Double, width: Double, wall: Double): BonecarveAreaBreakdown {
        val frontBack = 2.0 * length * width
        val edgeRim = 2.0 * (length + width) * wall
        return BonecarveAreaBreakdown(frontBack, edgeRim, frontBack + edgeRim)
    }

    /**
     * 可去料量 = 外体积 − 保留内芯体积。
     * 为什么内芯长/宽各扣两层壁厚：刻面从四边各吃进一层壁厚，中间骨骼主体保留不刻。
     * 壁厚大于半料宽时内芯为负，按零截断，避免出现“可去料量”为负的台账矛盾。
     */
    private fun calcRemovableVolume(length: Double, width: Double, wall: Double): Double {
        val outerVolume = length * width * wall
        val coreLength = max(0.0, length - 2.0 * wall)
        val coreWidth = max(0.0, width - 2.0 * wall)
        val coreVolume = coreLength * coreWidth * wall
        return max(0.0, outerVolume - coreVolume)
    }

    /**
     * 成器率 = 保留内芯体积 / 外体积。
     * 除零保护：外体积不大于零时直接回零，绝不在分母上裸除。
     */
    private fun calcYieldRate(length: Double, width: Double, wall: Double): Double {
        val outerVolume = length * width * wall
        if (outerVolume <= 0.0) {
            return 0.0
        }
        val coreLength = max(0.0, length - 2.0 * wall)
        val coreWidth = max(0.0, width - 2.0 * wall)
        val coreVolume = coreLength * coreWidth * wall
        return coreVolume / outerVolume
    }

    /** 壁厚与坯宽配比：超过阈值说明料壁过厚，Stats 可单列告警；坯宽非正回零。 */
    fun wallRatio(input: BonecarveFormInput): Double {
        if (input.width <= 0.0) {
            return 0.0
        }
        return input.wallThickness / input.width
    }

    /** 批量计算：保持输入次序，纯映射不筛除非法项，非法项以失败结果原样落位。 */
    fun evaluateBatch(inputs: List<BonecarveFormInput>): List<BonecarveFormResult> {
        return inputs.map { evaluate(it) }
    }

    /** 从批量里挑出有效项：下游排序、统计只吃有效形制，不重复判错。 */
    fun validResults(results: List<BonecarveFormResult>): List<BonecarveFormResult> {
        return results.filter { it.isValid }
    }

    /**
     * 两条坯料成器率比较：返回 1 表示前者优，-1 后者优，0 持平。
     * 用于排活时稳定排序；非法件成器率视为零，排在有效件之后。
     */
    fun compareYield(a: BonecarveFormResult, b: BonecarveFormResult): Int {
        return a.yieldRateClamped.compareTo(b.yieldRateClamped)
    }

    /** 把结果翻成一句可读说明：台账与调试界面直接展示，不暴露内部错误码细节。 */
    fun describe(result: BonecarveFormResult): String {
        return "${result.status.label}｜刻面 ${result.faceArea}｜成器率 ${"%.2f".format(result.yieldRateClamped)}"
    }

    /** 失败结果统一构造：派生量全部回零，message 携带判错理由，便于台账回源。 */
    private fun fail(code: BonecarveFormCode, message: String): BonecarveFormResult {
        return BonecarveFormResult(
            status = code,
            faceArea = 0.0,
            removableVolume = 0.0,
            yieldRate = 0.0,
            message = message
        )
    }

    /** 非有限值前置检查：三件任一为 NaN 或无穷大即返回对应错误码，否则回 null。 */
    private fun checkFinite(length: Double, width: Double, wall: Double): BonecarveFormCode? {
        if (!length.isFinite() || !width.isFinite() || !wall.isFinite()) {
            return BonecarveFormCode.NOT_FINITE
        }
        return null
    }

    /** 仅供测试与统计回查：判断一个双精度值是否落在有效坯料区间。 */
    fun isWithinBounds(value: Double): Boolean {
        return value.isFinite() && value >= MIN_DIM && value <= MAX_DIM
    }

    /** 残余量自查：去料量不得超过外体积，用于二阶校验结果一致性。 */
    fun sanityRemovable(removable: Double, outerVolume: Double): Boolean {
        return removable >= 0.0 && removable <= outerVolume + kotlin.math.abs(outerVolume) * 1e-9
    }
}
