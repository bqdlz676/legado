package io.legado.app.ui.main

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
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
import io.legado.app.ui.book.read.ink.InkReadActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONArray

/**
 * 人物详情：本名 · 生卒 · 身份 · 朝代 · 称谓 · 出场段落
 *
 * 档案数据只走 D2 人物新栈 [PersonProfile]（别名归并 + 同名分组消歧 + 生卒 / 身份 / 出处）；
 * 旧 `help.relation.PersonProfile` 扁平表与 CBDB txt 资产栈不再读取。
 * D2 为纯 JVM 目录，无 Context 预热；查无此人返回 null，页面不凭姓名猜身份。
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_person_detail)

        HanConv.ensureLoaded(this)
        Chronology.ensureLoaded(this)

        findViewById<ImageButton>(R.id.btn_back).setOnClickListener { finish() }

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
        // 清上一轮动态插入行（年代 / 档案说明 / 摘要 / 同名分组 / 最近出场 / 同现）：按统一 tag 精确移除，
        // XML 固定控件（含 layout_appear 容器）一律不动；容器内旧行由 renderAppearances() 自行 removeAllViews。
        clearDynamicViews()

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
        val anchorLabel = this@PersonDetailActivity.intent.getStringExtra("anchorLabel")?.takeIf { it.isNotBlank() }
            ?: ContextAnchor.eraLabel()
        val prof = PersonProfile.profileOf(name, personId)
        val display = HanConv.toTrad(prof?.name ?: name)

        findViewById<TextView>(R.id.tv_name).text = display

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
        findViewById<TextView>(R.id.tv_life).apply {
            text = life
            visibility = if (life.isBlank()) View.GONE else View.VISIBLE
        }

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
        findViewById<TextView>(R.id.tv_meta).apply {
            text = meta
            visibility = if (meta.isBlank()) View.GONE else View.VISIBLE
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
        findViewById<TextView>(R.id.tv_alias).apply {
            text = aliasLine
            visibility = if (aliasLine.isBlank()) View.GONE else View.VISIBLE
        }

        // 所处年代（文本锚点）排在档案说明最前；与档案自身生卒朝代区分。
        anchorLabel?.let { insertAnchorEra(it) }

        // 事迹 / 小传 / 谱系 / 出处：D2 冻结字段里有、旧页没位置展示，
        // 动态插到「出场段落」之前，不改动布局 XML；字段无载则整行省略。
        prof?.let { insertProfileNotes(it, name) }

        // 名物关联块：内置名物种子表按本名 / 字号 / 别名检索被引及的在册名物；零命中出兜底行。
        insertArtifactLinks(prof)

        // 出场摘要行（Q-770）：档案信息区，排在档案说明之后、同名分组块之前；零记录也占一行兜底。
        insertAppearanceSummary(name)

        // 出场节奏块（Q-807）：摘要行下方、最近出场块之上，按章节归一位置分桶画密度条；口径与摘要行同源，零记录整块省略。
        insertAppearanceRhythm(name)

        // 最近出场明细块（Q-787）：摘要行下方前 3 条只读明细；零记录整块省略，口径与摘要行同源。
        insertRecentAppearances(name)

        // 同章同现块（Q-791）：最近出场块下方列共现人物；零结果整块省略；纯读出场表，不改写。
        insertCoAppearances(prof?.personId ?: personId ?: name)

        // 同名分组块：排在称谓 / 档案说明之后、出场段落之前；无分组退一行固定兜底。
        insertDupGroup(name)

        renderAppearances(intent)
    }

    /**
     * 移除上一轮重建残留的动态行：只按统一 tag [TAG_DYNAMIC] 精确移除根容器内本页动态插入的 View。
     * 为什么不用基线子 View 计数：动态行插在 layout_appear 之前，计数倒删会把右移后的 appearBox 误删并残留孤儿行（Q-801 D-1）；
     * XML 固定控件 tag 为 null，不在删除集合内，appearBox 与全部 XML 节点一律保留。
     */
    private fun clearDynamicViews() {
        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
        val root = appearBox.parent as? LinearLayout ?: return
        // 倒序遍历：removeViewAt 不改变尚未遍历的低下标相对位置；只认 tag，固定控件 tag 为 null 不受影响。
        for (i in root.childCount - 1 downTo 0) {
            val child = root.getChildAt(i)
            if (child.tag == TAG_DYNAMIC) root.removeViewAt(i)
        }
    }

    /** 在出场段落列表之前插入「所处年代」行（当前文本锚定的朝代 / 公元年 / 干支）。 */
    private fun insertAnchorEra(label: String) {
        // 缺控件即放弃本节：findViewById 落空（XML 结构变动）时早退，不裸取 .parent 触发 NPE，与其余 helper 空判口径统一。
        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
        val root = appearBox.parent as? LinearLayout ?: return
        val pos = root.indexOfChild(appearBox)
        // 打统一动态 tag：重建清旧时按 tag 精确移除，不按计数倒删（Q-801）。
        val row = infoLine("所处年代　$label")
        row.tag = TAG_DYNAMIC
        root.addView(row, pos)
    }

    /**
     * 在出场段落列表之前插入档案说明行；无载字段不占行。
     * 规格切片-11 §5.2 ④：本名 / 字 / 号 / 封号 / 生卒 / 谱系 顺序；身份行（本名 / 字号 / 封号 / 生卒 / 别名）
     * 排在既有事迹 / 小传 / 谱系 / 出处之前，标签均两字与既有档案行对齐。
     *
     * @param titleToken 页面标题展示的入口称呼（Intent 透传的 name）；本名与之相同则省略本名行，避免标题与档案区重复同一称呼。
     */
    private fun insertProfileNotes(prof: PersonProfile, titleToken: String) {
        // 缺控件即放弃本节：findViewById 落空（XML 结构变动）时早退，不裸取 .parent 触发 NPE，与其余 helper 空判口径统一。
        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
        val root = appearBox.parent as? LinearLayout ?: return
        var pos = root.indexOfChild(appearBox)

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
            // 打统一动态 tag：重建清旧时按 tag 精确移除，避免计数口径误删固定容器（Q-801）。
            val row = infoLine("$label　$value")
            row.tag = TAG_DYNAMIC
            root.addView(row, pos)
            pos++
        }
    }

    /**
     * 关联名物块（X5 接线名单；X8 补关系推断）：从内置名物种子表 [ArtifactSeedTable] 按人物
     * 本名 / 字 / 号 / 别名检索被引及的在册名物（正名 / 别名逐字相等，或摘要 / 释义 / 出处句中含称谓），
     * 再交 [ArtifactRelationBridge] 折出名物类目、出处、种子牵连与名物-名物推断关系边。
     *
     * 兜底口径：称谓表为空、种子表检索异常、零命中、推断内核异常都出一行固定兜底文案，
     * 不空白、不崩、不猜名物；动态行统一打 [TAG_DYNAMIC]，重建清旧时按 tag 精确移除。
     */
    private fun insertArtifactLinks(prof: PersonProfile?) {
        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
        val root = appearBox.parent as? LinearLayout ?: return
        val pos = root.indexOfChild(appearBox)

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

        val title = sectionTitle("关联名物")
        title.tag = TAG_DYNAMIC
        root.addView(title, pos)

        if (matched.isEmpty()) {
            val row = infoLine("本人物暂无在册名物关联")
            row.tag = TAG_DYNAMIC
            root.addView(row, pos + 1)
            return
        }

        // 关系推断 / 类目 / 出处折形收口在桥接件；桥内异常已退兜底视图，不外抛炸档案区。
        val view = ArtifactRelationBridge.build(matched)
        // X11：推断边折成图谱快照（节点 + 登记边），供邻居分桶 / 逐级路径投影消费。
        detailGraphSnapshot = ArtifactGraphProjection.buildSnapshot(matched, view.links)
        var insertPos = pos + 1

        val emptyReason = view.emptyReason
        if (emptyReason != null && view.items.isEmpty()) {
            val row = infoLine(emptyReason)
            row.tag = TAG_DYNAMIC
            root.addView(row, insertPos)
            return
        }

        view.items.forEach { item ->
            val category = item.taxonomyWire ?: "类目未载"
            val line = infoLine("名物　${item.entry.name} · $category · ${item.entry.headline}", singleLine = true)
            line.tag = TAG_DYNAMIC
            root.addView(line, insertPos)
            insertPos++

            if (item.sourceLine.isNotBlank()) {
                val source = infoLine("出处　${item.sourceLine}", singleLine = true)
                source.tag = TAG_DYNAMIC
                root.addView(source, insertPos)
                insertPos++
            }
            // X11：篇卷（deity originCitation 实录）与三源标注（reviewTag）按内核真实字段落行；
            // 字段空白 / null 不占行，不补约数。
            if (item.originCitation.isNotBlank()) {
                val citation = infoLine("篇卷　${item.originCitation}", singleLine = true)
                citation.tag = TAG_DYNAMIC
                root.addView(citation, insertPos)
                insertPos++
            }
            item.reviewTag?.takeIf { it.isNotBlank() }?.let { tag ->
                val tagRow = infoLine("标注　$tag", singleLine = true)
                tagRow.tag = TAG_DYNAMIC
                root.addView(tagRow, insertPos)
                insertPos++
            }
            if (item.relatedNames.isNotEmpty()) {
                val related = infoLine("牵连　${item.relatedNames.joinToString(" · ")}", singleLine = true)
                related.tag = TAG_DYNAMIC
                root.addView(related, insertPos)
                insertPos++
            }
            item.cautionNote?.let { caution ->
                val cautionRow = infoLine("存疑　$caution", singleLine = true)
                cautionRow.tag = TAG_DYNAMIC
                root.addView(cautionRow, insertPos)
                insertPos++
            }
        }

        // 名物-名物推断关系边：四类（同指 / 上下位 / 共现 / 引证）按内核归桶结果成句；
        // 边数受桥内 MAX_LINKS 截断，长清单不进档案区。
        view.links.take(ARTIFACT_LINK_LIMIT).forEach { link ->
            val relation = infoLine(
                "关系　${link.leftName} ⇄ ${link.rightName} · ${link.kind.wire} · ${link.note}",
                singleLine = true,
            )
            relation.tag = TAG_DYNAMIC
            root.addView(relation, insertPos)
            insertPos++
        }
        view.ambiguousNotes.forEach { note ->
            val cautionRow = infoLine("存疑　$note", singleLine = true)
            cautionRow.tag = TAG_DYNAMIC
            root.addView(cautionRow, insertPos)
            insertPos++
        }

        // X11：名物脉络盒（锚点 / 两跳邻居分桶 / 逐级路径）；独立容器，点邻居换锚后只重刷本盒，
        // 不重建整份档案。无在册名物时投影件回空快照，本盒不占行。
        val graphBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            tag = TAG_DYNAMIC
        }
        root.addView(graphBox, insertPos)
        renderDetailArtifactGraph(graphBox)
    }

    /**
     * X11：详情页名物脉络盒渲染。锚点默认首条在册名物；邻居两跳分桶、逐级最短路成句上屏。
     * 点邻居名物换锚后只重刷本盒；邻居 / 路径异常由投影件收口为兜底行，不外抛炸档案区。
     */
    private fun renderDetailArtifactGraph(box: LinearLayout) {
        box.removeAllViews()
        val snapshot = detailGraphSnapshot
        if (snapshot == null || snapshot.nodes.isEmpty()) return

        val anchor = detailGraphAnchor?.takeIf { it in snapshot.nodes } ?: snapshot.nodes.first()
        detailGraphAnchor = anchor
        // 年代锚点口径同档案区：优先路由透传 anchorLabel，回落共享锚点总线；无锚点落「年代未载」，不猜年份。
        val anchorLabel = this.intent.getStringExtra("anchorLabel")?.takeIf { it.isNotBlank() }
            ?: ContextAnchor.eraLabel()
        val neighbor = ArtifactGraphProjection.neighborsOf(snapshot, anchor)
        val paths = ArtifactGraphProjection.pathsFrom(snapshot, anchor)

        appendGraphRow(box, "所处年代", anchorLabel ?: "年代未载", click = null)
        appendGraphRow(box, "锚点", anchor, click = null)

        neighbor.fallbackReason?.let { reason ->
            appendGraphRow(box, "脉络", reason, click = null)
            return
        }

        neighbor.buckets.forEach { bucket ->
            appendGraphRow(box, bucket.relationWire, "${bucket.neighbors.size} 条邻居", click = null)
            bucket.neighbors.forEach { neighborNode ->
                appendGraphRow(
                    box,
                    "· ${neighborNode.name}",
                    "（${neighborNode.hops}跳）",
                ) {
                    detailGraphAnchor = neighborNode.name
                    renderDetailArtifactGraph(box)
                }
            }
        }

        if (paths.isEmpty()) {
            appendGraphRow(box, "路径", "暂无可达牵连路径", click = null)
            return
        }
        paths.forEach { path ->
            appendGraphRow(box, "链 ${path.length} 跳", path.sentence, click = null)
            path.candidates.forEach { candidate ->
                appendGraphRow(box, "另途", "${candidate.sentence}（${candidate.length}跳）", click = null)
            }
        }
    }

    /** X11：脉络盒单行（标签 + 正文）；click 非空时整行可点换锚点，样式对齐既有档案信息行。 */
    private fun appendGraphRow(box: LinearLayout, label: String, body: String, click: (() -> Unit)?) {
        val row = infoLine("$label　$body", singleLine = true)
        row.tag = TAG_DYNAMIC
        click?.let { row.setOnClickListener { it() } }
        box.addView(row)
    }

    /**
     * 出场摘要行（Q-770 / Q-784）：把 Q-763 持久化出场表在详情页可见化。
     * 口径 A：在读书 URL 与登记侧同口径（均为 `book.bookUrl`），本书有记录时只算本书；
     * 口径 B：无在读书 / 本书零记录时退全库聚合，前缀改「全库」，不冒充本书。
     */
    private fun insertAppearanceSummary(raw: String) {
        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
        val root = appearBox.parent as? LinearLayout ?: return
        val pos = root.indexOfChild(appearBox)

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
            // 打统一动态 tag：零记录兜底行同样属重建清旧集合，不残留孤儿行（Q-801）。
            val row = infoLine(emptyLabel)
            row.tag = TAG_DYNAMIC
            root.addView(row, pos)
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
            val line = infoLine(text, singleLine = true)
            line.tag = TAG_DYNAMIC
            line.contentDescription = text
            root.addView(line, pos)
            return
        }

        val latestRecord = latest ?: return
        // 章节标题复用 chapterTitleOf 归一口径（负序钳 1）；覆盖键每人每章一条，size 即章数，文案用「章」不用「次」（Q-824）。
        val chapterLabel = PersonDirectory.chapterTitleOf(latestRecord)
        val jumpable = latestRecord.bookId.isNotBlank()
        val arrow = if (jumpable) " ›" else ""
        val line = infoLine("本书出现 ${scoped.size} 章 · 最近：$chapterLabel$arrow", singleLine = true)
        line.tag = TAG_DYNAMIC
        line.contentDescription = if (jumpable) "查看该书该章" else "无可跳转章节"

        // 跳转必须用该条记录自己的 bookId 作 bookUrl，逐字取行内字段，防止跨书时错用当前书 url（Q-824）；
        // bookId 空白不可回书，不挂监听；startActivity 异常包 runCatching 不崩。
        if (jumpable) {
            line.setOnClickListener {
                runCatching {
                    val intent = Intent(this, InkReadActivity::class.java)
                        .putExtra("bookUrl", latestRecord.bookId)
                        .putExtra("index", latestRecord.order)
                        .putExtra("chapterPos", 0)
                    startActivity(intent)
                }
            }
        }
        root.addView(line, pos)
    }

    /**
     * 出场节奏块（Q-807 / Q-810）：摘要行下方画一条横向密度条，把【当前书】出场记录按章节 order 归一到桶，看出人物在本书哪一段活跃。
     * Q-810 口径修正（N-1）：B 口径（无在读书 / 本书零记录）下 order 来自不同书，章节序号跨书不可比，压到同一横轴会失真；
     * 因此节奏条只按当前书范围分桶；当前书无来源时不再画条，节奏条整块省略，只留一句口径 B 说明文字，不留空块。
     * 点击动线：点某一桶跳到该桶内代表性记录（eventTime 升序最早一条）所在章节；复用最近出场既有 startActivity + runCatching 通道，不新造 Intent 约定。
     * 只做分桶展示与跳章，不改出场表口径，不新增数据源；旧块由 renderFor 入口 clearDynamicViews() 按统一 tag 清旧防叠加（Q-801）。
     */
    private fun insertAppearanceRhythm(raw: String) {
        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
        val root = appearBox.parent as? LinearLayout ?: return
        val pos = root.indexOfChild(appearBox)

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
            val line = infoLine(hint)
            line.tag = TAG_DYNAMIC
            line.contentDescription = hint
            root.addView(line, pos)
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
        // 用 coerceAtMost 替代裸 kotlin.math.min 调用：该函数未 import 会编译红（CI 46509527567 L318 Unresolved reference 'min'），不新增 import 赌解析。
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

        // 小标题复用 sectionTitle 既有样式（15sp/bold/#3A3122/上留白 18dp），不新造标题常量；打统一动态 tag 供入口清旧识别。
        val title = sectionTitle("出场节奏")
        title.tag = TAG_DYNAMIC
        root.addView(title, pos)

        val bar = AppearanceRhythmBar(this)
        bar.setData(buckets, scoped.size, clickableBuckets)
        bar.tag = TAG_DYNAMIC
        // 高度 36dp：密度条只占观感一条，不堆高档案区；dp 换算不硬编码 px。
        val barHeight = (36 * resources.displayMetrics.density).toInt()
        bar.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, barHeight)

        // 读屏语义：整体分布播报章数与最活跃区段百分比；最活跃桶取计数最大者（并列取最早桶，indexOf 命中首个）。
        val activeIdx = buckets.indexOf(buckets.maxOrNull() ?: 0).coerceIn(0, bucketCount - 1)
        val startPct = activeIdx * 100 / bucketCount
        val endPct = (activeIdx + 1) * 100 / bucketCount
        bar.contentDescription = "出场分布：共 ${chapterCount} 章，最活跃在 ${startPct}%–${endPct}% 区段"

        // 桶点击：复用最近出场既有跳转通道（InkReadActivity extra bookUrl/index/chapterPos=0），不新造 Intent 约定；
        // 不可回书的桶已在 clickableBuckets 置 false，View 不派发；startActivity 异常包 runCatching 不崩。
        bar.setOnBucketClickListener { bucketIndex ->
            val rep = bucketRep.getOrNull(bucketIndex) ?: return@setOnBucketClickListener
            if (rep.bookId.isBlank()) return@setOnBucketClickListener
            runCatching {
                val intent = Intent(this, InkReadActivity::class.java)
                    .putExtra("bookUrl", rep.bookId)
                    .putExtra("index", rep.order)
                    .putExtra("chapterPos", 0)
                startActivity(intent)
            }
        }
        root.addView(bar, pos + 1)
    }

    /**
     * 最近出场明细块（Q-787）：摘要行下方列前 [RECENT_LIMIT] 条出场记录，只读展示，不新增数据源。
     * 口径与 [insertAppearanceSummary] 完全同源：有在读书且本书有记录 → 本书；否则全库聚合；
     * 排序先按 order 降序、同 order 按 eventTime 降序（空值沉底），超出上限部分不在本块展开。
     */
    private fun insertRecentAppearances(raw: String) {
        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
        val root = appearBox.parent as? LinearLayout ?: return
        val pos = root.indexOfChild(appearBox)

        // 读侧整体包 runCatching：与摘要行同一容错口径，持久化表异常退空列表，页面不崩、不凭姓名猜身份。
        val records = runCatching { PersonDirectory.appearancesOf(raw) }.getOrElse { emptyList() }

        // 口径判定与摘要行逐字对齐：当前书可定位且本书记录非空才算本书，否则全库聚合，避免把别书出场记到本书名下。
        val currentBookUrl = ReadBook.book?.bookUrl?.takeIf { it.isNotBlank() }
        // matched 显式收成非空列表：与摘要行同一写法，避免下游按可空 List 触发智能转换报错。
        val matched = currentBookUrl?.let { url -> records.filter { it.bookId == url } }.orEmpty()
        val useBookScope = currentBookUrl != null && matched.isNotEmpty()
        val scoped = if (useBookScope) matched else records

        // 防叠加：旧块已由 renderFor 入口的 clearDynamicViews() 按统一 TAG_DYNAMIC 清掉，本方法不再重复清旧，避免两套清旧口径并存（Q-801）。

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

        // 小标题复用 sectionTitle 既有样式（15sp/bold/#3A3122/上留白 18dp），不新造标题常量；打统一动态 tag 供入口清旧识别。
        val title = sectionTitle("最近出场")
        title.tag = TAG_DYNAMIC
        root.addView(title, pos)

        var insertPos = pos + 1
        // 本轮明细行留存：书名后台批量取回后按行回填；轮次不符 / 行已被清旧时丢弃结果（Q-834）。
        val recentRows = mutableListOf<RecentBookRow>()
        for (record in recent) {
            // 章节标题走 chapterTitleOf 归一口径（空标题兜底「第N章」、负序钳 1）；读侧不另写兜底串，避免双源漂移。
            val chapterLabel = PersonDirectory.chapterTitleOf(record)
            // B 口径跨书：行首带书名《…》，否则同章号在不同书之间无法辨认；A 口径全为本书，不加书名前缀，沿用既有行式。
            // 查询未完成前先落既有兜底串（空 id「佚名书」/ 查无「书#尾6位」），真实书名后台取回后回填，不出《》空号或字面 null。
            val fallbackLabel = PersonDetailBookLabels.fallbackLabel(record.bookId)
            val bookPrefix = if (useBookScope) "" else "《$fallbackLabel》"
            // 行摘要为空时只显示章节；非空以「·」分隔，与既有档案行分隔符口径一致。
            val summary = record.line.takeIf { it.isNotBlank() }
            val text = when {
                bookPrefix.isEmpty() && summary != null -> "$chapterLabel · $summary"
                bookPrefix.isEmpty() -> chapterLabel
                summary != null -> "$bookPrefix$chapterLabel · $summary"
                else -> "$bookPrefix$chapterLabel"
            }
            // 明细行复用 infoLine 既有档案行常量，单行 END 省略不换行撑高；不新造字号 / 颜色 / 行距 / padding 数字。
            val line = infoLine(text, singleLine = true)
            line.tag = TAG_DYNAMIC

            // 跳转与摘要行同一通道；跨书必须用该行自己的 bookId 作 bookUrl，不许套用当前在读书 url（Q-824）；bookId 空白不挂监听。
            val jumpable = record.bookId.isNotBlank()
            // TalkBack 沿用摘要行两分支语义：可跳转明确说「查看该书该章」；不可跳转如实说「无可跳转章节」。
            line.contentDescription = if (jumpable) "查看该书该章" else "无可跳转章节"
            if (jumpable) {
                line.setOnClickListener {
                    runCatching {
                        val intent = Intent(this, InkReadActivity::class.java)
                            .putExtra("bookUrl", record.bookId)
                            .putExtra("index", record.order)
                            .putExtra("chapterPos", 0)
                        startActivity(intent)
                    }
                }
            }
            root.addView(line, insertPos)
            recentRows.add(RecentBookRow(line, record.bookId, chapterLabel, summary))
            insertPos++
        }

        // A 口径全为本书，无书名前缀，不触发书架查询；B 口径才批量离主线程取书名回贴（Q-834）。
        if (!useBookScope) scheduleRecentBookLabels(root, recentRows)
    }

    /**
     * B 口径书名后台回填（Q-834）：bookId 去重后一次批量查，[Dispatchers.IO] 取完回主线程；
     * 回填前双闸校验——轮次闸防两轮渲染结果互覆，视图闸防写进已被清旧移除 / 切人后的旧行。
     * 作用域挂 [lifecycleScope]：Activity 销毁时协程随生命周期取消，回调不再触碰视图。
     */
    private fun scheduleRecentBookLabels(root: LinearLayout, rows: List<RecentBookRow>) {
        val bookIds = rows.map { it.bookId }.filter { it.isNotBlank() }.distinct()
        if (bookIds.isEmpty()) return
        recentLabelsJob?.cancel()
        val round = ++recentLabelsRound
        recentLabelsJob = lifecycleScope.launch {
            val labels = PersonDetailBookLabels.resolve(bookIds)
            // 轮次闸：本轮渲染已被 onNewIntent / 二次 renderFor 取代，旧结果丢弃，不回写新页面。
            if (round != recentLabelsRound) return@launch
            rows.forEach { row ->
                // 视图闸：行已被 clearDynamicViews 移除（切人 / 重建）时不再触碰；tag 复核防误写固定控件。
                if (row.line.parent !== root || row.line.tag != TAG_DYNAMIC) return@forEach
                // 落空 / 空白名保留既有兜底串，不覆盖成空书名号或字面 null。
                val realName = labels[row.bookId]?.takeIf { it.isNotBlank() } ?: return@forEach
                val prefix = "《$realName》"
                val text = if (row.summary != null) "$prefix${row.chapterLabel} · ${row.summary}" else "$prefix${row.chapterLabel}"
                row.line.text = text
            }
        }
    }

    /**
     * 同章同现块（Q-791）：最近出场块下方列共现人物（章数降序 → personId 升序，默认前 8），只读展示，不新增数据源。
     * 数据源 [PersonDirectory.coAppearedPersonIds]；零结果整块省略；旧块由 renderFor 入口 clearDynamicViews() 按统一 tag 清旧防叠加（Q-801）。
     */
    private fun insertCoAppearances(target: String) {
        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
        val root = appearBox.parent as? LinearLayout ?: return
        val pos = root.indexOfChild(appearBox)

        // 读侧整体包 runCatching：与既有出场块同一容错口径，出场表异常退空列表，页面不崩、不凭姓名猜身份。
        val co = runCatching { PersonDirectory.coAppearedPersonIds(target) }.getOrElse { emptyList() }

        // 防叠加：旧块已由 renderFor 入口的 clearDynamicViews() 按统一 TAG_DYNAMIC 清掉，本方法不再重复清旧（Q-801）。

        // 零结果整块不渲染：小标题与明细行均在非空分支内 addView；旧块已由入口清旧移除，不残留。
        if (co.isEmpty()) return

        // 小标题复用 sectionTitle 既有样式（15sp/bold/#3A3122/上留白 18dp），不新造标题常量；打统一动态 tag 供入口清旧识别。
        val title = sectionTitle("同章同现")
        title.tag = TAG_DYNAMIC
        root.addView(title, pos)

        var insertPos = pos + 1
        for ((pid, chapters) in co) {
            // 人名走档案目录按主键查；查不到不猜，兜底加「人物#」前缀 + personId 尾 6 位（短 id 取全串），
            // 前缀便于与真实姓名区分，避免裸尾串被误认作真名（Q-795 N2）。
            val resolved = PersonProfile.profileOf("", pid)?.name?.takeIf { it.isNotBlank() }
            val display = resolved ?: "人物#${pid.takeLast(6)}"
            // 明细行复用 infoLine 既有档案行常量，单行 END 省略不换行撑高；不新造字号 / 颜色 / 行距 / padding 数字。
            val line = infoLine("$display · 共现 $chapters 章", singleLine = true)
            line.tag = TAG_DYNAMIC

            // 跳转同 Activity：personId 为主键目标；name 带当前解析名（兜底尾段），入口缺 name 会 finish，故必须带上。
            line.setOnClickListener {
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
            root.addView(line, insertPos)
            insertPos++
        }
    }

    /**
     * 同名分组块（规格 §3.4：同一本书内同名人物分组，跨书不串；切片-11 ⑤ 同名的其他 N 人）。
     * 提示语与候选标签均取 D2 同名分组持久化表 API 返回值，UI 不另写一套人数 / 生卒文案；
     * 空名、API 抛异常、分组为空均退一行固定兜底，不空白、不崩、不伪造人数。
     */
    private fun insertDupGroup(raw: String) {
        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
        val root = appearBox.parent as? LinearLayout ?: return
        val pos = root.indexOfChild(appearBox)

        val rows = runCatching { PersonDirectory.duplicatesOf(raw) }.getOrElse { emptyList() }

        // D-2：分组块独立成区，插到「出场段落」标题之前。历史 helper（所处年代 / 档案说明）
        // 已先插在标题与 appearBox 之间，故从 pos-1 向前回溯定位标题 TextView；
        // 找不到标题则退回 appearBox 紧前的原插入点，不崩、不空白。
        val titleIdx = (pos - 1 downTo 0).firstOrNull { i ->
            root.getChildAt(i) is TextView &&
                (root.getChildAt(i) as TextView).text?.toString() == "出场段落"
        } ?: pos

        var insertPos = titleIdx
        // 块首独立小标题，样式对齐「出场段落」标题：15sp、bold、#3A3122，上留白 18dp；打统一动态 tag 供入口清旧识别（Q-801）。
        val groupTitle = sectionTitle("同名的其他人物")
        groupTitle.tag = TAG_DYNAMIC
        root.addView(groupTitle, insertPos)
        insertPos++

        if (rows.isEmpty()) {
            // 兜底行同样属动态集合：重建清旧按 tag 移除，不残留孤儿行（Q-801）。
            val emptyLine = infoLine("本书未见同名分组")
            emptyLine.tag = TAG_DYNAMIC
            root.addView(emptyLine, insertPos)
            return
        }

        // 首行提示直接取 dupTag；不足两人或无分组时为 null，此时不占提示行，只列候选。
        val hint = runCatching { PersonDirectory.dupTag(raw) }.getOrNull()
            ?.takeIf { it.isNotBlank() }
        if (hint != null) {
            val hintLine = infoLine(hint)
            hintLine.tag = TAG_DYNAMIC
            root.addView(hintLine, insertPos)
            insertPos++
        }
        for (row in rows) {
            val line = infoLine("${row.name} · ${row.tag()}")
            line.tag = TAG_DYNAMIC
            line.setOnClickListener {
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
            root.addView(line, insertPos)
            insertPos++
        }
    }

    /** 出场段落列表：appearances extra 取 renderFor 显式传下的形参 Intent，不再回读 this.intent，杜绝局部 Intent 与入口 Intent 双口径（Q-805 N-2）。 */
    private fun renderAppearances(intent: Intent) {
        val raw = intent.getStringExtra("appearances").orEmpty()
        // appearBox 空判：防未来清旧逻辑误删固定容器导致 findViewById 落空；取不到直接 return，不裸调 removeAllViews 触发 NPE（Q-801）。
        val box = findViewById<LinearLayout>(R.id.layout_appear) ?: return
        box.removeAllViews()

        val list = runCatching { JSONArray(raw) }.getOrNull()
        if (list == null || list.length() == 0) {
            box.addView(itemText("本书未记到可直接定位的段落。"))
            return
        }
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val ch = o.optString("chapter")
            val t = o.optString("text")
            box.addView(itemText(if (ch.isNotBlank()) "〔$ch〕$t" else t))
        }
    }

    // singleLine=true 时单行 END 省略（摘要行文案可能超长）；其余档案行默认 false，字号/颜色/行距/ padding 与既有行逐字一致，不新造样式常量。
    private fun infoLine(s: String, singleLine: Boolean = false): TextView = TextView(this).apply {
        text = s
        setTextColor(0xFF473E2E.toInt())
        textSize = 14.5f
        setLineSpacing(6f, 1.1f)
        setPadding(0, 10, 0, 10)
        if (singleLine) {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
    }

    /** 区块小标题：对齐 XML「出场段落」标题（15sp、bold、#3A3122、上留白 18dp，下留白 0）。 */
    private fun sectionTitle(s: String): TextView = TextView(this).apply {
        text = s
        setTextColor(0xFF3A3122.toInt())
        textSize = 15f
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        val topPad = (18 * resources.displayMetrics.density).toInt()
        setPadding(0, topPad, 0, 0)
    }

    private fun itemText(s: String): TextView = infoLine(s)

    /** 生卒年格式化：公元前用「前 N」，生卒双全都算岁数；无载标「?」。 */
    private fun formatLifeSpan(birth: Int?, death: Int?): String {
        if (birth == null && death == null) return "生卒无载"
        val b = fmtYear(birth)
        val d = fmtYear(death)
        return if (birth != null && death != null) "$b — $d（${death - birth}岁）" else "$b — $d"
    }

    /** 本轮最近出场明细行留存（Q-834）：后台书名取回后按行定位回填，不重查视图树；行引用随本轮动态行一并被清旧移除。 */
    private data class RecentBookRow(
        val line: TextView,
        val bookId: String,
        val chapterLabel: String,
        val summary: String?
    )

    private fun fmtYear(y: Int?): String =
        y?.let { if (it <= 0) "前${1 - it}" else "$it" } ?: "?"

    companion object {
        /** 最近出场明细只列前 3 条：详情页档案区不宜堆长列表，超出部分由摘要行「最近：…」覆盖。 */
        private const val RECENT_LIMIT = 3

        /** 关联名物块最多列 5 条：种子名物与人物为句中引用关系，长清单不进档案区。 */
        private const val ARTIFACT_LINK_LIMIT = 5

        /** 出场节奏默认桶数：章节跨度大于 24 时压成 24 格；跨度更小用实际章数，避免虚分。 */
        private const val DEFAULT_RHYTHM_BUCKETS = 24

        /**
         * 根容器动态行统一标识：年代行 / 档案说明行 / 摘要行 / 最近出场块 / 同章同现块 / 同名分组块的小标题与行都打此 tag；
         * rebuild 时 clearDynamicViews() 只按 tag 精确移除，XML 固定控件（含 layout_appear）永不入删除集合（Q-801）。
         */
        private const val TAG_DYNAMIC = "person_detail_dynamic"
    }
}
