package io.legado.app.core.host.duskform

import io.legado.app.core.host.duskform.SolarFormConst.DAY_MINUTES
import io.legado.app.core.host.duskform.SolarFormConst.TOLERANCE
import io.legado.app.core.host.duskform.SolarFormConst.TWILIGHT_DEGREE

/**
 * 形态分析 Host：纯数学计算，不依赖 java.time 与任何平台类型。
 * 适用条件：输入为一日内若干（分钟, 高度角）采样；越界入参一律返回错误码结果，不抛异常。
 */
class SolarFormHost {

    /**
     * 合法性校验：按写死顺序返回首个命中的错误码；全部通过返回 null。
     * 顺序固定为 空列表 → 分钟越界 → 重复分钟 → 全 NaN，便于测试逐类覆盖。
     */
    private fun validate(samples: List<SolarSample>): SolarFormCode? {
        if (samples.isEmpty()) return SolarFormCode.EMPTY
        for (s in samples) {
            if (s.minute < 0 || s.minute >= DAY_MINUTES) return SolarFormCode.MINUTE_OUT_OF_RANGE
        }
        val minuteSet = HashSet<Int>()
        for (s in samples) {
            if (!minuteSet.add(s.minute)) return SolarFormCode.DUPLICATE_MINUTE
        }
        if (samples.all { !it.altitude.isFinite() }) return SolarFormCode.ALL_NAN
        return null
    }

    /**
     * 主入口：先校验，再在有效样本上计算昼长、最大高度角时刻与晨昏分界。
     * 校验命中即返回对应错误码的兜底结果，不再继续计算。
     */
    fun analyze(samples: List<SolarSample>): SolarFormResult {
        val invalid = validate(samples)
        if (invalid != null) {
            return SolarFormResult(invalid, 0, Double.NaN, -1, -1, -1, 0, messageOf(invalid))
        }
        val valid = samples.filter { it.altitude.isFinite() }
        val above = valid.filter { it.altitude > 0.0 }
        val dayLength = dayLengthOf(above, valid.size)
        val maxSample = maxSampleOf(valid)
        val twilight = valid.filter { it.altitude >= TWILIGHT_DEGREE }
        val dawn = if (twilight.isEmpty()) -1 else twilight.minOf { it.minute }
        val dusk = if (twilight.isEmpty()) -1 else twilight.maxOf { it.minute }
        return SolarFormResult(
            SolarFormCode.OK,
            dayLength,
            maxSample.altitude,
            maxSample.minute,
            dawn,
            dusk,
            valid.size,
            "形态分析完成"
        )
    }

    /**
     * 详细入口：在基础指标上补充边界结构、走势、昼段样本数与蒙影时长。
     * 供时段画像使用；非法入参返回带错误码的兜底详细结果。
     */
    fun analyzeDetail(samples: List<SolarSample>): SolarFormDetail {
        val invalid = validate(samples)
        if (invalid != null) {
            val emptyBoundary = SolarFormBoundary(-1, -1, -1, -1)
            return SolarFormDetail(
                invalid, emptyBoundary, 0, Double.NaN, -1,
                SolarTrend.UNKNOWN, 0, 0, 0, messageOf(invalid)
            )
        }
        val valid = samples.filter { it.altitude.isFinite() }.sortedBy { it.minute }
        val above = valid.filter { it.altitude > 0.0 }
        val twilight = valid.filter { it.altitude >= TWILIGHT_DEGREE }
        val maxSample = maxSampleOf(valid)
        val boundary = SolarFormBoundary(
            dawnTwilight = if (twilight.isEmpty()) -1 else twilight.minOf { it.minute },
            dayStart = if (above.isEmpty()) -1 else above.minOf { it.minute },
            dayEnd = if (above.isEmpty()) -1 else above.maxOf { it.minute },
            duskTwilight = if (twilight.isEmpty()) -1 else twilight.maxOf { it.minute }
        )
        val trend = trendOf(valid)
        val twilightMinutes = twilightSpan(boundary)
        return SolarFormDetail(
            SolarFormCode.OK,
            boundary,
            dayLengthOf(above, valid.size),
            maxSample.altitude,
            maxSample.minute,
            trend,
            above.size,
            twilightMinutes,
            valid.size,
            "形态详细分析完成"
        )
    }

    /** 昼长推算：无高于地平线样本记 0；全部高于地平线按极昼取满一日；否则取首末跨度。 */
    private fun dayLengthOf(above: List<SolarSample>, validCount: Int): Int {
        if (above.isEmpty()) return 0
        // 极昼按多条样本全部高于地平线判定；单点采样不构成极昼，昼长记 0。
        if (above.size == validCount && validCount > 1) return DAY_MINUTES
        return above.maxOf { it.minute } - above.minOf { it.minute }
    }

    /** 最大高度角样本：数值最大者优先；等值保留较早分钟，保证结果确定可复现。 */
    private fun maxSampleOf(valid: List<SolarSample>): SolarSample {
        var maxSample = valid[0]
        for (s in valid) {
            if (s.altitude > maxSample.altitude ||
                (s.altitude == maxSample.altitude && s.minute < maxSample.minute)
            ) {
                maxSample = s
            }
        }
        return maxSample
    }

    /** 走势判定：首末有效样本对比；单点记 UNKNOWN；容差内相等记 FLAT。 */
    private fun trendOf(valid: List<SolarSample>): SolarTrend {
        if (valid.isEmpty()) return SolarTrend.UNKNOWN
        if (valid.size == 1) return SolarTrend.UNKNOWN
        val first = valid.first().altitude
        val last = valid.last().altitude
        return when {
            last - first > TOLERANCE -> SolarTrend.RISING
            first - last > TOLERANCE -> SolarTrend.FALLING
            else -> SolarTrend.FLAT
        }
    }

    /** 蒙影总时长：晨蒙段加暮蒙段；边界缺失或逆序时对应段记 0。 */
    private fun twilightSpan(b: SolarFormBoundary): Int {
        val dawn = spanOrZero(b.dawnTwilight, b.dayStart)
        val dusk = spanOrZero(b.dayEnd, b.duskTwilight)
        return dawn + dusk
    }

    /** 通用跨度换算：边界缺失或逆序时归零，避免负时长。 */
    private fun spanOrZero(from: Int, to: Int): Int {
        if (from < 0 || to < 0 || to < from) return 0
        return to - from
    }

    /** 错误码对应中文说明，便于结果落盘与上层展示。 */
    private fun messageOf(code: SolarFormCode): String = when (code) {
        SolarFormCode.EMPTY -> "采样为空"
        SolarFormCode.ALL_NAN -> "高度角全为 NaN"
        SolarFormCode.MINUTE_OUT_OF_RANGE -> "分钟越界"
        SolarFormCode.DUPLICATE_MINUTE -> "重复分钟"
        SolarFormCode.OK -> "形态分析完成"
    }
}
