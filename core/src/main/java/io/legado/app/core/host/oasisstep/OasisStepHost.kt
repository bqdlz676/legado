package io.legado.app.core.host.oasisstep

// 覆盖度分级宿主：把 0..1 的覆盖比落到五个写死的阶里。
// 适用条件：coverage 为地物面积占所在分区面积的比值；不在 [0,1] 的上游量纲先归一化再进来。
class OasisStepHost {

    // 单值分级。校验顺序：NaN → 无穷 → 负 → 超一；任一失败返回 Failure，不抛异常。
    fun classify(coverage: Double): OasisStepResult {
        if (coverage.isNaN()) {
            return OasisStepResult.Failure(OasisStepError.E_NAN, "覆盖度为 NaN，无法落阶")
        }
        if (coverage.isInfinite()) {
            return OasisStepResult.Failure(OasisStepError.E_INF, "覆盖度为无穷大，量纲异常")
        }
        if (coverage < 0.0) {
            return OasisStepResult.Failure(OasisStepError.E_BELOW_ZERO, "覆盖度为负：$coverage")
        }
        if (coverage > 1.0) {
            return OasisStepResult.Failure(OasisStepError.E_ABOVE_ONE, "覆盖度超过 1：$coverage")
        }

        val level = resolveLevel(coverage)
        val span = level.upper - level.lower
        // 阶内位置：落在阶下界上为 0，上界为 1；单阶退化为零宽时给 0，避免除零。
        val ratio = if (span <= 0.0) 0.0 else (coverage - level.lower) / span
        val clamped = if (ratio < 0.0) 0.0 else if (ratio > 1.0) 1.0 else ratio

        val success = OasisStepSuccess(
            coverage = coverage,
            level = level,
            bandLower = level.lower,
            bandUpper = level.upper,
            ratioInBand = clamped
        )
        return OasisStepResult.Success(success)
    }

    // 落阶判定：沿阶表顺序比较；左闭右开由 upperInclusive 控制，
    // 域阶把 1.0 收进来，其余阶在边界处归入下一阶（等值归属写死在模型里）。
    private fun resolveLevel(coverage: Double): OasisStepLevel {
        for (level in OasisStepLevel.ordered()) {
            val belowUpper = if (level.upperInclusive) {
                coverage <= level.upper
            } else {
                coverage < level.upper
            }
            if (coverage >= level.lower && belowUpper) {
                return level
            }
        }
        // 理论上不可达：1.0 已被域阶闭区间收下；兜底返回域阶，保证不返回 null。
        return OasisStepLevel.DOMAIN
    }

    // 批量分级：失败样本原样收集，统计层再决定剔除还是标灰。
    fun classifyBatch(coverages: List<Double>): List<OasisStepResult> {
        return coverages.map { classify(it) }
    }

    // 边界自测用：返回某阶的上下界文案，供注记图例直接引用，避免阈值在 UI 层抄第二遍。
    fun bandLabel(level: OasisStepLevel): String {
        return "${level.label}[${level.lower}–${level.upper}${if (level.upperInclusive) "闭" else "开"})"
    }

    // 仅做合法性判断，不落阶；供表单层在输入过程中即时提示，不产生失败对象。
    fun isValid(coverage: Double): Boolean {
        return !coverage.isNaN() && !coverage.isInfinite() && coverage >= 0.0 && coverage <= 1.0
    }

    // 取某阶的数值区间；成对返回，避免调用方直接读枚举字段后拼错开闭口径。
    fun coverageRange(level: OasisStepLevel): Pair<Double, Double> {
        return level.lower to level.upper
    }

    // 两覆盖度之间的阶别变化描述：升阶、降阶或同阶；失败样本记为未定级。
    fun transition(before: Double, after: Double): String {
        val a = classify(before)
        val b = classify(after)
        if (a !is OasisStepResult.Success || b !is OasisStepResult.Success) {
            return "未定级"
        }
        val order = OasisStepLevel.ordered()
        val ai = order.indexOf(a.value.level)
        val bi = order.indexOf(b.value.level)
        return when {
            bi > ai -> "升阶至${b.value.level.label}"
            bi < ai -> "降阶至${b.value.level.label}"
            else -> "维持${b.value.level.label}"
        }
    }

    // 批次内成功落阶的条数；失败样本不计入，供质量面板算有效样本率。
    fun validCount(results: List<OasisStepResult>): Int {
        return results.count { it is OasisStepResult.Success }
    }

    // 批次内失败条数；与 validCount 互补，合计等于批次总长。
    fun invalidCount(results: List<OasisStepResult>): Int {
        return results.size - validCount(results)
    }

    // 抽取所有成功样本的阶别，保持原顺序；重复阶别不去重，便于画阶别序列轨迹。
    fun levelsIn(results: List<OasisStepResult>): List<OasisStepLevel> {
        val out = ArrayList<OasisStepLevel>()
        for (result in results) {
            if (result is OasisStepResult.Success) {
                out.add(result.value.level)
            }
        }
        return out
    }

    // 阶别中文名列表面向图例；顺序与阶表一致，不按计数重排。
    fun levelLabels(): List<String> {
        return OasisStepLevel.ordered().map { it.label }
    }
}
