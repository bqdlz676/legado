package io.legado.app.core.host.srcprobe

/** 选择器形态：XPath 路径表达式 / CSS 选择器串。 */
enum class ProbeKind { XPath, CSS }

/** 单条待探针选择器（输入契约）；空白串在 Host 侧判空拒绝。 */
data class ProbeInput(val raw: String, val kind: ProbeKind)

/** 单条探针结论；issues 为空表即合法。 */
data class ProbeResult(
    val selector: String,
    val kind: ProbeKind,
    val valid: Boolean,
    val issues: List<String>,
)

/** 探针只读快照；nowMs 为外部参照时刻，Host 不读系统钟。 */
data class ProbeState(val results: List<ProbeResult>, val nowMs: Long)

/** 事件封闭集合：批量探针 / 复位，校验规则收口在 SrcprobeHost。 */
sealed interface SrcprobeEvent {
    /** 批量探针；空串拒绝、括号成对、属性存在逐条校验。 */
    data class Probe(val inputs: List<ProbeInput>, val nowMs: Long) : SrcprobeEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : SrcprobeEvent
}

/** 处置标记：PLAIN 全合法；INVALID 有非法项；REJECTED 失败态挡回；FAILED 控制字符。 */
enum class SrcprobeMark { PLAIN, INVALID, REJECTED, FAILED }

/** 宿主显式四态：Ready / Degraded（有非法项）/ Empty（无选择器）/ Failed（控制字符）。 */
enum class SrcprobeStage { Ready, Degraded, Empty, Failed }
