package io.legado.app.core.host.explorefade

/**
 * 错开淡入统计：只对一批已生成的帧结论做分布聚合，不重算时序。
 *
 * 分层理由：推算是 Host 的职责，聚合是 Stats 的职责；壳层看板要的是"这一屏几张卡、
 * 几张还在等、几张收满、有没有溢出或脏值"，把这类口径固定在 Stats 里，
 * 壳层就不必自己写 for 循环，也避免各处统计口径漂移。
 *
 * 兜底口径：空清单返回全零统计而不是 null；任何字段都不做除零，比率一律带分母判断。
 */
class ExplorefadeStats {

    /**
     * 汇总入口：一趟遍历同时累计各归因计数、进度和与延迟和。
     *
     * 为什么一趟：手卷刷屏时每帧都会调用，两趟遍历会多一次内存读；计数与求和互不依赖，
     * 合并可省一半访问成本，代码也只维护一个循环。
     */
    fun summarize(resolutions: List<FadeResolution>): FadeSummary {
        val total = resolutions.size
        var readyCount = 0
        var beforeCount = 0
        var runningCount = 0
        var doneCount = 0
        var overflowCount = 0
        var invalidCount = 0
        var progressSum = 0L
        var delaySum = 0L
        var maxDelay = 0L
        var placeholderCount = 0
        for (res in resolutions) {
            when (res.reason) {
                FadeReason.READY -> readyCount += 1
                FadeReason.BEFORE_START -> beforeCount += 1
                FadeReason.RUNNING -> runningCount += 1
                FadeReason.DONE -> doneCount += 1
                FadeReason.OVERFLOW -> overflowCount += 1
                FadeReason.INVALID -> invalidCount += 1
            }
            progressSum += res.progress.toLong()
            delaySum += res.delayMs
            if (res.delayMs > maxDelay) maxDelay = res.delayMs
            if (res.stillPlaceholder) placeholderCount += 1
        }
        // 平均进度：分母为零（空清单）时直接给 0，不做除零
        val avgProgress = if (total > 0) (progressSum / total).toInt() else 0
        // 平均错开延迟：同上是空清单兜底；延迟和为 Long，除完再转 Int 足够表达
        val avgDelay = if (total > 0) delaySum / total else 0L
        // 收满比：千分整数，便于与进度同单位比较；空清单给 0
        val resolvedPermille = if (total > 0) doneCount * 1000 / total else 0
        return FadeSummary(
            total = total,
            readyCount = readyCount,
            beforeCount = beforeCount,
            runningCount = runningCount,
            doneCount = doneCount,
            overflowCount = overflowCount,
            invalidCount = invalidCount,
            placeholderCount = placeholderCount,
            progressSum = progressSum,
            avgProgress = avgProgress,
            delaySum = delaySum,
            avgDelayMs = avgDelay,
            maxDelayMs = maxDelay,
            resolvedPermille = resolvedPermille
        )
    }

    /**
     * 只看某一归因的帧：壳层做"只重播未收满的卡"时按归因过滤，顺序保持原清单次序。
     * 适用条件：入参已是同一屏的帧清单；返回新清单，不改原表。
     */
    fun filterByReason(
        resolutions: List<FadeResolution>,
        reason: FadeReason
    ): List<FadeResolution> {
        val out = ArrayList<FadeResolution>()
        for (res in resolutions) {
            if (res.reason == reason) out.add(res)
        }
        return out
    }

    /**
     * 未收满清单：给壳层续播用，按进度升序（进度低的先播，视觉上更像手卷铺开）。
     * 为什么按进度排：同一时刻取样时，先到达的卡进度本就更低者已播更久，
     * 用进度升序可让"最落后"的卡优先，避免观感上出现明显断档。
     */
    fun pendingSorted(resolutions: List<FadeResolution>): List<FadeResolution> {
        val pending = ArrayList<FadeResolution>()
        for (res in resolutions) {
            if (res.reason != FadeReason.DONE && res.reason != FadeReason.INVALID) {
                pending.add(res)
            }
        }
        pending.sortWith { left, right -> left.progress.compareTo(right.progress) }
        return pending
    }

    /**
     * 是否需要整块降级：非法数或溢出数为正即真。
     * 口径理由：手卷是一整块动画，单卡脏值会让整块节奏断裂，宁可整块降级也不做半截动画。
     */
    fun needsDegrade(summary: FadeSummary): Boolean {
        return summary.invalidCount > 0 || summary.overflowCount > 0
    }

    /**
     * 单行看板文案：给调试面板与人读日志，一次说清总数、收满数、异常数。
     */
    fun describe(summary: FadeSummary): String {
        if (summary.total == 0) return "本屏无卡，手卷未展开"
        return "共 %d 卡，收满 %d，占位 %d，溢出 %d，脏值 %d，平均进度 %d/1000".format(
            summary.total,
            summary.doneCount,
            summary.placeholderCount,
            summary.overflowCount,
            summary.invalidCount,
            summary.avgProgress
        )
    }

    /**
     * 节奏档位：按平均错开延迟归三档，供壳层决定骨架呼吸的快慢。
     * 阈值口径：单卡步长 60ms 为基准，平均落差在半档内算标准，超出视为偏慢或偏快。
     */
    fun paceBand(summary: FadeSummary): String {
        if (summary.total == 0) return "无卡"
        return when {
            summary.avgDelayMs <= ExplorefadeConstants.STAGGER_PER_CARD_MS / 2 -> "偏快"
            summary.avgDelayMs <= ExplorefadeConstants.STAGGER_PER_CARD_MS * 2 -> "标准"
            else -> "偏慢"
        }
    }

    /**
     * 两屏对照：收满比高者更好，持平看平均进度，仍持平按持平返回 0。
     * 为什么先比收满比：手卷观感首先取决于"有几张已经铺开"，进度只是铺开的程度。
     */
    fun compare(left: FadeSummary, right: FadeSummary): Int {
        if (left.resolvedPermille != right.resolvedPermille) {
            return left.resolvedPermille.compareTo(right.resolvedPermille)
        }
        return left.avgProgress.compareTo(right.avgProgress)
    }
}

/**
 * 一屏帧的聚合结论（全部整数/Long，禁 null 兜底）。
 *
 * @property total 帧总数。
 * @property readyCount READY 帧数（复位后的中性帧）。
 * @property beforeCount 未到起点帧数。
 * @property runningCount 动画中帧数。
 * @property doneCount 已收满帧数。
 * @property overflowCount 超槽位帧数。
 * @property invalidCount 非法入参帧数。
 * @property placeholderCount 仍占骨架位的帧数。
 * @property progressSum 进度总和，供上层二次求均值。
 * @property avgProgress 平均进度千分值。
 * @property delaySum 错开延迟总和毫秒。
 * @property avgDelayMs 平均错开延迟毫秒。
 * @property maxDelayMs 最大错开延迟毫秒。
 * @property resolvedPermille 收满比千分值。
 */
data class FadeSummary(
    val total: Int,
    val readyCount: Int,
    val beforeCount: Int,
    val runningCount: Int,
    val doneCount: Int,
    val overflowCount: Int,
    val invalidCount: Int,
    val placeholderCount: Int,
    val progressSum: Long,
    val avgProgress: Int,
    val delaySum: Long,
    val avgDelayMs: Long,
    val maxDelayMs: Long,
    val resolvedPermille: Int,
)
