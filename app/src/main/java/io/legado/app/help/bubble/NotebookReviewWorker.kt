package io.legado.app.help.bubble

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.Result
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.constant.NotificationId
import io.legado.app.ui.notebook.NotebookReviewActivity
import java.util.concurrent.TimeUnit

/**
 * 生字本单词级复习提醒调度（规格 原文-04 §1「复习提醒」）。
 *
 * 职责边界：
 * - WorkManager 每 6 小时轮询一次；到期条目 ≥ 3 条才推通知，少于 3 条不打扰。
 * - 通知文案口径：《书名·篇名》里有 N 个字需要复习；点击通知直接进复习列表。
 * - 权限缺失 / 读库失败 / 通知发送异常全部 [runCatching] 收口，不崩、不抛到调度层；
 *   一轮失败不进重试风暴，等下一个周期即可。
 */
object NotebookReviewScheduler {

    /** 周期任务唯一名；重复注册走 KEEP，不打断在途周期。 */
    private const val WORK_NAME = "notebook_review_periodic"

    /** 轮询间隔：6 小时（规格原文-04 §1）。 */
    private const val INTERVAL_HOURS = 6L

    /** 注册周期任务；App 启动异步段调用，任何失败只记日志，不阻启动。 */
    fun ensure(context: Context) {
        runCatching {
            val request = PeriodicWorkRequestBuilder<NotebookReviewWorker>(
                INTERVAL_HOURS,
                TimeUnit.HOURS,
            ).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }.onFailure { AppLog.put("生字本复习调度注册失败", it) }
    }
}

/** 周期轮询 Worker：读到 ≥3 条待复习生字即推一条通知。 */
class NotebookReviewWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    private val appContext = context.applicationContext

    override suspend fun doWork(): Result = runCatching {
        val now = System.currentTimeMillis()
        val entries = NotebookStore.list(appContext)
        val due = NotebookStore.dueEntries(entries, now)
        if (due.size >= MIN_NOTIFY_COUNT) {
            postReviewNotification(appContext, due)
        }
        Result.success()
    }.getOrElse {
        AppLog.put("生字本复习提醒执行失败", it)
        Result.success()
    }

    /** 待复习达到该条数才推通知（规格：≥3 条）。 */
    private companion object {
        const val MIN_NOTIFY_COUNT = 3
    }

    private fun postReviewNotification(context: Context, due: List<NotebookStore.Entry>) {
        runCatching {
            val first = due.first()
            val sourceLabel = listOf(first.bookName, first.chapterTitle)
                .filter { it.isNotBlank() }
                .joinToString("·")
            val bookLabel = if (sourceLabel.isNotBlank()) sourceLabel else "未题名篇目"
            val content = "《$bookLabel》里有 ${due.size} 个字需要复习"

            val intent = Intent(context, NotebookReviewActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE,
            )

            val notification = NotificationCompat.Builder(context, AppConst.channelIdNotebook)
                .setContentTitle(context.getString(R.string.notebook_review))
                .setContentText(content)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setSmallIcon(R.drawable.ic_history)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()

            NotificationManagerCompat.from(context)
                .notify(NotificationId.NotebookReview, notification)
        }.onFailure {
            AppLog.put("生字本复习通知发送失败\n${it.localizedMessage}", it)
        }
    }
}
