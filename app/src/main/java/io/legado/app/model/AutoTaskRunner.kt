package io.legado.app.model

import android.content.Context
import com.script.rhino.RhinoInterruptError
import com.script.rhino.runScriptWithContext
import io.legado.app.constant.AppLog
import io.legado.app.data.entities.AutoTaskRule
import io.legado.app.model.unresolved.SelfHealBatchSummary
import io.legado.app.model.unresolved.UnresolvedSelfHealRunner
import io.legado.app.utils.stackTraceStr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object AutoTaskRunner {

    data class Result(
        val success: Boolean,
        val result: String? = null,
        val error: String? = null,
        val log: String
    )

    suspend fun runDueTasks(context: Context, now: Long = System.currentTimeMillis()) {
        val dueRules = AutoTaskSchedulePolicy.dueRules(AutoTask.enabled(), now)
        for (task in dueRules) {
            currentCoroutineContext().ensureActive()
            runTask(context, task, persist = true)
        }
    }

    /**
     * 自愈批次入口（用法③）：编排件在 model/unresolved 包；认领集合由编排件经认领闸解析。
     * 本门面不触台账 / 主表 / manifest，仅做调用转接。
     */
    suspend fun runSelfHeal(context: Context): SelfHealBatchSummary =
        UnresolvedSelfHealRunner.run(context)

    suspend fun runTask(
        context: Context,
        task: AutoTaskRule,
        persist: Boolean
    ): Result {
        currentCoroutineContext().ensureActive()
        val script = AutoTask.normalizeScript(task.script)
        if (script.isBlank()) {
            return failure(task, IllegalArgumentException("Task script is empty"), persist)
        }
        val startedAt = System.currentTimeMillis()
        val source = AutoTask.buildSource(task)
        Debug.log(source.bookSourceUrl, "Running ${task.name}")
        return try {
            val rawResult = runScriptWithContext {
                source.evalJS(script)
            }
            currentCoroutineContext().ensureActive()
            val actionLogs = mutableListOf<String>()
            val protocolSummary = AutoTaskProtocol.handle(rawResult, context, task.name) {
                actionLogs.add(it)
                Debug.log(source.bookSourceUrl, it)
            }
            currentCoroutineContext().ensureActive()
            val resultText = rawResult?.toString()?.take(500)
            val finishedAt = System.currentTimeMillis()
            val log = AutoTaskLogFormatter.success(
                finishedAt,
                finishedAt - startedAt,
                actionLogs,
                protocolSummary ?: resultText
            )
            if (persist) {
                AutoTask.updateRunState(task.id, finishedAt, resultText, null, log)
            }
            AppLog.put("AutoTask[${task.id}] ${task.name} completed")
            Debug.log(source.bookSourceUrl, "Task completed", state = 1000)
            Result(true, resultText, log = log)
        } catch (error: Throwable) {
            error.autoTaskCancellation()?.let { throw it }
            failure(task, error, persist)
        }
    }

    private fun failure(task: AutoTaskRule, error: Throwable, persist: Boolean): Result {
        val finishedAt = System.currentTimeMillis()
        val message = AutoTaskLogFormatter.trimError(error.localizedMessage ?: error.toString())
        val log = AutoTaskLogFormatter.failure(finishedAt, message, error.stackTraceStr)
        if (persist) {
            AutoTask.updateRunState(task.id, finishedAt, null, message, log)
        }
        AppLog.put("AutoTask[${task.id}] ${task.name} failed: $message", error)
        Debug.log("${AutoTask.SOURCE_KEY}:${task.id}", message, state = -1)
        return Result(false, error = message, log = log)
    }
}

object AutoTaskLogFormatter {

    const val MAX_LENGTH = 4_000
    const val MAX_ERROR_LENGTH = 1_000
    private val timeFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    fun success(runAt: Long, elapsedMs: Long, actions: List<String>, detail: String?): String {
        return trim(buildString {
            append("[OK] ").append(formatTime(runAt))
            append('\n').append("Elapsed: ").append(elapsedMs).append("ms")
            actions.forEach { append('\n').append("- ").append(it) }
            if (!detail.isNullOrBlank() && detail != actions.joinToString(" | ")) {
                append('\n').append("Result: ").append(detail)
            }
        })
    }

    fun failure(runAt: Long, message: String, stackTrace: String?): String {
        return trim(buildString {
            append("[ERROR] ").append(formatTime(runAt))
            append('\n').append(message)
            if (!stackTrace.isNullOrBlank()) append('\n').append(stackTrace)
        })
    }

    /** 自愈批次流水：本轮准入 / 命中 / 熔断 / 认领暂停 / 冷却计数与分桶计数。 */
    fun selfHealBatch(runAt: Long, summary: SelfHealBatchSummary): String {
        return trim(buildString {
            append("[SELF-HEAL] ").append(formatTime(runAt))
            append('\n').append("Eligible: ").append(summary.eligible)
            append(" | Candidates: ").append(summary.candidates)
            append(" | Fused: ").append(summary.fused)
            append(" | ClaimedPaused: ").append(summary.claimedPaused)
            append(" | Cooldown: ").append(summary.cooldown)
            if (summary.bucketCounts.isNotEmpty()) {
                append('\n').append("Buckets: ")
                append(
                    summary.bucketCounts.entries.joinToString(" | ") { (bucket, count) ->
                        "$bucket=$count"
                    }
                )
            }
            if (!summary.gateReason.isNullOrBlank()) {
                append('\n').append("Gate: ").append(summary.gateReason)
            }
        })
    }

    fun trim(text: String): String = text.take(MAX_LENGTH)

    fun trimError(text: String): String = text.take(MAX_ERROR_LENGTH)

    private fun formatTime(epochMs: Long): String {
        return timeFormat.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))
    }
}

internal fun Throwable.autoTaskCancellation(): CancellationException? {
    return when (this) {
        is CancellationException -> this
        is RhinoInterruptError -> cause as? CancellationException
        else -> null
    }
}
