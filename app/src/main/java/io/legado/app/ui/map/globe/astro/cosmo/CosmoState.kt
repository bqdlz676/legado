package io.legado.app.ui.map.globe.astro.cosmo

import kotlin.math.max
import kotlin.math.min

/**
 * N-020 国学宇宙观层 · 帧状态契约（纯 JVM 内核，一次派生全层消费）。
 *
 * 出处：切片-27 §4.6.2（371–383 行，字段逐条对齐）、§4.6.4（385 行，派生签名与幂等）、
 * §4.4 跨态约束 1（348 行，重算逐字段相等）、§4.5（351–364 行，边界降级禁空白态）。
 * 口径：[Companion.derive] 为纯函数——任意 t 直算，拨回任意时刻与首达逐字段相等；所有数值钳制在合法区间，
 * 重复调用幂等。边界结果用 [CosmoResult] 四态表达（Ready / Degraded / Empty / Failed），
 * 不用 null 兜底；可空字段仅为规格明示的一期可空项（hou / hourGanzhi / yueLing / documentaryXiu / todayXiu）。
 * 适用条件：S1 契约产物交 S2 绘制 / S3 卡片 / S4 装配消费；本对象不碰 UI、资源与 Android 框架。
 */
data class CosmoState(
    val utcMillis: Long,
    val solarLongitudeDeg: Double,
    val declinationDeg: Double,
    val jieqi: Jieqi.Jieqi,
    val hou: Jieqi.Hou?,
    val yearGanzhi: String,
    val monthGanzhi: String,
    val dayGanzhi: String,
    val hourGanzhi: String?,
    val reigningElement: Wuxing.Wuxing,
    val yinYangPhase: Float,
    val guaQi: Guaqi.GuaQi,
    val lü: Lüli.Lü,
    val yueLing: Yueling.Yueling?,
    val documentaryXiu: String?,
    val todayXiu: String?,
) {

    /**
     * 边界结果四态（§4.5 禁空白态；§4.4 第 6/7 条空 / 错误降级）。
     * - [Ready] 全字段就绪；
     * - [Degraded] 可派生但有降级项（如公元前年干支回退、今测宿待核），附一行原因；
     * - [Empty] 无可用历法输入（不构造成态）；
     * - [Failed] 常量校验 / 派生失败，附原因，不崩、不留半套叠加。
     */
    sealed interface CosmoResult {
        data class Ready(val state: CosmoState) : CosmoResult
        data class Degraded(val state: CosmoState, val reason: String) : CosmoResult
        data object Empty : CosmoResult
        data class Failed(val reason: String) : CosmoResult
    }

    companion object {

        /** 月建 → 月令月次（与 [Yueling.YUELING_TABLE] 同序；闭合 12 支）。 */
        private val BRANCH_TO_MONTH_NAME: Map<String, String> = mapOf(
            "寅" to "孟春", "卯" to "仲春", "辰" to "季春",
            "巳" to "孟夏", "午" to "仲夏", "未" to "季夏",
            "申" to "孟秋", "酉" to "仲秋", "戌" to "季秋",
            "亥" to "孟冬", "子" to "仲冬", "丑" to "季冬",
        )

        /**
         * 纯函数派生入口（§4.6.4 签名逐字：`fun derive(utcMillis: Long, zoneOffsetHours: Int = 8): CosmoState`）。
         * 幂等：同一 utcMillis 重复派生逐字段相等；数值全部钳制，不抛受控异常之外的错误。
         */
        fun derive(utcMillis: Long, zoneOffsetHours: Int = CosmoParams.DEFAULT_ZONE_OFFSET_HOURS): CosmoState {
            val longitude = Jieqi.solarLongitudeDeg(utcMillis)
            val declination = Jieqi.declinationDeg(longitude)
            val jieqi = Jieqi.jieqiAt(longitude)
            val hou = Jieqi.houOf(jieqi.name)

            val yearGz = GanzhiCosmo.yearGanzhi(utcMillis, zoneOffsetHours)
            val monthGz = GanzhiCosmo.monthGanzhi(utcMillis, zoneOffsetHours)
            val dayGz = GanzhiCosmo.dayGanzhi(utcMillis, zoneOffsetHours)
            val hourGz = GanzhiCosmo.hourGanzhi(utcMillis, zoneOffsetHours)

            val element = Wuxing.reigningElementAt(longitude)
            val guaQi = Guaqi.guaOf(jieqi.monthBranch)
            val monthName = BRANCH_TO_MONTH_NAME[jieqi.monthBranch]
            val yueLing = monthName?.let { Yueling.monthOf(it) }
            val lü = yueLing?.let { Lüli.lüOf(it.monthName) }
                ?: Lüli.lüByName(jieqi.lüName)
                ?: Lüli.LÜ_TABLE.first { it.lüName == "黄钟" }

            val phase = yinYangPhase(declination)

            return CosmoState(
                utcMillis = utcMillis,
                solarLongitudeDeg = longitude,
                declinationDeg = declination,
                jieqi = jieqi,
                hou = hou,
                yearGanzhi = yearGz,
                monthGanzhi = monthGz,
                dayGanzhi = dayGz,
                hourGanzhi = hourGz,
                reigningElement = element,
                yinYangPhase = phase,
                guaQi = guaQi,
                lü = lü,
                yueLing = yueLing,
                documentaryXiu = yueLing?.documentaryXiu,
                todayXiu = yueLing?.todayXiu,
            )
        }

        /**
         * 派生并按四态收口（§4.5 边界迂回）。
         * 公元前年干支取不到记 Degraded；常量表缺行记 Failed；非法极端时刻记 Empty。
         */
        fun deriveResult(utcMillis: Long, zoneOffsetHours: Int = CosmoParams.DEFAULT_ZONE_OFFSET_HOURS): CosmoResult {
            if (utcMillis == Long.MIN_VALUE || utcMillis == Long.MAX_VALUE) return CosmoResult.Empty
            val state = try {
                derive(utcMillis, zoneOffsetHours)
            } catch (t: Throwable) {
                return CosmoResult.Failed(t.message ?: "cosmo derive failed")
            }
            val reasons = mutableListOf<String>()
            if (state.yearGanzhi.isEmpty()) reasons += "公元前纪年年干支回退，历法牌隐藏年干支行"
            if (state.todayXiu == null) reasons += "今测宿距度插值精度不足，标今测待核"
            return when {
                reasons.isEmpty() -> CosmoResult.Ready(state)
                else -> CosmoResult.Degraded(state, reasons.joinToString("；"))
            }
        }

        /**
         * 阴阳相位：冬至赤纬最低 → 0，夏至赤纬最高 → 1（§4.6.2.8）。
         * 以历算倾角 23.44° 归一；结果钳制 [0,1]，幂等。
         */
        private fun yinYangPhase(declinationDeg: Double): Float {
            val tilt = CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG
            val raw = ((declinationDeg + tilt) / (2.0 * tilt)).coerceIn(0.0, 1.0)
            return min(max(raw, 0.0), 1.0).toFloat()
        }
    }
}
