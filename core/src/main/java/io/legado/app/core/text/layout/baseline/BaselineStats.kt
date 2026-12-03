package io.legado.app.core.text.layout.baseline

/**
 * 基线层统计：六类留痕计数 + 行高 / 汉字偏移 / 上下标偏移 / 最大元素高累加。
 *
 * 为什么计数与累加分开：计数回答「兜底 / 钳制发生了多少次」，累加回答「偏移与行高实际落在哪」；
 * 上层据此判断混排是不是一直在靠钳制硬撑，而不是只看最终几何对不对。累加只记落位值，不记钳制前原始值。
 */
class BaselineStats {

    /** 字体盒度量缺损次数。 */
    var invalidCount: Int = 0
        private set

    /** 发生过钳制的次数（字体盒升部 / 负行距 / 越界比例合计）。 */
    var clampedCount: Int = 0
        private set

    /** 汉字偏移超可注入上限次数。 */
    var excessCount: Int = 0
        private set

    /** 元素自然高不足升部被撑高次数。 */
    var raisedCount: Int = 0
        private set

    /** 元素有效高超整页可排高次数。 */
    var oversizeCount: Int = 0
        private set

    /** 上下标偏移不足最小可见值被抬到下限次数。 */
    var tinyCount: Int = 0
        private set

    private var lineHeightSum: Float = 0f
    private var lineCount: Int = 0
    private var cjkOffsetSum: Float = 0f
    private var cjkCount: Int = 0
    private var superOffsetSum: Float = 0f
    private var superCount: Int = 0
    private var subOffsetSum: Float = 0f
    private var subCount: Int = 0
    private var maxItemHeight: Float = 0f

    /** 登记一个字体盒：缺损与升部钳制分别计数。 */
    fun recordBox(box: FontBox) {
        if (box.invalid) invalidCount++
        if (box.clamped) clampedCount++
    }

    /** 登记一次汉字对齐偏移：超限计入 excess，偏移累加。 */
    fun recordCjk(shift: CjkShift) {
        if (shift.excess) excessCount++
        cjkOffsetSum += shift.offsetPx
        cjkCount++
    }

    /** 登记一行行高：钳制 / 撑高 / 超高分别计数，行高与最高元素高累加。 */
    fun recordLineHeight(result: LineHeightResult) {
        if (result.clamped) clampedCount++
        if (result.raised) raisedCount++
        if (result.oversize) oversizeCount++
        lineHeightSum += result.lineHeightPx
        lineCount++
        if (result.maxItemHeightPx > maxItemHeight) maxItemHeight = result.maxItemHeightPx
    }

    /** 登记一次上下标偏移：钳制 / 过小计数，按方向分流累加。 */
    fun recordScript(result: ScriptShiftResult) {
        if (result.clamped) clampedCount++
        if (result.tiny) tinyCount++
        when (result.script) {
            ScriptShift.Script.SUPER -> {
                superOffsetSum += result.offsetPx
                superCount++
            }
            ScriptShift.Script.SUB -> {
                subOffsetSum += result.offsetPx
                subCount++
            }
        }
    }

    /** 平均行高；无样本记 0。 */
    fun averageLineHeightPx(): Float = if (lineCount == 0) 0f else lineHeightSum / lineCount

    /** 平均汉字偏移；无样本记 0。 */
    fun averageCjkOffsetPx(): Float = if (cjkCount == 0) 0f else cjkOffsetSum / cjkCount

    /** 平均上标偏移（正=向上）；无样本记 0。 */
    fun averageSuperOffsetPx(): Float = if (superCount == 0) 0f else superOffsetSum / superCount

    /** 平均下标偏移（负=向下）；无样本记 0。 */
    fun averageSubOffsetPx(): Float = if (subCount == 0) 0f else subOffsetSum / subCount

    /** 登记过的最大元素高；无样本记 0。 */
    fun maxItemHeightPx(): Float = maxItemHeight

    /** 清零计数与累加，供一趟排版复盘后复用。 */
    fun reset() {
        invalidCount = 0
        clampedCount = 0
        excessCount = 0
        raisedCount = 0
        oversizeCount = 0
        tinyCount = 0
        lineHeightSum = 0f
        lineCount = 0
        cjkOffsetSum = 0f
        cjkCount = 0
        superOffsetSum = 0f
        superCount = 0
        subOffsetSum = 0f
        subCount = 0
        maxItemHeight = 0f
    }
}
