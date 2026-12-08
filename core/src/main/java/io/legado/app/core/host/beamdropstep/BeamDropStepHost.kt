// W1071 戥子制秤工艺注记 · 校星分阶宿主
// 职责：工序序号落名、分度值分档；边界值归属在 tierOf 内写死，不抛异常。
package io.legado.app.core.host.beamdropstep

class BeamDropStepHost {

    /**
     * 主入口：工序序号 + 分度值 → 落阶模型。
     * 为什么先判分度值再判工序：两轴独立，任一非法都回错误码，互不覆盖注记。
     */
    fun resolve(stepIndex: Int, divisionValue: Double): BeamDropStepModel {
        // 1. 分度值有限性：NaN/Inf 无法与边界比较，先归 DIV_INVALID。
        if (!divisionValue.isFinite()) {
            return fail(stepIndex, divisionValue, BeamDropCode.DIV_INVALID, "分度值非有限，无法分档")
        }
        // 2. 分度值必须为正：零与负星档没有工艺意义。
        if (divisionValue <= 0.0) {
            return fail(stepIndex, divisionValue, BeamDropCode.DIV_INVALID, "分度值非正，星档不成立")
        }
        // 3. 工序序号必须落在 1–5 之间；越界归 STEP_INVALID。
        if (stepIndex !in BeamDropStage.ZERO..BeamDropStage.RECAL) {
            return fail(stepIndex, divisionValue, BeamDropCode.STEP_INVALID, "工序序号越界，不在五工序内")
        }

        // 4. 分档：边界值归低一档（更细档），比较顺序从细到粗落区间。
        val tier = tierOf(divisionValue)
        val stageName = BeamDropStage.NAMES[stepIndex] ?: "未知工序"

        return BeamDropStepModel(
            stepIndex = stepIndex,
            stageName = stageName,
            divisionValue = divisionValue,
            tierCode = tier.code,
            tierName = tier.name,
            boundaryHit = tier.boundaryHit,
            boundaryNote = if (tier.boundaryHit) "边界值归低一档（更细档），临界从严校对" else "非边界值，按区间正常落档",
            errorCode = BeamDropCode.OK,
            note = "工序 $stageName 落 ${tier.name}；适用分度值为正、工序序号 1–5 的校星流程"
        )
    }

    // 分档结果载体：档级码、档级名、是否命中边界。
    data class Tier(val code: Int, val name: String, val boundaryHit: Boolean)

    /**
     * 分度值分档（公开供统计与对照调用）。
     * 归属写死：0.01 归毫档、0.05 归小档、0.2 归中档——即上闭区间。
     * 理由见 Model 头注：临界值按更细一档校对，防止粗档放过临界误差。
     */
    fun tierOf(d: Double): Tier {
        return when {
            // 毫档：d ≤ 0.01，含边界 0.01。
            d <= BeamDropTier.BOUND_LOW -> Tier(BeamDropTier.TINY, BeamDropTier.NAMES[BeamDropTier.TINY] ?: "未分档", d == BeamDropTier.BOUND_LOW)
            // 小档：0.01 < d ≤ 0.05，含边界 0.05。
            d <= BeamDropTier.BOUND_MID -> Tier(BeamDropTier.SMALL, BeamDropTier.NAMES[BeamDropTier.SMALL] ?: "未分档", d == BeamDropTier.BOUND_MID)
            // 中档：0.05 < d ≤ 0.2，含边界 0.2。
            d <= BeamDropTier.BOUND_HIGH -> Tier(BeamDropTier.MID, BeamDropTier.NAMES[BeamDropTier.MID] ?: "未分档", d == BeamDropTier.BOUND_HIGH)
            // 大档：d > 0.2，无上限边界。
            else -> Tier(BeamDropTier.LARGE, BeamDropTier.NAMES[BeamDropTier.LARGE] ?: "未分档", false)
        }
    }

    /**
     * 工序必做项清单：按工序返回动作条目；
     * 为什么每工序留三条：校零/定点/刻星各有先后动作，缺一项则工序不算完成。
     */
    fun checklist(stepIndex: Int): List<BeamCheckItem> {
        if (stepIndex !in BeamDropStage.ZERO..BeamDropStage.RECAL) {
            return emptyList()
        }
        return when (stepIndex) {
            BeamDropStage.ZERO -> listOf(
                BeamCheckItem(stepIndex, "空盘平杆，记零点位置", true),
                BeamCheckItem(stepIndex, "轻砣试平，确认杆身不晃", true),
                BeamCheckItem(stepIndex, "零点记号落杆", false)
            )
            BeamDropStage.PIVOT -> listOf(
                BeamCheckItem(stepIndex, "按臂比量提纽位", true),
                BeamCheckItem(stepIndex, "系纽结牢，试提不转", true),
                BeamCheckItem(stepIndex, "复核盘臂与砣臂长度", false)
            )
            BeamDropStage.DIVIDE -> listOf(
                BeamCheckItem(stepIndex, "按砣臂等分星距", true),
                BeamCheckItem(stepIndex, "逐颗刻星，深浅一致", true),
                BeamCheckItem(stepIndex, "首尾星位对位复核", false)
            )
            BeamDropStage.PAN -> listOf(
                BeamCheckItem(stepIndex, "挂盘校皮重", true),
                BeamCheckItem(stepIndex, "盘绳等长不偏斜", true),
                BeamCheckItem(stepIndex, "空盘再校零点", false)
            )
            else -> listOf(
                BeamCheckItem(stepIndex, "满载往返各称一次", true),
                BeamCheckItem(stepIndex, "记零点与往返偏差", true),
                BeamCheckItem(stepIndex, "偏差在阈值内封杆", false)
            )
        }
    }

    /** 工序推进：返回下一工序序号；复校之后归 0 收束，越界归 -1，保证排程有确定终点。 */
    fun nextOf(stepIndex: Int): Int {
        return BeamDropStage.nextOf(stepIndex)
    }

    /**
     * 四档边界表：导出区间与归属说明，供验收对照；
     * 适用条件：边界口径与 tierOf 写死一致，改边界必须两处同改。
     */
    fun boundaryTable(): List<BeamBoundary> {
        return listOf(
            BeamBoundary(BeamDropTier.TINY, BeamDropTier.NAMES[BeamDropTier.TINY] ?: "未分档", 0.0, BeamDropTier.BOUND_LOW, "0.01 归毫档"),
            BeamBoundary(BeamDropTier.SMALL, BeamDropTier.NAMES[BeamDropTier.SMALL] ?: "未分档", BeamDropTier.BOUND_LOW, BeamDropTier.BOUND_MID, "0.05 归小档"),
            BeamBoundary(BeamDropTier.MID, BeamDropTier.NAMES[BeamDropTier.MID] ?: "未分档", BeamDropTier.BOUND_MID, BeamDropTier.BOUND_HIGH, "0.2 归中档"),
            BeamBoundary(BeamDropTier.LARGE, BeamDropTier.NAMES[BeamDropTier.LARGE] ?: "未分档", BeamDropTier.BOUND_HIGH, Double.POSITIVE_INFINITY, "大于 0.2 归大档")
        )
    }

    /**
     * 复校偏差判定：零点偏差与往返偏差都折成星，双阈值内通过；
     * 为什么双阈值：零点偏了起点，往返偏了一致性，两项各管一面。
     */
    fun deviationCheck(zeroErr: Double, repeatErr: Double): BeamDeviation {
        // 非有限偏差按超限处理，避免 NaN 比较漏判。
        val z = if (zeroErr.isFinite()) zeroErr else Double.POSITIVE_INFINITY
        val r = if (repeatErr.isFinite()) repeatErr else Double.POSITIVE_INFINITY
        val passed = z <= BEAM_ZERO_TOL && r <= BEAM_REPEAT_TOL
        return BeamDeviation(
            zeroErr = z,
            repeatErr = r,
            passed = passed,
            note = "零点容差半星、往返容差一星；${if (passed) "双项在内，复校通过" else "有项超限，回退刻星工序"}"
        )
    }

    /** 批量落阶：逐条独立判定，保留原顺序；空批返回空表，避免单条非法拖垮整批。 */
    fun resolveAll(items: List<Pair<Int, Double>>): List<BeamDropStepModel> {
        return items.map { resolve(it.first, it.second) }
    }

    // 越界模型：工序名与档级名记兜底文案，派生标记置否；不抛异常、不留 null。
    private fun fail(
        stepIndex: Int,
        divisionValue: Double,
        code: Int,
        reason: String
    ): BeamDropStepModel {
        return BeamDropStepModel(
            stepIndex = stepIndex,
            stageName = "未知工序",
            divisionValue = divisionValue,
            tierCode = 0,
            tierName = "未分档",
            boundaryHit = false,
            boundaryNote = "非法入参，不参与边界归属判定",
            errorCode = code,
            note = reason
        )
    }
}
