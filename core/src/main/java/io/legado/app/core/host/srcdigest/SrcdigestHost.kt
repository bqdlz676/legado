package io.legado.app.core.host.srcdigest

/**
 * 书源规则摘要状态机（纯 JVM，事件进快照出；不读系统钟、不碰平台类型）。
 * 判据：① name 缺项 ② searchUrl 缺项 ③ method 归一/非法 ④ encoding 缺项
 * ⑤ 缺项按固定顺序登记，任一缺项即 Degraded ⑥ 四态 Ready/Degraded/Empty/Failed。
 */
class SrcdigestHost {

    private companion object {
        const val KEY_NAME = "name"
        const val KEY_URL = "searchUrl"
        const val KEY_METHOD = "method"
        const val KEY_ENCODING = "encoding"
        const val METHOD_GET = "GET"
        const val METHOD_POST = "POST"
    }

    var state: DigestState = DigestState(emptyList(), 0L)
        private set
    var stage: SrcdigestStage = SrcdigestStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: SrcdigestMark = SrcdigestMark.PLAIN
        private set
    var stats: SrcdigestStats = SrcdigestStats.Empty
        private set

    private var summaries: List<DigestSummary> = emptyList()
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SrcdigestEvent): DigestState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SrcdigestEvent.Ingest -> onIngest(event.rule, event.nowMs)
            is SrcdigestEvent.Reset -> onReset()
        }
    }

    private fun onIngest(rule: SourceRule, nowMs: Long): DigestState {
        if (stage == SrcdigestStage.Failed) {
            return reject()
        }
        val rawMethod = rule.method?.trim().orEmpty()
        val upperMethod = rawMethod.uppercase()
        // 判据③：非空且不是 GET/POST，判非法进 Failed。
        if (rawMethod.isNotEmpty() && upperMethod != METHOD_GET && upperMethod != METHOD_POST) {
            fail("非法请求方法：$rawMethod")
            return publish(nowMs)
        }
        val name = rule.name?.trim().orEmpty()
        val searchUrl = rule.searchUrl?.trim().orEmpty()
        val encoding = rule.encoding?.trim().orEmpty()
        val missing = mutableListOf<String>()
        if (name.isEmpty()) missing.add(KEY_NAME)
        if (searchUrl.isEmpty()) missing.add(KEY_URL)
        if (rawMethod.isEmpty()) missing.add(KEY_METHOD)
        if (encoding.isEmpty()) missing.add(KEY_ENCODING)
        val summary = DigestSummary(name, searchUrl, upperMethod, encoding, missing.toList())
        summaries = summaries + summary
        if (missing.isNotEmpty()) {
            degraded = true
            stats = stats.copy(
                missingFieldCount = stats.missingFieldCount + missing.size,
                degradedRuleCount = stats.degradedRuleCount + 1,
            )
            lastMark = SrcdigestMark.MISSING
        } else {
            lastMark = SrcdigestMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish(nowMs)
    }

    private fun onReset(): DigestState {
        summaries = emptyList()
        degraded = false
        reason = ""
        stage = SrcdigestStage.Empty
        lastMark = SrcdigestMark.PLAIN
        return publish(0L)
    }

    private fun refreshStage() {
        if (stage == SrcdigestStage.Failed) return
        stage = when {
            summaries.isEmpty() -> SrcdigestStage.Empty
            degraded -> SrcdigestStage.Degraded
            else -> SrcdigestStage.Ready
        }
    }

    private fun reject(): DigestState {
        lastMark = SrcdigestMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = SrcdigestStage.Failed
        lastMark = SrcdigestMark.FAILED
        // fail 分支本身也是一次非法入参拒收，计入 rejectedCount；其后 Failed 态事件再由 reject() 累加。
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): DigestState {
        state = DigestState(summaries, nowMs)
        return state
    }
}
