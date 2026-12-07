package io.legado.app.core.host.shardblank

import kotlin.math.PI
import kotlin.math.min

// 宿主层：六种坏输入逐一归类，每类都回传确定快照；不抛异常、不留 null 字段。
// 为什么先分类再算派生量：坏输入一旦进入乘除（除零、Inf 放大）就会污染结果，
// 所以分类命中即走保守零值分支，不继续几何推算。

/** 最小砌筑下限：与窑体包同一口径，低于此值归极微。 */
private const val MIN_DIM: Double = 1.0

/** 工程上限：高于此值归极巨。 */
private const val MAX_DIM: Double = 100000.0

/** 应力归一参考：正常路径拱顶应力指数的除数。 */
private const val STRESS_REFERENCE: Double = 100.0

/** 空态宿主：resolve 永远出快照，evaluate 再把快照翻成四态状态。 */
class ShardBlankHost {

    /** 便捷重载：直接传三个数。 */
    fun evaluate(length: Double, width: Double, arch: Double): ShardBlankState {
        return evaluate(ShardBlankSpec(length, width, arch))
    }

    /** 便捷重载：直接取快照。 */
    fun resolve(length: Double, width: Double, arch: Double): ShardBlankStats {
        return resolve(ShardBlankSpec(length, width, arch))
    }

    /** 主入口：分类 → 组快照 → 映射四态；失败路径也带兜底快照。 */
    fun evaluate(spec: ShardBlankSpec): ShardBlankState {
        val stats = resolve(spec)
        return when (stats.kind) {
            BlankKind.VALID -> ShardBlankState.Ready(stats)
            BlankKind.EMPTY -> ShardBlankState.Empty
            BlankKind.NEGATIVE -> ShardBlankState.Failed(stats.kind, stats.note)
            BlankKind.ALL_NAN -> ShardBlankState.Failed(stats.kind, stats.note)
            BlankKind.ZERO_ARCH -> ShardBlankState.Degraded(stats, stats.note)
            BlankKind.HUGE -> ShardBlankState.Degraded(stats, stats.note)
            BlankKind.TINY -> ShardBlankState.Degraded(stats, stats.note)
        }
    }

    /** 永远回传统计快照：调用方拿到的对象字段齐备，不存在 null 分支。 */
    fun resolve(spec: ShardBlankSpec): ShardBlankStats {
        val kind = classify(spec.length, spec.width, spec.arch)
        if (kind == BlankKind.VALID) {
            return validStats(spec.length, spec.width, spec.arch)
        }
        return fallbackStats(kind, spec.length, spec.width, spec.arch)
    }

    /**
     * 分类优先级写死：非有限 → 全零 → 负值 → 零拱 → 极巨 → 极微 → 正常。
     * 靠前先命中：例如负拱高先归 NEGATIVE，不会再被零拱规则认领。
     */
    private fun classify(l: Double, w: Double, h: Double): BlankKind {
        if (!l.isFinite() || !w.isFinite() || !h.isFinite()) {
            return BlankKind.ALL_NAN
        }
        if (l == 0.0 && w == 0.0 && h == 0.0) {
            return BlankKind.EMPTY
        }
        if (l < 0.0 || w < 0.0 || h < 0.0) {
            return BlankKind.NEGATIVE
        }
        if (h == 0.0) {
            return BlankKind.ZERO_ARCH
        }
        if (l > MAX_DIM || w > MAX_DIM || h > MAX_DIM) {
            return BlankKind.HUGE
        }
        if (l < MIN_DIM || w < MIN_DIM || h < MIN_DIM) {
            return BlankKind.TINY
        }
        return BlankKind.VALID
    }

    /** 正常路径：几何派生量与窑体包同口径的简化版，只供本包兜底对照。 */
    private fun validStats(l: Double, w: Double, h: Double): ShardBlankStats {
        val wallHeight = w / 2.0
        val archArea = PI * w * h / 4.0
        val capacity = l * (wallHeight * w + archArea)
        val uniformity = 100.0 * min(1.0, h / w)
        val stressIndex = w * w / (h * STRESS_REFERENCE)
        return ShardBlankStats(
            kind = BlankKind.VALID,
            severity = BlankSeverity.OK,
            length = l,
            width = w,
            arch = h,
            finiteCount = 3,
            negativeCount = 0,
            zeroCount = 0,
            wallHeight = wallHeight,
            archArea = archArea,
            capacity = capacity,
            uniformity = uniformity,
            stressIndex = stressIndex,
            fallback = false,
            trace = BlankKind.VALID.name,
            hint = "",
            lengthFlag = "ok",
            widthFlag = "ok",
            archFlag = "ok",
            priority = priorityOf(BlankSeverity.OK),
            priorityLabel = priorityLabelOf(BlankSeverity.OK),
            fingerprint = "ok/ok/ok",
            echo = "长=$l 宽=$w 拱=$h",
            finiteLabel = "三维齐全",
            note = ""
        )
    }

    /** 兜底路径：派生量全部取零，统计维度命中数，note 与 hint 写明口径与修法。 */
    private fun fallbackStats(
        kind: BlankKind,
        l: Double,
        w: Double,
        h: Double
    ): ShardBlankStats {
        val values = listOf(l, w, h)
        val finiteCount = values.count { it.isFinite() }
        val negativeCount = values.count { it.isFinite() && it < 0.0 }
        val zeroCount = values.count { it == 0.0 }
        val severity = severityOf(kind)
        val note = noteOf(kind)
        val hint = hintOf(kind)
        val lengthFlag = dimensionFlag(l)
        val widthFlag = dimensionFlag(w)
        val archFlag = dimensionFlag(h)
        val fingerprint = "$lengthFlag/$widthFlag/$archFlag"
        val missingCount = 3 - finiteCount
        val echo = "长=$l 宽=$w 拱=$h"
        val finiteLabel = if (finiteCount == 3) "三维齐全" else "缺 $missingCount 维"
        val repairOrder = listOf(
            "长" to lengthFlag,
            "宽" to widthFlag,
            "拱" to archFlag
        ).filter { it.second != "ok" }.joinToString("、") { "${it.first}(${it.second})" }
        return ShardBlankStats(
            kind = kind,
            severity = severity,
            length = l,
            width = w,
            arch = h,
            finiteCount = finiteCount,
            negativeCount = negativeCount,
            zeroCount = zeroCount,
            wallHeight = 0.0,
            archArea = 0.0,
            capacity = 0.0,
            uniformity = 0.0,
            stressIndex = 0.0,
            fallback = true,
            trace = kind.name,
            hint = hint,
            lengthFlag = lengthFlag,
            widthFlag = widthFlag,
            archFlag = archFlag,
            priority = priorityOf(severity),
            priorityLabel = priorityLabelOf(severity),
            fingerprint = fingerprint,
            missingCount = missingCount,
            repairOrder = repairOrder,
            lengthValid = lengthFlag == "ok",
            widthValid = widthFlag == "ok",
            archValid = archFlag == "ok",
            echo = echo,
            finiteLabel = finiteLabel,
            note = note
        )
    }

    /** 严重度映射：负尺寸与非有限为致命，其余坏输入为护栏。 */
    private fun severityOf(kind: BlankKind): BlankSeverity = when (kind) {
        BlankKind.NEGATIVE -> BlankSeverity.FATAL
        BlankKind.ALL_NAN -> BlankSeverity.FATAL
        BlankKind.VALID -> BlankSeverity.OK
        else -> BlankSeverity.GUARD
    }

    /** 修复优先级数字：致命 1 先修，护栏 2 次修，正常 3 不排队。 */
    private fun priorityOf(severity: BlankSeverity): Int = when (severity) {
        BlankSeverity.FATAL -> 1
        BlankSeverity.GUARD -> 2
        BlankSeverity.OK -> 3
    }

    /** 优先级评语：与数字优先级同一套严重度，文案供队列展示。 */
    private fun priorityLabelOf(severity: BlankSeverity): String = when (severity) {
        BlankSeverity.FATAL -> "致命先修"
        BlankSeverity.GUARD -> "护栏次修"
        BlankSeverity.OK -> "正常不排队"
    }

    /** 单维度判定标记：按 非有限→负→零→巨→微→正常 顺序贴标，靠前先命中。 */
    private fun dimensionFlag(v: Double): String = when {
        !v.isFinite() -> "nan"
        v < 0.0 -> "neg"
        v == 0.0 -> "zero"
        v > MAX_DIM -> "huge"
        v < MIN_DIM -> "tiny"
        else -> "ok"
    }

    /** 分类说明：命中规则与保守口径。 */
    private fun noteOf(kind: BlankKind): String = when (kind) {
        BlankKind.EMPTY -> "三尺寸全零，按空态兜底，派生量记零"
        BlankKind.ZERO_ARCH -> "拱高为零，拱顶应力不可算，取保守零值"
        BlankKind.NEGATIVE -> "存在负尺寸，图纸方向错误，派生量记零"
        BlankKind.ALL_NAN -> "尺寸非有限，记录丢失，派生量记零"
        BlankKind.HUGE -> "尺寸越过工程上限，量级失真，派生量记零"
        BlankKind.TINY -> "尺寸低于砌筑下限，不可施工，派生量记零"
        BlankKind.VALID -> ""
    }

    /** 修复建议：按类别给可执行的补录方向，不写空话。 */
    private fun hintOf(kind: BlankKind): String = when (kind) {
        BlankKind.EMPTY -> "补录长、宽、拱高三项尺寸"
        BlankKind.ZERO_ARCH -> "补录拱高；若为平顶窑请另选平顶模型"
        BlankKind.NEGATIVE -> "核对尺寸方向，负值应改为正"
        BlankKind.ALL_NAN -> "回原始记录重新取数，修复丢失的尺寸字段"
        BlankKind.HUGE -> "复核单位与量级，超长尺寸需拆分窑段"
        BlankKind.TINY -> "核对是否漏写零头，补齐到可砌筑下限以上"
        BlankKind.VALID -> ""
    }
}
