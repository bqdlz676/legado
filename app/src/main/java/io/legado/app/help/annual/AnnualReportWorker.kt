package io.legado.app.help.annual

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.constant.NotificationId
import io.legado.app.ui.annual.AnnualReportActivity
import java.util.concurrent.TimeUnit

/**
 * 年报推送调度（规格 原文-03 §3「每年 12 月 31 日晚 8 点推通知」落文年度书单已生成）。
 *
 * 职责边界：
 * - 一次性 WorkRequest，初始延迟由纯函数 [AnnualReportAggregator.nextAnnualPushTime] 算出，
 *   跨过本年 12/31 20:00 后自动排到下一年；重复注册走 KEEP，不打断在途任务。
 * - 通知点击直达 [AnnualReportActivity]；权限缺失 / 读库失败 / 发送异常全部 [runCatching]
 *   收口，不崩、不进重试风暴，等下一个年度周期即可。
 */
object AnnualReportScheduler {

    /** 年报推送任务唯一名；重复注册 KEEP。 */
    private const val WORK_NAME = "annual_report_push"

    /** 注册年度推送任务；App 启动异步段调用，任何失败只记日志，不阻启动。 */
    fun ensure(context: Context) {
        runCatching {
            val now = System.currentTimeMillis()
            val delayMillis = (AnnualReportAggregator.nextAnnualPushTime(now) - now)
                .coerceAtLeast(0L)
            val request = OneTimeWorkRequestBuilder<AnnualReportWorker>()
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request,
            )
        }.onFailure { AppLog.put("年报推送调度注册失败", it) }
    }
}

/** 年报推送 Worker：到期推一条「落文年度书单已生成」通知。 */
class AnnualReportWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    private val appContext = context.applicationContext

    override suspend fun doWork(): Result = runCatching {
        postAnnualNotification(appContext)
        Result.success()
    }.getOrElse {
        AppLog.put("年报推送执行失败", it)
        Result.success()
    }

    private fun postAnnualNotification(context: Context) {
        runCatching {
            val intent = Intent(context, AnnualReportActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE,
            )

            val notification = NotificationCompat.Builder(context, AppConst.channelIdAnnualReport)
                .setContentTitle(context.getString(R.string.annual_report_notify_title))
                .setContentText(context.getString(R.string.annual_report_notify_text))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setSmallIcon(R.drawable.ic_history)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()

            NotificationManagerCompat.from(context)
                .notify(NotificationId.AnnualReport, notification)
        }.onFailure {
            AppLog.put("年报推送通知发送失败\n${it.localizedMessage}", it)
        }
    }
}
