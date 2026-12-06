package io.legado.app.ui.main

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.help.ChineseDict
import io.legado.app.help.HanConv
import io.legado.app.help.bubble.PersonProfileWiring
import io.legado.app.help.chrono.Chronology
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.help.person.AppearanceRecord
import io.legado.app.help.person.NameVariantKey
import io.legado.app.help.person.PersonDirectory
import io.legado.app.help.person.PersonProfile
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.ink.InkReadActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONArray

/**
 * 人物详情宿主（Compose 自绘壳；旧 `activity_person_detail.xml` + findViewById 栈已拆除）。
 *
 * 档案数据只走 D2 人物新栈 [PersonProfile]（别名归并 + 同名分组消歧 + 生卒 / 身份 / 出处）；
 * 出场记录走 [PersonDirectory]。本类只做 Intent 解析、模型装配与跳转分发，编排归 [PersonDetailScreen]。
 * 查无此人返回 null，页面不凭姓名猜身份；任何读表异常退空列表，不崩。
 */
class PersonDetailActivity : ComponentActivity() {

    /** 最近出场书名回填协程：新一轮 render 先 cancel 上一轮未完成查询，避免两轮结果互相覆盖（Q-834）。 */
    private var recentLabelsJob: Job? = null

    /** 最近出场回填轮次号：每次 renderFor 自增；协程回主线程后比对，轮次不符即丢弃旧结果（Q-834）。 */
    private var recentLabelsRound = 0

    private var ui by mutableStateOf<PersonDetailUi?>(null)
    private var bookLabels by mutableStateOf<Map<String, String>>(emptyMap())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        HanConv.ensureLoaded(this)
        Chronology.ensureLoaded(this)

        setContent {
            val current = ui
            if (current != null) {
                PersonDetailScreen(
                    ui = current,
                    bookLabels = bookLabels,
                    onBack = ::finish,
                    onOpenBook = ::openBook,
                    onOpenPerson = ::openPerson,
                )
            }
        }

        // N3：首建与栈顶复用共用同一渲染入口，两条路径不各写一份装配逻辑。
        renderFor(intent)
    }

    /**
     * N3：Manifest 设 singleTop 后，栈顶实例收到新 Intent 走本回调而非新建 Activity。
     * 先 setIntent 把入口 Intent 换成新 Intent，再整页重建；避免回退栈逐层叠加。
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // 先 setIntent：anchorLabel 口径仍从 this@PersonDetailActivity.intent 读取（Q-762 D-1 教训），
        // 必须在 renderFor 之前替换入口 Intent，否则锚点年代沿用上一人物。
        setIntent(intent)
        renderFor(intent)
    }

    /** 按传入 Intent 整页装配：首建与 onNewIntent 栈顶复用共用本方法。 */
    private fun renderFor(intent: Intent) {
        val name = intent.getStringExtra("name").orEmpty()
        if (name.isEmpty()) {
            finish()
            return
        }

        // 路由层可透传 personId：同名多人时按主键精确定位，避免默认命中张冠李戴
        val personId = intent.getStringExtra("personId")
        // 文本所处年代：气泡路由透传锚点年代；路由未带时回退共享锚点总线；仍无锚点则不占行。
        // 口径：显式读 this.intent（onNewIntent 已先 setIntent），不读形参局部 Intent（Q-762 D-1）。
        val anchorLabel = this.intent.getStringExtra("anchorLabel")?.takeIf { it.isNotBlank() }
            ?: ContextAnchor.eraLabel()
        val prof = PersonProfile.profileOf(name, personId)
        val display = HanConv.toTrad(prof?.name ?: name)

        // 注音：人名专用异读门面优先（档案读音 > 注册整词覆盖 > 内置异读表），未命中回落通用字库。
        val py = PersonProfileWiring.pinyin(prof?.name ?: name) {
            ChineseDict.pinyinOfWord(this, prof?.name ?: name)
        }.orEmpty()

        // 生卒年：优先 D2 的 lifeSpan（别名归并后取档案生卒），回退档案字段本身；任一年份无载标「?」。
        val span = PersonProfile.lifeSpan(name) ?: Pair(prof?.birthYear, prof?.deathYear)
        val lifeSpan = formatLifeSpan(span.first, span.second)
        val lifeLine = if (py.isNotBlank()) "$py\n$lifeSpan" else lifeSpan

        // 朝代 · 国别 · 身份 · 生年干支
        val meta = buildString {
            prof?.dynasty?.takeIf { it.isNotBlank() }?.let { append(it) }
            prof?.nationality?.takeIf { it.isNotBlank() && it != "?" }?.let {
                if (isNotEmpty()) append("　·　")
                append(it)
            }
            prof?.identity?.takeIf { it.isNotBlank() }?.let {
                if (isNotEmpty()) append("　·　")
                append(it)
            }
            prof?.birthYear?.let {
                if (isNotEmpty()) append("　·　")
                append(Chronology.yearLabel(it))
            }
        }

        // 称谓：字 / 号 / 封号 / 别称归并一列；繁简不同再补一行简体对照
        val calls = buildList {
            prof?.courtesyName?.let { add("字 $it") }
            prof?.styleName?.let { add("号 $it") }
            prof?.titles?.forEach { add(it) }
            prof?.aliases?.forEach { add(it) }
        }.filter { it.isNotBlank() }.distinct()
        val simp = HanConv.simpLine(name)
        val aliasLine = buildString {
            if (calls.isNotEmpty()) {
                append("称谓　").append(calls.joinToString(" · "))
            }
            if (simp.isNotEmpty()) {
                if (isNotEmpty()) append("\n")
                append(simp)
            }
        }

        val noteRows = profileNotes(prof, name)
        val summary = buildSummary(name)
        val rhythm = buildRhythm(name)
        val rhythmHint = buildRhythmHint(name)
        val recent = buildRecent(name)
        val coappear = buildCoappear(prof?.personId ?: personId ?: name)
        val dup = buildDup(name)
        val paragraphs = buildParagraphs(intent)

        ui = PersonDetailUi(
            displayName = display,
            lifeLine = lifeLine.ifBlank { null },
            metaLine = meta.ifBlank { null },
            aliasLine = aliasLine.ifBlank { null },
            anchorEra = anchorLabel,
            noteRows = noteRows,
            summary = summary,
            rhythm = rhythm,
            rhythmHint = rhythmHint,
            recent = recent,
            coappear = coappear,
            dup = dup,
            paragraphs = paragraphs,
        )

        scheduleRecentBookLabels(recent)
    }

    /** 档案说明行：本名 / 字号 / 封号 / 生卒 / 别名 + 事迹 / 小传 / 谱系 / 出处；空值不入列。 */
    private fun profileNotes(prof: PersonProfile?, titleToken: String): List<PersonNoteRow> {
        if (prof == null) return emptyList()
        val identityRows = buildList {
            prof.name.takeIf { it.isNotBlank() && NameVariantKey.key(it) != NameVariantKey.key(titleToken) }
                ?.let { add(PersonNoteRow("本名", it)) }
            val ziHao = NameVariantKey.distinctByKey(
                listOfNotNull(prof.courtesyName?.takeIf { it.isNotBlank() }, prof.styleName?.takeIf { it.isNotBlank() })
            )
            if (ziHao.isNotEmpty()) add(PersonNoteRow("字号", ziHao.joinToString(" · ")))
            val sealTitles = NameVariantKey.joinVariants(prof.titles)
            if (sealTitles.isNotEmpty()) add(PersonNoteRow("封号", sealTitles))
            val birth = prof.birthYear
            val death = prof.deathYear
            val noteYear: (Int) -> String = { y -> if (y < 0) "前 ${-y}" else "$y" }
            val lifeNote = when {
                birth != null && death != null -> "公元 ${noteYear(birth)}—${noteYear(death)}"
                birth != null -> "公元 ${noteYear(birth)}—"
                death != null -> "公元 —${noteYear(death)}"
                else -> null
            }
            lifeNote?.let { add(PersonNoteRow("生卒", it)) }
            val nameKey = NameVariantKey.key(prof.name)
            val extraAliases = NameVariantKey.distinctByKey(prof.aliases.filter { NameVariantKey.key(it) != nameKey })
            if (extraAliases.isNotEmpty()) add(PersonNoteRow("别名", NameVariantKey.joinVariants(extraAliases)))
        }
        val notes = identityRows + listOf(
            PersonNoteRow("事迹", prof.notableEvent),
            PersonNoteRow("小传", prof.biography),
            PersonNoteRow("谱系", NameVariantKey.joinVariants(prof.lineage)),
            PersonNoteRow("出处", prof.source.label),
        )
        return notes.filter { it.value.isNotBlank() }
    }

    /** 出场摘要（Q-770 / Q-784）：本书有记录只算本书；无在读书 / 本书零记录退全库聚合。 */
    private fun buildSummary(raw: String): PersonSummaryUi? {
        val records = runCatching { PersonDirectory.appearancesOf(raw) }.getOrElse { emptyList() }
        val currentBookUrl = ReadBook.book?.bookUrl?.takeIf { it.isNotBlank() }
        val matched = currentBookUrl?.let { url -> records.filter { it.bookId == url } }.orEmpty()
        val useBookScope = currentBookUrl != null && matched.isNotEmpty()
        val scoped = if (useBookScope) matched else records

        if (scoped.isEmpty()) {
            val emptyLabel = if (currentBookUrl != null) "本书暂无出场记录" else "暂无出场记录"
            return PersonSummaryUi(emptyLabel, emptyLabel, false, "", 0)
        }

        if (!useBookScope) {
            val bookCount = scoped.map { it.bookId }.filter { it.isNotBlank() }.distinct().size
            val text = if (bookCount > 0) {
                "全书出现 ${scoped.size} 章，分布于 $bookCount 本书"
            } else {
                "全书出现 ${scoped.size} 章"
            }
            return PersonSummaryUi(text, text, false, "", 0)
        }

        val latest = scoped.maxWithOrNull(
            compareByDescending<AppearanceRecord> { it.order }
                .thenByDescending { it.eventTime ?: "" }
        ) ?: return null
        val chapterLabel = PersonDirectory.chapterTitleOf(latest)
        val jumpable = latest.bookId.isNotBlank()
        val arrow = if (jumpable) " ›" else ""
        val text = "本书出现 ${scoped.size} 章 · 最近：$chapterLabel$arrow"
        val description = if (jumpable) "查看该书该章" else "无可跳转章节"
        return PersonSummaryUi(text, description, jumpable, latest.bookId, latest.order)
    }

    /** 出场节奏块（Q-807 / Q-810）：只按当前书范围分桶；跨书章序不可比，压条失真，退说明文字。 */
    private fun buildRhythm(raw: String): PersonRhythmUi? {
        val records = runCatching { PersonDirectory.appearancesOf(raw) }.getOrElse { emptyList() }
        val currentBookUrl = ReadBook.book?.bookUrl?.takeIf { it.isNotBlank() }
        val matched = currentBookUrl?.let { url -> records.filter { it.bookId == url } }.orEmpty()
        val useBookScope = currentBookUrl != null && matched.isNotEmpty()
        if (!useBookScope) return null

        val scoped = matched
        val orderedByTime = scoped.sortedWith(compareBy { it.eventTime ?: "" })
        val orders = scoped.map { it.order.coerceAtLeast(0) }
        val minOrder = orders.minOrNull() ?: 0
        val maxOrder = orders.maxOrNull() ?: 0
        val chapterCount = (maxOrder - minOrder + 1).coerceAtLeast(1)
        val bucketCount = DEFAULT_RHYTHM_BUCKETS.coerceAtMost(chapterCount)
        val buckets = IntArray(bucketCount)
        val bucketRep = arrayOfNulls<AppearanceRecord>(bucketCount)
        for (record in orderedByTime) {
            val order = record.order.coerceAtLeast(0)
            val idx = ((order - minOrder) * bucketCount / chapterCount).coerceIn(0, bucketCount - 1)
            buckets[idx]++
            if (bucketRep[idx] == null) bucketRep[idx] = record
        }
        val clickableBuckets = BooleanArray(bucketCount) { i ->
            val rep = bucketRep[i]
            rep != null && rep.bookId.isNotBlank()
        }
        return PersonRhythmUi(buckets, scoped.size, clickableBuckets, bucketRep, chapterCount)
    }

    /** 全库口径节奏说明（N-1）：各书 order 互不可比，不画条，只交代全库章数。 */
    private fun buildRhythmHint(raw: String): String? {
        val records = runCatching { PersonDirectory.appearancesOf(raw) }.getOrElse { emptyList() }
        val currentBookUrl = ReadBook.book?.bookUrl?.takeIf { it.isNotBlank() }
        val matched = currentBookUrl?.let { url -> records.filter { it.bookId == url } }.orEmpty()
        val useBookScope = currentBookUrl != null && matched.isNotEmpty()
        if (useBookScope || records.isEmpty()) return null
        return if (currentBookUrl != null) {
            "本书暂无出场，全书 ${records.size} 章"
        } else {
            "全书出现 ${records.size} 章，暂不展示章节分布"
        }
    }

    /** 最近出场明细（Q-787）：前 [RECENT_LIMIT] 条；本书内 order 降序，全库按书分组稳定排序。 */
    private fun buildRecent(raw: String): List<PersonRecentRow> {
        val records = runCatching { PersonDirectory.appearancesOf(raw) }.getOrElse { emptyList() }
        val currentBookUrl = ReadBook.book?.bookUrl?.takeIf { it.isNotBlank() }
        val matched = currentBookUrl?.let { url -> records.filter { it.bookId == url } }.orEmpty()
        val useBookScope = currentBookUrl != null && matched.isNotEmpty()
        val scoped = if (useBookScope) matched else records
        if (scoped.isEmpty()) return emptyList()

        val recent = scoped.sortedWith(
            if (useBookScope) {
                compareByDescending<AppearanceRecord> { it.order }
                    .thenByDescending { it.eventTime ?: "" }
            } else {
                compareBy<AppearanceRecord> { it.bookId }
                    .thenByDescending { it.order }
                    .thenByDescending { it.eventTime ?: "" }
            }
        ).take(RECENT_LIMIT)

        return recent.map { record ->
            val chapterLabel = PersonDirectory.chapterTitleOf(record)
            val fallbackLabel = PersonDetailBookLabels.fallbackLabel(record.bookId)
            val summary = record.line.takeIf { it.isNotBlank() }
            PersonRecentRow(
                bookId = record.bookId,
                chapterLabel = chapterLabel,
                summary = summary,
                fallbackLabel = fallbackLabel,
                useBookScope = useBookScope,
                jumpable = record.bookId.isNotBlank(),
                order = record.order,
            )
        }
    }

    /** 同章同现块（Q-791）：章数降序 → personId 升序，默认前 8；只读展示。 */
    private fun buildCoappear(target: String): List<PersonCoRow> {
        val co = runCatching { PersonDirectory.coAppearedPersonIds(target) }.getOrElse { emptyList() }
        return co.map { (pid, chapters) ->
            val resolved = PersonProfile.profileOf("", pid)?.name?.takeIf { it.isNotBlank() }
            val display = resolved ?: "人物#${pid.takeLast(6)}"
            PersonCoRow(display, pid, chapters)
        }
    }

    /** 同名分组块：提示语与候选标签均取 D2 同名分组持久化表 API 返回值。 */
    private fun buildDup(raw: String): PersonDupUi {
        val rows = runCatching { PersonDirectory.duplicatesOf(raw) }.getOrElse { emptyList() }
        val hint = runCatching { PersonDirectory.dupTag(raw) }.getOrNull()?.takeIf { it.isNotBlank() }
        return PersonDupUi(hint, rows)
    }

    /** 出场段落列表：appearances extra 取入口 Intent；空 JSON 落固定兜底句。 */
    private fun buildParagraphs(intent: Intent): List<String> {
        val raw = intent.getStringExtra("appearances").orEmpty()
        val list = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        if (list.length() == 0) return listOf("本书未记到可直接定位的段落。")
        return buildList {
            for (i in 0 until list.length()) {
                val o = list.optJSONObject(i) ?: continue
                val ch = o.optString("chapter")
                val t = o.optString("text")
                add(if (ch.isNotBlank()) "〔$ch〕$t" else t)
            }
        }
    }

    /**
     * B 口径书名后台回填（Q-834）：bookId 去重后一次批量查；轮次闸防两轮结果互覆。
     * A 口径全为本书，无书名前缀，不触发书架查询。
     */
    private fun scheduleRecentBookLabels(rows: List<PersonRecentRow>) {
        val bookIds = rows.filter { !it.useBookScope }.map { it.bookId }.filter { it.isNotBlank() }.distinct()
        if (bookIds.isEmpty()) return
        recentLabelsJob?.cancel()
        val round = ++recentLabelsRound
        recentLabelsJob = lifecycleScope.launch {
            val labels = PersonDetailBookLabels.resolve(bookIds)
            if (round != recentLabelsRound) return@launch
            bookLabels = labels
        }
    }

    /** 跳章：用该条记录自己的 bookId 作 bookUrl；bookId 空白不可回书；异常包 runCatching 不崩。 */
    private fun openBook(bookUrl: String, order: Int) {
        runCatching {
            val intent = Intent(this, InkReadActivity::class.java)
                .putExtra("bookUrl", bookUrl)
                .putExtra("index", order)
                .putExtra("chapterPos", 0)
            startActivity(intent)
        }
    }

    /** 跳转同人物详情：personId 为主键目标；anchorLabel 随原入口下传；异常包 runCatching。 */
    private fun openPerson(name: String, personId: String?) {
        runCatching {
            val nextIntent = Intent(this, PersonDetailActivity::class.java)
                .putExtra("name", name)
            personId?.let { nextIntent.putExtra("personId", it) }
            this.intent.getStringExtra("anchorLabel")
                ?.takeIf { it.isNotBlank() }
                ?.let { nextIntent.putExtra("anchorLabel", it) }
            startActivity(nextIntent)
        }
    }

    /** 生卒年格式化：公元前用「前 N」，生卒双全都算岁数；无载标「?」。 */
    private fun formatLifeSpan(birth: Int?, death: Int?): String {
        if (birth == null && death == null) return "生卒无载"
        val b = fmtYear(birth)
        val d = fmtYear(death)
        return if (birth != null && death != null) "$b — $d（${death - birth}岁）" else "$b — $d"
    }

    private fun fmtYear(y: Int?): String =
        y?.let { if (it <= 0) "前${1 - it}" else "$it" } ?: "?"

    companion object {
        /** 最近出场明细只列前 3 条：详情页档案区不宜堆长列表，超出部分由摘要行「最近：…」覆盖。 */
        private const val RECENT_LIMIT = 3

        /** 出场节奏默认桶数：章节跨度大于 24 时压成 24 格；跨度更小用实际章数，避免虚分。 */
        private const val DEFAULT_RHYTHM_BUCKETS = 24
    }
}
