package io.legado.app.core.relativity

import kotlin.math.abs

/**
 * 临界点端点锚校验纯 JVM 内核件（W24 交互内核 · 段四）。
 *
 * ## 定位
 *
 * 对三档代表轨道——ISS(400 km) / GPS(20200 km) / GEO(35786 km)——做跨文件逐位一致性校验：
 * satellites.json 装载记录的高度与 clock 四值，必须与 lab.json 的 anchors 块对齐；
 * 不一致即落 [AnchorCheck.Mismatch] 写明分歧字段，缺记录落 [AnchorCheck.Missing]，**不静默放过**。
 *
 * ## 职责边界
 *
 * 本件只比对两份数据包装载后的 DTO，不读盘、不解析 JSON、不内置第二份参考数表；
 * 期望值由接线层从 lab.json anchors 块注入，实测值从 satellites.json 注入。
 * 纯函数：同输入两次校验结论逐位相等；无随机、无时钟。
 */
object LabAnchors {

    /** 高度比对容差（km）：数据包高度字段为一位小数，钳到 1e-6 视为逐位一致。 */
    private const val ALT_EPS_KM: Double = 1e-6

    /** 钟差比对容差（μs/日）：钟差保留四位小数，钳到 1e-4 视为逐位一致。 */
    private const val CLOCK_EPS_US_PER_DAY: Double = 1e-4

    /** 三档锚点次序：ISS 低轨 → GPS MEO → GEO 同步轨道。 */
    val TIER_IDS: List<String> = listOf("iss", "gps", "beidou_geo")

    // ── 入参 DTO ──

    /** satellites.json 装载的一颗锚点星：高度 + 钟差四值。 */
    data class AnchorSatelliteRecord(
        val id: String,
        val altitudeKm: Double,
        val clock: RelativityStageDirector.SatelliteClock,
    )

    /** lab.json anchors 块对应的一档期望：高度 + 狭义 / 广义 / 净差。 */
    data class LabAnchorExpectation(
        val id: String,
        val altitudeKm: Double,
        val netUsPerDay: Double,
        val srUsPerDay: Double,
        val grUsPerDay: Double,
    )

    // ── 出参 ──

    /** 锚点校验结论 sealed：一致 / 分歧 / 缺记录。 */
    sealed class AnchorCheck {
        /** 三字段与高度全部对齐；回带锚点高度与净差供展示层核对。 */
        data class Match(val id: String, val altitudeKm: Double, val netUsPerDay: Double) : AnchorCheck()

        /** 至少一字段分歧；[detail] 逐条列出期望值与实测值。 */
        data class Mismatch(val id: String, val detail: String) : AnchorCheck()

        /** satellites.json 中查不到该锚点星。 */
        data class Missing(val id: String) : AnchorCheck()
    }

    /**
     * 逐档校验。[records] 以卫星 id 为键；[expectations] 同键。返回与 [TIER_IDS] 同序的结论表。
     * 期望缺失视同该档无法核对，落 [AnchorCheck.Mismatch] 说明，不静默跳过。
     */
    fun check(
        records: Map<String, AnchorSatelliteRecord>,
        expectations: Map<String, LabAnchorExpectation>,
    ): List<AnchorCheck> = TIER_IDS.map { id ->
        val record = records[id]
        val expectation = expectations[id]
        when {
            record == null -> AnchorCheck.Missing(id)
            expectation == null -> AnchorCheck.Mismatch(id, "lab.json anchors 缺 $id 期望档，无法核对")
            else -> compare(id, record, expectation)
        }
    }

    // ── 内部 ──

    /** 比对高度与三列钟差；收集全部分歧字段后一并落 Mismatch。 */
    private fun compare(
        id: String,
        record: AnchorSatelliteRecord,
        expectation: LabAnchorExpectation,
    ): AnchorCheck {
        val divergences = mutableListOf<String>()

        if (abs(record.altitudeKm - expectation.altitudeKm) > ALT_EPS_KM) {
            divergences.add("高度 实测 ${record.altitudeKm} km ≠ 期望 ${expectation.altitudeKm} km")
        }
        if (abs(record.clock.refNetUsPerDay - expectation.netUsPerDay) > CLOCK_EPS_US_PER_DAY) {
            divergences.add("净差 实测 ${record.clock.refNetUsPerDay} ≠ 期望 ${expectation.netUsPerDay} μs/日")
        }
        if (abs(record.clock.refSrUsPerDay - expectation.srUsPerDay) > CLOCK_EPS_US_PER_DAY) {
            divergences.add("狭义 实测 ${record.clock.refSrUsPerDay} ≠ 期望 ${expectation.srUsPerDay} μs/日")
        }
        if (abs(record.clock.refGrUsPerDay - expectation.grUsPerDay) > CLOCK_EPS_US_PER_DAY) {
            divergences.add("广义 实测 ${record.clock.refGrUsPerDay} ≠ 期望 ${expectation.grUsPerDay} μs/日")
        }

        return if (divergences.isEmpty()) {
            AnchorCheck.Match(id, record.altitudeKm, record.clock.refNetUsPerDay)
        } else {
            AnchorCheck.Mismatch(id, "$id 锚点分歧：" + divergences.joinToString("；"))
        }
    }
}
