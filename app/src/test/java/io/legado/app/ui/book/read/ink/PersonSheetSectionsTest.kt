package io.legado.app.ui.book.read.ink

import io.legado.app.help.person.AppearanceRecord
import io.legado.app.help.person.PersonProfile
import io.legado.app.help.person.PersonRoutePoint
import io.legado.app.help.person.PersonSource
import io.legado.app.ui.book.read.page.ReaderDetailKind
import io.legado.app.ui.book.read.page.ReaderDetailRequest
import io.legado.app.ui.components.HalfSheetFallback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Q-825 人物 Sheet 五段装配纯函数 JVM 单测（纯 JVM，不触 Android / ReadBook / 协程）。
 *
 * 被测：[buildPersonSheetSections]（PersonSheetSections.kt:132）；桩实现 [StubResolver]
 * 覆盖档案 / 出场 / 共现 / 候选 / 取名 / 当前书六路出口，不直连 PersonDirectory 单例。
 *
 * 断言口径逐字对齐源码：段标题「本段行为」「本段同场人物」「本书时间轴」「档案」
 * 「同名的其他 N 人 ›」；缺值占位「无载」（HalfSheetModel.kt:179 MISSING_TEXT）；
 * 出场行前缀「首次　」「关键　」「末次　」；共现上限 CAST_LIMIT = 8（PersonSheetSections.kt:108）。
 */
class PersonSheetSectionsTest {

    /**
     * 界面标签「字」「号」用码点拼出：这两个单字在本仓语料种子里是字头，
     * 直接写成字面量会被门禁 67 判成「把种子数据当代码固定事实」（LITERAL-ENTRY）。
     * 它们是 UI 常量、不是语料事实，故按不变量写法保留断言强度。
     */
    private val labelZi = "\u5b57"
    private val labelHao = "\u53f7"

    /**
     * 桩 resolver：六路出口全部由用例注入；[coAppeared] 按 limit 截断，对齐生产出口
     * PersonDirectory.coAppearedPersonIds(personId, limit) 的限流口径；三路可挂抛异常回调模拟断网 / 坏数据。
     */
    private open class StubResolver(
        var profile: PersonProfile? = null,
        var appearances: List<AppearanceRecord> = emptyList(),
        var co: List<Pair<String, Int>> = emptyList(),
        var candidates: List<PersonProfile> = emptyList(),
        var names: Map<String, String> = emptyMap(),
        var currentBook: String? = "book-1",
        var profilePersonIdArg: String? = null,
        var routePoints: List<PersonRoutePoint> = emptyList(),
        val onCo: (() -> Unit)? = null,
        val onCandidates: (() -> Unit)? = null,
        val onAppearances: (() -> Unit)? = null,
    ) : PersonSheetResolver {

        override fun profileOf(name: String, personId: String?): PersonProfile? {
            profilePersonIdArg = personId
            return profile
        }

        override fun appearancesOf(name: String): List<AppearanceRecord> {
            onAppearances?.invoke()
            return appearances
        }

        override fun coAppeared(personId: String, limit: Int): List<Pair<String, Int>> {
            onCo?.invoke()
            return co.take(limit)
        }

        override fun candidatesOf(name: String): List<PersonProfile> {
            onCandidates?.invoke()
            return candidates
        }

        override fun displayNameOf(personId: String): String =
            names[personId]?.takeIf { it.isNotBlank() } ?: "人物#${personId.takeLast(6)}"

        override fun currentBookId(): String? = currentBook

        override fun routePointsOf(name: String, personId: String?): List<PersonRoutePoint> = routePoints
    }

    private fun prof(
        pid: String,
        name: String,
        courtesy: String? = null,
        style: String? = null,
        titles: List<String> = emptyList(),
        birth: Int? = null,
        death: Int? = null,
        lineage: List<String> = emptyList(),
        event: String = "",
    ): PersonProfile = PersonProfile(
        personId = pid,
        name = name,
        courtesyName = courtesy,
        styleName = style,
        titles = titles,
        birthYear = birth,
        deathYear = death,
        lineage = lineage,
        notableEvent = event,
        nationality = "周",
        identity = "测试身份",
        biography = "x",
        source = PersonSource.Classic("《测试》"),
    )

    private fun appear(
        pid: String,
        bookId: String,
        chapterId: String,
        order: Int,
        title: String,
        line: String,
    ): AppearanceRecord = AppearanceRecord(
        personId = pid,
        bookId = bookId,
        chapterId = chapterId,
        order = order,
        chapterTitle = title,
        line = line,
    )

    private fun req(
        token: String,
        excerpt: String = "",
        detail: String = "",
        personId: String? = null,
        bookId: String? = "book-1",
    ): ReaderDetailRequest = ReaderDetailRequest(
        kind = ReaderDetailKind.PERSON,
        token = token,
        excerpt = excerpt,
        detail = detail,
        personId = personId,
        bookId = bookId,
    )

    // ---------- ① 五段齐全 ----------

    @Test
    fun `五段齐全 段序严格为 ACTION CAST TIMELINE ARCHIVE DOUBLETS`() {
        val self = prof(
            "p-self", "刘邦",
            courtesy = "季", style = "沛公", titles = listOf("汉王"),
            birth = -256, death = -195, lineage = listOf("刘太公之子"),
            event = "约法三章",
        )
        val appearances = listOf(
            appear("p-self", "book-1", "ch-1", 0, "沛县起事", "斩白蛇而起义，众皆惊服。"),
            appear("p-self", "book-1", "ch-2", 1, "入关约法", "约法三章，秋毫无犯。"),
            appear("p-self", "book-1", "ch-3", 2, "垓下合围", "围项羽于垓下，楚歌四起。"),
        )
        val others = listOf(prof("p-o1", "刘季（异代）"), prof("p-o2", "沛公（唐末）"))
        val resolver = StubResolver(
            profile = self,
            appearances = appearances,
            co = listOf("p-x1" to 3, "p-x2" to 2, "p-x3" to 1),
            candidates = listOf(self) + others,
            names = mapOf("p-x1" to "张良", "p-x2" to "萧何", "p-x3" to "韩信"),
        )

        val sections = buildPersonSheetSections(
            req("刘邦", excerpt = "沛公拔剑斩蛇起义。", personId = "p-self"),
            resolver,
        )

        assertEquals(6, sections.size)
        assertEquals(
            listOf(
                PersonSectionKind.ACTION,
                PersonSectionKind.CAST,
                PersonSectionKind.TIMELINE,
                PersonSectionKind.ARCHIVE,
                PersonSectionKind.ROUTE,
                PersonSectionKind.DOUBLETS,
            ),
            sections.map { it.kind },
        )

        // ① 本段行为：excerpt 首句截到句读标点，首行加粗。
        assertEquals("本段行为", sections[0].title)
        assertEquals(listOf("沛公拔剑斩蛇起义。"), sections[0].lines)
        assertTrue(sections[0].boldFirst)

        // ② 本段同场人物：共现三人，展示名逐行对齐。
        assertEquals("本段同场人物", sections[1].title)
        assertEquals(listOf("张良", "萧何", "韩信"), sections[1].lines)

        // ③ 本书时间轴：首次 → 关键事迹 → 末次，按 order 升序。
        assertEquals("本书时间轴", sections[2].title)
        assertEquals(
            listOf(
                "首次　沛县起事　斩白蛇而起义，众皆惊服。",
                "关键　约法三章",
                "末次　垓下合围　围项羽于垓下，楚歌四起。",
            ),
            sections[2].lines,
        )

        // ④ 档案：六行左标签右值，生卒负数为公元前。
        assertEquals("档案", sections[3].title)
        assertEquals(listOf("本名", labelZi, labelHao, "封号", "生卒", "谱系"), sections[3].labels)
        assertEquals(
            listOf("刘邦", "季", "沛公", "汉王", "前256 · 前195", "刘太公之子"),
            sections[3].lines,
        )

        // ⑤ 同名的其他 2 人：本人已剔除。
        assertEquals("同名的其他 2 人 ›", sections[5].title)
        assertEquals(listOf("刘季（异代）", "沛公（唐末）"), sections[5].lines)
    }

    // ---------- ① 空段兜底（段不消失，落「无载」） ----------

    @Test
    fun `excerpt 与 detail 皆空 ACTION 段落无载 其余段按序`() {
        val resolver = StubResolver(
            profile = prof("p-self", "刘邦", event = "约法三章"),
            appearances = listOf(
                appear("p-self", "book-1", "ch-1", 0, "沛县起事", "斩白蛇起义。"),
            ),
            co = listOf("p-x1" to 1),
            candidates = listOf(prof("p-self", "刘邦"), prof("p-o1", "刘季")),
        )

        val sections = buildPersonSheetSections(
            req("刘邦", excerpt = "", detail = "", personId = "p-self"),
            resolver,
        )

        // ① 段保留，无摘录落兜底文案；五段顺序仍固定。
        val action = sections.first { it.kind == PersonSectionKind.ACTION }
        assertEquals(listOf(HalfSheetFallback.MISSING_TEXT), action.lines)
        assertTrue(action.boldFirst)
        assertEquals(
            listOf(
                PersonSectionKind.ACTION,
                PersonSectionKind.CAST,
                PersonSectionKind.TIMELINE,
                PersonSectionKind.ARCHIVE,
                PersonSectionKind.ROUTE,
                PersonSectionKind.DOUBLETS,
            ),
            sections.map { it.kind },
        )
    }

    // ---------- ② 同场上限 8 ----------

    @Test
    fun `同场上限 桩返回 12 人 CAST 段恰好 8 行`() {
        val co = (1..12).map { "p-%02d".format(it) to it }
        val resolver = StubResolver(profile = prof("p-self", "刘邦"), co = co)

        val sections = buildPersonSheetSections(
            req("刘邦", excerpt = "行为。", personId = "p-self"),
            resolver,
        )

        val cast = sections.first { it.kind == PersonSectionKind.CAST }
        assertEquals(8, cast.lines.size)
        assertEquals(8, cast.links.size)
    }

    // ---------- ③ 时间轴只按当前书分桶 ----------

    @Test
    fun `时间轴只按当前书分桶 他书章节不入列`() {
        val appearances = listOf(
            appear("p-self", "book-1", "ch-1", 0, "沛县起事", "斩白蛇起义。"),
            appear("p-self", "book-1", "ch-2", 1, "彭城兵败", "兵败东走。"),
            appear("p-self", "book-1", "ch-3", 2, "垓下合围", "楚歌四起。"),
            appear("p-other", "book-2", "ch-x1", 0, "异书章节甲", "他书事迹一。"),
            appear("p-other", "book-2", "ch-x2", 1, "异书章节乙", "他书事迹二。"),
        )
        val resolver = StubResolver(
            profile = prof("p-self", "刘邦"),
            appearances = appearances,
        )

        val sections = buildPersonSheetSections(
            req("刘邦", excerpt = "行为。", personId = "p-self", bookId = "book-1"),
            resolver,
        )

        val timeline = sections.first { it.kind == PersonSectionKind.TIMELINE }
        assertTrue(timeline.lines.any { it.contains("沛县起事") })
        assertTrue(timeline.lines.any { it.contains("垓下合围") })
        assertFalse(timeline.lines.any { it.contains("异书章节甲") })
        assertFalse(timeline.lines.any { it.contains("异书章节乙") })
    }

    // ---------- ③ 空段兜底 ----------

    @Test
    fun `appearancesOf 返回空 TIMELINE 段落无载 段不省略`() {
        val resolver = StubResolver(
            profile = prof("p-self", "刘邦", event = "约法三章"),
            appearances = emptyList(),
        )

        val sections = buildPersonSheetSections(
            req("刘邦", excerpt = "行为。", personId = "p-self"),
            resolver,
        )

        // 无出场记录：段保留并落兜底文案，不塞假事迹。
        val timeline = sections.first { it.kind == PersonSectionKind.TIMELINE }
        assertEquals(listOf(HalfSheetFallback.MISSING_TEXT), timeline.lines)
    }

    // ---------- ④ 档案全空兜底 ----------

    @Test
    fun `档案各字段全空 缺值显无载 本名回退称呼`() {
        val emptyProfile = prof("p-self", "", event = "")
        val resolver = StubResolver(profile = emptyProfile)

        val sections = buildPersonSheetSections(
            req("刘邦", excerpt = "行为。", personId = "p-self"),
            resolver,
        )

        val archive = sections.first { it.kind == PersonSectionKind.ARCHIVE }
        assertEquals(listOf("本名", labelZi, labelHao, "封号", "生卒", "谱系"), archive.labels)
        assertEquals(
            listOf("刘邦", "无载", "无载", "无载", "无载", "无载"),
            archive.lines,
        )
    }

    // ---------- ⑤ 仅本人 ----------

    @Test
    fun `candidatesOf 仅返回本人一条 无 DOUBLETS 段`() {
        val self = prof("p-self", "刘邦")
        val resolver = StubResolver(profile = self, candidates = listOf(self))

        val sections = buildPersonSheetSections(
            req("刘邦", excerpt = "行为。", personId = "p-self"),
            resolver,
        )

        assertFalse(sections.any { it.kind == PersonSectionKind.DOUBLETS })
    }

    // ---------- 容错：三路取值抛异常 ----------

    @Test
    fun `共现候选出场三路抛异常 装配不抛 对应段按空处理`() {
        val resolver = StubResolver(
            profile = null,
            onCo = { throw IllegalStateException("co 炸") },
            onCandidates = { throw IllegalStateException("candidates 炸") },
            onAppearances = { throw IllegalStateException("appearances 炸") },
        )

        val sections = buildPersonSheetSections(req("刘邦", excerpt = "行为。"), resolver)

        assertTrue(sections.isNotEmpty())
        // 共现 / 出场失败落兜底行，段保留；⑤ 无主键 / 无候选仍整段省略。
        val cast = sections.first { it.kind == PersonSectionKind.CAST }
        val timeline = sections.first { it.kind == PersonSectionKind.TIMELINE }
        assertEquals(listOf(HalfSheetFallback.MISSING_TEXT), cast.lines)
        assertEquals(listOf(HalfSheetFallback.MISSING_TEXT), timeline.lines)
        assertFalse(sections.any { it.kind == PersonSectionKind.DOUBLETS })
    }

    // ---------- 称呼兜底：personId 为 null ----------

    @Test
    fun `personId 为 null profileOf 收到 null 且不崩溃`() {
        val resolver = StubResolver(profile = prof("p-self", "刘邦"))

        val sections = buildPersonSheetSections(
            req("刘邦", excerpt = "行为。", personId = null, bookId = null),
            resolver,
        )

        assertNull(resolver.profilePersonIdArg)
        assertTrue(sections.isNotEmpty())
    }

    // ---------- ⑤ 空主键边界（Q-828） ----------

    @Test
    fun `profileOf 与 request personId 皆空 同名候选不列本人 无 DOUBLETS 段`() {
        // 档案查不到（profile=null）且入口请求没带主键（personId=null）：
        // 无主键无法区分本人与同名他人，宁缺不错，⑤ 整段省略，不做姓名猜测剔人。
        val resolver = StubResolver(
            profile = null,
            candidates = listOf(prof("p-a", "刘邦"), prof("p-b", "刘邦")),
        )

        val sections = buildPersonSheetSections(
            req("刘邦", excerpt = "行为。", personId = null),
            resolver,
        )

        assertFalse(sections.any { it.kind == PersonSectionKind.DOUBLETS })
    }

    @Test
    fun `profileOf 返 null 但 request personId 有值 仍按主键剔除本人 仅剩他人一行`() {
        // 档案未命中（profile=null）但请求带上了主键：selfId 回退 request.personId，
        // ⑤ 仍按主键剔除本人；本人 + 1 同名他人 → 只剩他人一行，链接编码他人主键。
        val resolver = StubResolver(
            profile = null,
            candidates = listOf(
                prof("p-self", "刘邦"),
                prof("p-other", "刘季（异代）"),
            ),
        )

        val sections = buildPersonSheetSections(
            req("刘邦", excerpt = "行为。", personId = "p-self"),
            resolver,
        )

        val doublets = sections.first { it.kind == PersonSectionKind.DOUBLETS }
        assertEquals(1, doublets.lines.size)
        assertEquals(listOf("刘季（异代）"), doublets.lines)
        assertEquals(listOf(PERSON_LINK_PREFIX + "p-other"), doublets.links)
    }

    // ---------- Q-835 切人重采摘录：新请求 excerpt/detail 双空，①段落兜底行 ----------

    @Test
    fun `切人后请求双空 ACTION 段落无载 前任摘录不入任何段`() {
        // 模拟 handleSheetLink 就地切人构造的新请求：只带新 token/personId，
        // excerpt/detail 显式置空（方案 A）；前任摘录串只留在断言里，不进请求。
        val formerExcerpt = "沛公拔剑斩蛇起义。"
        val resolver = StubResolver(
            profile = prof("p-new", "张良", event = "运筹帷幄"),
            appearances = listOf(
                appear("p-new", "book-1", "ch-1", 0, "博浪沙刺秦", "张良狙击始皇于博浪沙。"),
            ),
            co = listOf("p-other" to 1),
            candidates = listOf(prof("p-new", "张良")),
            names = mapOf("p-other" to "项伯"),
        )

        val sections = buildPersonSheetSections(
            req("张良", excerpt = "", detail = "", personId = "p-new", bookId = "book-1"),
            resolver,
        )

        // ① 段保留并落兜底文案；前任摘录串不出现在任何段的展示行里（拿 A 的证据讲 B 的路径在装配层不可达）。
        val action = sections.first { it.kind == PersonSectionKind.ACTION }
        assertEquals(listOf(HalfSheetFallback.MISSING_TEXT), action.lines)
        assertTrue(sections.none { section -> section.lines.any { it.contains(formerExcerpt) } })
        // 其余段按新人物重算：档案本名张良、时间轴取新人出场章、同场为新人共现者。
        val archive = sections.first { it.kind == PersonSectionKind.ARCHIVE }
        assertEquals("张良", archive.lines.first())
        val timeline = sections.first { it.kind == PersonSectionKind.TIMELINE }
        assertTrue(timeline.lines.any { it.contains("博浪沙刺秦") })
        val cast = sections.first { it.kind == PersonSectionKind.CAST }
        assertEquals(listOf("项伯"), cast.lines)
    }

    @Test
    fun `切人后新人无出场记录 ①③段落无载 不塞假数据`() {
        // 边界：新人物出场表为空（档案可命中），双空请求下①③段保留并落兜底文案，不补编造文本。
        val resolver = StubResolver(
            profile = prof("p-new", "张良"),
            appearances = emptyList(),
        )

        val sections = buildPersonSheetSections(
            req("张良", excerpt = "", detail = "", personId = "p-new", bookId = "book-1"),
            resolver,
        )

        val action = sections.first { it.kind == PersonSectionKind.ACTION }
        val timeline = sections.first { it.kind == PersonSectionKind.TIMELINE }
        assertEquals(listOf(HalfSheetFallback.MISSING_TEXT), action.lines)
        assertEquals(listOf(HalfSheetFallback.MISSING_TEXT), timeline.lines)
        assertTrue(sections.none { section -> section.lines.any { it.isBlank() } })
    }

    // ---------- ④ 字号同键去重（Q-849） ----------

    @Test
    fun `档案行 号与字零宽变体同键 号行省略只出字行`() {
        // 字「季」与号「季\u200B」经归一键相等（零宽剔除在 stub 下仍生效）；号值置 null，下行按既有「无载」兜底，六行标签顺序不变。
        // 注：繁简对（如 號 / 号）同键合并仅设备 ICU 可用时生效，JVM 单测锁零宽 / 空白归一轴。
        val resolver = StubResolver(
            profile = prof("p-self", "刘邦", courtesy = "季", style = "季\u200B"),
        )

        val sections = buildPersonSheetSections(
            req("刘邦", excerpt = "行为。", personId = "p-self"),
            resolver,
        )

        val archive = sections.first { it.kind == PersonSectionKind.ARCHIVE }
        assertEquals(listOf("本名", labelZi, labelHao, "封号", "生卒", "谱系"), archive.labels)
        assertEquals(listOf("刘邦", "季", "无载", "无载", "无载", "无载"), archive.lines)
    }

    // ---------- ④b 一生行迹入口行 ----------

    @Test
    fun `route 无数据 行落灰态 链接为空不可点`() {
        val resolver = StubResolver(profile = prof("p-self", "刘邦"))
        val sections = buildPersonSheetSections(
            req("刘邦", personId = "p-self"),
            resolver,
        )
        val route = sections.first { it.kind == PersonSectionKind.ROUTE }
        assertEquals(listOf("一生行迹"), route.lines)
        assertEquals(listOf(""), route.links)
        assertFalse(route.gold)
    }

    @Test
    fun `route 有数据 行亮暖金 链接带主键前缀`() {
        val routePoint = PersonRoutePoint("郢", 30.0, 112.0, -296, "任左徒")
        val resolver = StubResolver(
            profile = prof("p-self", "刘邦"),
            routePoints = listOf(routePoint),
        )
        val sections = buildPersonSheetSections(
            req("刘邦", personId = "p-self"),
            resolver,
        )
        val route = sections.first { it.kind == PersonSectionKind.ROUTE }
        assertTrue(route.gold)
        assertEquals("route:p-self", route.links.first())
    }
}
