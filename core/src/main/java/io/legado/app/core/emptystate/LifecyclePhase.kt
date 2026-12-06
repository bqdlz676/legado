package io.legado.app.core.emptystate

/**
 * 为什么单列四态归组：四态契约（加载 / 就绪 / 空 / 失败）是上层状态机的收口口径，失败与空
 * 不能混在一组画法里；归组规则集中在此文件，避免渲染层各自按枚举值重复 when 归类。
 */
enum class LifecyclePhase {

    /** 加载中：数据回灌途中，骨架或等待提示承接。 */
    Loading,

    /** 就绪：有正文可展示，容器直出内容。 */
    Ready,

    /** 空：有范围但条目为零或字段缺失，给引导性兜底。 */
    Empty,

    /** 失败：链路 / 权限 / 消歧 / 画质受阻，给可重试或可绕行的兜底。 */
    Failed,
}

/**
 * 枚举值 → 生命周期归组的唯一映射。
 *
 * 为什么用扩展函数而不是字段：[EmptyState] 只做身份枚举，归组属于视图分层口径，
 * 放扩展处便于在不改动枚举本体的前提下调整画法分组。
 */
val EmptyState.phase: LifecyclePhase
    get() = when (this) {
        EmptyState.Loading -> LifecyclePhase.Loading
        EmptyState.Ready -> LifecyclePhase.Ready
        EmptyState.NoData,
        EmptyState.SearchNoResult,
        EmptyState.YearMissing -> LifecyclePhase.Empty
        EmptyState.NetworkDown,
        EmptyState.DisambiguationFailed,
        EmptyState.FrameDropped,
        EmptyState.PermissionDenied -> LifecyclePhase.Failed
    }
