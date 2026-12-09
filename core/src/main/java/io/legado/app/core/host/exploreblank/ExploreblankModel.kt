package io.legado.app.core.host.exploreblank

/**
 * 探索页空白态归因契约（exploreblank）：判定「探索页无内容」的多种成因，并为每种成因给可继续的出口。
 * 为什么单包定契约：成因优先级与出口映射在一处约束，壳层不允许落到无动作的死空白态。
 * 纯度约束：可达性、源数、筛选数等全部来自入参，本包不读系统钟、不碰 IO、不引协程/日志/随机；同一入参反复判定结论恒定。
 */

/** 空白成因：POPULATED 有内容；其余五类为不同成因的空态。 */
enum class ExploreCause {
    /** 有内容：探索结果正常展示。 */
    POPULATED,

    /** 未配置书源：没有可用来源可拉取。 */
    SOURCE_NOT_CONFIGURED,

    /** 网络不可达：断开或离线，无法刷新目录。 */
    OFFLINE,

    /** 筛选过窄：现有筛选条件把结果全部滤掉。 */
    FILTER_TOO_NARROW,

    /** 目录为空：源与筛选都正常，但目录本身没有条目。 */
    CATALOG_EMPTY,

    /** 加载失败：请求出错或入参非法，需重试。 */
    LOAD_FAILED,
}

/** 可继续的出口：每种空态成因都映射到一个有动作的出口，禁止无动作死空白。 */
enum class ExploreExit(val label: String) {
    /** 去添加可用书源。 */
    ADD_SOURCE("添加书源"),

    /** 重新加载 / 重试。 */
    RETRY("重新加载"),

    /** 放宽或清除当前筛选。 */
    CLEAR_FILTER("放宽筛选"),

    /** 回书架继续读已有书籍。 */
    BROWSE_SHELF("回书架"),

    /** 刷新探索结果。 */
    REFRESH("刷新探索"),
}

/**
 * 探索结论封闭集合：正常 [Populated]；边界 [SourceNotConfigured] / [Offline] / [FilterTooNarrow] /
 * [CatalogEmpty] / [LoadFailed]，各带 reason 与出口。
 * 为什么用 sealed：结论只有这几种合法取值，收口在编译期，上层不可能拼出第四个结论类型。
 */
sealed interface ExploreOutcome {
    /** 结论说明：空态成因必须写明，供提示与留痕。 */
    val reason: String

    /** 该结论对应的可继续出口。 */
    val exit: ExploreExit

    /** 有内容：探索结果正常，条目数透传。 */
    data class Populated(
        /** 可展示条目数。 */
        val entryCount: Int,
        override val reason: String,
    ) : ExploreOutcome {
        override val exit: ExploreExit = ExploreExit.REFRESH
    }

    /** 未配置书源：出口为添加书源。 */
    data class SourceNotConfigured(
        override val reason: String,
    ) : ExploreOutcome {
        override val exit: ExploreExit = ExploreExit.ADD_SOURCE
    }

    /** 网络不可达：出口为重试。 */
    data class Offline(
        override val reason: String,
    ) : ExploreOutcome {
        override val exit: ExploreExit = ExploreExit.RETRY
    }

    /** 筛选过窄：出口为放宽筛选。 */
    data class FilterTooNarrow(
        override val reason: String,
    ) : ExploreOutcome {
        override val exit: ExploreExit = ExploreExit.CLEAR_FILTER
    }

    /** 目录为空：出口为回书架。 */
    data class CatalogEmpty(
        override val reason: String,
    ) : ExploreOutcome {
        override val exit: ExploreExit = ExploreExit.BROWSE_SHELF
    }

    /** 加载失败：出口为重试；入参非法也兜底到此态。 */
    data class LoadFailed(
        override val reason: String,
    ) : ExploreOutcome {
        override val exit: ExploreExit = ExploreExit.RETRY
    }
}
