package io.legado.app.core.a2.autoname2

/**
 * 自动命名统计只读快照（不可变纯数据）。
 *
 * 为什么统计与回执分开：回执是一趟命名的即时候选与标记，画像是跨多趟累计的回显
 * （成候选几、兜底几、截断几、非法几、替换字符几、追加序号几）；累计过程放
 * [AutoName2Stats2Recorder]，出账落成快照拷贝，外部拿不到可变状态。
 *
 * @param candidateCount 计入命名趟数
 * @param assumedCount 空名兜底趟数
 * @param clampedCount 长度截断趟数
 * @param invalidCount 书名作者兜底名皆空的非法趟数
 * @param replacedCharCount 累计被替换的非法字符个数
 * @param suffixedCount 因避让追加过序号的趟数
 */
data class AutoName2Stats2(
    val candidateCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val replacedCharCount: Int,
    val suffixedCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: AutoName2Stats2 = AutoName2Stats2(0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：逐趟吃 [AutoNameOutcome]，取 [snapshot] 冻结一帧上报。
 * 不用可变全局单例：每本书 / 每次导入可独立起止，多份记录互不串账。
 */
class AutoName2Stats2Recorder {

    private var candidateCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0
    private var replacedCharCount = 0
    private var suffixedCount = 0

    /** 上报一趟命名回执；三态单列计数，替换字符与序号避让分别累计。 */
    fun record(outcome: AutoNameOutcome) {
        candidateCount++
        when (outcome.mark) {
            AutoNameMark2.ASSUMED -> assumedCount++
            AutoNameMark2.CLAMPED -> clampedCount++
            AutoNameMark2.INVALID -> invalidCount++
            AutoNameMark2.PLAIN -> Unit
        }
        replacedCharCount += outcome.replacedIllegal
        if (outcome.suffixed) suffixedCount++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): AutoName2Stats2 =
        AutoName2Stats2(
            candidateCount = candidateCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            replacedCharCount = replacedCharCount,
            suffixedCount = suffixedCount,
        )
}
