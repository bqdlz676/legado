package io.legado.app.core.data.progsync

import io.legado.app.core.port.ClockPort
import io.legado.app.core.data.progsync.port.ProgSyncTransportPort
import io.legado.app.core.data.progsync.ProgSyncDocument

/** 测试用可变时钟：指针可手动推进，供队列 / 钩子钉住时刻与顺序。 */
class TestClock(var now: Long) : ClockPort {
    override fun nowMillis(): Long = now
    fun advance(millis: Long) { now += millis }
}

/**
 * 脚本化传输假实现：按预置结果序列依次返回，并记录每次上传的文档类别 + 首条身份，
 * 供断网 / 恢复重放顺序断言。
 */
class FakeTransport(
    private val outcomes: List<ProgSyncTransportPort.UploadOutcome>,
) : ProgSyncTransportPort {

    private val script = outcomes.toMutableList()
    val uploads = mutableListOf<String>()

    override fun upload(document: ProgSyncDocument): ProgSyncTransportPort.UploadOutcome {
        val first = document.entries.firstOrNull()?.entryId ?: "-"
        uploads.add("${document.kind.wireId}|$first")
        return if (script.isEmpty()) {
            ProgSyncTransportPort.UploadOutcome.Success
        } else {
            script.removeAt(0)
        }
    }
}
