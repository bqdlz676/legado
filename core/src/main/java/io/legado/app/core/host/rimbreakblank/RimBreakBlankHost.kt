package io.legado.app.core.host.rimbreakblank

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * 六种兜底宿主。
 * 纯函数口径：任何异常输入都返回非空确定对象，禁止 null、禁止抛异常；
 * 兜底分支产物三项置 0，尺寸回填为安全下限，下游可直接使用有限值。
 */
object RimBreakBlankHost {

    // 有限值判断：NaN 与 Infinity 都视为非有限，后续比较前先识别。
    private fun finite(v: Double): Boolean = v.isFinite()

    // 备注文案：按分支落字段，不依赖上层翻码表。
    private fun noteFor(kind: FallbackKind): String = when (kind) {
        FallbackKind.NORMAL -> "形制正常"
        FallbackKind.EMPTY_BODY -> "空箕身：无尺寸记录，回填安全下限"
        FallbackKind.ZERO_MOUTH -> "零箕口宽：底篾无法排条，产物置零"
        FallbackKind.NEG_HEIGHT -> "负帮高：几何不成立，产物置零"
        FallbackKind.ALL_NAN -> "参数全 NaN：三项均非数值，回填安全下限"
        FallbackKind.OVERSIZE -> "极巨：任一项超上限，产物置零"
        FallbackKind.UNDERSIZE -> "极微：任一项低于下限，产物置零"
    }

    // 错误码与分支对齐：便于上层按码分流，kind 与人读、code 与机读各取所需。
    private fun codeFor(kind: FallbackKind): Int = when (kind) {
        FallbackKind.NORMAL -> BLANK_OK
        FallbackKind.EMPTY_BODY -> BLANK_EMPTY
        FallbackKind.ZERO_MOUTH -> BLANK_ZERO_MOUTH
        FallbackKind.NEG_HEIGHT -> BLANK_NEG_HEIGHT
        FallbackKind.ALL_NAN -> BLANK_ALL_NAN
        FallbackKind.OVERSIZE -> BLANK_OVERSIZE
        FallbackKind.UNDERSIZE -> BLANK_UNDERSIZE
    }

    // 兜底结果构造：尺寸回填安全下限，容量/篾条/幅度三项置 0。
    private fun fallback(kind: FallbackKind): RimBreakBlankResult = RimBreakBlankResult(
        mouthWidth = BlankBound.SAFE_MOUTH,
        depth = BlankBound.SAFE_DEPTH,
        sideHeight = BlankBound.SAFE_HEIGHT,
        capacityLiter = 0.0,
        stripUsageCm = 0.0,
        tossAmplitude = 0.0,
        kind = kind,
        code = codeFor(kind),
        note = noteFor(kind)
    )

    // 正常分支推算：公式与形制包一致，此处内联以保持兜底包自包含；入口已保证尺寸有限且在区间内。
    private fun computeNormal(mouth: Double, depth: Double, height: Double): RimBreakBlankResult {
        val capacity = mouth * depth * height / 1000.0
        val baseCount = ceil(mouth / 0.8)
        val baseTotal = baseCount * depth
        val sidePasses = ceil(height / 1.2)
        val sideTotal = sidePasses * 2.0 * (mouth + depth)
        val strip = baseTotal + sideTotal
        val tossRaw = (height / mouth) * 40.0
        val toss = min(max(tossRaw, 2.0), 30.0)
        return RimBreakBlankResult(mouth, depth, height, capacity, strip, toss, FallbackKind.NORMAL, BLANK_OK, noteFor(FallbackKind.NORMAL))
    }

    /**
     * 主入口：六类兜底逐条判定，顺序即优先级。
     * 先判空身标记，再判全 NaN，再判零口宽/负帮高，最后卡上下限；
     * NaN 不等于 0 也不小于 0，故全 NaN 必须先于比较分支识别，避免漏网。
     */
    fun resolve(input: RimBreakBlankInput): RimBreakBlankResult {
        if (input.empty) return fallback(FallbackKind.EMPTY_BODY)

        val mouthFinite = finite(input.mouthWidth)
        val depthFinite = finite(input.depth)
        val heightFinite = finite(input.sideHeight)
        if (!mouthFinite && !depthFinite && !heightFinite) {
            return fallback(FallbackKind.ALL_NAN)
        }
        if (!mouthFinite || !depthFinite || !heightFinite) {
            // 仅单项非有限：未归入六种兜底，记 407 其他非法；kind 取 UNDERSIZE 占位并改码改备注。
            return fallback(FallbackKind.UNDERSIZE).copy(
                code = BLANK_OTHER,
                note = "含单项 NaN/无穷大，未归入六类兜底"
            )
        }

        if (input.mouthWidth == 0.0) return fallback(FallbackKind.ZERO_MOUTH)
        if (input.sideHeight < 0.0) return fallback(FallbackKind.NEG_HEIGHT)

        val oversize = input.mouthWidth > BlankBound.MOUTH_MAX ||
            input.depth > BlankBound.DEPTH_MAX ||
            input.sideHeight > BlankBound.HEIGHT_MAX
        if (oversize) return fallback(FallbackKind.OVERSIZE)

        val undersize = input.mouthWidth < BlankBound.MOUTH_MIN ||
            input.depth < BlankBound.DEPTH_MIN ||
            input.sideHeight < BlankBound.HEIGHT_MIN
        if (undersize) return fallback(FallbackKind.UNDERSIZE)

        return computeNormal(input.mouthWidth, input.depth, input.sideHeight)
    }

    // 六个具名兜底入口：供测试与上层按分支直调，返回与主入口同一形态的确定对象。
    fun resolveEmpty(): RimBreakBlankResult = fallback(FallbackKind.EMPTY_BODY)
    fun resolveZeroMouth(): RimBreakBlankResult = fallback(FallbackKind.ZERO_MOUTH)
    fun resolveNegativeHeight(): RimBreakBlankResult = fallback(FallbackKind.NEG_HEIGHT)
    fun resolveAllNan(): RimBreakBlankResult = fallback(FallbackKind.ALL_NAN)
    fun resolveOversize(): RimBreakBlankResult = fallback(FallbackKind.OVERSIZE)
    fun resolveUndersize(): RimBreakBlankResult = fallback(FallbackKind.UNDERSIZE)

    // 单项夹取：非有限值回填下限，再夹到 [min, max]；保证返回有限数。
    internal fun safeClamp(v: Double, min: Double, max: Double): Double {
        if (!v.isFinite()) return min
        return kotlin.math.min(kotlin.math.max(v, min), max)
    }

    // 六类判定谓词逐一拆开：主入口按优先级串联，测试与上层也可单点直调。
    fun isEmptyBody(input: RimBreakBlankInput): Boolean = input.empty

    fun isAllNan(mouth: Double, depth: Double, height: Double): Boolean =
        !finite(mouth) && !finite(depth) && !finite(height)

    fun isZeroMouth(mouth: Double): Boolean = mouth == 0.0

    fun isNegHeight(height: Double): Boolean = height < 0.0

    fun isOversize(mouth: Double, depth: Double, height: Double): Boolean =
        mouth > BlankBound.MOUTH_MAX || depth > BlankBound.DEPTH_MAX || height > BlankBound.HEIGHT_MAX

    fun isUndersize(mouth: Double, depth: Double, height: Double): Boolean =
        mouth < BlankBound.MOUTH_MIN || depth < BlankBound.DEPTH_MIN || height < BlankBound.HEIGHT_MIN

    /**
     * 回填报告：与主入口同一套优先级判定，列出被替换的字段。
     * 全 NaN 三项都记替换；零口宽只记口宽；负帮高只记帮高；极巨/极微逐项对照上下限记字段。
     */
    fun reportOf(input: RimBreakBlankInput): RecoveryReport {
        if (isEmptyBody(input)) {
            return RecoveryReport(input.mouthWidth, input.depth, input.sideHeight,
                listOf(BlankField.MOUTH, BlankField.DEPTH, BlankField.HEIGHT), FallbackKind.EMPTY_BODY)
        }
        if (isAllNan(input.mouthWidth, input.depth, input.sideHeight)) {
            return RecoveryReport(input.mouthWidth, input.depth, input.sideHeight,
                listOf(BlankField.MOUTH, BlankField.DEPTH, BlankField.HEIGHT), FallbackKind.ALL_NAN)
        }
        if (!finite(input.mouthWidth) || !finite(input.depth) || !finite(input.sideHeight)) {
            return RecoveryReport(input.mouthWidth, input.depth, input.sideHeight,
                listOf(BlankField.MOUTH, BlankField.DEPTH, BlankField.HEIGHT), FallbackKind.UNDERSIZE)
        }
        if (isZeroMouth(input.mouthWidth)) {
            return RecoveryReport(input.mouthWidth, input.depth, input.sideHeight,
                listOf(BlankField.MOUTH), FallbackKind.ZERO_MOUTH)
        }
        if (isNegHeight(input.sideHeight)) {
            return RecoveryReport(input.mouthWidth, input.depth, input.sideHeight,
                listOf(BlankField.HEIGHT), FallbackKind.NEG_HEIGHT)
        }
        val replaced = mutableListOf<String>()
        if (input.mouthWidth > BlankBound.MOUTH_MAX || input.mouthWidth < BlankBound.MOUTH_MIN) replaced.add(BlankField.MOUTH)
        if (input.depth > BlankBound.DEPTH_MAX || input.depth < BlankBound.DEPTH_MIN) replaced.add(BlankField.DEPTH)
        if (input.sideHeight > BlankBound.HEIGHT_MAX || input.sideHeight < BlankBound.HEIGHT_MIN) replaced.add(BlankField.HEIGHT)
        val kind = when {
            isOversize(input.mouthWidth, input.depth, input.sideHeight) -> FallbackKind.OVERSIZE
            isUndersize(input.mouthWidth, input.depth, input.sideHeight) -> FallbackKind.UNDERSIZE
            else -> FallbackKind.NORMAL
        }
        return RecoveryReport(input.mouthWidth, input.depth, input.sideHeight, replaced, kind)
    }

    // 便捷重载：三项数值直接入参，empty 默认为 false。
    fun resolve(mouthWidth: Double, depth: Double, sideHeight: Double): RimBreakBlankResult =
        resolve(RimBreakBlankInput(mouthWidth, depth, sideHeight, empty = false))
}
