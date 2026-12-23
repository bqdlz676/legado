package io.legado.app.ui2.dailyquote

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * 每日一句调度：WorkManager 唯一周期任务，每天 08:00 触发 [DailyQuoteWorker]。
 *
 * - 周期 24h；初始延迟算到下一个 08:00（[initialDelayMillis] 纯函数）；
 * - [ExistingPeriodicWorkPolicy.KEEP]：已存在任务不重复建，进程重建 / 重装后按周期续跑；
 * - 任务名稳定，便于 [cancel] 收口与排障。
 */
object DailyQuoteScheduler {

    const val WORK_NAME = "daily_quote_work"
    private const val HOUR = 8
    private const val MINUTE = 0

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<DailyQuoteWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(
                initialDelayMillis(Instant.now(), ZoneId.systemDefault(), HOUR, MINUTE),
                TimeUnit.MILLISECONDS,
            )
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
    }
}
