package io.legado.app.core.host.bracketfit

/**
 * 书档托架 · 配隙模型（纯 JVM 纯数据，不持有 UI / 平台类型，不引用其他 host 包）。
 *
 * 主题口径：书厚与档距 → 余隙、是否需收档（余隙 > 书厚 1/3）、建议档位。
 * 全部整数运算；时间由事件入参 nowMs 带入，宿主内部不读系统时钟。
 */

/** 配隙问题分类：书厚为零 / 档距非法 / 书厚超档距 / 未识别。 */
enum class FitIssue {
    THICKNESS_ZERO,
    GAP_ILLEGAL,
    OVERSIZE,
    UNKNOWN,
}

/**
 * 配隙快照（不可变，外部只读）。
 *
 * @property bookThickness 书厚（厚度单位，整数）。
 * @property slotGap 档距（格板间距，整数）。
 * @property remainder 余隙 = 档距 - 书厚；非法输入时为 0。
 * @property needRetract 是否需要收档：余隙 > 书厚 1/3。
 * @property suggestedSlot 建议收档格数（沿收档方向推进的档位步数）；无需收档为 0。
 * @property issue 命中的问题分类。
 * @property textKey 文案键，供资源层取展示文案；无可用文案为空串。
 * @property suggestion 面向用户的处置建议。
 * @property detail 附加诊断明细；无明细为空串。
 */
data class FitState(
    val bookThickness: Int,
    val slotGap: Int,
    val remainder: Int,
    val needRetract: Boolean,
    val suggestedSlot: Int,
    val issue: FitIssue,
    val textKey: String,
    val suggestion: String,
    val detail: String,
)

/** 事件封闭集合：测量侧推入书厚与档距，收口规则全部落在 [FitHost]。 */
sealed interface FitEvent {

    /** 一次实测：书厚 bookThickness、档距 slotGap、事件时间戳 nowMs。 */
    data class Measure(
        val bookThickness: Int,
        val slotGap: Int,
        val nowMs: Long,
    ) : FitEvent

    /** 通用解析通道：按问题分类与明细落态，便于其他来源接入。 */
    data class Resolve(
        val issue: FitIssue,
        val detail: String,
        val nowMs: Long,
    ) : FitEvent

    /** 复位：清空配隙结果。 */
    data object Reset : FitEvent
}

/** 处置标记：[PLAIN] 原样采纳；[RETRACT] 需收档；[INVALID] 非法输入；[DEGRADED] 附降级明细。 */
enum class FitVerdict { PLAIN, RETRACT, INVALID, DEGRADED }

/**
 * 宿主四态封闭集合：
 * [Ready] 尚未判定；[Degraded] 已知问题附降级明细；
 * [Empty] 命中已知空态/非法输入；[Failed] 分类未识别。
 */
sealed interface FitStage {
    data object Ready : FitStage
    data object Degraded : FitStage
    data object Empty : FitStage
    data object Failed : FitStage
}
