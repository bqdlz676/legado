package io.legado.app.help.study

/**
 * 遗忘曲线复习调度 · 纯算法层。
 *
 * 〔边界约定〕本层不读系统时钟、不调用任何 Android API；所有时间基准由调用方注入 [nowMs]，
 * 保证纯 JVM 可测、同一时间戳在任何机器与时区下结论一致。通知展示、开关、DB 读写均由既有提醒层负责，本层只回答「什么时候该复习、挑哪几条」。
 */

/**
 * 一条待复习条目。
 *
 * @param key 稳定唯一标识（生字本词条等）；通知选序时作为同日内的兜底排序键，须可稳定比较。
 * @param addedAtMs 入册时间（epoch ms）；从未复习时作为到期锚点，避免 [lastReviewMs] 为 0 被误判成远古逾期。
 * @param lastReviewMs 上次复习完成时间（epoch ms）；0 表示尚未复习过。
 * @param reviewCount 成功复习次数，用于沿间隔阶梯抬升档位。
 * @param lapses 回忆失败（遗忘）次数，每记一次把有效档位回退一档。
 */
data class ReviewItem(
    val key: String,
    val addedAtMs: Long,
    val lastReviewMs: Long,
    val reviewCount: Int,
    val lapses: Int
)

/**
 * 间隔阶梯、到期判定、通知门槛与免打扰时段的无状态纯函数集合；调用方持有自己的时间与数据。
 */
object ForgettingCurve {

    private const val MINUTE_MS: Long = 60_000L
    private const val DAY_MS: Long = 24 * 60 * MINUTE_MS

    /**
     * 间隔阶梯（毫秒），下标即有效档位。
     *
     * 〔为什么这么设〕对照艾宾浩斯遗忘曲线：刚记牢时遗忘最快，所以首档只给 10 分钟，趁记忆还新鲜先巩固一次；
     * 之后按 1d → 2d → 4d 近等比拉长，再放宽到 7d / 15d / 30d，对应「越记得牢、复习越稀疏」。
     * 30d 是长期留存上限：继续复习也不再无限拉长，避免本就不牢的记忆被拖到遗忘边缘。阶梯收在常量里，读数/调档都只改这一处。
     */
    private val LADDER_MS: List<Long> = listOf(
        10L * MINUTE_MS,             // 0 首档：入册或回退到底，10 分钟后再见
        1L * DAY_MS,                 // 1 一日
        2L * DAY_MS,                 // 2 两日
        4L * DAY_MS,                 // 3 四日
        7L * DAY_MS,                 // 4 七日
        15L * DAY_MS,                // 5 十五日
        30L * DAY_MS                 // 6 三十日：上限档，再复习也不再拉长
    )

    /** 通知门槛：最近 7 天内到期条目达到该数量才推送，避免零星一条也打扰用户。 */
    private const val NOTIFY_THRESHOLD: Int = 3

    /** 统计窗口：只看最近 7 天内到期过的条目；库存里的陈年旧账不计入推送门槛。 */
    private const val RECENT_WINDOW_MS: Long = 7L * DAY_MS

    /**
     * 计算下次复习间隔（毫秒）。
     *
     * 〔为什么 lapse 要回退〕一次回忆失败说明上一档间隔已经超出记忆保持能力，若沿原档继续拉长，条目会直接沉底再想不起来；
     * 因此每记一次 lapse 把有效档位退回一档，重新沿阶梯往上爬。回退不低于首档：失败后重新进入也从最密档开始，
     * 不会出现负间隔，也不会比 10 分钟更短地反复抖动。
     *
     * 入参为负时按 0 兜底（脏数据不崩）；有效档位 = reviewCount - lapses，夹在 [0, 末档] 内。
     */
    fun nextIntervalMs(reviewCount: Int, lapses: Int): Long {
        val positiveReviews = reviewCount.coerceAtLeast(0)
        val positiveLapses = lapses.coerceAtLeast(0)
        val rawIndex = positiveReviews - positiveLapses
        val index = rawIndex.coerceIn(0, LADDER_MS.lastIndex)
        return LADDER_MS[index]
    }

    /** 条目到期时间：上次复习时间 + 当前档间隔；从未复习（[ReviewItem.lastReviewMs] ≤ 0）时锚定入册时间。 */
    private fun dueMs(item: ReviewItem): Long {
        val anchor = if (item.lastReviewMs > 0L) item.lastReviewMs else item.addedAtMs
        return anchor + nextIntervalMs(item.reviewCount, item.lapses)
    }

    /**
     * 返回已到期条目，按到期时间升序。
     * 未到期（到期时间晚于 [nowMs]）不返回；空表原样返回空列表，不抛异常、不出空白态。
     */
    fun dueItems(items: List<ReviewItem>, nowMs: Long): List<ReviewItem> =
        items.filter { dueMs(it) <= nowMs }
            .sortedBy { dueMs(it) }

    /**
     * 是否达到推送门槛：最近 7 天内「到期过」的条目数 ≥ [NOTIFY_THRESHOLD]。
     *
     * 〔为什么只统计近 7 天〕陈年逾期的库存条目不代表当下的记忆压力，计入会把门槛长期顶满、通知变成常态打扰；
     * 窗口外的旧账交给用户主动翻找，不进通知判断。统计区间为 [nowMs - 窗口, nowMs]。
     */
    fun shouldNotify(items: List<ReviewItem>, nowMs: Long): Boolean {
        val windowStart = nowMs - RECENT_WINDOW_MS
        val recentDueCount = items.count { item ->
            val due = dueMs(item)
            due <= nowMs && due >= windowStart
        }
        return recentDueCount >= NOTIFY_THRESHOLD
    }

    /**
     * 为通知正文挑选前 [limit] 条已到期条目。
     *
     * 〔为什么要稳定排序〕每次轮询通知都必须让同一批数据给出同一份名单：先按到期时间升序，
     * 同日再按 [ReviewItem.key] 字典序兜底。排序键确定、 ties 可复现，保证相邻两次选出的条目与顺序一致，
     * 避免通知标题与内容来回抖动。[limit] 非正时返回空列表。
     */
    fun selectForNotify(
        items: List<ReviewItem>,
        nowMs: Long,
        limit: Int = NOTIFY_THRESHOLD
    ): List<ReviewItem> {
        if (limit <= 0) return emptyList()
        return items.filter { dueMs(it) <= nowMs }
            .sortedWith(compareBy({ dueMs(it) }, { it.key }))
            .take(limit)
    }

    /**
     * 是否处于夜间免打扰时段。
     *
     * 跨零点（startHour > endHour）命中 [startHour, 24) 或 [0, endHour)；不跨零点命中 [startHour, endHour)。
     * 端点 endHour 整点视为已离开免打扰；起止同点时按全天静默处理，避免边界空窗。
     *
     * 小时从 epoch ms 按 UTC 折算（`ms / 3600_000 mod 24`），不读设备时区、不调系统日历，
     * 保证同一时间戳在任何机器上结论一致；需要按本地时区免打扰时，由调用方先换算好再传入。
     */
    fun isWithinQuietHours(nowMs: Long, startHour: Int = 22, endHour: Int = 8): Boolean {
        val hour = (((nowMs / 3_600_000L) % 24) + 24) % 24
        val start = startHour.coerceIn(0, 23)
        val end = endHour.coerceIn(0, 23)
        return when {
            start > end -> hour >= start || hour < end
            start == end -> true
            else -> hour >= start && hour < end
        }
    }
}
