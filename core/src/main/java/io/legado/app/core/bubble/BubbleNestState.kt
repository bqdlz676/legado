package io.legado.app.core.bubble

// ---- 阈值锚点（只锚规格行号；无规格口径在此写兜底理由） ----

/**
 * 气泡正文嵌套列表层级判定的阈值集中处；上层与规划器只引用本对象，不在实现里散落魔法数。
 *
 * 〔回源〕`docs/落文-规格切片/切片-02-气泡协议.md` 全篇只给气泡正文「2~3 行解释」的篇幅口径，
 * 未给嵌套列表缩进档、层级上限与行数上限；其余规格切片亦无气泡嵌套层级条目。本件三项阈值均为
 * 兜底，取值对齐同仓既有先例，理由见各常量 KDoc；B 段接线若规格补嵌套口径，只改本对象一处。
 */
object NestBudget {

    /**
     * 一层级对应的原始缩进空格数；层级 = 原始缩进空格数整除本单位，非整数倍向下取整。
     * 兜底理由：规格未给缩进档；对齐同仓先例
     * `core/compute/IndentHierarchy.kt:35` `DEFAULT_QUOTE_INDENT_CHARS = 2`（引文每深一级加两档），
     * 气泡短清单同取两空格一档，过深档位会把窄气泡正文挤成竖条。
     */
    const val INDENT_UNIT: Int = 2

    /**
     * 生效层级封顶值（层级取值区间 0..[MAX_LEVEL]）；原始层级超出即夹取到本值，并在记录里
     * 留痕原层级与生效层级，不静默压平。
     * 兜底理由：规格未给层级线；对齐同仓嵌套层级先例
     * `core/compute/IndentHierarchy.kt:38` `DEFAULT_MAX_QUOTE_LEVELS = 3` 与
     * `core/compute/VerticalInterlinearNote.kt:42` `DEFAULT_MAX_NEST_LEVEL = 3`，跨件不另立数字。
     */
    const val MAX_LEVEL: Int = 3

    /**
     * 一次判定纳入的行总数上限；行数超过即落拒绝，不在内核截断压缩，超长清单交上层分段后再扫。
     * 兜底理由：规格未给列表条目线；对齐同包先例
     * `core/bubble/BubbleListNumberState.kt:21` `ListNumberBudget.MAX_ROWS = 32`（并列条目条数上限）。
     */
    const val MAX_ROWS: Int = 32
}

/**
 * 一行待判定文本：原始缩进空格数与行内正文；不可变纯数据，行序号由输入清单下标确定。
 *
 * @param rawIndentSpaces 行首原始缩进空格数；负值在规划器落 [NestRejectReason.NEGATIVE_INDENT]。
 * @param content 行内正文（前导空白不计入层级，由本字段原样携带）。
 */
data class BubbleNestRow(
    val rawIndentSpaces: Int,
    val content: String,
)

/**
 * 一行的层级记录：生效层级、换算缩进量与夹取留痕；非夹取行 [originalLevel] 与 [level] 相等。
 *
 * @param rowIndex 输入行序号（0 起始）；输出按此序稳定排列，不依赖集合 hash 序。
 * @param level 生效层级；夹取行已封顶到 [NestBudget.MAX_LEVEL]。
 * @param indentSpaces 换算缩进量 = 生效层级 × 缩进单位；供上层排版直接取用。
 * @param originalLevel 原始计算层级（缩进空格数整除单位，向下取整）；未夹取时与 [level] 相等。
 * @param clamped 是否被夹取：原始层级超过 [NestBudget.MAX_LEVEL] 为 true，夹取必须留痕、禁静默。
 */
data class NestRecord(
    val rowIndex: Int,
    val level: Int,
    val indentSpaces: Int,
    val originalLevel: Int,
    val clamped: Boolean,
)

/** 拒绝态原因码：空行集 / 行数超上限 / 缩进单位为 0 / 缩进为负 / 跳层大于 1 分档，便于上层按码分流。 */
enum class NestRejectReason {

    /** 输入行清单为空，无可判定对象，须上层补正文。 */
    EMPTY_ROWS,

    /** 行数超过 [NestBudget.MAX_ROWS]，拒绝判定，交上层分段。 */
    TOO_MANY_ROWS,

    /** 缩进单位为 0，整除口径非法；须上层给正整数档位。 */
    UNIT_ZERO,

    /** 任一行原始缩进空格数为负；缩进只能 ≥ 0，须上层修正行首空白。 */
    NEGATIVE_INDENT,

    /** 相对上一行原始层级增超过 1（跳层）；层级只允许逐级加深，跳层须上层补中间层或拆段。 */
    JUMP_LEVEL,
}

/** 气泡嵌套层级判定事件；封闭分支，上层按事件驱动 [BubbleNestPlanner] 推进判定。 */
sealed class BubbleNestEvent {

    /**
     * 一次层级判定请求：给出待判定行清单与缩进单位；层级换算、夹取与跳层校验在规划器入口内完成，
     * 事件只携带输入。
     *
     * @param rows 待判定行清单；空集 / 超上限 / 负缩进 / 跳层分别落拒绝态。
     * @param indentUnit 缩进单位（一层级对应的空格数）；默认 [NestBudget.INDENT_UNIT]，为 0 落拒绝。
     */
    data class Plan(
        val rows: List<BubbleNestRow>,
        val indentUnit: Int = NestBudget.INDENT_UNIT,
    ) : BubbleNestEvent()
}

/**
 * 气泡嵌套层级判定密封结论（sealed 三分支；边界态各带非空原因与留痕信息，禁 `null` 兜底、
 * 禁静默丢弃）。
 *
 * 上层 `when(state)` 须穷尽三分支：夹取必须回报原层级与生效层级，跳层必须落拒绝，不允许静默
 * 降级；拒绝分支必须留原因码与实际行数。
 */
sealed class BubbleNestState {

    /**
     * 已分层：全部行层级均未超上限，层级与缩进量按单位换算完成。
     *
     * @param records 层级记录清单，按行序号升序稳定排列。
     * @param maxLevel 生效最大层级；恒等于 [records] 内各 [NestRecord.level] 的最大值。
     * @param rowCount 输入行数；恒等于 [records.size]。
     */
    data class Layered(
        val records: List<NestRecord>,
        val maxLevel: Int,
        val rowCount: Int,
    ) : BubbleNestState()

    /**
     * 已夹取：至少一行原始层级超过 [NestBudget.MAX_LEVEL]，生效层级封顶到上限并逐行留痕。
     *
     * @param records 层级记录清单，按行序号升序稳定排列；夹取行 [NestRecord.originalLevel] 大于
     *   [NestRecord.level]，[NestRecord.clamped] 为 true。
     * @param maxLevel 生效最大层级；夹取后恒不超过 [NestBudget.MAX_LEVEL]。
     * @param rowCount 输入行数；恒等于 [records.size]。
     * @param clampedCount 被夹取行数；恒 ≥ 1，夹取计数必须回报、禁静默压平。
     */
    data class Clamped(
        val records: List<NestRecord>,
        val maxLevel: Int,
        val rowCount: Int,
        val clampedCount: Int,
    ) : BubbleNestState()

    /**
     * 拒绝：空行集 / 行数超上限 / 缩进单位为 0 / 缩进为负 / 跳层大于 1；不补默认结论、不静默降级。
     *
     * @param reason 拒绝原因码。
     * @param message 拒绝说明留痕；非空，带实际行数或越限层级口径。
     * @param rowCount 输入清单实际行数，供上层核对拒绝线。
     */
    data class Rejected(
        val reason: NestRejectReason,
        val message: String,
        val rowCount: Int,
    ) : BubbleNestState()
}
