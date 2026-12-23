package io.legado.app.core.data.progsync

import io.legado.app.core.port.ClockPort
import io.legado.app.core.port.KeyValueStorePort
import io.legado.app.core.data.progsync.port.ProgSyncTransportPort
import java.util.UUID

/**
 * 阅读进度云同步 · 离线队列与重试（纯 JVM 内核，持久化到 [KeyValueStorePort]）。
 *
 * 〔口径回源〕规格《落文-原文-03-阅读进度云同步》：断网时先把待推载荷入队，网络恢复后按序
 * 补推；队列必须进程重启不丢。本件只管「入队 → 到期重放 → 失败退避留痕 → 持久化」，不直连
 * 网络，传输走 [ProgSyncTransportPort]。
 *
 * 〔顺序口径〕入队按 FIFO；重放严格按入队顺序逐条调传输端口，成功出队、失败留队退避，不跳序、
 * 不并发乱序。同一条目多次失败按 [ProgSyncBackoff] 指数退避；达最大尝试次数标死信留痕但不删除。
 *
 * 〔持久化口径〕队列整体序列化成 JSON 存在 KV 端口固定键下；每次入队 / 出队 / 退避后落盘。
 * 新实例用同一个 [KeyValueStorePort] 构造即可恢复历史队列，进程重启不丢。
 *
 * 〔边界〕本件不负责采集载荷内容、不做冲突裁决；载荷 JSON 由上游用 [ProgSyncCodec] 编好再
 * 交给队列。解码不出的毒丸条目不参与重放，记入报告，避免坏条目卡死整条队列。
 */
class ProgSyncQueue(
    private val store: KeyValueStorePort,
    private val clock: ClockPort,
) {

    /** 一条待推 / 在重试的队列条目。 */
    data class QueuedProgSync(
        val id: String,
        val kindWire: String,
        val payloadJson: String,
        val enqueuedAt: Long,
        val attempts: Int,
        val nextAttemptAt: Long,
        val lastError: String?,
    )

    /** 一次排空（drain）的结果分型，供上层断言顺序与留痕。 */
    data class DrainReport(
        /** 本次上传成功、已出队的条目 id（按重放顺序）。 */
        val uploaded: List<String>,
        /** 本次失败、留队进入下一轮退避的条目 id。 */
        val retried: List<String>,
        /** 尚未到期（未到 nextAttemptAt）、本轮不动的条目 id。 */
        val deferred: List<String>,
        /** 达最大尝试次数、标死信留痕的条目 id（仍保留在队列）。 */
        val deadLettered: List<String>,
        /** 本地载荷解码失败、无法重放而剔除的条目 id。 */
        val skipped: List<String>,
    )

    private val items: MutableList<QueuedProgSync> = load()

    /** 待推条目快照；顺序即 FIFO 重放顺序。 */
    fun pending(): List<QueuedProgSync> = items.toList()

    /** 队列当前条数。 */
    fun size(): Int = items.size

    /**
     * 入队一条已编码好的同步载荷；立即持久化。
     *
     * @param kind 载荷类别；线协议标识落条目
     * @param payloadJson [ProgSyncCodec.encode] 产出的文档 JSON
     */
    fun enqueue(kind: ProgSyncKind, payloadJson: String): QueuedProgSync {
        val now = clock.nowMillis()
        val item = QueuedProgSync(
            id = UUID.randomUUID().toString(),
            kindWire = kind.wireId,
            payloadJson = payloadJson,
            enqueuedAt = now,
            attempts = 0,
            nextAttemptAt = 0L,
            lastError = null,
        )
        items.add(item)
        persist()
        return item
    }

    /**
     * 按 FIFO 顺序排空到期条目；逐条走 [transport]，成功出队、失败退避留队。
     *
     * 不到 [QueuedProgSync.nextAttemptAt] 的条目本轮跳过，保持原顺序留队。
     */
    fun drain(transport: ProgSyncTransportPort): DrainReport {
        val now = clock.nowMillis()
        val remaining = mutableListOf<QueuedProgSync>()
        val uploaded = mutableListOf<String>()
        val retried = mutableListOf<String>()
        val deferred = mutableListOf<String>()
        val deadLettered = mutableListOf<String>()
        val skipped = mutableListOf<String>()

        for (item in items) {
            if (item.nextAttemptAt > now) {
                remaining.add(item)
                deferred.add(item.id)
                continue
            }
            val document = try {
                ProgSyncCodec.decode(item.payloadJson)
            } catch (_: IllegalStateException) {
                null
            }
            if (document == null) {
                skipped.add(item.id)
                continue
            }
            when (val outcome = transport.upload(document)) {
                is ProgSyncTransportPort.UploadOutcome.Success -> {
                    uploaded.add(item.id)
                }
                is ProgSyncTransportPort.UploadOutcome.Failure -> {
                    val attempts = item.attempts + 1
                    val updated = item.copy(
                        attempts = attempts,
                        nextAttemptAt = now + ProgSyncBackoff.delayMillis(attempts),
                        lastError = outcome.message,
                    )
                    remaining.add(updated)
                    if (ProgSyncBackoff.isDeadLetter(attempts)) {
                        deadLettered.add(item.id)
                    } else {
                        retried.add(item.id)
                    }
                }
            }
        }

        items.clear()
        items.addAll(remaining)
        persist()
        return DrainReport(uploaded, retried, deferred, deadLettered, skipped)
    }

    // ---------------- 持久化 ----------------

    private fun persist() {
        val arr = items.map { item ->
            linkedMapOf(
                "id" to item.id,
                "kindWire" to item.kindWire,
                "payloadJson" to item.payloadJson,
                "enqueuedAt" to item.enqueuedAt,
                "attempts" to item.attempts,
                "nextAttemptAt" to item.nextAttemptAt,
                "lastError" to item.lastError,
            )
        }
        store.putString(QUEUE_KEY, ProgSyncJson.stringify(arr))
    }

    private fun load(): MutableList<QueuedProgSync> {
        val raw = store.getString(QUEUE_KEY) ?: return mutableListOf()
        val arr = try {
            ProgSyncJson.parse(raw) as? List<*>
        } catch (_: IllegalStateException) {
            return mutableListOf()
        }
        return arr.orEmpty().mapNotNull { entry ->
            val m = entry as? Map<*, *> ?: return@mapNotNull null
            QueuedProgSync(
                id = m["id"] as? String ?: return@mapNotNull null,
                kindWire = m["kindWire"] as? String ?: "",
                payloadJson = m["payloadJson"] as? String ?: "",
                enqueuedAt = (m["enqueuedAt"] as? Number)?.toLong() ?: 0L,
                attempts = (m["attempts"] as? Number)?.toInt() ?: 0,
                nextAttemptAt = (m["nextAttemptAt"] as? Number)?.toLong() ?: 0L,
                lastError = m["lastError"] as? String,
            )
        }.toMutableList()
    }

    private companion object {
        /** 队列在 KV 端口下的固定键；结构升级时换键名并保留旧键迁移。 */
        const val QUEUE_KEY: String = "progsync.queue.v1"
    }
}
