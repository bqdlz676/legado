package io.legado.app.help.bubble

import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.help.person.AppearanceRecord
import io.legado.app.help.person.AppearanceTable
import io.legado.app.help.person.PersonDirectory
import io.legado.app.help.person.PersonProfile

/**
 * 首末次出场 Provider（W06 新增；本单不注册进 [BubbleResolver]，接线留待 W06b 接线单）。
 *
 * 语义：点中人物 X 时，回答「X 第一次 / 最后一次出现在当前作品的位置」。出场记录取自整本
 * 出场表（按 personId 主键直查 `PersonDirectory.appearancesOf`）；当前作品以
 * [ContextAnchor.bookId] 锁定，锚点书为空时才允许跨书汇总，并显式标注跨作品口径。
 *
 * 边界全部走 [AppearIndexResult] 显式分支，禁 `null` 兜底、禁空列表冒充「未索引」：
 *  - [AppearIndexResult.Hit]：命中，`first` / `last` 为当前作品范围内首末两条记录；
 *  - [AppearIndexResult.BookNotIndexed]：作品未索引——人物在档，但当前书无出场记录（或全表无记录）；
 *  - [AppearIndexResult.PositionMissing]：记录在档，但章名 / 行摘要 / 章序位置不可用，无法定位；
 *  - [AppearIndexResult.AmbiguousCrossBook]：跨作品同名或记录散布多书，锚点未锁定作品，交候选切换；
 *  - [AppearIndexResult.UnknownPerson]：token 归不到任何档案，交回优先级链下落。
 *
 * 异常口径同其他 Provider：查表一路 `runCatching` 兜住，不把异常抛进 Resolver。
 */
object AppearIndexProvider : BubbleProvider {

    override fun hitAt(paragraph: String, pos: Int, anchor: ContextAnchor): BubbleContent? {
        if (pos !in paragraph.indices) return null
        // 首末出场按人名称谓匹配，先取 2~5 字长词窗（与 PersonProvider 同一切词口径）。
        for (span in BubbleSupport.windows(paragraph, pos, 5)) {
            if (span.length < 2) continue
            query(span.token, anchor)?.let { return it }
        }
        return null
    }

    override fun query(token: String, anchor: ContextAnchor): BubbleContent? =
        when (val result = resolve(token, anchor)) {
            is AppearIndexResult.Hit -> hitContent(result)
            is AppearIndexResult.AmbiguousCrossBook -> ambiguousContent(result)
            is AppearIndexResult.BookNotIndexed -> insufficientContent(
                token,
                "当前作品未建立出场索引，首末出场位置暂不可考。",
            )
            is AppearIndexResult.PositionMissing -> insufficientContent(
                token,
                "出场记录在档，但章节 / 行位置缺失，无法给出首末位置。",
            )
            is AppearIndexResult.UnknownPerson -> null
        }

    /**
     * 密封结果解析入口；测试与后续接线单直接消费此返回值，不依赖 [BubbleContent] 拼串。
     * 返回值永不为 `null`：每一种边界都对应一个显式分支。
     *
     * [preferredPersonId]：上游已定档的人物主键（气泡层消歧后透传）；非空且在候选内时直达该档，
     * 不再按称呼二次消歧，避免同名跨用例共享档案时被先注册、无出场记录的旧档顶掉。
     */
    fun resolve(
        token: String,
        anchor: ContextAnchor,
        preferredPersonId: String? = null,
    ): AppearIndexResult {
        val clean = BubbleSupport.cleanToken(token)
        if (clean.isEmpty()) return AppearIndexResult.UnknownPerson

        val all = runCatching { PersonProfile.candidatesOf(clean) }.getOrNull().orEmpty()
        if (all.isEmpty()) return AppearIndexResult.UnknownPerson

        // 跨作品同名：多名同名人且锚点未锁定当前书，无法判断讲的是哪一位，交歧义分支。
        if (all.size > 1 && anchor.bookId.isBlank()) {
            val books = all.flatMap { appearancesById(it.personId) }.map { it.bookId }.distinct()
            return AppearIndexResult.AmbiguousCrossBook(all, books)
        }

        val selected = selectDefault(all, anchor, preferredPersonId)
        val records = appearancesById(selected.personId)
        if (records.isEmpty()) return AppearIndexResult.BookNotIndexed

        // 锚点书非空：只取当前作品范围；当前书一条记录也没有 → 作品未索引分支。
        val scope = if (anchor.bookId.isBlank()) {
            records
        } else {
            records.filter { it.bookId == anchor.bookId }
        }
        if (anchor.bookId.isNotBlank() && scope.isEmpty()) return AppearIndexResult.BookNotIndexed

        // 锚点书为空且记录散布多书：跨作品口径下首末位置没有唯一答案，交歧义分支。
        val books = scope.map { it.bookId }.distinct()
        if (anchor.bookId.isBlank() && books.size > 1) {
            return AppearIndexResult.AmbiguousCrossBook(listOf(selected), books)
        }

        val sorted = scope.sortedWith(
            compareBy({ it.bookId }, { it.order }, { it.chapterId }),
        )
        val first = sorted.first()
        val last = sorted.last()
        if (!locatable(first) || !locatable(last)) return AppearIndexResult.PositionMissing

        return AppearIndexResult.Hit(selected, first, last, scope)
    }

    /**
     * 把 [AppearIndexResult.Hit] 转成 D8 附加字段 [BubbleAppearance]：
     * 首 / 末标签复用 [chapterLabel] 口径，段数与书数与 [hitContent] 明细一致。
     * 仅命中分支走本入口；未索引 / 位置缺失 / 歧义 / 无人物等分支由调用方判空，不经过这里。
     */
    fun appearanceOf(hit: AppearIndexResult.Hit): BubbleAppearance {
        val books = hit.records.map { it.bookId }.distinct()
        return BubbleAppearance(
            firstLabel = chapterLabel(hit.first),
            lastLabel = chapterLabel(hit.last),
            recordCount = hit.records.size,
            bookCount = books.size,
        )
    }

    // ---------- 内部 ----------

    /** 按主键直查出档记录；称呼 → 主键的二次消歧不在此重复，避免同名共享档案时错配到空档。 */
    private fun appearancesById(personId: String): List<AppearanceRecord> =
        runCatching { PersonDirectory.appearancesOf(personId) }.getOrNull().orEmpty()

    /**
     * 同名分组选默认项：上游透传 [preferredPersonId] 时直达该档；锚点书非空时取在当前书有
     * 出场记录者（按主键直查，不走称呼归并）；其余取首位。锚点书为空的多名同名已在 [resolve]
     * 前置拦截到歧义分支，不会走到这里的猜测兜底。
     */
    private fun selectDefault(
        candidates: List<PersonProfile>,
        anchor: ContextAnchor,
        preferredPersonId: String? = null,
    ): PersonProfile {
        if (candidates.size == 1) return candidates.first()
        if (!preferredPersonId.isNullOrBlank()) {
            candidates.firstOrNull { it.personId == preferredPersonId }?.let { return it }
        }
        val book = anchor.bookId
        if (book.isNotBlank()) {
            candidates.firstOrNull { appearancesById(it.personId).any { r -> r.bookId == book } }
                ?.let { return it }
        }
        return candidates.first()
    }

    /** 位置可定位：章序非负、章名与行摘要至少在档；三者缺一即位置缺失分支。 */
    private fun locatable(r: AppearanceRecord): Boolean =
        r.order >= 0 && r.chapterTitle.isNotBlank() && r.line.isNotBlank()

    private fun chapterLabel(r: AppearanceRecord): String {
        val title = AppearanceTable.chapterTitleOf(r)
        return if (r.bookId.isNotBlank()) "$title（${r.bookId}）" else title
    }

    /** 行摘要截断口径复用出场表：≤46 字原样，超出取 45 字加省略号。 */
    private fun lineText(r: AppearanceRecord): String {
        val one = r.line.replace('\n', ' ')
        return if (one.length <= 46) one else one.take(45) + "…"
    }

    /**
     * 把命中记录转成中性外观字段，供人名气泡附加槽位复用（首末次出场）。
     *
     * 只做结构映射，不重新解析、不补位置：记录缺失时由调用方按 null 兜底。
     * 标签口径与本包 [hitContent] 一致：章名 + 书（如「卷一（w06-ai-book1）」）。
     */
    fun appearanceOf(hit: AppearIndexResult.Hit): BubbleAppearance {
        val books = hit.records.map { it.bookId }.distinct()
        return BubbleAppearance(
            firstLabel = "${chapterLabel(hit.first)}（${hit.first.bookId}）",
            lastLabel = "${chapterLabel(hit.last)}（${hit.last.bookId}）",
            recordCount = hit.records.size,
            bookCount = books.size,
        )
    }

    private fun hitContent(hit: AppearIndexResult.Hit): BubbleContent {
        val person = hit.person
        val firstLine = "首次　${chapterLabel(hit.first)}　${lineText(hit.first)}"
        val lastLine = "末次　${chapterLabel(hit.last)}　${lineText(hit.last)}"
        val books = hit.records.map { it.bookId }.distinct()

        val detail = buildList {
            add(firstLine)
            add(lastLine)
            add("共 ${hit.records.size} 段 · ${books.size} 书")
        }.joinToString("\n")

        return BubbleContent(
            kind = BubbleKind.PERSON,
            token = person.name,
            phonetic = runCatching { PersonProfile.pinyinOf(person.name) }.getOrNull(),
            headline = "${person.name} · 首末出场",
            body = "$firstLine\n$lastLine",
            detail = detail,
            actions = listOf(Action.OpenPerson(person.name, person.personId)),
            candidates = emptyList(),
            source = person.source.label,
            appearance = appearanceOf(hit),
        )
    }

    private fun ambiguousContent(ambiguous: AppearIndexResult.AmbiguousCrossBook): BubbleContent {
        val nameLines = ambiguous.candidates.map { it.name }
        val bookLines = ambiguous.books.joinToString("、")
        return BubbleContent(
            kind = BubbleKind.PERSON,
            token = ambiguous.candidates.firstOrNull()?.name.orEmpty(),
            phonetic = null,
            headline = "跨作品同名 ${ambiguous.candidates.size} 人，首末位置无法唯一确定",
            body = buildList {
                add("跨作品同名：同名条目：" + nameLines.joinToString("、"))
                if (bookLines.isNotBlank()) add("涉及作品：$bookLines")
            }.joinToString("\n"),
            detail = "锚点未锁定当前作品时，跨书首末位置并列展示，不默认取其中一位。\n" +
                "同名条目：" + nameLines.joinToString("、") + "\n涉及作品：$bookLines",
            actions = emptyList(),
            candidates = ambiguous.candidates.map {
                BubbleCandidate(query = it.name, display = it.name)
            },
            source = "出场表跨作品分组",
        )
    }

    /** 未索引 / 位置缺失气泡：不开放联网与生字本入口，待出场表回填后本地重查。 */
    private fun insufficientContent(token: String, message: String): BubbleContent {
        val t = token.ifBlank { "此处" }.trim()
        return BubbleContent(
            kind = BubbleKind.MISSING,
            token = t,
            phonetic = null,
            headline = t,
            body = message,
            detail = "首末出场位置取自整本出场表；作品未索引或位置字段缺失时不凭上下文补章名 / 行序，避免错注。",
            actions = emptyList(),
            candidates = emptyList(),
            source = "出场索引未就绪",
            allowWebSearch = false,
            allowNotebook = false,
        )
    }
}

/**
 * 首末出场解析密封结果（W06）。每种边界一个子类，`when` 穷尽分支，禁 `else` 兜底吞掉未显式处理的状态。
 */
sealed class AppearIndexResult {

    /** 命中：[person] 为本人档案，[first] / [last] 为当前作品范围内首末两条记录，[records] 为范围内全部记录。 */
    data class Hit(
        val person: PersonProfile,
        val first: AppearanceRecord,
        val last: AppearanceRecord,
        val records: List<AppearanceRecord>,
    ) : AppearIndexResult()

    /** 作品未索引：人物在档，但当前书无出场记录，或全表无该人物出场记录。 */
    data object BookNotIndexed : AppearIndexResult()

    /** 位置缺失：记录在档，但章名 / 行摘要 / 章序不可用，无法给出首末位置。 */
    data object PositionMissing : AppearIndexResult()

    /** 跨作品同名 / 记录散布多书且锚点未锁定作品；[candidates] 交候选切换，[books] 为涉及作品。 */
    data class AmbiguousCrossBook(
        val candidates: List<PersonProfile>,
        val books: List<String>,
    ) : AppearIndexResult()

    /** token 归不到任何人物档案；交回优先级链下落，本 Provider 不猜身份。 */
    data object UnknownPerson : AppearIndexResult()
}
