package io.legado.app.core.imports.sniff

/**
 * 嗅探结果 sealed 分支：可识别给 [Known]，不可识别给 [Unknown]。
 * 为什么 sealed：出口两类，上层 when 穷尽；UNKNOWN 不走异常分支，原因落在 [Unknown.reasons]。
 */
sealed class SniffResult {

    /** 可识别：kind 为归一格式；byExtension/byMagic 标明两路依据是否命中；reason 给人话结论。 */
    data class Known(
        val kind: FormatKind,
        val byExtension: Boolean,
        val byMagic: Boolean,
        val notes: List<SniffNote>,
        val reason: String,
    ) : SniffResult()

    /** 不可识别：reasons 逐条说明判不出来的原因（缺扩展名/缺头字节/魔数未识别），notes 同口径留痕。 */
    data class Unknown(
        val reasons: List<String>,
        val notes: List<SniffNote>,
    ) : SniffResult()
}
