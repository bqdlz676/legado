package io.legado.app.service

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.model.AutoTask
import io.legado.app.model.AutoTaskSchedulePolicy
import io.legado.app.utils.getPrefBoolean
import splitties.init.appCtx

object AutoTaskScheduler {

    const val JOB_ID_FIRST = 0x41555401
    const val JOB_ID_SECOND = 0x41555402

    /**
     * 「未解断点自愈」独立槽位 id（用法③）。
     *
     * 口径：与既有规则槽位共用同一 JobScheduler 通道与 `AutoTaskJobService` 执行体，
     * 不另起调度器；退避沿用 [RETRY_BACKOFF_MS] 线性策略，持久化沿用 `setPersisted(true)`，
     * 总开关复用既有 `PreferKey.autoTaskService`；联网 / 闲时 / 充电 / 冷却期闸由执行体收口。
     * 本槽位独立于 FIRST / SECOND 交替逻辑：只跑自愈批次，不跑既有规则流水。
     */
    const val JOB_ID_SELF_HEAL = 0x41555403

    private const val RETRY_BACKOFF_MS = 60_000L
    private val jobIds = intArrayOf(JOB_ID_FIRST, JOB_ID_SECOND)
    private val runningJobIds = linkedSetOf<Int>()

    @Synchronized
    fun refresh(
        context: Context = appCtx,
        afterBatch: Boolean = false,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        if (!context.getPrefBoolean(PreferKey.autoTaskService)) {
            cancelAll(context)
            return false
        }
        val rules = AutoTask.enabled()
        val runAt = if (afterBatch) {
            AutoTaskSchedulePolicy.nextAfterBatchAt(rules, now)
        } else {
            AutoTaskSchedulePolicy.nextDueAt(rules, now)
        }
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return false
        if (runAt == null) {
            cancelPendingJobs(scheduler)
            return false
        }
        val jobId = jobIds.firstOrNull { it !in runningJobIds } ?: return false
        cancelPendingJobs(scheduler)
        val info = JobInfo.Builder(jobId, ComponentName(context, AutoTaskJobService::class.java))
            .setMinimumLatency((runAt - now).coerceAtLeast(0L))
            .setBackoffCriteria(RETRY_BACKOFF_MS, JobInfo.BACKOFF_POLICY_LINEAR)
            .setPersisted(true)
            .build()
        return try {
            scheduler.schedule(info) == JobScheduler.RESULT_SUCCESS
        } catch (error: RuntimeException) {
            AppLog.put("Unable to schedule automatic tasks", error)
            false
        }
    }

    @Synchronized
    fun markRunning(jobId: Int) {
        runningJobIds.add(jobId)
    }

    @Synchronized
    fun markStopped(jobId: Int) {
        runningJobIds.remove(jobId)
    }

    @Synchronized
    fun cancelPendingAlternate(context: Context, currentJobId: Int) {
        val alternate = AutoTaskSchedulePolicy.alternateSlot(
            currentJobId,
            JOB_ID_FIRST,
            JOB_ID_SECOND
        )
        if (alternate !in runningJobIds) {
            context.getSystemService(JobScheduler::class.java)?.cancel(alternate)
        }
    }

    @Synchronized
    fun cancelAll(context: Context = appCtx) {
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        jobIds.forEach(scheduler::cancel)
        scheduler.cancel(JOB_ID_SELF_HEAL)
    }

    fun shouldRetry(context: Context): Boolean {
        if (!context.getPrefBoolean(PreferKey.autoTaskService)) return false
        return AutoTaskSchedulePolicy.nextAfterBatchAt(
            AutoTask.enabled(),
            System.currentTimeMillis()
        ) != null
    }

    /**
     * 自愈批次是否具备入口条件：复用自动任务总开关；联网 / 闲时充电 / 冷却期由执行体再收口。
     * 开关关闭时自愈与既有自动任务一并取消，不在后台空跑。
     */
    fun shouldRunSelfHeal(context: Context): Boolean =
        context.getPrefBoolean(PreferKey.autoTaskService)

    /**
     * 独立排程自愈槽位（用法③）。
     *
     * 复用既有 JobScheduler 通道：同一 `AutoTaskJobService` 组件、线性退避与持久化口径；
     * 与 FIRST / SECOND 规则槽位互不占用。开关关闭即撤槽位；联网 / 闲时充电 / 条目冷却期
     * 在执行体收口，本方法只负责把槽位挂上。触发时机由后续入口（设置 / 批次收尾）调用。
     *
     * @param delayMs 槽位最小延迟毫秒；条目级冷却期仍由执行体按 `lastAttemptUtc` 复核
     */
    @Synchronized
    fun scheduleSelfHeal(
        context: Context = appCtx,
        delayMs: Long = 0L,
    ): Boolean {
        if (!shouldRunSelfHeal(context)) {
            cancelSelfHeal(context)
            return false
        }
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return false
        val info = JobInfo.Builder(
            JOB_ID_SELF_HEAL,
            ComponentName(context, AutoTaskJobService::class.java)
        )
            .setMinimumLatency(delayMs.coerceAtLeast(0L))
            .setBackoffCriteria(RETRY_BACKOFF_MS, JobInfo.BACKOFF_POLICY_LINEAR)
            .setPersisted(true)
            .build()
        return try {
            scheduler.schedule(info) == JobScheduler.RESULT_SUCCESS
        } catch (error: RuntimeException) {
            AppLog.put("Unable to schedule unresolved self-heal", error)
            false
        }
    }

    /** 撤出自愈槽位；规则槽位不受影响。 */
    @Synchronized
    fun cancelSelfHeal(context: Context = appCtx) {
        context.getSystemService(JobScheduler::class.java)?.cancel(JOB_ID_SELF_HEAL)
    }

    private fun cancelPendingJobs(scheduler: JobScheduler) {
        jobIds.filter { it !in runningJobIds }.forEach(scheduler::cancel)
    }
}
