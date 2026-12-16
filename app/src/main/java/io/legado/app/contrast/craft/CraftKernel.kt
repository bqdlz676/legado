package io.legado.app.contrast.craft

/**
 * 通用工艺状态机内核。
 *
 * 与旧机对齐的四条主干：
 * 1. 两侧参数各自钳制到声明区间，越界记 clamped；
 * 2. 指标值 = 两侧归一分量按权重加权，再钳到 [0, 1]；
 * 3. 阈值闸门按声明的来源 / 侧别 / 触发口径落标记与计数；
 * 4. 四态迁移：Empty → Ready → Degraded；非有限输入落 Failed，Reset 清累计标记但不清统计。
 *
 * 本类不包含任何物料专属分支；所有差异由 [CraftSpec] 参数表达。
 */

/** 通用宿主显式四态，与旧机 Ready / Degraded / Empty / Failed 对齐。 */
enum class CraftStage { Empty, Ready, Degraded, Failed }

/** 通用回执标记。 */
enum class CraftMark { Plain, Clamped, Flag, Idempotent, Rejected, Invalid }

/** 累计计数，键位与旧机统计快照一一对应。 */
data class CraftCounts(
    var events: Long = 0,
    var clamped: Long = 0,
    var flag: Long = 0,
    var idempotent: Long = 0,
    var success: Long = 0,
    var rejected: Long = 0,
    var failed: Long = 0,
)

/** 只读快照。 */
data class CraftSnapshot(
    val a: Float,
    val b: Float,
    val metric: Float,
    val flagActive: Boolean,
)

/** 通用工艺内核实例；一个实例对应一条状态机。 */
class CraftKernel(val spec: CraftSpec) {

    var stage: CraftStage = CraftStage.Empty
        private set

    var lastMark: CraftMark = CraftMark.Plain
        private set

    val counts: CraftCounts = CraftCounts()

    private var a: Float? = null
    private var b: Float? = null
    private var rawA: Float? = null
    private var rawB: Float? = null
    private var knownA = false
    private var everClamped = false
    private var everFlag = false
    private var failed = false
    private var flagActive = false
    private var metric = 0f

    /** 投递第一参数事件。 */
    fun primary(raw: Float): CraftSnapshot = dispatch(isPrimary = true, raw = raw)

    /** 投递第二参数事件。 */
    fun secondary(raw: Float): CraftSnapshot = dispatch(isPrimary = false, raw = raw)

    /** 复位：回到未设第一参数的初始态；累计统计不清零。 */
    fun reset() {
        // 旧机每条事件（含 Reset）都先计入事件总数：Reset 也是被投递的事件。
        counts.events++
        a = null
        b = null
        rawA = null
        rawB = null
        knownA = false
        everClamped = false
        everFlag = false
        failed = false
        flagActive = false
        metric = 0f
        lastMark = CraftMark.Plain
        refreshStage()
    }

    private fun dispatch(isPrimary: Boolean, raw: Float): CraftSnapshot {
        counts.events++

        if (failed && spec.rejectAfterFailed) return reject()
        if (!knownA && !isPrimary && spec.rejectSecondBeforeFirst) return reject()

        val finiteCheck = if (isPrimary) spec.finiteCheckPrimary else spec.finiteCheckSecondary
        if (finiteCheck && !raw.isFinite()) return fail()

        val side = if (isPrimary) spec.primary else spec.secondary
        // 对齐旧机整型事件入参（SetTemp(Int) 等）：先截断再加钳，否则 200.6 这类值归一会分叉。
        val eff = if (side.isInteger) raw.toInt().toFloat() else raw
        val storedRaw = if (isPrimary) rawA else rawB
        val storedClamped = if (isPrimary) a else b
        val bothKnown = rawA != null && rawB != null
        if (isPrimary && spec.primaryKnownBeforeIdempotent) knownA = true

        // idempotentRequiresSecondaryUnclamped 只约束"第一参数事件"的幂等判定（墨杏 onSetFruits
// 用 rawDot == dot 判），不能套到第二参数事件上——墨杏 onSetDot 只看 rawDot == d，
// 连续两次越界墨密（如 1.5、1.5）第二次在旧机算幂等。
        // 旧机 dot / fireTemp 等字段初值非空（0f / 0），kernel 的 b 在未设第二参数时是 null；
        // 与旧机同口径比较必须把 null 视作 0f，否则"连续两次同第一参数"在旧机算幂等、kernel 不算。
        val bForCompare = b ?: spec.defaultSecondary
        val rawEqual = storedRaw == eff &&
            (!isPrimary || !spec.idempotentRequiresSecondaryUnclamped || (rawB != null && rawB == bForCompare))
        val idempotent = when {
            spec.requireBothKnownForIdempotent && !bothKnown -> false
            spec.idempotentCompare == CraftIdempotentCompare.Raw -> rawEqual
            else -> storedClamped == side.clamp(eff)
        }
        if (idempotent) {
            counts.idempotent++
            if (spec.idempotentEarlyReturn) {
                lastMark = CraftMark.Idempotent
                return snapshot()
            }
        }

        val clamped = eff < side.min || eff > side.max
        val newVal = side.clamp(eff)
        if (isPrimary) {
            a = newVal
            rawA = eff
            // 墨杏旧机 onSetFruits 末尾 rawDot = dot：第一参数成功会把第二参数原始值同步回钳制值。
            // 旧机 rawMesh = mesh，mesh 未设时是 MESH_MIN=80，故同步的是规格默认值而非 0f。
            if (spec.resyncSecondaryRawOnPrimarySuccess) rawB = b ?: spec.defaultSecondary
            knownA = true
        } else {
            b = newVal
            rawB = eff
        }

        val prevFlag = flagActive
        metric = recompute()
        flagActive = evalGate()

        if (clamped) {
            everClamped = true
            counts.clamped++
        }

        val countOnThisSide = when (spec.countSide) {
            CraftCountSide.Both -> true
            CraftCountSide.PrimaryOnly -> isPrimary
            CraftCountSide.SecondaryOnly -> !isPrimary
        }
        if (flagActive && countOnThisSide) {
            val edgeOk = spec.trigger == CraftTrigger.Repeated || !prevFlag
            if (edgeOk && (!clamped || spec.flagCountWhenClamped)) counts.flag++
            everFlag = true
        }

        lastMark = when {
            // 幂等命中但旧机不早退（茜素红）：标记仍是 IDEMPOTENT，优先于其它一切。
            idempotent -> CraftMark.Idempotent
            spec.markOrder == CraftMarkOrder.FlagFirst && flagActive && countOnThisSide -> CraftMark.Flag
            spec.markOrder == CraftMarkOrder.FlagFirst && clamped -> CraftMark.Clamped
            clamped -> CraftMark.Clamped
            flagActive && countOnThisSide -> CraftMark.Flag
            else -> CraftMark.Plain
        }
        counts.success++
        refreshStage()
        return snapshot()
    }

    private fun recompute(): Float {
        val av = a ?: spec.defaultPrimary
        val bv = b ?: spec.defaultSecondary
        val raw = spec.primary.normalize(av) * spec.primary.weight +
            spec.secondary.normalize(bv) * spec.secondary.weight
        return raw.coerceIn(0f, 1f)
    }

    private fun evalGate(): Boolean {
        val av = a ?: spec.defaultPrimary
        val bv = b ?: spec.defaultSecondary
        val gateOnA = when (spec.gateSource) {
            CraftGateSource.Metric -> metric
            else -> av
        }
        val okA = spec.checkA == null || spec.checkA.test(gateOnA)
        // 第二参数未设置过时，若规格要求双参数已知（石青返碱），闸门直接不成立。
        val okB = when {
            spec.gateRequiresSecondaryKnown && b == null -> false
            spec.checkB == null -> true
            else -> spec.checkB.test(bv)
        }
        return okA && okB
    }

    private fun reject(): CraftSnapshot {
        counts.rejected++
        lastMark = CraftMark.Rejected
        return snapshot()
    }

    private fun fail(): CraftSnapshot {
        counts.failed++
        failed = true
        lastMark = CraftMark.Invalid
        refreshStage()
        return snapshot()
    }

    private fun refreshStage() {
        stage = when {
            failed -> CraftStage.Failed
            !knownA -> CraftStage.Empty
            everClamped || everFlag -> CraftStage.Degraded
            else -> CraftStage.Ready
        }
    }

    /** 当前只读快照。 */
    fun snapshot(): CraftSnapshot = CraftSnapshot(
        a = a ?: spec.defaultPrimary,
        b = b ?: spec.defaultSecondary,
        metric = metric,
        flagActive = flagActive,
    )

    /** 按通用键名读取累计计数；未知键返回 0。 */
    fun countValue(key: String): Long = when (key) {
        "events" -> counts.events
        "clamped" -> counts.clamped
        "flag" -> counts.flag
        "idempotent" -> counts.idempotent
        "success" -> counts.success
        "rejected" -> counts.rejected
        "failed" -> counts.failed
        else -> 0L
    }
}
