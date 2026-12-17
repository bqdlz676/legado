package io.legado.app.core.topic.satellite

import kotlin.math.PI
import kotlin.math.cbrt
import kotlin.math.pow

/**
 * TLE 两行根数解析（纯 JVM，不读盘、不联网、不引日期库）。
 *
 * 列位按 CCSDS：L1 19–20 两位年、21–32 年积日；L2 9–16 倾角、18–25 升交点赤经、
 * 27–33 偏心率（省略前导小数点）、35–42 近地点幅角、44–51 平近点角、53–63 平均角速度（圈/天）。
 * 行数不足 / 行号不符 / 非数值 / 越界一律返回 null，不抛异常、不留半成品根数。
 */
object TleParser {

    private const val LINE_WIDTH = 69
    private const val MILLIS_PER_DAY = 86_400_000L

    /**
     * 解析结果（不可变）。
     *
     * @param catalog 目录编号（L1 3–7 列），仅溯源用
     * @param epochUtcMillis 历元 UTC 毫秒戳（epoch 1970-01-01）
     */
    data class TleElements(
        val catalog: String,
        val epochUtcMillis: Long,
        val epochYear: Int,
        val epochDayOfYear: Double,
        val inclinationDeg: Double,
        val raanDeg: Double,
        val eccentricity: Double,
        val argPerigeeDeg: Double,
        val meanAnomalyDeg: Double,
        val meanMotionRevPerDay: Double,
    ) {
        /** n（rad/s）= n[圈/天] · 2π / 86400。 */
        val meanMotionRadPerSec: Double
            get() = meanMotionRevPerDay * 2.0 * PI / 86_400.0

        /** 半长轴 a（km）= (μ/n²)^(1/3)，μ 回源 observer_runtime.json。 */
        val semiMajorAxisKm: Double
            get() = cbrt(SatelliteOrbitMath.GM_KM3_PER_S2 / meanMotionRadPerSec.pow(2.0))

        /** 转成与离线根数同口径的 [OrbitalElements]。 */
        fun toOrbitalElements(): OrbitalElements = OrbitalElements.of(
            aKm = semiMajorAxisKm,
            e = eccentricity,
            iDeg = inclinationDeg,
            raanDeg = raanDeg,
            argpDeg = argPerigeeDeg,
            m0Deg = meanAnomalyDeg,
            epochUtcMillis = epochUtcMillis,
        )
    }

    /** 解析 TLE 文本；允许上方带卫星名行（取末两数据行），任一缺陷返回 null。 */
    fun parse(text: String): TleElements? {
        val lines = text.split('\n').map { it.trimEnd() }.filter { it.isNotBlank() }
        if (lines.size < 2) return null
        val l1 = lines[lines.size - 2].padEnd(LINE_WIDTH)
        val l2 = lines[lines.size - 1].padEnd(LINE_WIDTH)
        if (l1[0] != '1' || l2[0] != '2') return null

        val catalog = l1.substring(2, 7).trim()
        val epochYear = l1.substring(18, 20).toIntOrNull() ?: return null
        val epochDay = l1.substring(20, 32).toDoubleOrNull() ?: return null
        val inclination = l2.substring(8, 16).toDoubleOrNull() ?: return null
        val raan = l2.substring(17, 25).toDoubleOrNull() ?: return null
        val eccentricity = parseEcc(l2.substring(26, 33)) ?: return null
        val argPerigee = l2.substring(34, 42).toDoubleOrNull() ?: return null
        val meanAnomaly = l2.substring(43, 51).toDoubleOrNull() ?: return null
        val meanMotion = l2.substring(52, 63).toDoubleOrNull() ?: return null

        if (epochYear !in 0..99) return null
        if (epochDay < 1.0 || epochDay > 366.99999) return null
        if (!inclination.isFinite() || inclination < 0.0 || inclination > 180.0) return null
        if (!raan.isFinite() || raan < 0.0 || raan >= 360.0) return null
        if (!eccentricity.isFinite() || eccentricity < 0.0 || eccentricity >= 1.0) return null
        if (!argPerigee.isFinite() || argPerigee < 0.0 || argPerigee >= 360.0) return null
        if (!meanAnomaly.isFinite() || meanAnomaly < 0.0 || meanAnomaly >= 360.0) return null
        if (!meanMotion.isFinite() || meanMotion <= 0.0) return null

        val year = 2000 + epochYear
        return TleElements(
            catalog = catalog,
            epochUtcMillis = epochMillis(year, epochDay),
            epochYear = year,
            epochDayOfYear = epochDay,
            inclinationDeg = inclination,
            raanDeg = raan,
            eccentricity = eccentricity,
            argPerigeeDeg = argPerigee,
            meanAnomalyDeg = meanAnomaly,
            meanMotionRevPerDay = meanMotion,
        )
    }

    /** e 列省略前导小数点：`0000721` → 0.0000721；空白按 0。 */
    private fun parseEcc(raw: String): Double? {
        val trimmed = raw.trim()
        return if (trimmed.isEmpty()) 0.0 else ("0.$trimmed").toDoubleOrNull()
    }

    /** 年积日（1 起算，含小数）→ UTC 毫秒戳；纯算术，不引日期库。 */
    private fun epochMillis(year: Int, dayOfYear: Double): Long {
        var daysBeforeYear = 0L
        for (y in 1970 until year) daysBeforeYear += if (isLeap(y)) 366 else 365
        val zeroBased = dayOfYear - 1.0
        val wholeDays = zeroBased.toLong()
        val fracMillis = ((zeroBased - wholeDays) * MILLIS_PER_DAY).toLong()
        return (daysBeforeYear + wholeDays) * MILLIS_PER_DAY + fracMillis.coerceAtLeast(0L)
    }

    private fun isLeap(year: Int): Boolean =
        year % 4 == 0 && year % 100 != 0 || year % 400 == 0
}
