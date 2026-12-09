package io.legado.app.core.host.exploreblank

/**
 * 探索空白态归因判定器（纯 JVM，可单测）。
 * 判定口径：非法负值最先拦截；加载失败优先；再判离线；无书源；筛选滤空；目录本身为空；其余为有内容。
 * 为什么固定这个优先级：失败与离线是硬故障先挡；无书源与筛选滤空是可配置问题；目录为空才是内容侧结果，层级不可颠倒。
 */
class ExploreblankHost {

    /**
     * 判定探索页结论。
     * 适用条件：条目数、源数、筛选数任意取值，可达性与加载失败为布尔；nowMs 仅入参透传，不取系统时钟；结果恒非空、不抛异常。
     */
    fun judge(
        entryCount: Int,
        sourceCount: Int,
        reachable: Boolean,
        activeFilterCount: Int,
        loadFailed: Boolean,
        nowMs: Long,
    ): ExploreOutcome {
        if (entryCount < 0 || sourceCount < 0 || activeFilterCount < 0) {
            // 负计数：入参非法，按加载失败兜底，出口重试。
            return ExploreOutcome.LoadFailed(
                "入参非法（条目 $entryCount / 源 $sourceCount / 筛选 $activeFilterCount），按加载失败处理"
            )
        }
        if (loadFailed) {
            // 加载失败：请求出错，出口重试。
            return ExploreOutcome.LoadFailed("探索内容加载失败，可重新加载重试")
        }
        if (!reachable) {
            // 离线：网络不可达，先恢复网络再重试。
            return ExploreOutcome.Offline("当前网络不可达，恢复网络后重试")
        }
        if (sourceCount == 0) {
            // 未配置书源：没有来源可拉取，出口添加书源。
            return ExploreOutcome.SourceNotConfigured("尚未配置可用书源，先添加来源再浏览")
        }
        if (activeFilterCount > 0 && entryCount == 0) {
            // 筛选滤空：条件过窄把结果全部滤掉，出口放宽筛选。
            return ExploreOutcome.FilterTooNarrow("当前筛选条件过窄，已无匹配结果，可放宽筛选")
        }
        if (entryCount == 0) {
            // 目录为空：源与筛选都正常，目录本身无条目，出口回书架。
            return ExploreOutcome.CatalogEmpty("书源目录暂无内容，可先回书架阅读已有书籍")
        }
        // 有内容：条目数透传。
        return ExploreOutcome.Populated(entryCount = entryCount, reason = "探索结果正常，共 $entryCount 条")
    }

    /** 是否为空态：除 Populated 外均为需要给出口的空态。 */
    fun isEmptyOutcome(outcome: ExploreOutcome): Boolean = outcome !is ExploreOutcome.Populated

    /** 提取条目数：空态返回 0，供列表快速取数。 */
    fun entryCountOf(outcome: ExploreOutcome): Int =
        (outcome as? ExploreOutcome.Populated)?.entryCount ?: 0

    /** 成因标签：把结论映射回成因枚举，供批次分布统计。 */
    fun causeOf(outcome: ExploreOutcome): ExploreCause = when (outcome) {
        is ExploreOutcome.Populated -> ExploreCause.POPULATED
        is ExploreOutcome.SourceNotConfigured -> ExploreCause.SOURCE_NOT_CONFIGURED
        is ExploreOutcome.Offline -> ExploreCause.OFFLINE
        is ExploreOutcome.FilterTooNarrow -> ExploreCause.FILTER_TOO_NARROW
        is ExploreOutcome.CatalogEmpty -> ExploreCause.CATALOG_EMPTY
        is ExploreOutcome.LoadFailed -> ExploreCause.LOAD_FAILED
    }
}
