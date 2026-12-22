package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.person.AppearanceRecord
import io.legado.app.help.person.DefaultPersonRouteProvider
import io.legado.app.help.person.NameVariantKey
import io.legado.app.help.person.PersonDirectory
import io.legado.app.help.person.PersonProfile
import io.legado.app.help.person.PersonRoutePoint
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.page.ReaderDetailRequest
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.typo.typeface.TypographyTokens
import io.legado.app.ui.components.HalfSheetFallback
import io.legado.app.ui.components.contract.ComponentSystemParams
import io.legado.app.ui.components.rememberInkGesture

/**
 * 人物 Sheet 固定顺序（切片-11 §5.2，顺序铁律不可调换）。
 *
 * ① [ACTION] 本段行为（一句加粗）；② [CAST] 本段同场人物；③ [TIMELINE] 本书时间轴；
 * ④ [ARCHIVE] 档案；④b [ROUTE] 一生行迹入口行；⑤ [DOUBLETS] 同名的其他 N 人。
 * ①~④ 无数据时该段保留标题并落 [HalfSheetFallback.MISSING_TEXT] 兜底行，不整段消失；
 * ④b 无数据落灰态不可点；⑤ 无候选 / 无主键时整段省略（Q-828 自指防护，冻结模型
 * HalfSheetMapper 同口径）。
 */
internal enum class PersonSectionKind {
    ACTION,
    CAST,
    TIMELINE,
    ARCHIVE,
    ROUTE,
    DOUBLETS,
}

/**
 * 人物 Sheet 一个分区的纯数据模型（非 Composable，可进 JVM 单测）。
 *
 * @param labels 档案段左标签列；与 [lines] 逐行对齐，其余段为空。
 * @param links 与 [lines] 逐行对齐的跳转 query；空串表示该行不可点。
 * @param boldFirst 首行是否加粗（① 本段行为一句加粗）。
 * @param gold 行是否亮暖金（④b 一生行迹有数据态）；false 按普通 / 灰态口径着色。
 */
internal data class PersonSheetSection(
    val kind: PersonSectionKind,
    val title: String,
    val lines: List<String>,
    val labels: List<String> = emptyList(),
    val links: List<String> = emptyList(),
    val boldFirst: Boolean = false,
    val gold: Boolean = false,
)

/**
 * 人物 Sheet 数据出口（纯 JVM 可测）：装配纯函数只经此接口取档案 / 出场 / 共现 / 候选，
 * 不直连单例；测试可注入桩实现覆盖空表、坏数据、断网查不到等边界。
 */
internal interface PersonSheetResolver {

    /** 按称呼 + 主键查档案；查无返回 null，不凭姓名猜身份。 */
    fun profileOf(name: String, personId: String?): PersonProfile?

    /** 该人在整本出场表中的记录（装配层再按当前书过滤）；无出场返回空列表。 */
    fun appearancesOf(name: String): List<AppearanceRecord>

    /** 同章同现人物：personId → (对方主键, 共现章数)，按共现章数降序。 */
    fun coAppeared(personId: String, limit: Int): List<Pair<String, Int>>

    /** 同名分组候选（含默认命中项）；无候选返回空列表。 */
    fun candidatesOf(name: String): List<PersonProfile>

    /** 主键 → 展示名；档案查不到不猜，兜底「人物#」+ 主键尾 6 位（Q-795 N2 同口径）。 */
    fun displayNameOf(personId: String): String

    /** 当前阅读书标识；不可定位返回 null，时间轴退化为跨书保留。 */
    fun currentBookId(): String?

    /** 一生行迹点位；库未灌 / 查无返回空列表，装配层据此定亮金 / 灰态。 */
    fun routePointsOf(name: String, personId: String?): List<PersonRoutePoint>
}

/** 生产默认出口：薄委托既有 [PersonDirectory] / [PersonProfile] 门面，不改出场表与档案层。 */
internal object DefaultPersonSheetResolver : PersonSheetResolver {

    override fun profileOf(name: String, personId: String?): PersonProfile? =
        PersonProfile.profileOf(name, personId)

    override fun appearancesOf(name: String): List<AppearanceRecord> =
        PersonDirectory.appearancesOf(name)

    override fun coAppeared(personId: String, limit: Int): List<Pair<String, Int>> =
        PersonDirectory.coAppearedPersonIds(personId, limit)

    override fun candidatesOf(name: String): List<PersonProfile> =
        PersonProfile.candidatesOf(name)

    override fun displayNameOf(personId: String): String {
        val resolved = PersonProfile.profileOf("", personId)?.name
        return resolved?.takeIf { it.isNotBlank() } ?: "人物#${personId.takeLast(6)}"
    }

    override fun currentBookId(): String? = ReadBook.book?.bookUrl

    override fun routePointsOf(name: String, personId: String?): List<PersonRoutePoint> =
        DefaultPersonRouteProvider.routeOf(personId, name)
}

/** ② 同场人物上限：规格取前 8 人。 */
private const val CAST_LIMIT = 8

/** 出场行摘要截断长度，与出场表既有 trimLine 口径一致（45 字 + 省略号）。 */
private const val LINE_TRIM = 45

/**
 * 人物跳转链接载荷前缀：装配层把主键编码进 `links`，覆盖层凭此前缀在本地「保持开窗切人」，
 * 不外抛宿主。装配层（本文件）与覆盖层（[ReaderSheetOverlay]）两层共用此常量，禁止各写一遍字面量。
 */
internal const val PERSON_LINK_PREFIX = "person:"

/**
 * 一生行迹入口链接载荷前缀：装配层把主键（回退称呼）编码进 `links`，覆盖层凭此前缀
 * 拉起全屏地图页。与 [PERSON_LINK_PREFIX] 同口径：装配层 / 覆盖层共用此常量，不各写字面量。
 */
internal const val ROUTE_LINK_PREFIX = "route:"

/** 行链接编码：主键非空 → `route:<主键>`；否则带称呼回退，空串表示该行不可点。 */
private fun routeLinkOrEmpty(personId: String?, name: String): String {
    val pid = personId?.takeIf { it.isNotBlank() }
    return when {
        pid != null -> ROUTE_LINK_PREFIX + pid
        name.isNotBlank() -> ROUTE_LINK_PREFIX + "name:" + name
        else -> ""
    }
}

/** 行链接编码：主键非空 → `person:<主键>`；空主键给空串（沿用「空串表示该行不可点」既有契约）。 */
private fun personLinkOrEmpty(personId: String): String =
    personId.takeIf { it.isNotBlank() }?.let { PERSON_LINK_PREFIX + it }.orEmpty()

/**
 * 装配人物 Sheet 五段（非 Composable 纯函数，可补 JVM 单测）。
 *
 * 容错口径（任务约束 4）：档案 / 出场 / 共现 / 候选每一路取值都包 [runCatching]，
 * 失败按空数据处理，不把异常抛进渲染层；①~④ 缺字段落兜底文案，不塞假数据。
 *
 * @param request 点字详情请求；[request.personId] / [request.bookId] 可为 null 回退称呼与当前书。
 * @param resolver 数据出口；生产传 [DefaultPersonSheetResolver]，测试传桩实现。
 */
internal fun buildPersonSheetSections(
    request: ReaderDetailRequest,
    resolver: PersonSheetResolver,
): List<PersonSheetSection> {
    val name = request.token.trim()
    val profile = runCatching { resolver.profileOf(name, request.personId) }.getOrNull()
    val selfId = profile?.personId ?: request.personId

    val sections = mutableListOf<PersonSheetSection>()

    // ① 本段行为：excerpt 首句 → detail 首行；再无则落「无载」兜底行，段不消失。
    sections += actionSection(request)

    // ② 本段同场人物：共现前 8 人，纯文本每人一行，点击回传名字交宿主切换；空共现落兜底行。
    sections += castSection(resolver, selfId, name)

    // ③ 本书时间轴：首次出场 → 关键事迹 → 末次出场；按 order 升序，事迹置于首末之间；空出场落兜底行。
    sections += timelineSection(request, resolver, profile, name)

    // ④ 档案：六行左标签右值；值缺失显「无载」，整段无任何字段落兜底行。
    sections += archiveSection(request, profile)

    // ④b 一生行迹入口：有数据亮暖金可点全屏地图；无数据灰态不可点，行不省略。
    sections += routeSection(resolver, selfId, name)

    // ⑤ 同名的其他 N 人：无候选 / 无主键时整段省略（Q-828 自指防护）。
    doubletSection(resolver, name, selfId).let { if (it.lines.isNotEmpty()) sections += it }

    return sections
}

/** ① 本段行为段：首句加粗；无摘录 / 无小传时落「无载」兜底行，段不整段消失。 */
private fun actionSection(request: ReaderDetailRequest): PersonSheetSection {
    val line = actionLine(request)
    return PersonSheetSection(
        kind = PersonSectionKind.ACTION,
        title = "本段行为",
        lines = listOf(line ?: HalfSheetFallback.MISSING_TEXT),
        boldFirst = true,
    )
}

/** ① 取首句：excerpt 优先；为空回退 detail 首行；按句读标点截首句，无句读取整行。 */
private fun actionLine(request: ReaderDetailRequest): String? {
    val raw = request.excerpt.takeIf { it.isNotBlank() }
        ?: request.detail.lineSequence().firstOrNull { it.isNotBlank() }
        ?: return null
    val line = raw.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return null
    val end = line.indexOfFirst { it in "。！？!?；;" }
    val sentence = if (end >= 0) line.substring(0, end + 1) else line
    return sentence.trim().ifEmpty { null }
}

/**
 * ② 同场人物段；查询失败 / 零共现落兜底行，段保留不消失。
 *
 * 空主键口径（Q-828 复核）：[selfId] 为空时回退称呼 [name] 作查询键，不做候选剔除；
 * 己方排除由出场表 `AppearanceTable.aggregateCoAppeared` 在成员层按解析出的己方 id
 * 完成（`if (otherId == id) continue`），装配层不存在「拿主键剔候选」这一步，
 * 故空主键不会像 ⑤ 那样把本人漏进「他人」列表；称呼消歧失败时表侧己方章集合为空、退空表。
 */
private fun castSection(
    resolver: PersonSheetResolver,
    selfId: String?,
    name: String,
): PersonSheetSection {
    val key = selfId?.takeIf { it.isNotBlank() } ?: name
    val co = runCatching { resolver.coAppeared(key, CAST_LIMIT) }
        .getOrElse { emptyList() }
    val lines = co.map { (pid, _) ->
        runCatching { resolver.displayNameOf(pid) }
            .getOrElse { "人物#${pid.takeLast(6)}" }
    }
    // 链接只编码主键，与 [lines] 逐行对齐；展示文案不在链接载荷里。
    val links = co.map { (pid, _) -> personLinkOrEmpty(pid) }
    if (lines.isEmpty()) {
        // 无共现人物：段保留，落兜底行，不留空白态。
        return PersonSheetSection(
            kind = PersonSectionKind.CAST,
            title = "本段同场人物",
            lines = listOf(HalfSheetFallback.MISSING_TEXT),
        )
    }
    return PersonSheetSection(
        kind = PersonSectionKind.CAST,
        title = "本段同场人物",
        lines = lines,
        links = links,
    )
}

/** ③ 时间轴段；当前书不可定位时跨书保留；单条出场不重复首末。 */
private fun timelineSection(
    request: ReaderDetailRequest,
    resolver: PersonSheetResolver,
    profile: PersonProfile?,
    name: String,
): PersonSheetSection {
    val records = runCatching { resolver.appearancesOf(name) }.getOrElse { emptyList() }
    val bookId = request.bookId?.takeIf { it.isNotBlank() }
        ?: runCatching { resolver.currentBookId() }.getOrNull().orEmpty()
    val inBook = records.filter { bookId.isEmpty() || it.bookId == bookId }
    val sorted = inBook.sortedBy { it.order }
    if (sorted.isEmpty()) {
        // 无出场记录：段保留，落兜底行，不塞假事迹。
        return PersonSheetSection(
            PersonSectionKind.TIMELINE,
            "本书时间轴",
            listOf(HalfSheetFallback.MISSING_TEXT),
        )
    }

    val lines = mutableListOf<String>()
    val first = sorted.first()
    lines += "首次　${appearLabel(first)}"

    val event = profile?.notableEvent?.takeIf { it.isNotBlank() }
    if (!event.isNullOrBlank()) lines += "关键　$event"

    val last = sorted.last()
    val sameAsFirst = last.personId == first.personId &&
        last.chapterId == first.chapterId &&
        last.order == first.order
    if (!sameAsFirst) lines += "末次　${appearLabel(last)}"

    return PersonSheetSection(PersonSectionKind.TIMELINE, "本书时间轴", lines)
}

/** 出场记录展示行：章节标题 + 截断摘录；空标题按序号兜底（与出场表归一口径一致）。 */
private fun appearLabel(record: AppearanceRecord): String {
    val title = record.chapterTitle.takeIf { it.isNotBlank() }
        ?: "第${(record.order + 1).coerceAtLeast(1)}章"
    val line = record.line.replace('\n', ' ')
    val trimmed = if (line.length <= LINE_TRIM) line else line.take(LINE_TRIM - 1) + "…"
    return if (trimmed.isBlank()) title else "$title　$trimmed"
}

/** ④ 档案段：本名 / 字 / 号 / 封号 / 生卒 / 谱系六行；全空降兜底行，段不省略。 */
private fun archiveSection(
    request: ReaderDetailRequest,
    profile: PersonProfile?,
): PersonSheetSection {
    val fallbackName = request.token.trim()
    val courtesy = profile?.courtesyName?.takeIf { it.isNotBlank() }
    // 号与字同键（繁简 / 全半角 / 空白变体）时省略号行，避免同一称呼占两行；六行字段顺序不变。
    val style = profile?.styleName?.takeIf { it.isNotBlank() }
        ?.takeIf { NameVariantKey.key(it) != NameVariantKey.key(courtesy ?: "") }
    val rows = listOf(
        "本名" to (profile?.name?.takeIf { it.isNotBlank() } ?: fallbackName),
        "字" to courtesy,
        "号" to style,
        "封号" to NameVariantKey.joinVariants(profile?.titles ?: emptyList()),
        "生卒" to lifeSpanText(profile),
        "谱系" to profile?.lineage?.let { NameVariantKey.joinVariants(it) },
    )
    if (rows.all { it.second.isNullOrBlank() }) {
        // 档案六字段全空：段保留，落兜底行；标签列随空段收拢，不摆空标签。
        return PersonSheetSection(
            PersonSectionKind.ARCHIVE,
            "档案",
            listOf(HalfSheetFallback.MISSING_TEXT),
        )
    }
    val values = rows.map { (_, value) ->
        value?.takeIf { it.isNotBlank() } ?: HalfSheetFallback.MISSING_TEXT
    }
    return PersonSheetSection(
        kind = PersonSectionKind.ARCHIVE,
        title = "档案",
        lines = values,
        labels = rows.map { it.first },
    )
}

/** 生卒年格式化：负数为公元前；单边无载显「—」；双无载返回 null（该字段省略）。 */
private fun lifeSpanText(profile: PersonProfile?): String? {
    if (profile == null) return null
    val birth = fmtYear(profile.birthYear)
    val death = fmtYear(profile.deathYear)
    if (birth == null && death == null) return null
    return "${birth ?: HalfSheetFallback.MISSING_TEXT} · ${death ?: HalfSheetFallback.MISSING_TEXT}"
}

private fun fmtYear(year: Int?): String? = when {
    year == null -> null
    year < 0 -> "前${-year}"
    else -> "$year"
}

/**
 * ④b 一生行迹入口行（切片-04 §3 UI）：档案段之下单独一行。
 *
 * 有行迹点位 → 亮暖金、挂路由链接可点全屏地图；无数据 → 灰态、空链接不可点。
 * 取值失败按空数据兜底（[runCatching]），不把异常抛进渲染层，也不塞假行迹。
 */
private fun routeSection(
    resolver: PersonSheetResolver,
    selfId: String?,
    name: String,
): PersonSheetSection {
    val points = runCatching { resolver.routePointsOf(name, selfId) }
        .getOrElse { emptyList() }
    if (points.isNotEmpty()) {
        return PersonSheetSection(
            kind = PersonSectionKind.ROUTE,
            title = "",
            lines = listOf("一生行迹"),
            links = listOf(routeLinkOrEmpty(selfId, name)),
            gold = true,
        )
    }
    // 无行迹：行保留落灰态，链接为空串，渲染层不挂手势。
    return PersonSheetSection(
        kind = PersonSectionKind.ROUTE,
        title = "",
        lines = listOf("一生行迹"),
        links = listOf(""),
        gold = false,
    )
}

/**
 * ⑤ 同名候选段：剔除本人后为 0 则整段省略；标题计数 N 随候选数。
 *
 * 空主键边界（Q-828）：[selfId] 为 null 或空白（档案查不到、入口请求也没带主键）时，
 * 无稳定主键即无法区分本人与同名他人——宁缺不错，整段省略，不按姓名猜测剔人。
 * 同名同人不同人各持独立 personId，姓名不构成剔除依据；旧实现此时过滤恒真，
 * 本人会被算进「同名的其他 N 人」，点进去等于自指死循环。返回形态与
 * 「剔除本人后为 0 也空段」一致：title 空串、lines 空列表，装配层空段不入列。
 * 标题计数 N = 过滤后 `others.size`，只在非空路径渲染；空主键早退时标题不构造，
 * 不存在先错算 N 再省略的计数口径问题。
 */
private fun doubletSection(
    resolver: PersonSheetResolver,
    name: String,
    selfId: String?,
): PersonSheetSection {
    if (selfId.isNullOrBlank()) {
        // 无主键不猜身份：整段省略，不查候选、不列他人。
        return PersonSheetSection(PersonSectionKind.DOUBLETS, "", emptyList())
    }
    val candidates = runCatching { resolver.candidatesOf(name) }
        .getOrElse { emptyList() }
    val others = candidates.filter { it.personId != selfId }
    if (others.isEmpty()) {
        return PersonSheetSection(PersonSectionKind.DOUBLETS, "", emptyList())
    }
    val lines = others.map { other ->
        other.name.takeIf { it.isNotBlank() } ?: "人物#${other.personId.takeLast(6)}"
    }
    // 链接编码候选主键，与 [lines] 逐行对齐；空主键该行不可点（空串契约）。
    val links = others.map { other -> personLinkOrEmpty(other.personId) }
    return PersonSheetSection(
        kind = PersonSectionKind.DOUBLETS,
        title = "同名的其他 ${others.size} 人 ›",
        lines = lines,
        links = links,
    )
}

// ── 渲染层（Composable 只做渲染，装配口径全在上面的纯函数）─────────────────────────

/**
 * 按 [PersonSectionKind] 固定顺序渲染五段：段间云灰 1px 分隔线，色基取
 * [ComponentPalette.COLOR_DIVIDER]（经 [ComponentTokens.colorDivider] 令牌透出，不内联 hex）。
 * 带链接的行点击回传名字交宿主重查切换；档案段左标签右值对齐。
 */
@Composable
internal fun PersonSheetSectionList(
    sections: List<PersonSheetSection>,
    onLinkSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        sections.forEachIndexed { index, section ->
            if (index > 0) PersonSheetDivider()
            Column(Modifier.padding(vertical = 10.dp)) {
                if (section.title.isNotBlank()) {
                    BasicText(
                        text = section.title,
                        style = TextStyle(
                            color = ComponentTokens.stoneBlue,
                            fontSize = ComponentTokens.fontSize14,
                            fontFamily = TypographyTokens.resolveFamily(TypographyTokens.TITLE),
                        ),
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                section.lines.forEachIndexed { lineIndex, line ->
                    val label = section.labels.getOrNull(lineIndex)
                    val link = section.links.getOrNull(lineIndex).orEmpty()
                    val rowModifier = if (link.isNotEmpty()) {
                        // 可点行触达区外扩到无障碍下限 48dp（MIN_TOUCH_TARGET_DP），不按可视文字收窄。
                        Modifier.heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
                            .then(
                                rememberInkGesture(enabled = true) { onLinkSelected(link) }
                                    .gestureModifier,
                            )
                    } else {
                        Modifier
                    }
                    if (label != null) {
                        ArchiveRow(label = label, value = line, modifier = rowModifier)
                    } else {
                        val bold = section.boldFirst && lineIndex == 0
                        val fallbackLine = line == HalfSheetFallback.MISSING_TEXT
                        BasicText(
                            text = line,
                            style = TextStyle(
                                color = when {
                                    // ④b 一生行迹有数据：暖金可点；无数据灰态不可点。
                                    section.gold && link.isNotEmpty() -> ComponentTokens.brandGold
                                    section.kind == PersonSectionKind.ROUTE -> ComponentTokens.textTertiary
                                    link.isNotEmpty() -> ComponentTokens.colorLink
                                    fallbackLine -> ComponentTokens.textTertiary
                                    else -> ComponentTokens.textPrimary
                                },
                                fontSize = ComponentTokens.fontSize16,
                                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
                                lineHeight = ComponentTokens.lineHeight26,
                            ),
                            modifier = rowModifier.padding(vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 档案行：左标签列固定宽对齐，右值占满剩余行宽。 */
@Composable
private fun ArchiveRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = ComponentTokens.fontSize14,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                lineHeight = ComponentTokens.lineHeight26,
            ),
            modifier = Modifier.width(56.dp).padding(end = 12.dp),
        )
        BasicText(
            text = value,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = ComponentTokens.fontSize16,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                lineHeight = ComponentTokens.lineHeight26,
            ),
            modifier = Modifier.weight(1f),
        )
    }
}

/** 段间云灰 1px 分隔线；宽 / 色均走组件令牌，不写内联色值。 */
@Composable
private fun PersonSheetDivider() {
    Canvas(Modifier.fillMaxWidth().height(1.dp)) {
        drawLine(
            color = ComponentTokens.colorDivider,
            start = Offset(0f, 0.5f),
            end = Offset(size.width, 0.5f),
            strokeWidth = 1.dp.toPx(),
        )
    }
}
