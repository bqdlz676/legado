package io.legado.app.ui2.reader.unresolved

import androidx.compose.runtime.mutableStateOf
import io.legado.app.core.data.source.DegradationLog
import io.legado.app.core.data.source.MapAssetSource
import io.legado.app.core.lexicon.unresolved.PendingSpan
import io.legado.app.core.lexicon.unresolved.UnresolvedEntry
import io.legado.app.core.lexicon.unresolved.UnresolvedLedgerReader
import io.legado.app.core.lexicon.unresolved.UnresolvedReconciler
import io.legado.app.core.lexicon.unresolved.UnresolvedSegmentKind
import io.legado.app.core.text.glossary.GlossaryScanner
import io.legado.app.core.text.glossary.wire.GlossaryWiring
import io.legado.app.ui.book.read.page.ReaderDetailKind
import io.legado.app.ui.book.read.page.ReaderDetailRequest
import splitties.init.appCtx

/**
 * 新皮未解（待考）标注 ↔ 老皮对账链路窄桥（第四片 P0）。
 *
 * 口径对齐老皮 `ContentTextView`：
 * - 台账读取器 [UnresolvedLedgerReader] 与主表扫描器 [GlossaryScanner] 由同一 asset 接缝只读装配，
 *   缺件 / 装配失败静默回落 null，整条对账链不抛穿透；
 * - 行内分段走 core 既有 [UnresolvedReconciler.reconcile]，只取 `PENDING` 段，不新造判定逻辑；
 * - 台账条目只读：本桥不写台账、不写 manifest、不回填候选；采纳 / 认领走既有悬赏出站箱链路，
 *   阅读 Sheet 只做档案卡查看（与老皮能力对齐）。
 *
 * 生命周期：[clear] 供 detach 时清空行内标注缓存与 Sheet 状态，避免残留上一书片段；
 * 重复 attach 后按新章节文本重新对账，不注册任何全局观察点。
 */
internal object UnresolvedBridge {

    /** core 资产接缝：由应用 assets 供数，缺件开口返 null；内核不持有平台句柄。 */
    private val assetSource by lazy {
        MapAssetSource { path ->
            runCatching { appCtx.assets.open(path).use { it.readBytes() } }.getOrNull()
        }
    }

    /** 未解台账只读读取器；索引缺件 / 解析失败为 null。 */
    private val ledgerReader: UnresolvedLedgerReader? by lazy {
        runCatching { UnresolvedLedgerReader.from(assetSource) }.getOrNull()
    }

    /** 主表词条扫描器；装配失败为 null，已解区间按空序列回落。 */
    private val glossaryScanner: GlossaryScanner? by lazy {
        runCatching { GlossaryWiring.build(assetSource, emptySet(), DegradationLog()) }.getOrNull()
    }

    /** 行文本 → 待考区间缓存；翻页 / 重排不重复对账，detach 整表清空。 */
    private val cache = mutableMapOf<String, List<PendingSpan>>()

    /** 当前待考档案卡请求；null 表示 Sheet 未打开。 */
    private val sheetState = mutableStateOf<ReaderDetailRequest?>(null)

    /** 当前待考档案卡请求；Host 组合期读取，非空即渲染 Sheet 覆盖层。 */
    val unresolvedRequest: ReaderDetailRequest? get() = sheetState.value

    /**
     * 行内对账：返回 PENDING 待考区间（行本地偏移，含 `start` 不含 `end`）。
     * 文本过短 / 对账异常回落空表；不把异常抛进正文渲染。
     */
    fun pendingSpans(lineText: String): List<PendingSpan> {
        if (lineText.length < 2) return emptyList()
        cache[lineText]?.let { return it }
        val result = runCatching {
            UnresolvedReconciler.reconcile(lineText, glossaryScanner, ledgerReader)
        }.getOrNull() ?: return emptyList()
        val spans = result.segments
            .filter { it.kind == UnresolvedSegmentKind.PENDING }
            .mapNotNull { it.pending }
        cache[lineText] = spans
        return spans
    }

    /** 点待考片段：按台账条目装配档案卡请求并打开 Sheet。 */
    fun openSheet(span: PendingSpan) {
        sheetState.value = buildRequest(span.entry)
    }

    /** 收起 Sheet；不清空标注缓存。 */
    fun closeSheet() {
        sheetState.value = null
    }

    /** detach 时清空缓存与 Sheet 状态；不留上一书片段或残留开合 Sheet。 */
    fun clear() {
        cache.clear()
        sheetState.value = null
    }

    /**
     * 装配待考档案卡请求，字段口径对齐老皮 `showUnresolvedBubble`：
     * 主体词 / 域 / 台账 id / 终态 / 缺口 / 已试源 / 候选源 / 备注 / 轮次 / 最近尝试 / 现行状态。
     */
    private fun buildRequest(entry: UnresolvedEntry): ReaderDetailRequest {
        val reader = ledgerReader
        val state = runCatching { reader?.terminalState(entry.subject) }.getOrNull()
        return ReaderDetailRequest(
            kind = ReaderDetailKind.UNRESOLVED,
            token = entry.subject,
            source = entry.domain,
            ledgerId = entry.id,
            terminalState = state?.name,
            missingFields = entry.missingFields.ifBlank { null },
            triedSources = entry.triedSources.ifBlank { null },
            nextSources = entry.nextSources.ifBlank { null },
            note = entry.note.ifBlank { null },
            attempts = entry.attempts,
            lastAttempt = entry.lastAttemptUtc.ifBlank { null },
            status = entry.status.ifBlank { null },
        )
    }
}
