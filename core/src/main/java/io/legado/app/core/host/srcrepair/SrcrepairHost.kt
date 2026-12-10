package io.legado.app.core.host.srcrepair

/**
 * 规则修补状态机（纯 JVM，不联网不解析 HTML；事件进建议出）。
 * 判据：① 空选择器丢弃 ② 地址缺协议补 https:// ③ 重复字段留先到者
 * ④ 括号失配不可自动修 ⑤ 无问题建议为空 ⑥ 四态 Ready/Degraded/Empty/Failed。
 */
class SrcrepairHost {

    private companion object {
        const val DEFAULT_SCHEME = "https://"
        const val HTTP_PREFIX = "http://"
        const val HTTPS_PREFIX = "https://"
        const val CONTROL_CODE_MAX = 31
    }

    var state: RepairState = RepairState(emptyList(), RepairedDraft("", "", emptyList()), 0L)
        private set
    var stage: SrcrepairStage = SrcrepairStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: SrcrepairMark = SrcrepairMark.CLEAN
        private set
    var stats: SrcrepairStats = SrcrepairStats.Empty
        private set

    private var items: List<RepairItem> = emptyList()
    private var cleaned: RepairedDraft = RepairedDraft("", "", emptyList())
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SrcrepairEvent): RepairState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SrcrepairEvent.Repair -> onRepair(event.draft, event.nowMs)
            is SrcrepairEvent.Reset -> onReset()
        }
    }

    private fun onRepair(draft: RepairDraft, nowMs: Long): RepairState {
        if (stage == SrcrepairStage.Failed) return reject()
        if (hasControlChar(draft.name) || hasControlChar(draft.searchUrl) ||
            draft.selectors.any { hasControlChar(it) }
        ) {
            fail("草稿含控制字符")
            return publish(nowMs)
        }
        val proposed = mutableListOf<RepairItem>()
        val kept = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        var dropped = 0
        var dedup = 0
        var unfix = 0
        for (raw in draft.selectors) {
            when {
                raw.isBlank() -> {
                    proposed.add(RepairItem(RepairKind.DROP_EMPTY, "selector", raw, "", "去除空选择器"))
                    dropped += 1
                }
                !bracketsPaired(raw) -> {
                    proposed.add(RepairItem(RepairKind.UNFIXABLE, "selector", raw, raw, "括号失配，需人工修"))
                    kept.add(raw)
                    unfix += 1
                }
                seen.contains(raw) -> {
                    proposed.add(RepairItem(RepairKind.DEDUP_FIELD, "selector", raw, "", "去除重复字段"))
                    dedup += 1
                }
                else -> {
                    seen.add(raw)
                    kept.add(raw)
                }
            }
        }
        var cleanedUrl = draft.searchUrl
        var added = 0
        if (draft.searchUrl.isNotBlank() && !hasScheme(draft.searchUrl)) {
            cleanedUrl = DEFAULT_SCHEME + draft.searchUrl.trim()
            proposed.add(RepairItem(RepairKind.ADD_PROTOCOL, "searchUrl", draft.searchUrl, cleanedUrl, "补协议头"))
            added += 1
        }
        items = proposed
        cleaned = RepairedDraft(draft.name, cleanedUrl, kept.toList())
        stats = stats.copy(
            droppedEmpty = stats.droppedEmpty + dropped,
            addedProtocol = stats.addedProtocol + added,
            deduped = stats.deduped + dedup,
            unfixable = stats.unfixable + unfix,
            successCount = stats.successCount + 1,
        )
        when {
            unfix > 0 -> { degraded = true; lastMark = SrcrepairMark.UNFIXABLE }
            proposed.isNotEmpty() -> lastMark = SrcrepairMark.REPAIRED
            else -> lastMark = SrcrepairMark.CLEAN
        }
        refreshStage()
        return publish(nowMs)
    }

    private fun onReset(): RepairState {
        items = emptyList()
        cleaned = RepairedDraft("", "", emptyList())
        degraded = false
        reason = ""
        stage = SrcrepairStage.Empty
        lastMark = SrcrepairMark.CLEAN
        return publish(0L)
    }

    /** 括号成对校验：三类括号各自计数归零且过程中不为负。 */
    private fun bracketsPaired(raw: String): Boolean {
        var paren = 0
        var square = 0
        var curly = 0
        for (ch in raw) {
            when (ch) {
                '(' -> paren += 1
                ')' -> paren -= 1
                '[' -> square += 1
                ']' -> square -= 1
                '{' -> curly += 1
                '}' -> curly -= 1
            }
            if (paren < 0 || square < 0 || curly < 0) return false
        }
        return paren == 0 && square == 0 && curly == 0
    }

    private fun hasScheme(url: String): Boolean =
        url.startsWith(HTTP_PREFIX) || url.startsWith(HTTPS_PREFIX)

    private fun hasControlChar(text: String): Boolean =
        text.any {
            it.code in 0..CONTROL_CODE_MAX && it != '\t' && it != '\n' && it != '\r'
        }

    private fun refreshStage() {
        if (stage == SrcrepairStage.Failed) return
        stage = when {
            items.isEmpty() -> SrcrepairStage.Empty
            degraded -> SrcrepairStage.Degraded
            else -> SrcrepairStage.Ready
        }
    }

    private fun reject(): RepairState {
        lastMark = SrcrepairMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = SrcrepairStage.Failed
        lastMark = SrcrepairMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): RepairState {
        state = RepairState(items, cleaned, nowMs)
        return state
    }
}
