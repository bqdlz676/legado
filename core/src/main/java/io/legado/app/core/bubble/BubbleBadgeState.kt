package io.legado.app.core.bubble

/**
 * 气泡角标「同屏数量 · 优先级堆叠 · 超量合并」状态机冻结纯 JVM 内核（A 段写码期；
 * core 侧只落不可变状态与封闭事件，不接 UI 渲染、不触网、不读时钟、不引平台类型）。
 *
 * 〔分工划界〕书架卡片状态角标归 `core/badge/BookStateBadge.kt`；气泡正文截断 / 展开归
 * [BubbleTruncationState]。本件只回答「同一气泡上挂哪几枚来源角标、谁先上屏、同来源如何
 * 合并计数、超可见上限如何合成总括或截断、非法计数如何拒绝」，不做角位排布、不做文案翻译、
 * 不补渲染层样式。
 *
 * 〔纯 JVM 口径〕不可变数据 + sealed 封闭分支；零计数 / 负计数 / 空来源码各带显式原因码，
 * 禁 `null` 兜底、禁默认值静默降级；阈值集中在 [BubbleBadgeBudget]，改口径只改这里。
 */

// ---- 阈值锚点（只锚规格行号；无规格口径在此写兜底理由） ----

/**
 * 角标堆叠阈值常量集中处；上层只引用本对象，不在实现里散落魔法数。
 *
 * 〔回源〕可见条数锚 `docs/落文-规格切片/切片-02-气泡协议.md:6`：`body: String, // 气泡内 2~3 行解释`，
 * 取上限 3 条；规格未给角标条数口径，与正文行上限同档兜底。硬截断线规格未给，按下方兜底理由取值。
 */
object BubbleBadgeBudget {

    /**
     * 同屏可见角标条数上限；锚切片-02:6「气泡内 2~3 行解释」取上限 3。
     * 兜底：规格未给角标条数，与气泡正文行上限同档，避免同屏角标压过正文。
     */
    const val VISIBLE_LIMIT: Int = 3

    /**
     * 分组硬截断线：超过此组数的尾部条目直接丢弃并落 [BubbleBadgeState.Capped]。
     * 兜底：规格未给；取 12 组——同屏角标只服务多命中来源提示，超出即认为上游 Provider
     * 产出失控，尾部截断交上层查 Provider，不在气泡内无限堆叠。
     */
    const val MAX_GROUPS: Int = 12

    /** 总括条计数文案模板；`%d` 为被合并的来源条目数，由堆叠器按口径填充。 */
    const val SUMMARY_TEXT_TEMPLATE: String = "其余 +%d"

    /** 总括条来源码固定值；不与任何上游来源码冲突，供清除 / 对账时识别。 */
    const val SUMMARY_SOURCE_CODE: String = "__bubble_badge_summary__"
}

/** 拒绝态原因码；负计数与空来源码各占一档，不共用一条笼统失败。 */
enum class BadgeRejectReason {

    /** 命中计数为负：不是合法量级，拒绝堆叠，交上层修来源数据。 */
    NEGATIVE_COUNT,

    /** 来源类型码为空串 / 纯空白：无法做同来源合并与字典序决胜，拒绝堆叠。 */
    BLANK_SOURCE_CODE,
}

/**
 * 待堆叠角标原始条目（不可变；堆叠器不改入参）。
 *
 * @property sourceCode 来源类型稳定码；同码合并计数，同优先级时按此码字典序决胜
 * @property sourceLabel 来源类型显示名；计数合并后按「名 +N」口径拼成上屏文本
 * @property priority 堆叠优先级：数值越大越先上屏
 * @property count 该来源命中计数；0 不上屏，<0 落 [BubbleBadgeState.Rejected]
 * @property text 上游已解析的单条显示文本；计数合并口径由内核覆盖，原样保留供接线层回查
 */
data class BubbleBadge(
    val sourceCode: String,
    val sourceLabel: String,
    val priority: Int,
    val count: Int,
    val text: String,
)

/**
 * 上屏角标描述：内核输出面，视觉层只据此绘制，不反查原始状态字段。
 *
 * @property sourceCode 来源类型码；总括条为 [BubbleBadgeBudget.SUMMARY_SOURCE_CODE]
 * @property sourceLabel 来源类型显示名；总括条为「其余」
 * @property priority 优先级冗余副本，便于接线层二次排序不回查原始条目
 * @property count 合并后命中计数；总括条为被合并来源的命中计数之和
 * @property displayText 上屏文本：计数 1 用来源名，>1 按「来源名 +N」口径；总括条按模板
 */
data class StackedBadge(
    val sourceCode: String,
    val sourceLabel: String,
    val priority: Int,
    val count: Int,
    val displayText: String,
)

/**
 * 状态机事件；封闭分支，上层按事件驱动 [BubbleBadgeStacker] 推进状态。
 */
sealed class BubbleBadgeEvent {

    /**
     * 堆叠请求：对一组原始角标按优先级 / 计数口径出初始状态。
     *
     * @property raw 待堆叠原始条目；空集 / 全零计数落 [BubbleBadgeState.Empty]，非法落拒绝态
     */
    data class Stack(
        val raw: List<BubbleBadge>,
    ) : BubbleBadgeEvent()

    /**
     * 清除单条事件：按来源码从当前上屏集合剔除后重新走堆叠管线；码不存在时幂等原样返回。
     *
     * @property sourceCode 待剔除来源类型码；空码不触发剔除
     */
    data class DismissSource(
        val sourceCode: String,
    ) : BubbleBadgeEvent()

    /** 全清事件：回到 [BubbleBadgeState.Empty]，不留残余角标。 */
    object ClearAll : BubbleBadgeEvent()
}

/**
 * 角标堆叠结论（sealed 五分支；四个边界态各带非空原因码或可核对计数，禁 `null` 兜底）。
 *
 * 上层 `when(state)` 须穷尽五分支，不允许把任一结论读成默认空列表或空占位。
 */
sealed class BubbleBadgeState {

    /** 无角标：输入为空，或全部计数为 0；不是错误态，视觉层不挂任何角标。 */
    object Empty : BubbleBadgeState()

    /**
     * 已堆叠：分组排序后未超可见上限，无总括条。
     *
     * @property visible 上屏条目，按优先级降序、同优先级按来源码字典序排列
     * @property sourceMergedCount 同来源类型被合并进各条计数的原始条目数
     *  （可核：原始有效条数 − 分组条数；0 = 未发生同来源合并）
     */
    data class Stacked(
        val visible: List<StackedBadge>,
        val sourceMergedCount: Int,
    ) : BubbleBadgeState()

    /**
     * 已合并：条目数超可见上限，前 [BubbleBadgeBudget.VISIBLE_LIMIT] 条上屏，其余合成一条总括。
     *
     * @property visible 上屏的高优先级条目（不含总括条）
     * @property summary 总括条；[StackedBadge.displayText] 写明被合并条目数
     * @property mergedCount 被并入总括的来源条目数（可核：折叠分组条数）
     * @property sourceMergedCount 同来源合并计数，口径同 [Stacked.sourceMergedCount]
     */
    data class Merged(
        val visible: List<StackedBadge>,
        val summary: StackedBadge,
        val mergedCount: Int,
        val sourceMergedCount: Int,
    ) : BubbleBadgeState()

    /**
     * 超上限截断：分组数超硬截断线，尾部条目直接丢弃不上屏，capped 标记置真。
     *
     * @property visible 上屏条目（高优先级条目 + 超量总括条）
     * @property droppedCount 被截断丢弃的来源条目数（可核：硬截断线之外的分组条数）
     * @property capped 恒为 `true`，供上层识别发生过硬截断；与 [Merged] 的区别是本态丢弃尾部
     */
    data class Capped(
        val visible: List<StackedBadge>,
        val droppedCount: Int,
        val capped: Boolean,
    ) : BubbleBadgeState()

    /**
     * 拒绝态：非法入参（负计数 / 空来源码），不静默降级、不猜默认值。
     *
     * @property reason 拒绝原因码
     * @property detail 非空定位说明，带实际值或来源码，供上层留痕
     * @property offendingCode 触发拒绝的来源码；空码场景为 `null`
     */
    data class Rejected(
        val reason: BadgeRejectReason,
        val detail: String,
        val offendingCode: String?,
    ) : BubbleBadgeState()
}
