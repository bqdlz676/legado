package io.legado.app.ui.main

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.help.ChineseDict
import io.legado.app.help.HanConv
import io.legado.app.help.bubble.PersonProfileWiring
import io.legado.app.help.chrono.Chronology
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.help.artifact.seed.ArtifactSeedTable
import io.legado.app.help.person.AppearanceRecord
import io.legado.app.help.person.NameVariantKey
import io.legado.app.help.person.PersonDirectory
import io.legado.app.help.person.PersonProfile
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkReadActivity
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui2.skin.compose.LocalSkin
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONArray

/**
 * 人物详情：本名 · 生卒 · 身份 · 朝代 · 称谓 · 出场段落
 *
 * 档案数据只走 D2 人物新栈 [PersonProfile]（别名归并 + 同名分组消歧 + 生卒 / 身份 / 出处）；
 * 旧 `help.relation.PersonProfile` 扁平表与 CBDB txt 资产栈不再读取。
 * D2 为纯 JVM 目录，无 Context 预热；查无此人返回 null，页面不凭姓名猜身份。
 *
 * 皮层：旧 `activity_person_detail.xml`（NestedScrollView + LinearLayout 动态插行）已拆除，
 * 改 Compose 装配；档案数据口径、Intent 解析、跳转动线、异步书名回填与生命周期行为逐条对齐旧实现，
 * 不砍功能、不凭姓名猜身份。
 */
class PersonDetailActivity : AppCompatActivity() {

    /** 最近出场书名回填协程：新一轮 render 先 cancel 上一轮未完成查询，避免两轮结果互相覆盖（Q-834）。 */
    private var recentLabelsJob: Job? = null

    /** 最近出场回填轮次号：每次 renderFor 自增；协程回主线程后比对，轮次不符即丢弃旧结果（Q-834）。 */
    private var recentLabelsRound = 0

    /** X11：详情页名物图谱快照（节点正名 + 推断边）；重建人物时随脉络盒一起重置。 */
    private var detailGraphSnapshot: ArtifactGraphSnapshot? = null

    /** X11：详情页图谱当前锚点名物；点邻居换锚后只重刷脉络盒，不重建整份档案。 */
    private var detailGraphAnchor: String? = null

    /** X11：锚点两跳邻居视图（按首跳关系分桶）；随锚点重算；null = 无在册名物。 */
    private var neighborView by mutableStateOf<ArtifactNeighborView?>(null)

    /** X11：锚点可达逐级路径清单；随锚点重算；空清单落兜底句，不空白。 */
    private var pathViews by mutableStateOf<List<ArtifactPathView>>(emptyList())

    /** 文本所处年代锚点标签：路由透传优先，回落共享锚点总线；图谱盒「所处年代」行复用此口径。 */
    private var anchorLabel: String? = null

    /** Compose 展示态：档案模型快照；null = 尚未装配（名字为空已 finish，不占空态）。 */
    private var model by mutableStateOf<PersonDetailModel?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        HanConv.ensureLoaded(this)
        Chronology.ensureLoaded(this)

        setContentView(ComposeView(this).apply {
            setContent {
                PersonDetailScreen(
                    model = model,
                    anchorLabel = anchorLabel,
                    neighborView = neighborView,
                    pathViews = pathViews,
                    onBack = { finish() },
                    onNeighborClick = ::switchArtifactAnchor,
                )
            }
        })

        // N3：首建与栈顶复用共用同一渲染入口，两条路径不各写一份五块重建逻辑。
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

    /**
     * 按传入 Intent 整页渲染：onCreate 首建与 onNewIntent 栈顶复用共用本方法，重建人物 / 同名分组 /
     * 出场摘要 / 最近出场 / 同章同现五个块及出场段落列表。
     * name / personId 取传入 Intent；anchorLabel 显式读本 Activity 入口 Intent（this.intent），
     * 与两处跳转监听的 D-1 口径一致，不被局部新 Intent 遮蔽为 null。
     */
    private fun renderFor(intent: Intent) {
        // 清上一轮动态状态：图谱快照 / 锚点 / 邻居 / 路径与未完成回填协程全部随本轮重建重置，
        // 防旧人物邻居 / 旧书名残留进新档案（Q-801 / Q-834）。
        detailGraphSnapshot = null
        detailGraphAnchor = null
        neighborView = null
        pathViews = emptyList()
        recentLabelsJob?.cancel()
        recentLabelsRound++

        val name = intent.getStringExtra("name").orEmpty()
        if (name.isEmpty()) {
            finish()
            return
        }

        // 路由层可透传 personId：同名多人时按主键精确定位，避免默认命中张冠李戴
        val personId = intent.getStringExtra("personId")
        // 文本所处年代：气泡路由透传锚点年代（朝代 · 公元年 · 干支）；
        // 路由未带时回退共享锚点总线；仍无锚点则不占行，不猜年份。
        // 口径：显式读 this.intent（onNewIntent 已先 setIntent），不读形参局部 Intent（Q-762 D-1）。
        anchorLabel = this@PersonDetailActivity.intent.getStringExtra("anchorLabel")?.takeIf { it.isNotBlank() }
            ?: ContextAnchor.eraLabel()
        val prof = PersonProfile.profileOf(name, personId)
        val display = HanConv.toTrad(prof?.name ?: name)

        // 注音：人名专用异读门面优先（档案读音 > 注册整词覆盖 > 内置异读表），
        // 未命中回落通用字库 ChineseDict 词级 / 字级读音；旧 relation 包扁平栈已断开。
        val py = PersonProfileWiring.pinyin(prof?.name ?: name) {
            ChineseDict.pinyinOfWord(this, prof?.name ?: name)
        }.orEmpty()

        // 生卒年：优先 D2 的 `lifeSpan(name)`（别名归并后取档案生卒），回退档案字段本身；
        // 任一年份无载对应位置为 null，页面如实标「?」，不补约数。
        val span = PersonProfile.lifeSpan(name) ?: Pair(prof?.birthYear, prof?.deathYear)
        val lifeSpan = formatLifeSpan(span.first, span.second)
        val life = if (py.isNotBlank()) "$py\n$lifeSpan" else lifeSpan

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

        val header = DetailHeader(
            name = display,
            life = life,
            lifeVisible = life.isNotBlank(),
            meta = meta,
            metaVisible = meta.isNotBlank(),
            alias = aliasLine,
            aliasVisible = aliasLine.isNotBlank(),
        )

        val blocks = mutableListOf<DetailBlock>()

        // 所处年代（文本锚点）排在档案说明最前；与档案自身生卒朝代区分。
        anchorLabel?.let { blocks.add(DetailBlock.EraRow("所处年代　$it")) }

        // 事迹 / 小传 / 谱系 / 出处：D2 冻结字段里有、旧页没位置展示，
        // 动态插到「出场段落」之前，不改动布局 XML；字段无载则整行省略。
        prof?.let { appendProfileNotes(blocks, it, name) }

        // 名物关联块：内置名物种子表按本名 / 字号 / 别名检索被引及的在册名物；零命中出兜底行。
        appendArtifactLinks(blocks, prof)

        // 出场摘要行（Q-770）：档案信息区，排在档案说明之后、同名分组块之前；零记录也占一行兜底。
        appendAppearanceSummary(blocks, name)

        // 出场节奏块（Q-807）：摘要行下方、最近出场块之上，按章节归一位置分桶画密度条；口径与摘要行同源，零记录整块省略。
        appendAppearanceRhythm(blocks, name)

        // 最近出场明细块（Q-787）：摘要行下方前 3 条只读明细；零记录整块省略，口径与摘要行同源。
        appendRecentAppearances(blocks, name)

        // 同章同现块（Q-791）：最近出场块下方列共现人物；零结果整块省略；纯读出场表，不改写。
        appendCoAppearances(blocks, prof?.personId ?: personId ?: name)

        // 同名分组块：排在称谓 / 档案说明之后、出场段落之前；无分组退一行固定兜底。
        appendDupGroup(blocks, name)

        // 出场段落列表：appearances extra 取 renderFor 显式传下的形参 Intent，不再回读 this.intent，杜绝局部 Intent 与入口 Intent 双口径（Q-805 N-2）。
        val appearances = renderAppearances(intent)

        model = PersonDetailModel(header = header, blocks = blocks, appearances = appearances)
    }

    /**
     * 档案说明行：无载字段不占行。
     * 规格切片-11 §5.2 ④：本名 / 字 / 号 / 封号 / 生卒 / 谱系 顺序；身份行（本名 / 字号 / 封号 / 生卒 / 别名）
     * 排在既有事迹 / 小传 / 谱系 / 出处之前，标签均两字与既有档案行对齐。
     *
     * @param titleToken 页面标题展示的入口称呼（Intent 透传的 name）；本名与之相同则省略本名行，避免标题与档案区重复同一称呼。
     */
    private fun appendProfileNotes(blocks: MutableList<DetailBlock>, prof: PersonProfile, titleToken: String) {
        // 身份行先于事迹 / 小传 / 谱系 / 出处入列；空值一律不入列，不留空行或占位符。
        val identityRows = buildList {
            // 本名：标题行已展示入口称呼；若经别名 / 字 / 号点入、归并后本名与标题不同，才补本名行便于核对身份；相同则省略，避免重复同一行。
            prof.name.takeIf { it.isNotBlank() && NameVariantKey.key(it) != NameVariantKey.key(titleToken) }?.let { add("本名" to it) }
            // 字 / 号合并为「字号」一行：标签与既有两字标签（事迹 / 小传…）对齐；二者皆空则整行省略，不拆出单字标签。
            // 先按归一键去重：同键（繁简 / 全半角 / 空白 / 零宽变体）只保留先出现的原文，避免「寶玉 · 宝玉」式同称呼重复；分隔符与标签不动。
            val ziHao = NameVariantKey.distinctByKey(listOfNotNull(
                prof.courtesyName?.takeIf { it.isNotBlank() },
                prof.styleName?.takeIf { it.isNotBlank() }
            ))
            if (ziHao.isNotEmpty()) add("字号" to ziHao.joinToString(" · "))
            // 封号：多封号经共享出口拼接；空条目先过滤，避免出现空段或连续顿号。
            val sealTitles = NameVariantKey.joinVariants(prof.titles)
            if (sealTitles.isNotEmpty()) add("封号" to sealTitles)
            // 生卒：古籍人物往往只存生年或卒年其一，单边无载用「—」占位空缺侧（仅生年 `公元 123—`，仅卒年 `公元 —167`），
            // 不猜约数；两侧皆无则省略本行。负数年份为公元前，按「前 N」书写；0 不做公元前折算，原样显示。
            val birth = prof.birthYear
            val death = prof.deathYear
            val noteYear: (Int) -> String = { y -> if (y < 0) "前 ${-y}" else "$y" }
            val lifeNote = when {
                birth != null && death != null -> "公元 ${noteYear(birth)}—${noteYear(death)}"
                birth != null -> "公元 ${noteYear(birth)}—"
                death != null -> "公元 —${noteYear(death)}"
                else -> null
            }
            lifeNote?.let { add("生卒" to it) }
            // 别名：归并后与本名重复的别称剔除，非空才出列；避免与本名行 / 标题重复造成噪音。
            val nameKey = NameVariantKey.key(prof.name)
            val extraAliases = NameVariantKey.distinctByKey(prof.aliases.filter { NameVariantKey.key(it) != nameKey })
            if (extraAliases.isNotEmpty()) add("别名" to NameVariantKey.joinVariants(extraAliases))
        }

        val notes = identityRows + listOf(
            "事迹" to prof.notableEvent,
            "小传" to prof.biography,
            "谱系" to NameVariantKey.joinVariants(prof.lineage),
            "出处" to prof.source.label,
        )
        for ((label, value) in notes) {
            if (value.isBlank()) continue
            blocks.add(DetailBlock.Info(DetailInfoLine(label = label, body = value, singleLine = false)))
        }
    }

    /**
     * 关联名物块（X5 接线名单；X8 补关系推断）：从内置名物种子表 [ArtifactSeedTable] 按人物
     * 本名 / 字 / 号 / 别名检索被引及的在册名物（正名 / 别名逐字相等，或摘要 / 释义 / 出处句中含称谓），
     * 再交 [ArtifactRelationBridge] 折出名物类目、出处、种子牵连与名物-名物推断关系边。
     *
     * 兜底口径：称谓表为空、种子表检索异常、零命中、推断内核异常都出一行固定兜底文案，
     * 不空白、不崩、不猜名物。
     */
    private fun appendArtifactLinks(blocks: MutableList<DetailBlock>, prof: PersonProfile?) {
        val terms = buildList {
            prof?.name?.takeIf { it.isNotBlank() }?.let { add(it) }
            prof?.courtesyName?.let { add(it) }
            prof?.styleName?.let { add(it) }
            prof?.aliases?.forEach { add(it) }
        }.map { it.trim() }.filter { it.length >= 2 }.distinct()

        val matched = runCatching {
            if (terms.isEmpty()) emptyList()
            else ArtifactSeedTable.entries.flatMap { it.value }.filter { entry ->
                terms.any { t ->
                    entry.name == t || entry.aliases.contains(t) ||
                        entry.headline.contains(t) || entry.body.contains(t) || entry.source.contains(t)
                }
            }
        }.getOrElse { emptyList() }

        // X11：上一轮脉络快照 / 锚点先清，防旧人物邻居残留进新档案。
        detailGraphSnapshot = null
        detailGraphAnchor = null

        blocks.add(DetailBlock.Title("关联名物"))

        if (matched.isEmpty()) {
            blocks.add(DetailBlock.Info(DetailInfoLine(label = null, body = "本人物暂无在册名物关联")))
            return
        }

        // 关系推断 / 类目 / 出处折形收口在桥接件；桥内异常已退兜底视图，不外抛炸档案区。
        val view = ArtifactRelationBridge.build(matched)
        // X11：推断边折成图谱快照（节点 + 登记边），供邻居分桶 / 逐级路径投影消费。
        val graphSnapshot = ArtifactGraphProjection.buildSnapshot(matched, view.links)
        detailGraphSnapshot = graphSnapshot

        val emptyReason = view.emptyReason
        if (emptyReason != null && view.items.isEmpty()) {
            blocks.add(DetailBlock.Info(DetailInfoLine(label = null, body = emptyReason)))
            return
        }

        view.items.forEach { item ->
            val category = item.taxonomyWire ?: "类目未载"
            blocks.add(DetailBlock.Info(DetailInfoLine(
                label = "名物",
                body = "${item.entry.name} · $category · ${item.entry.headline}",
                singleLine = true,
            )))

            if (item.sourceLine.isNotBlank()) {
                blocks.add(DetailBlock.Info(DetailInfoLine(
                    label = "出处",
                    body = item.sourceLine,
                    singleLine = true,
                )))
            }
            // X11：篇卷（deity originCitation 实录）与三源标注（reviewTag）按内核真实字段落行；
            // 字段空白 / null 不占行，不补约数。
            if (item.originCitation.isNotBlank()) {
                blocks.add(DetailBlock.Info(DetailInfoLine(
                    label = "篇卷",
                    body = item.originCitation,
                    singleLine = true,
                )))
            }
            item.reviewTag?.takeIf { it.isNotBlank() }?.let { tag ->
                blocks.add(DetailBlock.Info(DetailInfoLine(
                    label = "标注",
                    body = tag,
                    singleLine = true,
                )))
            }
            if (item.relatedNames.isNotEmpty()) {
                blocks.add(DetailBlock.Info(DetailInfoLine(
                    label = "牵连",
                    body = item.relatedNames.joinToString(" · "),
                    singleLine = true,
                )))
            }
            item.cautionNote?.let { caution ->
                blocks.add(DetailBlock.Info(DetailInfoLine(
                    label = "存疑",
                    body = caution,
                    singleLine = true,
                )))
            }
        }

        // 名物-名物推断关系边：四类（同指 / 上下位 / 共现 / 引证）按内核归桶结果成句；
        // 边数受桥内 MAX_LINKS 截断，长清单不进档案区。
        view.links.take(ARTIFACT_LINK_LIMIT).forEach { link ->
            blocks.add(DetailBlock.Info(DetailInfoLine(
                label = "关系",
                body = "${link.leftName} ⇄ ${link.rightName} · ${link.kind.wire} · ${link.note}",
                singleLine = true,
            )))
        }
        view.ambiguousNotes.forEach { note ->
            blocks.add(DetailBlock.Info(DetailInfoLine(
                label = "存疑",
                body = note,
                singleLine = true,
            )))
        }

        // X11：名物脉络盒（锚点 / 两跳邻居分桶 / 逐级路径）；独立容器，点邻居换锚后只重刷本盒，
        // 不重建整份档案。无在册名物时投影件回空快照，本盒不占行。
        reloadArtifactGraph()
        blocks.add(DetailBlock.GraphBox(
            snapshot = graphSnapshot,
            anchor = detailGraphAnchor,
            onNeighbor = ::switchArtifactAnchor,
        ))
    }

    /**
     * 出场摘要行（Q-770 / Q-784）：把 Q-763 持久化出场表在详情页可见化。
     * 口径 A：在读书 URL 与登记侧同口径（均为 `book.bookUrl`），本书有记录时只算本书；
     * 口径 B：无在读书 / 本书零记录时退全库聚合，前缀改「全库」，不冒充本书。
     */
    private fun appendAppearanceSummary(blocks: MutableList<DetailBlock>, raw: String) {
        // 读侧整体包 runCatching：持久化表为阅读副产物，任何异常都退空列表，页面不凭姓名猜身份。
        val records = runCatching { PersonDirectory.appearancesOf(raw) }.getOrElse { emptyList() }

        // 详情页启动器不透传 bookUrl extra，bookId 只从单例状态源 ReadBook 取，与登记侧同一状态源。
        val currentBookUrl = ReadBook.book?.bookUrl?.takeIf { it.isNotBlank() }
        // matched 显式收成非空列表：否定 isNullOrEmpty 不触发可空智能转换，避免下游按可空 List 编译报错。
        val matched = currentBookUrl?.let { url -> records.filter { it.bookId == url } }.orEmpty()
        val useBookScope = currentBookUrl != null && matched.isNotEmpty()

        // 口径判定：当前书可定位且本书记录非空才算 A；否则 B 取全库聚合，避免把别书出场记到本书头上。
        val scoped = if (useBookScope) matched else records

        // 零记录兜底：整行不隐藏、不空白、不可点击。当前书可定位才标「本书」；无在读书不挂「本书」字样，避免跨书错标（Q-784 O-2）。
        if (scoped.isEmpty()) {
            val emptyLabel = if (currentBookUrl != null) "本书暂无出场记录" else "暂无出场记录"
            blocks.add(DetailBlock.Summary(DetailSummaryLine(
                text = emptyLabel,
                action = null,
                contentDesc = emptyLabel,
            )))
            return
        }

        // 口径 A（本书有记录）才在本书内按 order 取最近一条；order 是各书自有的章序号，跨书不可比（Q-824）。
        val latest = if (useBookScope) {
            scoped.maxWithOrNull(
                compareByDescending<AppearanceRecord> { it.order }
                    .thenByDescending { it.eventTime ?: "" }
            )
        } else null

        // 口径 B（本书无记录 / 无在读书）：跨书 order 不可比，不再挑单一「最近第 X 章」冒充本书进度；只按书聚合计数，无单一可跳目标（Q-824）。
        if (!useBookScope) {
            // 覆盖键 bookId+chapterId 每人每章一条；distinct bookId 即涉及书数，空 id 不计入书分组。
            val bookCount = scoped.map { it.bookId }.filter { it.isNotBlank() }.distinct().size
            val text = if (bookCount > 0) "全书出现 ${scoped.size} 章，分布于 $bookCount 本书" else "全书出现 ${scoped.size} 章"
            blocks.add(DetailBlock.Summary(DetailSummaryLine(
                text = text,
                action = null,
                contentDesc = text,
            )))
            return
        }

        val latestRecord = latest ?: return
        // 章节标题复用 chapterTitleOf 归一口径（负序钳 1）；覆盖键每人每章一条，size 即章数，文案用「章」不用「次」（Q-824）。
        val chapterLabel = PersonDirectory.chapterTitleOf(latestRecord)
        val jumpable = latestRecord.bookId.isNotBlank()
        val arrow = if (jumpable) " ›" else ""
        val text = "本书出现 ${scoped.size} 章 · 最近：$chapterLabel$arrow"

        // 跳转必须用该条记录自己的 bookId 作 bookUrl，逐字取行内字段，防止跨书时错用当前书 url（Q-824）；
        // bookId 空白不可回书，不挂监听；startActivity 异常包 runCatching 不崩。
        val action: (() -> Unit)? = if (jumpable) {
            {
                runCatching {
                    val intent = Intent(this, InkReadActivity::class.java)
                        .putExtra("bookUrl", latestRecord.bookId)
                        .putExtra("index", latestRecord.order)
                        .putExtra("chapterPos", 0)
                    startActivity(intent)
                }
            }
        } else null
        blocks.add(DetailBlock.Summary(DetailSummaryLine(
            text = text,
            action = action,
            contentDesc = if (jumpable) "查看该书该章" else "无可跳转章节",
        )))
    }

    /**
     * 出场节奏块（Q-807 / Q-810）：摘要行下方画一条横向密度条，把【当前书】出场记录按章节 order 归一到桶，看出人物在本书哪一段活跃。
     * Q-810 口径修正（N-1）：B 口径（无在读书 / 本书零记录）下 order 来自不同书，章节序号跨书不可比，压到同一横轴会失真；
     * 因此节奏条只按当前书范围分桶；当前书无来源时不再画条，节奏条整块省略，只留一句口径 B 说明文字，不留空块。
     * 点击动线：点某一桶跳到该桶内代表性记录（eventTime 升序最早一条）所在章节；复用最近出场既有 startActivity + runCatching 通道，不新造 Intent 约定。
     * 只做分桶展示与跳章，不改出场表口径，不新增数据源。
     */
    private fun appendAppearanceRhythm(blocks: MutableList<DetailBlock>, raw: String) {
        // 读侧整体包 runCatching：与摘要行同一容错口径，持久化表异常退空列表，页面不崩、不凭姓名猜身份。
        val records = runCatching { PersonDirectory.appearancesOf(raw) }.getOrElse { emptyList() }

        // 口径判定与摘要行逐字对齐：当前书可定位且本书记录非空才算本书，否则全库聚合，避免把别书出场记到本书名下。
        val currentBookUrl = ReadBook.book?.bookUrl?.takeIf { it.isNotBlank() }
        val matched = currentBookUrl?.let { url -> records.filter { it.bookId == url } }.orEmpty()
        val useBookScope = currentBookUrl != null && matched.isNotEmpty()

        // 口径 B 兜底：本书无来源时，各书 order 序列互不可比（N-1），不再分桶压条。
        // 为什么只按当前书分桶：跨书章序压到同一横轴，会把别书章节位置误读成本书进度，观感失真比缺一条更糟；
        // 故节奏条省略，只留一句说明文字交代全库章数，不画空槽占行；摘要行已列全库章数与分布书数，此处不重复。
        if (!useBookScope) {
            // 全库也零记录：摘要行已有「暂无出场记录」兜底，节奏块不重复占行（与最近出场同一零记录口径）。
            if (records.isEmpty()) return
            // 文案对齐摘要行 Q-784 口径：当前书可定位才标「本书」；无在读书不挂「本书」字样，避免跨书错标。
            val hint = if (currentBookUrl != null) {
                "本书暂无出场，全书 ${records.size} 章"
            } else {
                "全书出现 ${records.size} 章，暂不展示章节分布"
            }
            blocks.add(DetailBlock.RhythmHint(hint))
            return
        }

        // 走到这里 matched 非空（useBookScope 已保证）；显式收成本书范围列表，避免下游按可空 List 触发智能转换报错。
        val scoped = matched

        // 桶内代表性记录按 eventTime 升序取最早一条：点桶回溯到人物在该段最早登场的那一章，符合「出场节奏」向前看的动线；
        // eventTime 为纪年标签字符串，无解析型时间戳时以字符串序作代理比较，空值沉底用 "" 占位，不编先后（与最近出场排序同一口径）。
        val orderedByTime = scoped.sortedWith(compareBy<AppearanceRecord> { it.eventTime ?: "" })

        // order 为负按 0 处理：分桶坐标只认非负章序号，负序钳到 0，避免桶下标为负越界。
        val orders = scoped.map { it.order.coerceAtLeast(0) }
        val minOrder = orders.minOrNull() ?: 0
        val maxOrder = orders.maxOrNull() ?: 0
        // 章节跨度（章数）：单章（min==max）时跨度钳到 1，全部落同一桶，不做除零除法。
        val chapterCount = (maxOrder - minOrder + 1).coerceAtLeast(1)
        // 桶数取实际章节跨度：跨度 <24 用实际段数，避免单章人物也被压成 24 格虚分；跨度大默认 24 桶。
        val bucketCount = DEFAULT_RHYTHM_BUCKETS.coerceAtMost(chapterCount)
        val buckets = IntArray(bucketCount)
        // 逐桶代表性记录：orderedByTime 已按时间升序，先到即最早，后到不覆盖；null 表示该桶无可回书记录。
        val bucketRep = arrayOfNulls<AppearanceRecord>(bucketCount)
        for (record in orderedByTime) {
            val order = record.order.coerceAtLeast(0)
            // 归一到桶：整数映射后钳到末桶，防止舍入把最后一章挤出数组下标。
            val idx = ((order - minOrder) * bucketCount / chapterCount).coerceIn(0, bucketCount - 1)
            buckets[idx]++
            if (bucketRep[idx] == null) bucketRep[idx] = record
        }

        // 可点桶判定：代表性记录 bookId 空白说明不可回书，该桶不挂监听、不可点击（与摘要行/最近出场同一 jumpable 口径）；
        // order 缺失在解码侧已钳 0（AppearanceRecord.decode），读侧不另判 null。
        val clickableBuckets = BooleanArray(bucketCount) { i ->
            val rep = bucketRep[i]
            rep != null && rep.bookId.isNotBlank()
        }

        blocks.add(DetailBlock.Title("出场节奏"))

        // 读屏语义：整体分布播报章数与最活跃区段百分比；最活跃桶取计数最大者（并列取最早桶，indexOf 命中首个）。
        val activeIdx = buckets.indexOf(buckets.maxOrNull() ?: 0).coerceIn(0, bucketCount - 1)
        val startPct = activeIdx * 100 / bucketCount
        val endPct = (activeIdx + 1) * 100 / bucketCount
        val desc = "出场分布：共 ${chapterCount} 章，最活跃在 ${startPct}%–${endPct}% 区段"

        // 桶点击：复用最近出场既有跳转通道（InkReadActivity extra bookUrl/index/chapterPos=0），不新造 Intent 约定；
        // 不可回书的桶已在 clickableBuckets 置 false，View 不派发；startActivity 异常包 runCatching 不崩。
        blocks.add(DetailBlock.RhythmBar(
            buckets = buckets,
            total = scoped.size,
            clickable = clickableBuckets,
            desc = desc,
            onBucket = { bucketIndex ->
                val rep = bucketRep.getOrNull(bucketIndex) ?: return@RhythmBar
                if (rep.bookId.isBlank()) return@RhythmBar
                runCatching {
                    val intent = Intent(this, InkReadActivity::class.java)
                        .putExtra("bookUrl", rep.bookId)
                        .putExtra("index", rep.order)
                        .putExtra("chapterPos", 0)
                    startActivity(intent)
                }
            },
        ))
    }

    /**
     * 最近出场明细块（Q-787）：摘要行下方列前 [RECENT_LIMIT] 条出场记录，只读展示，不新增数据源。
     * 口径与 [appendAppearanceSummary] 完全同源：有在读书且本书有记录 → 本书；否则全库聚合；
     * 排序先按 order 降序、同 order 按 eventTime 降序（空值沉底），超出上限部分不在本块展开。
     */
    private fun appendRecentAppearances(blocks: MutableList<DetailBlock>, raw: String) {
        // 读侧整体包 runCatching：与摘要行同一容错口径，持久化表异常退空列表，页面不崩、不凭姓名猜身份。
        val records = runCatching { PersonDirectory.appearancesOf(raw) }.getOrElse { emptyList() }

        // 口径判定与摘要行逐字对齐：当前书可定位且本书记录非空才算本书，否则全库聚合，避免把别书出场记到本书名下。
        val currentBookUrl = ReadBook.book?.bookUrl?.takeIf { it.isNotBlank() }
        // matched 显式收成非空列表：与摘要行同一写法，避免下游按可空 List 触发智能转换报错。
        val matched = currentBookUrl?.let { url -> records.filter { it.bookId == url } }.orEmpty()
        val useBookScope = currentBookUrl != null && matched.isNotEmpty()
        val scoped = if (useBookScope) matched else records

        // 零记录整块不渲染：摘要行已有「暂无出场记录」兜底，本块不重复占行；旧块已由入口清旧移除，不残留。
        if (scoped.isEmpty()) return

        // 排序分两支（Q-824）：A 口径本书内 order 降序、同序 eventTime 后者；B 口径跨书 order 不可比，
        // 先按 bookId 分组稳定排序、同书内再 order 降序——单按 order 会把别书章号混入本书序列，跳章跳错书。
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
        if (recent.isEmpty()) return

        blocks.add(DetailBlock.Title("最近出场"))

        val recentRows = mutableListOf<DetailRecentLine>()
        for (record in recent) {
            // 章节标题走 chapterTitleOf 归一口径（空标题兜底「第N章」、负序钳 1）；读侧不另写兜底串，避免双源漂移。
            val chapterLabel = PersonDirectory.chapterTitleOf(record)
            // B 口径跨书：行首带书名《…》，否则同章号在不同书之间无法辨认；A 口径全为本书，不加书名前缀，沿用既有行式。
            // 查询未完成前先落既有兜底串（空 id「佚名书」/ 查无「书#尾6位」），真实书名后台取回后回填，不出《》空号或字面 null。
            val fallbackLabel = PersonDetailBookLabels.fallbackLabel(record.bookId)
            // 行摘要为空时只显示章节；非空以「·」分隔，与既有档案行分隔符口径一致。
            val summary = record.line.takeIf { it.isNotBlank() }
            // 跳转与摘要行同一通道；跨书必须用该行自己的 bookId 作 bookUrl，不许套用当前在读书 url（Q-824）；bookId 空白不挂监听。
            val jumpable = record.bookId.isNotBlank()
            // TalkBack 沿用摘要行两分支语义：可跳转明确说「查看该书该章」；不可跳转如实说「无可跳转章节」。
            val action: (() -> Unit)? = if (jumpable) {
                {
                    runCatching {
                        val intent = Intent(this, InkReadActivity::class.java)
                            .putExtra("bookUrl", record.bookId)
                            .putExtra("index", record.order)
                            .putExtra("chapterPos", 0)
                        startActivity(intent)
                    }
                }
            } else null
            val line = DetailRecentLine(
                bookId = record.bookId,
                chapterLabel = chapterLabel,
                summary = summary,
                useBookScope = useBookScope,
                fallbackLabel = fallbackLabel,
                action = action,
                contentDesc = if (jumpable) "查看该书该章" else "无可跳转章节",
            )
            blocks.add(DetailBlock.Recent(line))
            recentRows.add(line)
        }

        // A 口径全为本书，无书名前缀，不触发书架查询；B 口径才批量离主线程取书名回贴（Q-834）。
        if (!useBookScope) scheduleRecentBookLabels(recentRows)
    }

    /**
     * B 口径书名后台回填（Q-834）：bookId 去重后一次批量查，[Dispatchers.IO] 取完回主线程；
     * 回填前双闸校验——轮次闸防两轮渲染结果互覆，视图闸防写进已被清旧移除 / 切人后的旧行。
     * 作用域挂 [lifecycleScope]：Activity 销毁时协程随生命周期取消，回调不再触碰视图。
     */
    private fun scheduleRecentBookLabels(rows: List<DetailRecentLine>) {
        val bookIds = rows.map { it.bookId }.filter { it.isNotBlank() }.distinct()
        if (bookIds.isEmpty()) return
        recentLabelsJob?.cancel()
        val round = ++recentLabelsRound
        recentLabelsJob = lifecycleScope.launch {
            val labels = PersonDetailBookLabels.resolve(bookIds)
            // 轮次闸：本轮渲染已被 onNewIntent / 二次 renderFor 取代，旧结果丢弃，不回写新页面。
            if (round != recentLabelsRound) return@launch
            rows.forEach { row ->
                // 视图闸：行已被本轮模型替换（切人 / 重建）时不再触碰；落空 / 空白名保留既有兜底串，不覆盖成空书名号或字面 null。
                val realName = labels[row.bookId]?.takeIf { it.isNotBlank() } ?: return@forEach
                row.label = realName
            }
        }
    }

    /**
     * 同章同现块（Q-791）：最近出场块下方列共现人物（章数降序 → personId 升序，默认前 8），只读展示，不新增数据源。
     * 数据源 [PersonDirectory.coAppearedPersonIds]；零结果整块省略；旧块由 renderFor 入口清旧防叠加（Q-801）。
     */
    private fun appendCoAppearances(blocks: MutableList<DetailBlock>, target: String) {
        // 读侧整体包 runCatching：与既有出场块同一容错口径，出场表异常退空列表，页面不崩、不凭姓名猜身份。
        val co = runCatching { PersonDirectory.coAppearedPersonIds(target) }.getOrElse { emptyList() }

        // 零结果整块不渲染：小标题与明细行均在非空分支内入列；旧块已由入口清旧移除，不残留。
        if (co.isEmpty()) return

        blocks.add(DetailBlock.Title("同章同现"))

        for ((pid, chapters) in co) {
            // 人名走档案目录按主键查；查不到不猜，兜底加「人物#」前缀 + personId 尾 6 位（短 id 取全串），
            // 前缀便于与真实姓名区分，避免裸尾串被误认作真名（Q-795 N2）。
            val resolved = PersonProfile.profileOf("", pid)?.name?.takeIf { it.isNotBlank() }
            val display = resolved ?: "人物#${pid.takeLast(6)}"
            // 跳转同 Activity：personId 为主键目标；name 带当前解析名（兜底尾段），入口缺 name 会 finish，故必须带上。
            val action: () -> Unit = {
                val nextIntent = Intent(this, PersonDetailActivity::class.java)
                    .putExtra("name", display)
                    .putExtra("personId", pid)
                // anchorLabel 口径与同名分组块一致：显式读本 Activity 入口 extra，避免局部新 Intent 遮蔽导致恒 null。
                this@PersonDetailActivity.intent.getStringExtra("anchorLabel")
                    ?.takeIf { it.isNotBlank() }
                    ?.let { nextIntent.putExtra("anchorLabel", it) }
                // startActivity 异常包 runCatching，跳转失败不崩当前页。
                runCatching { startActivity(nextIntent) }
            }
            blocks.add(DetailBlock.CoRow(display = display, chapters = chapters, action = action))
        }
    }

    /**
     * 同名分组块（规格 §3.4：同一本书内同名人物分组，跨书不串；切片-11 ⑤ 同名的其他 N 人）。
     * 提示语与候选标签均取 D2 同名分组持久化表 API 返回值，UI 不另写一套人数 / 生卒文案；
     * 空名、API 抛异常、分组为空均退一行固定兜底，不空白、不崩、不伪造人数。
     */
    private fun appendDupGroup(blocks: MutableList<DetailBlock>, raw: String) {
        val rows = runCatching { PersonDirectory.duplicatesOf(raw) }.getOrElse { emptyList() }

        blocks.add(DetailBlock.Title("同名的其他人物"))

        if (rows.isEmpty()) {
            blocks.add(DetailBlock.Info(DetailInfoLine(label = null, body = "本书未见同名分组")))
            return
        }

        // 首行提示直接取 dupTag；不足两人或无分组时为 null，此时不占提示行，只列候选。
        val hint = runCatching { PersonDirectory.dupTag(raw) }.getOrNull()
            ?.takeIf { it.isNotBlank() }
        if (hint != null) {
            blocks.add(DetailBlock.Info(DetailInfoLine(label = null, body = hint)))
        }
        for (row in rows) {
            val action: () -> Unit = {
                // 只透传姓名，不传 personId：由 profileOf 按称呼 + 锚点年代自行消歧；
                // 锚点年代属上下文，随原入口下传；出场段落属上一人物，不沿袭。
                val nextIntent = Intent(this, PersonDetailActivity::class.java)
                    .putExtra("name", row.name)
                // D-1：显式读 Activity 入口 Intent，避免局部新 Intent 遮蔽导致 anchorLabel 恒 null。
                this@PersonDetailActivity.intent.getStringExtra("anchorLabel")
                    ?.takeIf { it.isNotBlank() }
                    ?.let { nextIntent.putExtra("anchorLabel", it) }
                startActivity(nextIntent)
            }
            blocks.add(DetailBlock.DupRow(text = "${row.name} · ${row.tag()}", action = action))
        }
    }

    /** 出场段落列表：appearances extra 取 renderFor 显式传下的形参 Intent，不再回读 this.intent，杜绝局部 Intent 与入口 Intent 双口径（Q-805 N-2）。 */
    private fun renderAppearances(intent: Intent): List<String> {
        val raw = intent.getStringExtra("appearances").orEmpty()
        val list = runCatching { JSONArray(raw) }.getOrNull()
        if (list == null || list.length() == 0) {
            return listOf("本书未记到可直接定位的段落。")
        }
        val out = mutableListOf<String>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val ch = o.optString("chapter")
            val t = o.optString("text")
            out.add(if (ch.isNotBlank()) "〔$ch〕$t" else t)
        }
        return out
    }

    /**
     * X11：按当前锚点重算两跳邻居分桶与逐级路径；快照为空 / 锚点缺失时清空视图并落兜底条。
     * 锚点不在节点表内（换书 / 快照刷新）回退首条在册名物，不保留悬空锚点。
     */
    private fun reloadArtifactGraph() {
        val snapshot = detailGraphSnapshot
        if (snapshot == null || snapshot.nodes.isEmpty()) {
            neighborView = null
            pathViews = emptyList()
            detailGraphAnchor = null
            return
        }
        val anchor = detailGraphAnchor?.takeIf { it in snapshot.nodes } ?: snapshot.nodes.first()
        detailGraphAnchor = anchor
        neighborView = ArtifactGraphProjection.neighborsOf(snapshot, anchor)
        pathViews = ArtifactGraphProjection.pathsFrom(snapshot, anchor)
    }

    /** X11：点邻居名物换锚点：旧脉络收回，以被点节点为新锚点重算邻居 / 路径（可连续走链）。 */
    private fun switchArtifactAnchor(name: String) {
        detailGraphAnchor = name
        reloadArtifactGraph()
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

        /** 关联名物块最多列 5 条：种子名物与人物为句中引用关系，长清单不进档案区。 */
        private const val ARTIFACT_LINK_LIMIT = 5

        /** 出场节奏默认桶数：章节跨度大于 24 时压成 24 格；跨度更小用实际章数，避免虚分。 */
        private const val DEFAULT_RHYTHM_BUCKETS = 24
    }
}

// ─────────────────────────── 档案模型（纯数据，不持有 View / Compose 引用） ───────────────────────────

/** 档案头部固定四块：本名 / 生卒注音 / 朝代身份 / 称谓别名；可见性口径与旧 XML 控件 GONE/VISIBLE 对齐。 */
data class DetailHeader(
    val name: String,
    val life: String,
    val lifeVisible: Boolean,
    val meta: String,
    val metaVisible: Boolean,
    val alias: String,
    val aliasVisible: Boolean,
)

/** 档案信息行：标签 + 正文；singleLine 单行省略；标签为空时正文整行展示。 */
data class DetailInfoLine(
    val label: String?,
    val body: String,
    val singleLine: Boolean = false,
)

/** 出场摘要行：可点击跳章；contentDesc 为 TalkBack 播报口径。 */
data class DetailSummaryLine(
    val text: String,
    val action: (() -> Unit)?,
    val contentDesc: String?,
)

/** 最近出场明细行：书名后台回填后写 [label]，未回填回落 [fallbackLabel]。 */
class DetailRecentLine(
    val bookId: String,
    val chapterLabel: String,
    val summary: String?,
    val useBookScope: Boolean,
    val fallbackLabel: String,
    val action: (() -> Unit)?,
    val contentDesc: String?,
) {
    var label by mutableStateOf<String?>(null)
}

sealed interface DetailBlock {
    /** 所处年代锚点行。 */
    data class EraRow(val text: String) : DetailBlock
    /** 区块小标题（关联名物 / 出场节奏 / 最近出场 / 同章同现 / 同名的其他人物）。 */
    data class Title(val text: String) : DetailBlock
    /** 普通档案信息行。 */
    data class Info(val line: DetailInfoLine) : DetailBlock
    /** 出场摘要行。 */
    data class Summary(val line: DetailSummaryLine) : DetailBlock
    /** 最近出场明细行。 */
    data class Recent(val line: DetailRecentLine) : DetailBlock
    /** 节奏块 B 口径说明行（不出密度条）。 */
    data class RhythmHint(val text: String) : DetailBlock
    /** 出场节奏密度条：复用既有 [AppearanceRhythmBar]，分桶数据 / 可点标记 / 点击回调由装配层算好。 */
    data class RhythmBar(
        val buckets: IntArray,
        val total: Int,
        val clickable: BooleanArray,
        val desc: String,
        val onBucket: (Int) -> Unit,
    ) : DetailBlock
    /** 同章同现行。 */
    data class CoRow(val display: String, val chapters: Int, val action: () -> Unit) : DetailBlock
    /** 同名分组候选行。 */
    data class DupRow(val text: String, val action: () -> Unit) : DetailBlock
    /** 名物脉络盒：快照 + 锚点；邻居 / 路径由宿主状态按锚点重算。 */
    data class GraphBox(
        val snapshot: ArtifactGraphSnapshot,
        val anchor: String?,
        val onNeighbor: (String) -> Unit,
    ) : DetailBlock
}

data class PersonDetailModel(
    val header: DetailHeader,
    val blocks: List<DetailBlock>,
    val appearances: List<String>,
)
// ─────────────────────────── Compose 屏（与旧 XML 层级 / 样式逐一对齐） ───────────────────────────

@Composable
private fun PersonDetailScreen(
    model: PersonDetailModel?,
    anchorLabel: String?,
    neighborView: ArtifactNeighborView?,
    pathViews: List<ArtifactPathView>,
    onBack: () -> Unit,
    onNeighborClick: (String) -> Unit,
) {
    // 动效降级档：系统减少动画时按压弹簧 / 进场弹簧退化为近瞬时档，不抖动、不过冲。
    val reduced = LocalSkin.current.motion.reduced
    // 页面入场 spring：复用仓内既有 rememberSpringEnter 先例（R79 发现页 / 搜索页同口径）。
    val enter = rememberSpringEnter(visible = true)

    Column(
        Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage)
            .springEnter(enter)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ComponentTokens.spaceXl)
            .padding(top = ComponentTokens.spaceMd, bottom = ComponentTokens.space2Xl),
    ) {
        PersonTopBar(onBack = onBack, reduced = reduced)

        val m = model ?: return
        val header = m.header

        // 档案头卡：本名 / 生卒注音 / 朝代身份 / 称谓别名；绢帛面 + 发丝描边，与条目卡同容器规格。
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                .background(ComponentTokens.bgSurface)
                .border(
                    ComponentTokens.borderWidth,
                    ComponentTokens.colorDivider,
                    RoundedCornerShape(ComponentTokens.cardRadius),
                )
                .padding(ComponentTokens.spaceMd),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm)) {
                BasicText(
                    text = header.name,
                    style = TextStyle(
                        fontFamily = InkFonts.composeTitleFamily,
                        color = ComponentTokens.textPrimary,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.06.sp,
                    ),
                    modifier = Modifier.padding(top = ComponentTokens.spaceXs),
                )
                if (header.lifeVisible) {
                    BasicText(
                        text = header.life,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            color = ComponentTokens.textSecondary,
                            fontSize = 16.sp,
                        ),
                        modifier = Modifier.padding(top = ComponentTokens.spaceSm),
                    )
                }
                if (header.metaVisible) {
                    BasicText(
                        text = header.meta,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            color = ComponentTokens.textTertiary,
                            fontSize = 13.5.sp,
                        ),
                        modifier = Modifier.padding(top = ComponentTokens.spaceSm),
                    )
                }
                if (header.aliasVisible) {
                    BasicText(
                        text = header.alias,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            color = ComponentTokens.textTertiary,
                            fontSize = 13.sp,
                        ),
                        modifier = Modifier.padding(top = ComponentTokens.spaceSm),
                    )
                }
            }
        }

        Spacer(Modifier.height(ComponentTokens.spaceMd))

        // 档案条目卡：分块条目 / 节奏条 / 邻居脉络 / 出场段落归入同一绢帛面。
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                .background(ComponentTokens.bgSurface)
                .border(
                    ComponentTokens.borderWidth,
                    ComponentTokens.colorDivider,
                    RoundedCornerShape(ComponentTokens.cardRadius),
                )
                .padding(ComponentTokens.spaceMd),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm)) {
                m.blocks.forEach { block ->
                    when (block) {
                        is DetailBlock.EraRow -> InfoRow(block.text)
                        is DetailBlock.Title -> SectionTitle(block.text)
                        is DetailBlock.Info -> InfoRow(
                            text = block.line.label?.let { "$it　${block.line.body}" } ?: block.line.body,
                            singleLine = block.line.singleLine,
                        )
                        is DetailBlock.Summary -> ClickableRow(
                            text = block.line.text,
                            contentDesc = block.line.contentDesc,
                            action = block.line.action,
                        )
                        is DetailBlock.Recent -> RecentRow(block.line)
                        is DetailBlock.RhythmHint -> InfoRow(block.text)
                        is DetailBlock.RhythmBar -> RhythmBarRow(block)
                        is DetailBlock.CoRow -> ClickableRow(
                            text = "${block.display} · 共现 ${block.chapters} 章",
                            action = block.action,
                        )
                        is DetailBlock.DupRow -> ClickableRow(text = block.text, action = block.action)
                        is DetailBlock.GraphBox -> ArtifactGraphPanel(
                            anchorLabel = anchorLabel,
                            neighborView = neighborView,
                            pathViews = pathViews,
                            onNeighborClick = onNeighborClick,
                        )
                    }
                }

                SectionTitle("出场段落")
                m.appearances.forEach { appearance ->
                    InfoRow(appearance)
                }
            }
        }
    }
}

/** 顶栏：返回气泡（按压微缩放回弹）+ 三级字 caption；描边 / 圆角取组件 token，不挂 Material ripple。 */
@Composable
private fun PersonTopBar(onBack: () -> Unit, reduced: Boolean) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = InkMotion.pressSpring(reduced),
        label = "person-back-press",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = ComponentTokens.spaceMd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .graphicsLayer(scaleX = scale, scaleY = scale)
                .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                .border(
                    ComponentTokens.borderWidth,
                    ComponentTokens.colorDivider,
                    RoundedCornerShape(ComponentTokens.bubbleRadius),
                )
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onBack,
                )
                .semantics { contentDescription = "返回" },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_arrow_back),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(ComponentTokens.spaceLg))
        BasicText(
            text = "人物详情",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                color = ComponentTokens.textTertiary,
                fontSize = 13.sp,
            ),
            modifier = Modifier.weight(1f),
        )
    }
}

/** 区块小标题：15sp、bold、主字墨色，上留白 16dp（对齐旧 XML「出场段落」标题）。 */
@Composable
private fun SectionTitle(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            fontFamily = InkFonts.composeTitleFamily,
            color = ComponentTokens.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
        ),
        modifier = Modifier.padding(top = ComponentTokens.spaceXl),
    )
}

/** 档案信息行：14.5sp 主字墨色，单行省略；纵向内边距 10dp。 */
@Composable
private fun InfoRow(text: String, singleLine: Boolean = false) {
    BasicText(
        text = text,
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            color = ComponentTokens.textPrimary,
            fontSize = 14.5.sp,
            lineHeight = 16.sp,
        ),
        maxLines = if (singleLine) 1 else Int.MAX_VALUE,
        modifier = Modifier.padding(vertical = 10.dp),
    )
}

/** 可点击档案行：整行可点跳转；按压微缩放回弹，contentDesc 挂 TalkBack 语义。 */
@Composable
private fun ClickableRow(
    text: String,
    contentDesc: String? = null,
    action: (() -> Unit)?,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "person-row-press",
    )
    val mod = Modifier
        .semantics { contentDesc?.let { contentDescription = it } }
        .graphicsLayer(scaleX = scale, scaleY = scale)
        .then(
            if (action != null) {
                Modifier.clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = action,
                )
            } else {
                Modifier
            },
        )
    BasicText(
        text = text,
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            color = ComponentTokens.textPrimary,
            fontSize = 14.5.sp,
            lineHeight = 16.sp,
        ),
        modifier = mod.padding(vertical = 10.dp),
    )
}

/** 最近出场行：B 口径行首书名前缀，后台回填后替换《兜底串》。 */
@Composable
private fun RecentRow(line: DetailRecentLine) {
    val prefix = if (line.useBookScope) "" else "《${line.label ?: line.fallbackLabel}》"
    val summary = line.summary
    val text = when {
        prefix.isEmpty() && summary != null -> "${line.chapterLabel} · $summary"
        prefix.isEmpty() -> line.chapterLabel
        summary != null -> "$prefix${line.chapterLabel} · $summary"
        else -> "$prefix${line.chapterLabel}"
    }
    ClickableRow(text = text, contentDesc = line.contentDesc, action = line.action)
}

/** 出场节奏密度条：互操作既有自绘 View，分桶数据 / 可点标记 / 读屏语义原样透传。 */
@Composable
private fun RhythmBarRow(block: DetailBlock.RhythmBar) {
    AndroidView(
        factory = { AppearanceRhythmBar(it) },
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp),
        update = { bar ->
            bar.setData(block.buckets, block.total, block.clickable)
            bar.contentDescription = block.desc
            bar.setOnBucketClickListener { index -> block.onBucket(index) }
        },
    )
}

/**
 * X11 名物脉络盒：锚点 / 两跳邻居分桶 / 逐级路径；邻居名可点换锚，链路可连续走。
 * 邻居 / 路径查询异常由投影件收口为兜底理由行，不外抛炸档案区。
 */
@Composable
private fun ArtifactGraphPanel(
    anchorLabel: String?,
    neighborView: ArtifactNeighborView?,
    pathViews: List<ArtifactPathView>,
    onNeighborClick: (String) -> Unit,
) {
    val view = neighborView ?: return
    val era = anchorLabel?.takeIf { it.isNotBlank() } ?: "年代未载"
    InfoRow("所处年代　$era")
    InfoRow("锚点　${view.anchor}")

    val reason = view.fallbackReason
    if (reason != null) {
        InfoRow("脉络　$reason")
        return
    }

    view.buckets.forEach { bucket ->
        InfoRow("${bucket.relationWire}（${bucket.neighbors.size} 条邻居）")
        bucket.neighbors.forEach { neighbor ->
            NeighborLine(name = neighbor.name, hops = neighbor.hops, onNeighborClick = onNeighborClick)
        }
    }

    if (pathViews.isEmpty()) {
        InfoRow("暂无可达牵连路径")
        return
    }
    pathViews.forEach { path ->
        InfoRow("链 ${path.length} 跳　${path.sentence}")
        path.candidates.forEach { candidate ->
            InfoRow("另途　${candidate.sentence}（${candidate.length}跳）")
        }
    }
}

/** 邻居条目：点邻居名换锚；按压微缩放回弹，邻居名 / 跳数原样透传。 */
@Composable
private fun NeighborLine(name: String, hops: Int, onNeighborClick: (String) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "person-neighbor-press",
    )
    BasicText(
        text = "· $name（${hops}跳）",
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            color = ComponentTokens.textPrimary,
            fontSize = 14.5.sp,
            lineHeight = 16.sp,
        ),
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clickable(interactionSource = interaction, indication = null) { onNeighborClick(name) }
            .padding(vertical = 4.dp),
    )
}
