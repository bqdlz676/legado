package io.legado.app.core.host.reedmouthblank

import io.legado.app.core.host.reedmouthblank.ReedmouthBlankInput.Companion.BORE_MAX
import io.legado.app.core.host.reedmouthblank.ReedmouthBlankInput.Companion.BORE_MIN
import io.legado.app.core.host.reedmouthblank.ReedmouthBlankInput.Companion.LENGTH_MAX
import io.legado.app.core.host.reedmouthblank.ReedmouthBlankInput.Companion.LENGTH_MIN
import io.legado.app.core.host.reedmouthblank.ReedmouthBlankInput.Companion.WALL_MAX
import io.legado.app.core.host.reedmouthblank.ReedmouthBlankInput.Companion.WALL_MIN
import kotlin.math.PI

/**
 * 六类兜底宿主：任何畸形输入都返回确定对象，禁止 null、禁止抛异常。
 * 判定顺序按数据污染程度从高到低：先清洗非有限值，再识别空 / 零孔 / 负壁厚，
 * 最后才做上下限夹取；顺序调换会让 NaN 被误判成极微或空管。
 *
 * 收口取舍：闭区间端点等号归正常，贴线合法口径不被误收；夹取只作用于出参安全值，原始脏值经 issueFields 留痕定位复测字段；判定与处置等级分层，recovered 管能否落表、repairLevel 管下一步工序；容积再做一次零防护，避免半径平方出 NaN。
 */
class ReedmouthBlankHost {

    /** 兜底主入口：把任意输入归到七态之一，并给出清洗后的安全参数。 */
    fun guard(input: ReedmouthBlankInput): ReedmouthBlankResult {
        // 第一级：任一参数非有限（NaN / Infinity）先归 ALL_NAN，非有限值清洗为 0。
        if (!input.lengthMm.isFinite() || !input.innerDiameterMm.isFinite() || !input.wallThicknessMm.isFinite()) {
            return ReedmouthBlankResult(
                status = ReedmouthBlankStatus.ALL_NAN,
                repairLevel = ReedmouthRepairLevel.RECHECK,
                lengthMm = 0.0,
                boreMm = 0.0,
                wallMm = 0.0,
                cavityVolumeMm3 = 0.0,
                recovered = ReedmouthBlankStatus.ALL_NAN.recovered,
                issueFields = listOf("length", "bore", "wall"),
                note = "量测缺失：参数含 NaN 或无穷大，已清洗为零，待重新量取"
            )
        }

        // 第二级：三参数全零即空笛管，尚未开料量尺。
        if (input.lengthMm == 0.0 && input.innerDiameterMm == 0.0 && input.wallThicknessMm == 0.0) {
            return ReedmouthBlankResult(
                status = ReedmouthBlankStatus.EMPTY,
                repairLevel = ReedmouthRepairLevel.RECHECK,
                lengthMm = 0.0,
                boreMm = 0.0,
                wallMm = 0.0,
                cavityVolumeMm3 = 0.0,
                recovered = ReedmouthBlankStatus.EMPTY.recovered,
                issueFields = listOf("length", "bore", "wall"),
                note = "空笛管：三参数均为零，待补量尺"
            )
        }

        // 第三级：内径为零，空腔未打通；容积记零，长度壁厚保留备查。
        if (input.innerDiameterMm == 0.0) {
            return ReedmouthBlankResult(
                status = ReedmouthBlankStatus.ZERO_BORE,
                repairLevel = ReedmouthRepairLevel.REJECT_BLANK,
                lengthMm = input.lengthMm,
                boreMm = 0.0,
                wallMm = input.wallThicknessMm,
                cavityVolumeMm3 = 0.0,
                recovered = ReedmouthBlankStatus.ZERO_BORE.recovered,
                issueFields = listOf("bore"),
                note = "零内径：空腔未打通，容积不可计"
            )
        }

        // 第四级：负壁厚在物理上不存在，先把壁厚夹到零再出注记。
        if (input.wallThicknessMm < 0.0) {
            val safeWall = 0.0
            return ReedmouthBlankResult(
                status = ReedmouthBlankStatus.NEGATIVE_WALL,
                repairLevel = ReedmouthRepairLevel.REPAIR,
                lengthMm = input.lengthMm,
                boreMm = input.innerDiameterMm,
                wallMm = safeWall,
                cavityVolumeMm3 = cavityVolume(input.innerDiameterMm, input.lengthMm),
                recovered = ReedmouthBlankStatus.NEGATIVE_WALL.recovered,
                issueFields = listOf("wall"),
                note = "负壁厚：量测符号反向，已夹为零，待复测壁厚"
            )
        }

        // 第五级：任一参数超上限归极巨，逐值夹到上限，防溢出防越界写入。
        val oversizeFields = mutableListOf<String>()
        if (input.lengthMm > LENGTH_MAX) oversizeFields.add("length")
        if (input.innerDiameterMm > BORE_MAX) oversizeFields.add("bore")
        if (input.wallThicknessMm > WALL_MAX) oversizeFields.add("wall")
        if (oversizeFields.isNotEmpty()) {
            val safeLength = clamp(input.lengthMm, LENGTH_MIN, LENGTH_MAX)
            val safeBore = clamp(input.innerDiameterMm, BORE_MIN, BORE_MAX)
            val safeWall = clamp(input.wallThicknessMm, WALL_MIN, WALL_MAX)
            return ReedmouthBlankResult(
                status = ReedmouthBlankStatus.OVERSIZE,
                repairLevel = ReedmouthRepairLevel.REPAIR,
                lengthMm = safeLength,
                boreMm = safeBore,
                wallMm = safeWall,
                cavityVolumeMm3 = cavityVolume(safeBore, safeLength),
                recovered = ReedmouthBlankStatus.OVERSIZE.recovered,
                issueFields = oversizeFields,
                note = "极巨超上限：疑似量纲错位（厘米 / 英寸录入），已夹到上限待复核"
            )
        }

        // 第六级：任一参数低于下限归极微，逐值夹到下限。
        val undersizeFields = mutableListOf<String>()
        if (input.lengthMm < LENGTH_MIN) undersizeFields.add("length")
        if (input.innerDiameterMm < BORE_MIN) undersizeFields.add("bore")
        if (input.wallThicknessMm < WALL_MIN) undersizeFields.add("wall")
        if (undersizeFields.isNotEmpty()) {
            val safeLength = clamp(input.lengthMm, LENGTH_MIN, LENGTH_MAX)
            val safeBore = clamp(input.innerDiameterMm, BORE_MIN, BORE_MAX)
            val safeWall = clamp(input.wallThicknessMm, WALL_MIN, WALL_MAX)
            return ReedmouthBlankResult(
                status = ReedmouthBlankStatus.UNDERSIZE,
                repairLevel = ReedmouthRepairLevel.REPAIR,
                lengthMm = safeLength,
                boreMm = safeBore,
                wallMm = safeWall,
                cavityVolumeMm3 = cavityVolume(safeBore, safeLength),
                recovered = ReedmouthBlankStatus.UNDERSIZE.recovered,
                issueFields = undersizeFields,
                note = "极微低于下限：疑似小数点错位，已夹到下限待复核"
            )
        }

        // 正常态：三参数都在区间内，直接算容积。
        return ReedmouthBlankResult(
            status = ReedmouthBlankStatus.OK,
            repairLevel = ReedmouthRepairLevel.NONE,
            lengthMm = input.lengthMm,
            boreMm = input.innerDiameterMm,
            wallMm = input.wallThicknessMm,
            cavityVolumeMm3 = cavityVolume(input.innerDiameterMm, input.lengthMm),
            recovered = true,
            issueFields = emptyList(),
            note = "参数在允许区间内"
        )
    }

    /** 便捷重载：散参进兜底流程，与数据类入口同一判定顺序。 */
    fun guard(lengthMm: Double, innerDiameterMm: Double, wallThicknessMm: Double): ReedmouthBlankResult {
        return guard(ReedmouthBlankInput(lengthMm, innerDiameterMm, wallThicknessMm))
    }

    /** 容积公式：内径为零由上游拦截；这里再做一次零防护，避免半径平方出 NaN。 */
    private fun cavityVolume(boreMm: Double, lengthMm: Double): Double {
        if (boreMm <= 0.0 || lengthMm <= 0.0) return 0.0
        val radius = boreMm / 2.0
        return PI * radius * radius * lengthMm
    }

    /** 夹取工具：把数值压到 [low, high] 闭区间，NaN 不进本函数（已在前级清洗）。 */
    private fun clamp(value: Double, low: Double, high: Double): Double {
        if (value < low) return low
        if (value > high) return high
        return value
    }

    /** 问题字段名清单：复测时按字段逐项补量，空清单表示正常件。 */
    fun issueFields(result: ReedmouthBlankResult): List<String> = result.issueFields

    /** 处置等级标签：把枚举翻成工序卡文字，不改变兜底状态判定。 */
    fun repairLabel(result: ReedmouthBlankResult): String = result.repairLevel.label

    /** 是否需要返工复测：处置等级为 RECHECK 或 REPAIR 的件进入待办队列。 */
    fun needsFollowUp(result: ReedmouthBlankResult): Boolean {
        return result.repairLevel == ReedmouthRepairLevel.RECHECK ||
            result.repairLevel == ReedmouthRepairLevel.REPAIR
    }

    /** 字段中文名对照：问题字段回填台账时用中文标签，避免英文键直接上墙。 */
    fun fieldLabel(field: String): String = when (field) {
        "length" -> "管长"
        "bore" -> "内径"
        "wall" -> "壁厚"
        else -> field
    }
}
