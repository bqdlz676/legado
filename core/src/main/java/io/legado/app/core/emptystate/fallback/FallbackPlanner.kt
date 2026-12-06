package io.legado.app.core.emptystate.fallback

import io.legado.app.core.emptystate.EmptyState
import io.legado.app.core.emptystate.StateSignals

/**
 * 边界态 → [FallbackPlan] 的纯规划器。为什么规划不碰 Compose / IO：规划结果要能在纯 JVM
 * 单测里逐分支构造信号核对；动作映射表集中在此文件，新增边界态只补一行 when 分支。
 *
 * 恢复口径：能靠本机快照或就地调参恢复记 [FallbackPlan.canRecoverInPlace] = true；
 * 需用户出页授权、或本机无快照必须等链路恢复的记 false。
 */
object FallbackPlanner {

    /**
     * 按当前态与信号出计划。信号里的 [StateSignals.hasCache] 只影响断网分支选快照还是预缓存，
     * 不参与态判定（态判定归 [io.legado.app.core.emptystate.StateClassifier]）。
     */
    fun plan(state: EmptyState, signals: StateSignals = StateSignals()): FallbackPlan = when (state) {
        // 权限拒：必须引导去系统授权，当前流程内无法就地恢复。
        EmptyState.PermissionDenied -> FallbackPlan(
            actions = listOf(FallbackAction.GuidePermission),
            canRecoverInPlace = false,
        )

        // 断网：有本机快照可就地退缓存；无快照只能先预缓存、等链路回来，不可就地恢复。
        EmptyState.NetworkDown -> if (signals.hasCache) {
            FallbackPlan(listOf(FallbackAction.RecentSnapshot), canRecoverInPlace = true)
        } else {
            FallbackPlan(listOf(FallbackAction.PreCache), canRecoverInPlace = false)
        }

        // 同名歧义：就地展开候选列表，由用户点选归并，不离开本页。
        EmptyState.DisambiguationFailed -> FallbackPlan(
            actions = listOf(FallbackAction.ExpandCandidates),
            canRecoverInPlace = true,
        )

        // 年份缺失：本机信息不足以补全年份，需多源复核，当前视图内不可就地补全。
        EmptyState.YearMissing -> FallbackPlan(
            actions = listOf(FallbackAction.RelaxFilter),
            canRecoverInPlace = false,
        )

        // 掉帧：就地降粒子 / 画质档位换流畅，无需出页。
        EmptyState.FrameDropped -> FallbackPlan(
            actions = listOf(FallbackAction.LowerQuality),
            canRecoverInPlace = true,
        )

        // 加载中：后台预热缓存，回灌途中不抢画空态。
        EmptyState.Loading -> FallbackPlan(
            actions = listOf(FallbackAction.PreCache),
            canRecoverInPlace = true,
        )

        // 空组：就地放宽筛选或换关键词再查。
        EmptyState.NoData,
        EmptyState.SearchNoResult,
        -> FallbackPlan(
            actions = listOf(FallbackAction.RelaxFilter),
            canRecoverInPlace = true,
        )

        // 就绪态本不走兜底块；此处仍给一个满足非空不变量的中性计划，渲染层按态直出内容、不挂动作键。
        EmptyState.Ready -> FallbackPlan(
            actions = listOf(FallbackAction.PreCache),
            canRecoverInPlace = true,
        )
    }
}
