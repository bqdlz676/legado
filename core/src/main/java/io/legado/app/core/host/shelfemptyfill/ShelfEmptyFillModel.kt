package io.legado.app.core.host.shelfemptyfill

/**
 * 书架空态五种原因：无书 / 加载中 / 断网 / 扫描失败 / 筛选无结果。
 *
 * 为什么枚举收口在功能侧：视觉层只按原因取内置兜底文案，不允许自行拼装空态提示，
 * 避免同一原因在不同页面出现两套说法。
 */
enum class EmptyReason {

    NO_BOOKS,
    LOADING,
    NETWORK_DOWN,
    SCAN_FAILED,
    FILTER_EMPTY,
}

/**
 * 空态展示文案：原因 + 标题 + 正文 + 可操作按钮标签。
 *
 * @param reason 生成本条文案的原因；兜底回落时记录实际采用的原因
 * @param title 标题，渲染层直接展示
 * @param body 正文说明；重试满三次后由 Host 追加升级提示
 * @param actionLabel 按钮标签；仅断网 / 扫描失败非空，其余原因为 null
 */
data class EmptyHint(
    val reason: EmptyReason,
    val title: String,
    val body: String,
    val actionLabel: String?,
)

/**
 * 空态只读快照：当前原因、展示文案、累计重试次数。
 *
 * @param reason 当前空态原因；null 表示尚未设定原因（初始态 / Clear 之后）
 * @param hint 展示文案；reason 未设定时为 null
 * @param retryCount 累计重试次数；Clear 保留，Reset 归零
 */
data class EmptyState(
    val reason: EmptyReason?,
    val hint: EmptyHint?,
    val retryCount: Int,
)

/**
 * 空态状态机输入事件封闭集合。
 *
 * 视觉层只把用户操作与链路状态翻译成这些事件；迁移规则全部收口在
 * [ShelfEmptyFillHost]，外部不得就地改快照。
 */
sealed interface ShelfEmptyFillEvent {

    /** 设定空态原因，按内置文案重建提示。 */
    data class SetReason(
        val reason: EmptyReason,
    ) : ShelfEmptyFillEvent

    /** 清空当前原因与文案；retryCount 保留不归零。 */
    data object Clear : ShelfEmptyFillEvent

    /** 请求重试；仅可操作态（带按钮标签）有效。 */
    data object Retry : ShelfEmptyFillEvent

    /** 链路失败：携带失败原因；null 按未知原因兜底为 NO_BOOKS 并计非法。 */
    data class Fail(
        val reason: EmptyReason?,
    ) : ShelfEmptyFillEvent

    /** 复位：回到未设定原因的初始空态；累计统计不清零。 */
    data object Reset : ShelfEmptyFillEvent
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截。 */
enum class ShelfEmptyFillMark {

    OK,
    INVALID,
    REJECTED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class ShelfEmptyFillStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
