package io.legado.app.ui.timeline

/**
 * 乙组时间轴宿主共享契约（W4 · 乙-4 马克思轴 / 乙-5 党史轴）。
 *
 * 本文件只放五件宿主共用的阶段枚举；各件的 State / Action / Store 互不 import，
 * 只读本枚举。Host 层不持 View、不 startActivity，副作用由 Store 登记回调，
 * 视觉层消费状态快照。
 */
enum class TimelinePhase {
    /** 无数据：给空态文案 + 重试入口，禁空白页。 */
    EMPTY,

    /** 加载中：给轴骨架，禁永久“加载中…”。 */
    LOADING,

    /** 数据落地：条目正常呈现。 */
    READY,

    /** 失败：保留已解析部分 + 角标告警，给降级件。 */
    FAILURE,
}
