package io.legado.app.service

import android.app.job.JobParameters
import android.app.job.JobService
import io.legado.app.constant.AppLog
import io.legado.app.model.AutoTaskRunner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

class AutoTaskJobService : JobService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<Int, Job>()
    private val stoppedJobs = ConcurrentHashMap.newKeySet<Int>()

    override fun onStartJob(params: JobParameters): Boolean {
        return when (params.jobId) {
            AutoTaskScheduler.JOB_ID_SELF_HEAL -> startSelfHealJob(params)
            AutoTaskScheduler.JOB_ID_FIRST, AutoTaskScheduler.JOB_ID_SECOND -> startRuleJob(params)
            else -> false
        }
    }

    /**
     * 既有规则槽位（FIRST / SECOND 交替）：只跑到期自动任务流水；
     * 自愈由独立 [AutoTaskScheduler.JOB_ID_SELF_HEAL] 槽位承担，不在本分支顺带执行。
     */
    private fun startRuleJob(params: JobParameters): Boolean {
        val jobId = params.jobId
        if (!AutoTaskScheduler.shouldRetry(this)) {
            AutoTaskScheduler.markStopped(jobId)
            AutoTaskScheduler.refresh(this)
            return false
        }

        stoppedJobs.remove(jobId)
        AutoTaskScheduler.markRunning(jobId)
        val nextScheduled = AutoTaskScheduler.refresh(this, afterBatch = true)
        jobs.remove(jobId)?.cancel()
        lateinit var currentJob: Job
        currentJob = scope.launch(start = CoroutineStart.LAZY) {
            var retry = false
            try {
                executionLock.withLock {
                    AutoTaskRunner.runDueTasks(this@AutoTaskJobService)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                retry = true
                AutoTaskScheduler.cancelPendingAlternate(this@AutoTaskJobService, jobId)
                AppLog.put("Automatic task job failed", error)
            } finally {
                jobs.remove(jobId, currentJob)
                val wasStopped = stoppedJobs.remove(jobId)
                AutoTaskScheduler.markStopped(jobId)
                if (!wasStopped) {
                    jobFinished(params, retry)
                    if (!retry && !nextScheduled) {
                        AutoTaskScheduler.refresh(this@AutoTaskJobService, afterBatch = true)
                    }
                }
            }
        }
        jobs[jobId] = currentJob
        currentJob.start()
        return true
    }

    /**
     * 自愈独立槽位（用法③）：只跑自愈批次，不跑既有规则流水；
     * 认领集合由编排件经认领闸解析。批次失败只留日志与退避重试，不触台账 / 主表 / manifest。
     */
    private fun startSelfHealJob(params: JobParameters): Boolean {
        val jobId = params.jobId
        if (!AutoTaskScheduler.shouldRunSelfHeal(this)) {
            AutoTaskScheduler.cancelSelfHeal(this)
            AutoTaskScheduler.markStopped(jobId)
            return false
        }

        stoppedJobs.remove(jobId)
        AutoTaskScheduler.markRunning(jobId)
        jobs.remove(jobId)?.cancel()
        lateinit var currentJob: Job
        currentJob = scope.launch(start = CoroutineStart.LAZY) {
            var retry = false
            try {
                executionLock.withLock {
                    runSelfHealBatch()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                retry = true
                AppLog.put("Self-heal job failed", error)
            } finally {
                jobs.remove(jobId, currentJob)
                val wasStopped = stoppedJobs.remove(jobId)
                AutoTaskScheduler.markStopped(jobId)
                if (!wasStopped) {
                    jobFinished(params, retry)
                }
            }
        }
        jobs[jobId] = currentJob
        currentJob.start()
        return true
    }

    /** 自愈批次执行：开关闸已在槽位入口复核；编排件内部再收联网 / 闲时充电 / 冷却期闸。 */
    private suspend fun runSelfHealBatch() {
        runCatching {
            AutoTaskRunner.runSelfHeal(this)
        }.onFailure { error ->
            AppLog.put("Self-heal batch failed", error)
        }
    }

    override fun onStopJob(params: JobParameters): Boolean {
        val jobId = params.jobId
        stoppedJobs.add(jobId)
        jobs.remove(jobId)?.cancel()
        if (jobId == AutoTaskScheduler.JOB_ID_FIRST || jobId == AutoTaskScheduler.JOB_ID_SECOND) {
            AutoTaskScheduler.cancelPendingAlternate(this, jobId)
        }
        AutoTaskScheduler.markStopped(jobId)
        if (jobId == AutoTaskScheduler.JOB_ID_SELF_HEAL) {
            return AutoTaskScheduler.shouldRunSelfHeal(this)
        }
        return AutoTaskScheduler.shouldRetry(this)
    }

    override fun onDestroy() {
        jobs.keys.toList().forEach { jobId ->
            stoppedJobs.add(jobId)
            jobs.remove(jobId)?.cancel()
            AutoTaskScheduler.markStopped(jobId)
        }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private val executionLock = Mutex()
    }
}
