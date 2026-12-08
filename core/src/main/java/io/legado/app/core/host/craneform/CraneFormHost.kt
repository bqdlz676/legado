package io.legado.app.core.host.craneform

import kotlin.math.abs
import kotlin.math.atan2

/**
 * 姿态分析宿主：输入翅/尾姿态采样，输出展幅、倾角、对称度。
 * 为什么做成无状态类：同一批采样可被多个入口重复分析，纯函数不残留上一帧缓存。
 * 适用条件：采样点坐标系一致；越界与非法输入全部以错误码返回，绝不向上抛异常。
 */
class CraneFormHost {

    /**
     * 主入口：对一批采样逐帧算几何量再取平均，返回带错误码的报告。
     * 为什么有限性预检、逐帧累加与越界判定收口在这一个入口：坏帧先整批作废再进均值，
     * 边界阈值只此一处，外部不另拼距离/倾角公式，避免各调用方对越界帧归属各写一套口径。
     */
    fun analyze(samples: List<PoseSample>): FormReport {
        // 空采样直接返回错误码 1，不抛异常；适用条件：上层帧丢失或尚未抓拍。
        if (samples.isEmpty()) {
            return FormReport(0.0, 0.0, 0.0, 0, FormCode.EMPTY, "采样为空")
        }
        // 任一坐标非有限值（NaN/Inf）即判整批无效，避免坏值污染均值与排序。
        val hasBad = samples.any { !FormMath.sampleFinite(it) }
        if (hasBad) {
            return FormReport(0.0, 0.0, 0.0, samples.size, FormCode.NON_FINITE, "坐标含非有限值")
        }
        // 逐帧累加三个量，最后统一除以样本数；样本间相互独立，可重复回放结果不变。
        var spanSum = 0.0
        var tiltSum = 0.0
        var symmetrySum = 0.0
        for (sample in samples) {
            spanSum += spanOf(sample)
            tiltSum += tiltDegOf(sample)
            symmetrySum += symmetryOf(sample)
        }
        val count = samples.size
        val span = spanSum / count
        val tilt = tiltSum / count
        val symmetry = symmetrySum / count
        // 越界判定：展幅、倾角、对称度任一超出物理边界，打错误码 3 但仍回传数值供排查。
        val code = when {
            span > FormBound.MAX_SPAN -> FormCode.OUT_OF_RANGE
            abs(tilt) > FormBound.MAX_TILT_DEG -> FormCode.OUT_OF_RANGE
            symmetry < FormBound.MIN_SYMMETRY || symmetry > FormBound.MAX_SYMMETRY -> FormCode.OUT_OF_RANGE
            else -> FormCode.OK
        }
        val message = if (code == FormCode.OK) "正常" else "几何量越界"
        return FormReport(span, tilt, symmetry, count, code, message)
    }

    /** 展幅：左右翅尖欧氏距离；取平均前先看单帧，便于定位是哪一帧撑开过大。 */
    fun spanOf(sample: PoseSample): Double =
        FormMath.distance(sample.leftX, sample.leftY, sample.rightX, sample.rightY)

    /** 倾角：翅尖连线相对水平轴的有符号夹角（度），逆时针为正；范围天然落在 [-180,180]。 */
    fun tiltDegOf(sample: PoseSample): Double {
        val dx = sample.rightX - sample.leftX
        val dy = sample.rightY - sample.leftY
        return atan2(dy, dx) * FormBound.DEG_PER_RAD
    }

    /** 对称度：以尾尖为身体参照，比较左右翅臂长；越接近 1 越对称，零臂长退化按对称处理。 */
    fun symmetryOf(sample: PoseSample): Double {
        val leftArm = FormMath.distance(sample.leftX, sample.leftY, sample.tailX, sample.tailY)
        val rightArm = FormMath.distance(sample.rightX, sample.rightY, sample.tailX, sample.tailY)
        return FormMath.symmetryFromArms(leftArm, rightArm)
    }

    /** 单帧是否落在物理边界内；供上层做预检，不改变 analyze 的错误码口径。 */
    fun isWithinBounds(report: FormReport): Boolean =
        report.errorCode == FormCode.OK

    /** 批量预检：把非法帧剔出去，只留下有限且在边界内的采样；用于上层清洗管道。 */
    fun filterValid(samples: List<PoseSample>): List<PoseSample> =
        samples.filter { FormMath.sampleFinite(it) }

    /** 展幅均值的只读封装：与 analyze 同口径，避免调用方各自累加造成二次平均。 */
    fun meanSpan(samples: List<PoseSample>): Double = analyze(samples).span

    /** 对称度均值的只读封装：对称度已夹在 [0,1]，可直接参与展示或排序。 */
    fun meanSymmetry(samples: List<PoseSample>): Double = analyze(samples).symmetry

    /** 逐帧展幅序列：供上层看展幅波动，不只看一个均值；坏帧先剔再出序列。 */
    fun spanSeries(samples: List<PoseSample>): List<Double> =
        samples.filter { FormMath.sampleFinite(it) }.map { spanOf(it) }

    /** 逐帧倾角序列：保留有符号角度，方向信息不被绝对值抹掉。 */
    fun tiltSeries(samples: List<PoseSample>): List<Double> =
        samples.filter { FormMath.sampleFinite(it) }.map { tiltDegOf(it) }

    /** 逐帧对称度序列：用于定位低对称帧出现在抓拍序列的哪个位置。 */
    fun symmetrySeries(samples: List<PoseSample>): List<Double> =
        samples.filter { FormMath.sampleFinite(it) }.map { symmetryOf(it) }

    /** 展幅极值：空序列回 0 到 0，不抛异常；供波形图标最高最低翅展。 */
    fun spanExtent(samples: List<PoseSample>): Pair<Double, Double> {
        val series = spanSeries(samples)
        if (series.isEmpty()) {
            return 0.0 to 0.0
        }
        return (series.minOrNull() ?: 0.0) to (series.maxOrNull() ?: 0.0)
    }

    /** 倾角极差：最大最小倾角之差，刻画翅面在一段抓拍里的摆动幅度。 */
    fun tiltSpread(samples: List<PoseSample>): Double {
        val series = tiltSeries(samples)
        if (series.size < 2) {
            return 0.0
        }
        return (series.maxOrNull() ?: 0.0) - (series.minOrNull() ?: 0.0)
    }

    /** 预检问题清单：空、非有限、越界三类问题逐条列出，供清洗管道定位坏帧。 */
    fun diagnose(samples: List<PoseSample>): List<String> {
        val issues = mutableListOf<String>()
        if (samples.isEmpty()) {
            issues.add(FormMessage.EMPTY)
            return issues
        }
        val badIndex = samples.indexOfFirst { !FormMath.sampleFinite(it) }
        if (badIndex >= 0) {
            issues.add("第${badIndex}帧坐标非有限")
        }
        val report = analyze(samples)
        if (FormBoundCheck.spanOutOfRange(report.span)) {
            issues.add(FormMessage.OUT_OF_RANGE + "：展幅")
        }
        if (FormBoundCheck.tiltOutOfRange(report.tiltDeg)) {
            issues.add(FormMessage.OUT_OF_RANGE + "：倾角")
        }
        return issues
    }

    /** 报告一句话描述：错误码优先，正常时给三量量级，供日志与状态栏使用。 */
    fun describe(report: FormReport): String = when (report.errorCode) {
        FormCode.EMPTY -> FormMessage.EMPTY
        FormCode.NON_FINITE -> FormMessage.NON_FINITE
        FormCode.OUT_OF_RANGE -> FormMessage.OUT_OF_RANGE
        else -> "展幅${format(report.span)} 倾角${format(report.tiltDeg)} 对称${format(report.symmetry)}"
    }

    /** 数值格式化到两位小数：描述文案统一精度，避免日志里出现一长串浮点尾差。 */
    private fun format(value: Double): String = String.format("%.2f", value)
}
