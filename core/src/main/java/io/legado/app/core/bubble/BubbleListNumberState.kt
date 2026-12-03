package io.legado.app.core.bubble

// ---- 阈值锚点（只锚规格行号；无规格口径在此写兜底理由） ----

/**
 * 气泡文本内有序列表编号归一与重排的阈值集中处；上层只引用本对象，不在实现里散落魔法数。
 *
 * 〔回源〕`docs/落文-规格切片/切片-02-气泡协议.md:6` 只给气泡正文「2~3 行解释」的篇幅口径，
 * 全篇未给列表条目行数上限与编号上限；`docs/落文-原文/` 各篇亦无列表编号形态条目。本件两项
 * 阈值均为兜底，取值对齐同仓既有先例，理由见各常量 KDoc；B 段接线若规格补列表口径，只改本
 * 对象一处。
 */
object ListNumberBudget {

    /**
     * 一次判定纳入的列表行总数上限；行数超过即落拒绝，不在内核截断压缩。
     * 兜底理由：规格切片未给列表条目线；对齐同域先例
     * `core/bubble/QuantitySpanState.kt:28` `MAX_HITS = 32`（并列命中条数上限），覆盖
     * 气泡正文与半屏 sheet 内短清单的常见并列量级，超长清单交上层分段后再扫。
     */
    const val MAX_ROWS: Int = 32

    /**
     * 编号（识别后的归一整数）上限；原编号超过即落拒绝，不在内核压缩编号。
     * 兜底理由：规格未给列表编号线；对齐同仓编号先例
     * `core/bubble/BubbleFootnoteState.kt:25` `MAX_NOTE_NUMBER = 999`（三位十进制可表达
     * 上限），跨件不另立数字；超出交上层拆段 / 精简条目。
     */
    const val MAX_NUMBER: Int = 999
}

/** 列表项编号形式封闭集：未知形式不入结果，不猜归属。 */
enum class ListItemForm {

    /** 阿拉伯数字加点：`1.` / `１．`（半角 / 全角数字，半角 / 全角句点）。 */
    DECIMAL,

    /** 中文圈号：①–⑳（U+2460–2473）、㉑–㉟（U+3251–325F），按圈位归一为整数。 */
    CIRCLED,

    /** 括号数字：`(1)` / `（1）`（半角 / 全角圆括号内阿拉伯数字）。 */
    PAREN,
}

/**
 * 气泡文本内一条有序列表项（不可变纯数据；行序号为输入清单下标，0 起始）。
 *
 * @param rowIndex 输入行序号（0 起始）；输出按此序稳定排列，不依赖集合 hash 序。
 * @param originalNumber 识别到的原编号（1 起整数）；留痕回源原写法。
 * @param renumberedNumber 重排后归一编号（组内 1 起，按出现顺序）；无需重排时与原编号相等。
 * @param form 编号形式，取自 [ListItemForm] 封闭集。
 * @param raw 原编号片段（含句点 / 圈号 / 括号原字），留痕回源与高亮切片。
 * @param body 编号标记之后的行内正文（首尾空白已裁；不含标记本身）。
 */
data class ListListItem(
    val rowIndex: Int,
    val originalNumber: Int,
    val renumberedNumber: Int,
    val form: ListItemForm,
    val raw: String,
    val body: String,
)

/**
 * 一个连续编号分组：相邻编号行组成一段；段内形式必须一致，段间由无编号行（含空行）断开。
 *
 * @param groupIndex 分组序号（0 起始，按出现顺序）。
 * @param form 本段统一编号形式；[items] 内各项形式恒与本字段一致。
 * @param items 本段列表项清单，按行序号升序稳定排列。
 */
data class ListNumberGroup(
    val groupIndex: Int,
    val form: ListItemForm,
    val items: List<ListListItem>,
)

/** 拒绝态原因码：空行集 / 行数超上限 / 段内形式混用 / 编号超上限分档，便于上层按码分流。 */
enum class ListNumberRejectReason {

    /** 输入行数为 0（空清单），无可判定对象。 */
    EMPTY_ROWS,

    /** 行数超过 [ListNumberBudget.MAX_ROWS]，拒绝判定，交上层分段。 */
    TOO_MANY_ROWS,

    /** 同一连续分组内出现两种及以上编号形式；形式口径非法，须上层统一写法。 */
    MIXED_FORM,

    /** 识别出的原编号超过 [ListNumberBudget.MAX_NUMBER]，编号口径非法。 */
    NUMBER_TOO_LARGE,
}

/** 列表编号归一状态机事件；封闭分支，上层按事件驱动 [BubbleListNumberer] 推进判定。 */
sealed class BubbleListNumberEvent {

    /**
     * 一次判定请求：给出待判定的行清单；编号识别、分组与重排在裁决入口内完成，事件只携带输入。
     *
     * @param lines 待判定行清单；空清单 / 超上限 / 形式混用 / 编号越限分别落拒绝态。
     */
    data class Analyze(val lines: List<String>) : BubbleListNumberEvent()
}

/**
 * 气泡有序列表编号归一密封结论（sealed 三分支；边界态各带非空原因与留痕信息，禁 `null` 兜底、
 * 禁静默丢弃）。
 *
 * 上层 `when(state)` 须穷尽三分支：改写必须回报改写项数，不允许静默重排；拒绝分支必须留原因码
 * 与实际行数。
 */
sealed class BubbleListNumberState {

    /**
     * 已重排：至少一个分组存在重号或跳号，已按组内出现顺序归一为 1 起连续编号。
     *
     * @param groups 分组清单，按出现顺序排列；组内项按行序号升序稳定排列。
     * @param groupCount 分组总数；恒等于 [groups.size]。
     * @param rewrittenCount 改写项数：原编号与重排后编号不一致的条目总数；恒 ≥ 1。
     */
    data class Renumbered(
        val groups: List<ListNumberGroup>,
        val groupCount: Int,
        val rewrittenCount: Int,
    ) : BubbleListNumberState()

    /**
     * 无需重排：各分组编号均为 1 起连续序列，且组内形式一致；结论原样保留原编号。
     *
     * @param groups 分组清单，按出现顺序排列；组内项按行序号升序稳定排列。
     * @param groupCount 分组总数；恒等于 [groups.size]。
     */
    data class AlreadyOrdered(
        val groups: List<ListNumberGroup>,
        val groupCount: Int,
    ) : BubbleListNumberState()

    /**
     * 拒绝：空行集 / 行数超上限 / 段内形式混用 / 编号超上限；不补默认结论、不静默降级。
     *
     * @param reason 拒绝原因码。
     * @param message 拒绝说明留痕；非空，带实际行数或越限口径。
     * @param rowCount 输入清单实际行数，供上层核对拒绝线。
     */
    data class Rejected(
        val reason: ListNumberRejectReason,
        val message: String,
        val rowCount: Int,
    ) : BubbleListNumberState()
}
