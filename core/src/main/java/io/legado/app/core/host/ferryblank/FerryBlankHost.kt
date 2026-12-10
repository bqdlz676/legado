package io.legado.app.core.host.ferryblank

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// 退化兜底宿主：吃任意型线输入，六类退化各返确定报告，不返 null、不抛异常。
// 适用条件：注记层在数据缺失、断网补采、脏值回灌等边界场景下先拿兜底对象占位，
// 后续补到新数据再重新评估；本宿主不做修复，只做归因与保底。
class FerryBlankHost {

    // 主入口：按固定优先级归因，先采样层后退尺寸层；每一档都给有限兜底指标。
    fun evaluate(input: FerryBlankInput): FerryBlankReport {
        val l = input.length
        val b = input.beam
        val t = input.draft

        // 空序列最先归因：没有采样点时尺寸数值再完整也画不出型线。
        if (input.samples.isEmpty()) {
            return blankReport(BlankKind.EMPTY_HULL, "型线采样序列为空，留占位不绘面")
        }
        // 单点次之：一个点连不成型线轮廓，与空序列分开计数便于定位采集断点。
        if (input.samples.size == 1) {
            return blankReport(BlankKind.SINGLE_POINT, "仅一个采样点，构不成型线")
        }
        // 全 NaN 优先于零吃水：NaN 是脏值，不能被零值比较盖过而误判成吃水退化。
        if (l.isNaN() || b.isNaN() || t.isNaN()) {
            return blankReport(BlankKind.ALL_NAN, "尺寸含 NaN，指标无法计算")
        }
        // 吃水为零：船浮于水面之上，稳性口径退化，单列一档提示补采吃水。
        if (t == 0.0) {
            return blankReport(BlankKind.ZERO_DRAFT, "吃水为零，型线浮于基线之上")
        }
        // 极巨：含无穷大或超过量级阈值，多半是单位错配（米看成千米），先标灰不缩放。
        if (l.isInfinite() || b.isInfinite() || t.isInfinite() ||
            abs(l) > HUGE_VALUE || abs(b) > HUGE_VALUE || abs(t) > HUGE_VALUE
        ) {
            return blankReport(BlankKind.HUGE, "尺寸极巨或无穷，疑单位错配")
        }
        // 极微：尺寸为正但小于量级阈值，多半是缩放残留，兜底给零不参与排序。
        if (abs(l) < TINY_VALUE || abs(b) < TINY_VALUE || abs(t) < TINY_VALUE) {
            return blankReport(BlankKind.TINY, "尺寸极微，低于可分辨阈值")
        }

        // 正常对照档：尺寸通过退化检测，按经验式给出长宽比与方形系数兜底值。
        val aspect = safeRatio(l, b)
        val cb = clamp(0.40 + 0.02 * safeRatio(b, t), CB_MIN, CB_MAX)
        return FerryBlankReport(
            kind = BlankKind.NORMAL,
            isValid = true,
            fallbackAspect = aspect,
            fallbackBlock = cb,
            reason = "型线可用"
        )
    }

    // 兜底比值：分母非正或为零时返回 0，避免除零污染后续统计。
    private fun safeRatio(numerator: Double, denominator: Double): Double {
        if (denominator <= 0.0 || denominator.isNaN() || denominator.isInfinite()) return 0.0
        if (numerator.isNaN() || numerator.isInfinite()) return 0.0
        return clamp(numerator / denominator, 0.0, ASPECT_MAX)
    }

    // 退化报告工厂：兜底指标一律置零，保证下游拿到的是有限确定对象。
    private fun blankReport(kind: BlankKind, reason: String): FerryBlankReport {
        return FerryBlankReport(
            kind = kind,
            isValid = false,
            fallbackAspect = 0.0,
            fallbackBlock = 0.0,
            reason = reason
        )
    }

    // 是否可补采恢复：单点、零吃水、极微属于采样不足，补采即可复算；
    // 空型线、全 NaN、极巨多为数据源故障，需先修上游。
    fun isRecoverable(kind: BlankKind): Boolean {
        return kind == BlankKind.SINGLE_POINT ||
            kind == BlankKind.ZERO_DRAFT ||
            kind == BlankKind.TINY
    }

    // 一句话描述：退化类型加归因理由，供侧栏占位提示直接展示。
    fun describe(report: FerryBlankReport): String {
        return "${report.kind.label}：${report.reason}"
    }

    private fun clamp(value: Double, lo: Double, hi: Double): Double {
        return min(max(value, lo), hi)
    }

    // 修复提示文案：按退化类型给出下一步动作，供补采队列直接展示。
    fun repairHint(kind: BlankKind): String {
        return when (kind) {
            BlankKind.EMPTY_HULL -> "重新拉取型线采样序列"
            BlankKind.SINGLE_POINT -> "补采相邻型线站线"
            BlankKind.ZERO_DRAFT -> "补测吃水深度"
            BlankKind.ALL_NAN -> "检查上游数据源脏值"
            BlankKind.HUGE -> "核查尺寸单位是否错配"
            BlankKind.TINY -> "核查缩放系数是否残留"
            BlankKind.NORMAL -> "无需修复"
        }
    }

    // 修复优先级映射：空型线、全 NaN、极巨归 P1 修数据源；单点、零吃水、极微归 P2 补采；正常归 P3。
    fun repairPriority(kind: BlankKind): RepairPriority {
        return when (kind) {
            BlankKind.EMPTY_HULL, BlankKind.ALL_NAN, BlankKind.HUGE -> RepairPriority.P1_SOURCE
            BlankKind.SINGLE_POINT, BlankKind.ZERO_DRAFT, BlankKind.TINY -> RepairPriority.P2_RESAMPLE
            BlankKind.NORMAL -> RepairPriority.P3_OBSERVE
        }
    }

    // 量级标记文本：与修复提示分开，供图例按量级上色。
    fun magnitudeBand(input: FerryBlankInput): String {
        if (input.length.isNaN() || input.beam.isNaN() || input.draft.isNaN()) return BlankKind.ALL_NAN.label
        if (abs(input.length) > HUGE_VALUE || abs(input.beam) > HUGE_VALUE || abs(input.draft) > HUGE_VALUE) {
            return BlankKind.HUGE.label
        }
        if (abs(input.length) < TINY_VALUE || abs(input.beam) < TINY_VALUE || abs(input.draft) < TINY_VALUE) {
            return BlankKind.TINY.label
        }
        return BlankKind.NORMAL.label
    }

    // 尺寸问题计数：统计 NaN、无穷、非正各有几处，问题多的样本优先退回上游。
    fun dimensionIssueCount(input: FerryBlankInput): Int {
        var issues = 0
        for (value in listOf(input.length, input.beam, input.draft)) {
            if (value.isNaN() || value.isInfinite() || value <= 0.0) issues += 1
        }
        return issues
    }

    // 是否退化：报告不可用即退化，注记层据此决定画占位还是画正式型线。
    fun isDegraded(report: FerryBlankReport): Boolean {
        return !report.isValid
    }

    // 兜底指标束：复用评估结果，把长宽比、方形系数、稳性指数与量级打包。
    // 退化样本稳性指数兜底为零，不参与稳性排序。
    fun fallbackBundle(input: FerryBlankInput): FallbackBundle {
        val report = evaluate(input)
        val stability = if (report.isValid) STABILITY_FALLBACK else 0.0
        return FallbackBundle(
            aspect = report.fallbackAspect,
            block = report.fallbackBlock,
            stability = stability,
            magnitude = magnitudeBand(input)
        )
    }

    // 严重度排序：P1 类退化排前面，数值越小越优先处理；正常档排最后。
    fun severityRank(kind: BlankKind): Int {
        return when (repairPriority(kind)) {
            RepairPriority.P1_SOURCE -> 0
            RepairPriority.P2_RESAMPLE -> 1
            RepairPriority.P3_OBSERVE -> 2
        }
    }

    companion object {
        // 极巨阈值：米级船长超过一百万视为量级错配；极微阈值：小于一百万分之一视为缩放残留。
        private const val HUGE_VALUE = 1.0e6
        private const val TINY_VALUE = 1.0e-6
        private const val ASPECT_MAX = 20.0
        private const val CB_MIN = 0.30
        private const val CB_MAX = 0.95
        private const val STABILITY_FALLBACK = 0.20
    }
}
