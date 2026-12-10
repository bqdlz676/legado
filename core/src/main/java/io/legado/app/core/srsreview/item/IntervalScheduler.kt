package io.legado.app.core.srsreview.item

/**
 * 间隔调度：依据作答档位计算下一次复习间隔与到期时间。
 * 纯函数：时间由 nowMs 入参给定，内部不读系统时钟、不产生副作用。
 */
object IntervalScheduler {

    private const val DAY_MS: Long = 86_400_000L    // 一天固定毫秒数：不依赖日历 API，跨时区也按固定自然日切分
    private const val RESET_DAYS: Int = 1           // 遗忘后重置间隔：次日再复习，巩固短期记忆
    private const val FIRST_DAYS: Int = 1           // 新增卡首答间隔：首日之后次日复习
    private const val MAX_INTERVAL_DAYS: Int = 365  // 间隔上限：避免单卡拖到一年以上失控

    /**
     * 计算下一张卡片状态。
     * grade<3：间隔重置为 1 天，lapses +1，ease 同步下调；
     * grade>=3：intervalDays==0 时首答取 1 天（不叠加 ×ease）；其余间隔按 ×ease 四舍五入增长，封顶 365 天。
     * @param item   当前卡片
     * @param grade  作答档位（0..5，内部先夹紧）
     * @param nowMs  当前时间戳（毫秒），外部传入
     */
    fun next(item: ReviewItem, grade: Int, nowMs: Long): ReviewItem {
        val safeGrade = GradeGuard.clamp(grade) // 先夹紧档位：避免非法输入进入分支判断
        val nextEase = EaseModel.adjust(item.ease, safeGrade)

        return if (safeGrade < 3) {
            // 遗忘分支：间隔回落、遗忘次数累加，ease 同步下调；lapses 只在遗忘时增长
            val nextInterval = RESET_DAYS
            item.copy(
                ease = nextEase,
                intervalDays = nextInterval,
                dueAtMs = nowMs + nextInterval * DAY_MS,
                lapses = item.lapses + 1
            )
        } else {
            // 熟练/中性分支：间隔按当前 ease 复利增长；新卡首答只落 1 天，不再叠加 ×ease
            val nextInterval = if (item.intervalDays == 0) {
                FIRST_DAYS
            } else {
                // ×ease 后四舍五入取整：避免小数天进入调度；封顶 365 天：超长卡不再拉长
                Math.round(item.intervalDays * nextEase).coerceAtMost(MAX_INTERVAL_DAYS)
            }
            item.copy(
                ease = nextEase,
                intervalDays = nextInterval,
                dueAtMs = nowMs + nextInterval * DAY_MS,
                lapses = item.lapses
            )
        }
    }
}
