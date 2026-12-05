package io.legado.app.core.host.sharecardflow

/**
 * 分享卡导出流程状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的枚举、快照与事件封闭集合，不引用其他 host 包（siblingFree）。
 *
 * 设计边界：本文件只描述「模板 / 阶段 / 事件」，阶段合法性裁决、失败回退与重试
 * 收口在 [ShareCardFlowHost]；渲染层只消费快照。
 */

/** 分享卡四模板：绢帛 / 宣纸 / 墨爆 / 暖金。 */
enum class ShareTemplate {

    PAPER,
    SILK,
    INK,
    GOLD,
}

/** 导出五阶段：空闲 → 渲染 → 保存 → 完成；失败为旁路终态，可重试回上一阶段。 */
enum class ExportStage {

    IDLE,
    RENDERING,
    SAVING,
    DONE,
    FAILED,
}

/**
 * 导出流程只读快照（不可变，外部只读）。
 *
 * @property template 当前选中模板；切模板不清空 [excerptCount]。
 * @property stage 当前导出阶段；非法跳步不会改动它。
 * @property excerptCount 待导出摘录条数；负值钳为 0。
 */
data class ShareState(
    val template: ShareTemplate,
    val stage: ExportStage,
    val excerptCount: Int,
)

/** 事件封闭集合：上层把用户操作与渲染回调翻译成这些事件，迁移规则收口在 [ShareCardFlowHost]。 */
sealed interface ShareEvent {

    /** 切换模板；不清空摘录条数。 */
    data class PickTemplate(
        val template: ShareTemplate,
    ) : ShareEvent

    /** 设置摘录条数；负值钳为 0。 */
    data class SetExcerptCount(
        val n: Int,
    ) : ShareEvent

    /** 开始导出；零摘录拒绝并进 Empty。 */
    data object Start : ShareEvent

    /** 渲染完成回调：RENDERING → SAVING。 */
    data object Rendered : ShareEvent

    /** 保存完成回调：SAVING → DONE。 */
    data object Saved : ShareEvent

    /** 导出失败回调；只能从 RENDERING / SAVING 进入 FAILED。 */
    data class Fail(
        val reason: String,
    ) : ShareEvent

    /** 失败重试：FAILED 回上一阶段；非 FAILED 发出计非法。 */
    data object Retry : ShareEvent

    /** 复位：回 IDLE，保留模板与摘录条数。 */
    data object Reset : ShareEvent
}
