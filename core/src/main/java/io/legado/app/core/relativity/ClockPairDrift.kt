package io.legado.app.core.relativity

import kotlin.math.abs

/**
 * 双钟漂移序列纯 JVM 内核件（W24 交互内核 · 段二）。
 *
 * ## 定位
 *
 * 给定一段 utcMillis 区间与采样步长，产出「地面手机钟读数 vs 卫星钟读数」两条累计漂移序列
 * （单位 μs），供实验室双钟面并排走动演示。本件不读系统时钟：起点 / 终点一律由调用方传入。
 *
 * ## 两路严格隔离（R2 口径红线：晶振漂移禁止计入相对论数值）
 *
 * - **卫星钟相对论一路**：只按净日差 [ClockPairDriftRequest.satelliteNetUsPerDay] 随时间累计，
 *   不含任何手机晶振项。
 * - **手机晶振一路**：只按可选 [ClockPairDriftRequest.phonePpm] 随时间累计，单独成列，
 *   **不与相对论项相加**；地面参考钟本身相对论偏移为 0，故地面钟累计漂移等于晶振一路。
 * - 两路在 [DriftSample] 中分字段陈列，UI 分栏展示；合并相加归展示层自行决定，本件不代加。
 *
 * ## 量级与可辨性
 *
 * 相对论量级为 μs/日，肉眼与普通秒表不可辨；[NAKED_EYE_THRESHOLD_US]（1 ms）是 UI 判定
 * 常数（不是物理常数）：累计相对论偏移低于此线即判肉眼不可见，需 GPS 授时 1PPS 比对才能测出。
 *
 * 确定性：同输入两次累计逐样本相等；无随机、无时钟、无可变全局态。
 */
object ClockPairDrift {

    /** 一天毫秒数（86400 s）。 */
    private const val MILLIS_PER_DAY: Double = 86_400_000.0

    /** 一秒毫秒数。 */
    private const val MILLIS_PER_SECOND: Double = 1_000.0

    /**
     * 肉眼 / 普通秒表可辨阈值 1000 μs（1 ms）。
     * 依据 observer_runtime.json「相对论量级 μs/日，肉眼与普通秒表不可辨」；纯展示判定线。
     */
    const val NAKED_EYE_THRESHOLD_US: Double = 1_000.0

    // ── 入参 / 出参 DTO ──

    /**
     * 双钟漂移请求。
     * @param startUtcMillis 区间起点（毫秒，调用方时钟传入）。
     * @param endUtcMillis 区间终点（毫秒）；早于起点返回空序列兜底，不崩溃。
     * @param tickMillis 采样步长（毫秒）；必须 >0，否则返回空序列兜底。
     * @param satelliteNetUsPerDay 卫星钟相对地面参考钟净日差（取自 clock.refNetUsPerDay）。
     * @param phonePpm 手机晶振频偏（ppm）；null 或 0 表示不模拟晶振漂移。
     */
    data class ClockPairDriftRequest(
        val startUtcMillis: Long,
        val endUtcMillis: Long,
        val tickMillis: Long,
        val satelliteNetUsPerDay: Double,
        val phonePpm: Double? = null,
    )

    /**
     * 单个采样点。[groundClockDriftUs] 为地面手机钟累计漂移（仅晶振一路）；
     * [satelliteRelativityDriftUs] 为卫星钟相对论累计漂移（仅净差一路）；
     * [phoneCrystalDriftUs] 与地面钟同源单列，便于 UI 把晶振提示与相对论数值分栏。
     */
    data class DriftSample(
        val elapsedMillis: Long,
        val groundClockDriftUs: Double,
        val satelliteRelativityDriftUs: Double,
        val phoneCrystalDriftUs: Double,
    )

    /** 累计漂移序列产物：样本表 + 末点两路偏移 + 肉眼可辨判定。 */
    data class DriftSeries(
        val samples: List<DriftSample>,
        val visibleRelativityDriftUs: Double,
        val phoneCrystalDriftUs: Double,
        val nakedEyeThresholdUs: Double,
        val visibleToNakedEye: Boolean,
    )

    // ── 入口 ──

    /**
     * 计算双钟累计漂移序列。区间非法（终点早于起点、步长非正）返回空序列与零值兜底；
     * 非有限净日差 / ppm 按 0 收敛，不产出 NaN 样本。
     */
    fun drift(request: ClockPairDriftRequest): DriftSeries {
        val elapsed = request.endUtcMillis - request.startUtcMillis
        if (elapsed <= 0L || request.tickMillis <= 0L) {
            return emptySeries()
        }
        val net = request.satelliteNetUsPerDay.takeIf { it.isFinite() } ?: 0.0
        val ppm = (request.phonePpm ?: 0.0).takeIf { it.isFinite() } ?: 0.0

        val count = (elapsed / request.tickMillis).toInt() + 1
        val samples = ArrayList<DriftSample>(count)
        var lastRel = 0.0
        var lastPhone = 0.0
        for (i in 0 until count) {
            val offset = (i * request.tickMillis).coerceAtMost(elapsed)
            val elapsedDays = offset / MILLIS_PER_DAY
            val elapsedSeconds = offset / MILLIS_PER_SECOND
            // 相对论一路：净日差 × 已过天数；晶振一路：ppm × 已过秒数（ppm·s = μs）。
            val rel = net * elapsedDays
            val phone = ppm * elapsedSeconds
            lastRel = rel
            lastPhone = phone
            samples.add(
                DriftSample(
                    elapsedMillis = offset,
                    groundClockDriftUs = phone,
                    satelliteRelativityDriftUs = rel,
                    phoneCrystalDriftUs = phone,
                ),
            )
        }
        return DriftSeries(
            samples = samples,
            visibleRelativityDriftUs = lastRel,
            phoneCrystalDriftUs = lastPhone,
            nakedEyeThresholdUs = NAKED_EYE_THRESHOLD_US,
            visibleToNakedEye = abs(lastRel) >= NAKED_EYE_THRESHOLD_US,
        )
    }

    /** 非法区间 / 步长的兜底空序列：零值、不可见，不抛异常。 */
    private fun emptySeries(): DriftSeries = DriftSeries(
        samples = emptyList(),
        visibleRelativityDriftUs = 0.0,
        phoneCrystalDriftUs = 0.0,
        nakedEyeThresholdUs = NAKED_EYE_THRESHOLD_US,
        visibleToNakedEye = false,
    )
}
