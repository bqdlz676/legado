package io.legado.app.ui.dict

/**
 * 词典弹窗热门词条分层解析（纯 JVM，可单测）。
 *
 * 数据优先级（高 → 低），口径同搜索域 D2 三档回落：
 * 1. [DictHotSource.USAGE] 本机查词频次榜（`search_keywords.usage` 降序）——真实本地日志；
 * 2. [DictHotSource.HISTORY] 最近查词历史回流——本机时间序日志；
 * 3. [DictHotSource.SEED] 随包精选典籍词——离线内置兜底，不声称实时热门；
 * 4. [DictHotSource.EMPTY] 防御空态，UI 回落引导句，不留白。
 *
 * 清洗 / 去重 / 截断统一走 [DictQueryNormalizer] 归一口径；本对象不碰网络、不碰 DAO，
 * 入参为 null / 空时安全回落，不抛异常。
 */
object DictHotResolver {

    /**
     * 内置精选词：逐词对应随包典籍（论语 / 诗经 / 楚辞 / 庄子 / 左传 / 孟子 / 老子 /
     * 尔雅 / 尚书 / 礼记），离线可用；仅作历史全空时的末档兜底，不声称实时热门。
     */
    val SEED_KEYS: List<String> = listOf(
        "论语", "诗经", "楚辞", "庄子", "左传",
        "孟子", "老子", "尔雅", "尚书", "礼记",
    )

    /**
     * 解析热门词条。
     *
     * @param usage 本机高频词（usage 降序，DAO 原始字串，允许 null）
     * @param history 最近查词历史（时间序，允许 null）
     * @param limit 热门行展示上限，默认 [DictLookupLimits.HOT_LIMIT]
     * @return 已解析的 [DictHot]；三档皆空时 [DictHot.keys] 为空、来源 [DictHotSource.EMPTY]
     */
    fun resolve(
        usage: List<String>?,
        history: List<String>?,
        limit: Int = DictLookupLimits.HOT_LIMIT,
    ): DictHot {
        val historyKeys = clean(history)

        // 第一档：本机高频词；剔除已在历史行展示的词条，避免同一词在两行重复出现。
        // clean() 已统一归一，词面逐字相等即视为重复。
        val usageKeys = clean(usage).filter { candidate ->
            historyKeys.none { history -> history == candidate }
        }
        if (usageKeys.isNotEmpty()) {
            return DictHot(usageKeys.take(limit.coerceAtLeast(0)), DictHotSource.USAGE)
        }

        // 第二档：最近查词历史回流（历史本身已清洗，这里再按热门上限截断）。
        if (historyKeys.isNotEmpty()) {
            return DictHot(
                historyKeys.take(limit.coerceAtLeast(0)),
                DictHotSource.HISTORY,
            )
        }

        // 第三档：随包精选词；清洗后仍为空（防御）→ EMPTY，面板回落引导句。
        val seedKeys = clean(SEED_KEYS)
        return if (seedKeys.isNotEmpty()) {
            DictHot(seedKeys.take(limit.coerceAtLeast(0)), DictHotSource.SEED)
        } else {
            DictHot(emptyList(), DictHotSource.EMPTY)
        }
    }

    /** 词表清洗：逐词走归一器，保留合法词面，首现去重、左到右确定序，不依赖 hash 序。 */
    private fun clean(keys: List<String>?): List<String> {
        val normalized = keys.orEmpty().mapNotNull { raw ->
            (DictQueryNormalizer.normalize(raw) as? DictQueryState.Normalized)?.normalized
        }
        return normalized.filter { it.isNotEmpty() }.distinct()
    }
}
