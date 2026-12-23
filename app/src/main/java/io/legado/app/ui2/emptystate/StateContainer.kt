package io.legado.app.ui2.emptystate

import androidx.compose.runtime.Composable
import io.legado.app.core.emptystate.fallback.FallbackAction

/** 容器分发结果：直出正文 / 挂兜底块。 */
enum class BlockKind {

    /** 就绪态：直接渲染业务正文。 */
    Content,

    /** 边界态：渲染居中兜底块，带首选动作回调。 */
    Fallback,
}

/**
 * 纯分发判断：就绪走内容，其余八态走兜底。抽成顶层函数便于本地单测逐态核对，
 * 容器内不再各自重复 when 判就绪。
 */
fun dispatch(host: StateHostState): BlockKind =
    if (host.showsContent) BlockKind.Content else BlockKind.Fallback

/**
 * 状态容器：按 [host] 分发正文或兜底块。
 *
 * - 正文态直接调 [content]；
 * - 兜底态挂 [StateBlock]，动作键点击时取 [StateHostState.primaryAction] 上抛 [onFallback]；
 *   无计划（理论上就绪态才会发生）时不触发回调，不抛异常。
 *
 * @param host 收口后的宿主态。
 * @param onFallback 首选兜底动作回调，由上层接规划执行。
 * @param content 就绪态正文槽位。
 */
@Composable
fun StateContainer(
    host: StateHostState,
    onFallback: (FallbackAction) -> Unit,
    content: @Composable () -> Unit,
) {
    when (dispatch(host)) {
        BlockKind.Content -> content()
        BlockKind.Fallback -> StateBlock(
            copy = host.copy,
            plan = host.fallbackPlan,
            onAction = { host.primaryAction?.let(onFallback) },
        )
    }
}
