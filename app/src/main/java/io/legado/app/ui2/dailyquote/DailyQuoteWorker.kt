package io.legado.app.ui2.dailyquote

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.constant.NotificationId

/**
 * 每日一句 Worker：取当日句 → 建渠道 → 竖排自定义通知。
 *
 * 通知栏只显文字：不显来源 / 作者 / 按钮（规格 5.逻辑-3）；
 * 清单为空或取句失败时不落通知，[Result.success] 收口，不重试不崩。
 */
class DailyQuoteWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val quote = DailyQuoteRepository.todayQuote() ?: return Result.success()
        ensureChannel()
        val notification = buildNotification(quote) ?: return Result.success()
        runCatching {
            NotificationManagerCompat.from(applicationContext)
                .notify(NotificationId.DailyQuote, notification)
        }
        return Result.success()
    }

    /** Android O+ 渠道缺失时补建；已存在不重复写，渠道名 / 重要性一经系统创建不可改。 */
    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = applicationContext
            .getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(AppConst.channelIdDailyQuote) != null) return
        val channel = NotificationChannel(
            AppConst.channelIdDailyQuote,
            applicationContext.getString(R.string.channel_daily_quote),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(quote: DailyQuote): Notification? {
        val contentIntent = buildContentIntent(quote) ?: return null
        val remoteViews = RemoteViews(
            applicationContext.packageName,
            R.layout.notification_daily_quote,
        ).apply {
            setTextViewText(R.id.notification_quote_text, quote.text.toVerticalLines())
        }
        return NotificationCompat.Builder(applicationContext, AppConst.channelIdDailyQuote)
            .setSmallIcon(R.drawable.ic_bookmark)
            .setContentIntent(contentIntent)
            .setCustomContentView(remoteViews)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }

    /** 点击通知落 [DailyQuoteActivity]；extra 带当日 `MM-dd`，未带则 Activity 回退今日句。 */
    private fun buildContentIntent(quote: DailyQuote): PendingIntent? {
        val intent = Intent(applicationContext, DailyQuoteActivity::class.java).apply {
            putExtra(DailyQuoteActivity.EXTRA_DAY, quote.day)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        // Android 12+ 强制 immutable；本通知回传后不改写 extra，IMMUTABLE 足够。
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        return runCatching {
            PendingIntent.getActivity(applicationContext, 0, intent, flags)
        }.getOrNull()
    }

    /** 竖排：一字一行；标点随字单列，RemoteViews 内不动态加子 View。 */
    private fun String.toVerticalLines(): String = toCharArray().joinToString("\n")
}
