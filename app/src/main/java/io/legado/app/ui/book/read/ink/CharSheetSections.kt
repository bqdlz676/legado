package io.legado.app.ui.book.read.ink

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.ChineseDict as LegacyDict
import io.legado.app.help.dict.CharEntry
import io.legado.app.help.dict.ChineseDict as SeedDict
import io.legado.app.ui.book.read.page.ReaderDetailRequest
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.typo.typeface.TypographyTokens
import io.legado.app.ui.components.HalfSheetFallback

/**
 * 字词 Sheet 四段固定顺序（切片-11 §5.3，顺序铁律不可调换）。
 *
 * ① [PRONUNCIATION] 拼音 + 部首 + 笔画 + 全义项 —云灰 1px 线—
 * ② [SHUOWEN] 说文释文 + 反切 —云灰 1px 线—
 * ③ [QUOTATIONS] 古籍用例（≤ [USAGE_LIMIT] 条）—云灰 1px 线—
 * ④ [WORDS] 以该字开头的常见词（≤ [WORD_LIMIT] 个）。
 *
 * 兜底口径：任一路取值失败 / 无载都落对应兜底文案，不留空白态、不编释义 / 说文 / 用例 / 词表。
 * 数据源分工：字目 / 义项 / 用例走内存种子层 [SeedDict]；反切与前缀词桶走资产旧字典 [LegacyDict]
 * （种子层 D1 未灌反切列，前缀词桶只在旧字典资产 ci_prefix.txt）。
 */
internal enum class CharSectionKind {
    PRONUNCIATION,
    SHUOWEN,
    QUOTATIONS,
    WORDS,
    /** ⑤ 字源演变入口（切片-04 §6）：点击进全屏 Canvas 竖排五字形；挂在既有四段之后。 */
    ETYMOLOGY,
}

/**
 * 字词 Sheet 一个分区的纯数据模型（非 Composable，可进 JVM 单测）。
 *
 * @param lines 分区展示行；空列表由装配层换成兜底文案，渲染层不判空。
 */
internal data class CharSheetSection(
    val kind: CharSectionKind,
    val title: String,
    val lines: List<String>,
)

/**
 * 字词 Sheet 数据出口（纯 JVM 可测）：装配纯函数只经此接口取字目 / 说文 / 反切 / 用例 / 词表，
 * 不直连字典单例；测试可注入桩实现覆盖空表、坏数据、断网查不到等边界。
 */
internal interface CharSheetResolver {

    /** 按字头查单字条目；字库未收返回 null，不猜义。 */
    fun entryOf(token: String): CharEntry?

    /** 《说文解字》大徐本释文；无载返回 null。 */
    fun shuowenOf(token: String): String?

    /** 说文反切上下字；旧字典资产未收返回 null，不造反切。 */
    fun fanqieOf(token: String): String?

    /** 古籍用例（《出处》例句）；无载返回空列表。 */
    fun usageOf(token: String): List<String>

    /** 以 prefix 首字起首的常见词；无命中返回空列表。 */
    fun prefixWords(prefix: String, limit: Int): List<String>
}

/**
 * 生产默认出口：种子层与资产旧字典薄委托，不改字表 / 词表种子与旧字典门面。
 *
 * 为什么持 Context：旧字典资产（反切、前缀词桶）经 assets 读取，方法签名带 Context；
 * [context] 取 applicationContext，避免持有 Activity 造成泄漏。
 */
internal class DefaultCharSheetResolver(context: Context) : CharSheetResolver {

    private val appContext = context.applicationContext

    override fun entryOf(token: String): CharEntry? =
        runCatching { SeedDict.getChar(token) }.getOrNull()

    override fun shuowenOf(token: String): String? =
        runCatching { SeedDict.getShuowen(token) }.getOrNull()

    override fun fanqieOf(token: String): String? =
        runCatching { LegacyDict.getShuowen(appContext, token)?.fanqie }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }

    override fun usageOf(token: String): List<String> =
        runCatching { SeedDict.getUsage(token) }.getOrElse { emptyList() }

    override fun prefixWords(prefix: String, limit: Int): List<String> =
        runCatching {
            prefix.firstOrNull()?.let { LegacyDict.wordsStartingWith(appContext, it, limit) }
                ?: emptyList()
        }.getOrElse { emptyList() }
}

/** 古籍用例上限：规格 §5.3 ③ 明定 ≤3 条。 */
private const val USAGE_LIMIT = 3

/** 常见词上限：规格 §5.3 ④ 明定最多 14 个。 */
private const val WORD_LIMIT = 14

/**
 * 装配字词 Sheet 四段（非 Composable 纯函数，可补 JVM 单测）。
 *
 * 容错口径：字目 / 说文 / 反切 / 用例 / 词表每一路取值都包 [runCatching]（在 resolver 出口内），
 * 失败按空段处理，不把异常抛进渲染层；缺字段按规格落兜底文案，不塞假数据。
 *
 * @param request 点字详情请求；[request.token] 为字头 / 词形，[request.detail] 为气泡阶段
 *        已采集的散行释义，字库未收时归入①段，不丢既有采集文本。
 * @param resolver 数据出口；生产传 [DefaultCharSheetResolver]，测试传桩实现。
 */
internal fun buildCharSheetSections(
    request: ReaderDetailRequest,
    resolver: CharSheetResolver,
): List<CharSheetSection> {
    val token = request.token.trim()
    val entry = resolver.entryOf(token)

    return listOf(
        pronunciationSection(entry, request),
        shuowenSection(resolver, token),
        usageSection(resolver, token),
        wordsSection(resolver, token),
    )
}

/** ① 拼音 + 部首 + 笔画 + 全义项；字库未收回退 detail 散行；仍空落兜底文案。 */
private fun pronunciationSection(
    entry: CharEntry?,
    request: ReaderDetailRequest,
): CharSheetSection {
    val meta = buildList {
        entry?.pinyin?.takeIf { it.isNotBlank() }?.let { add("拼音 $it") }
        entry?.radical?.takeIf { it.isNotBlank() }?.let { add("部首 $it") }
        entry?.strokes?.let { add("${it}画") }
    }
    val senses = entry?.senses.orEmpty()
    val detailFallback = request.detail.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toList()

    val lines = buildList {
        if (meta.isNotEmpty()) add(meta.joinToString(" · "))
        addAll(senses)
        // 字库未收 / 义项空缺时，气泡既有采集散行归入本节，不丢原文；多字词（典故 / 词）走此路。
        if (senses.isEmpty()) addAll(detailFallback)
    }
    return CharSheetSection(
        kind = CharSectionKind.PRONUNCIATION,
        title = "拼音 · 部首 · 笔画 · 义项",
        lines = lines.ifEmpty { listOf(HalfSheetFallback.MISSING_TEXT) },
    )
}

/** ② 说文释文 + 反切：说文取种子层大徐本；反切取资产旧字典，双无载落兜底行，不造反切。 */
private fun shuowenSection(resolver: CharSheetResolver, token: String): CharSheetSection {
    val shuowen = resolver.shuowenOf(token)?.takeIf { it.isNotBlank() }
    val fanqie = resolver.fanqieOf(token)?.takeIf { it.isNotBlank() }
    val lines = buildList {
        shuowen?.let { add("说文：$it") }
        fanqie?.let { add("反切：$it") }
    }
    return CharSheetSection(
        kind = CharSectionKind.SHUOWEN,
        title = "说文释文 · 反切",
        lines = lines.ifEmpty { listOf(HalfSheetFallback.MISSING_TEXT) },
    )
}

/** ③ 古籍用例：硬截断到 [USAGE_LIMIT] 条；为空出引导文案，不塞假用例。 */
private fun usageSection(resolver: CharSheetResolver, token: String): CharSheetSection {
    val usage = resolver.usageOf(token).take(USAGE_LIMIT)
    return CharSheetSection(
        kind = CharSectionKind.QUOTATIONS,
        title = "古籍用例",
        lines = usage.ifEmpty { listOf(HalfSheetFallback.QUOTATION_EMPTY_GUIDE) },
    )
}

/** ④ 以该字开头的常见词：硬截断到 [WORD_LIMIT] 个；为空出引导文案，不造词。 */
private fun wordsSection(resolver: CharSheetResolver, token: String): CharSheetSection {
    val words = resolver.prefixWords(token, WORD_LIMIT)
    return CharSheetSection(
        kind = CharSectionKind.WORDS,
        title = "常见词",
        lines = words.ifEmpty { listOf(HalfSheetFallback.WORDS_EMPTY_GUIDE) },
    )
}

/**
 * ⑤ 字源演变入口（切片-04 §6）：有字形数据出可点入口行；无载落 [ETYMOLOGY_EMPTY_TEXT]
 * 兜底文案，不编字形。入口点击由渲染层回调宿主打开全屏 Canvas 页。
 */
internal fun etymologySection(source: EtymologySource, token: String): CharSheetSection {
    val glyphs = assembleEtymology(source, token)
    val lines = if (glyphs.isEmpty()) listOf(ETYMOLOGY_EMPTY_TEXT) else listOf("字源演变 ›")
    return CharSheetSection(
        kind = CharSectionKind.ETYMOLOGY,
        title = "字源",
        lines = lines,
    )
}

// ── 渲染层（Composable 只做渲染，装配口径全在上面的纯函数）─────────────────────────

/**
 * 按 [CharSectionKind] 固定顺序渲染四段：段间云灰 1px 分隔线，色基取
 * [ComponentTokens.colorDivider] 令牌，不内联 hex；兜底行走 tertiary 弱化色。
 */
@Composable
internal fun CharSheetSectionList(
    sections: List<CharSheetSection>,
    modifier: Modifier = Modifier,
    onEtymologyEntry: () -> Unit = {},
) {
    Column(modifier) {
        sections.forEachIndexed { index, section ->
            if (index > 0) CharSheetDivider()
            Column(Modifier.padding(vertical = 10.dp)) {
                BasicText(
                    text = section.title,
                    style = TextStyle(
                        color = ComponentTokens.stoneBlue,
                        fontSize = 14.sp,
                        fontFamily = TypographyTokens.resolveFamily(TypographyTokens.TITLE),
                    ),
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                section.lines.forEach { line ->
                    val fallbackLine = line == HalfSheetFallback.MISSING_TEXT ||
                        line == HalfSheetFallback.QUOTATION_EMPTY_GUIDE ||
                        line == HalfSheetFallback.WORDS_EMPTY_GUIDE ||
                        line == ETYMOLOGY_EMPTY_TEXT
                    // ⑤ 字源入口行可点：点击回调宿主打开全屏 Canvas；兜底行不可点、弱化色。
                    val entryClickable = section.kind == CharSectionKind.ETYMOLOGY && !fallbackLine
                    BasicText(
                        text = line,
                        style = TextStyle(
                            color = if (fallbackLine) ComponentTokens.textTertiary
                            else ComponentTokens.textPrimary,
                            fontSize = 16.sp,
                            fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                            lineHeight = 26.sp,
                        ),
                        modifier = Modifier
                            .padding(vertical = 2.dp)
                            .clickable(enabled = entryClickable, onClick = onEtymologyEntry),
                    )
                }
            }
        }
    }
}

/** 段间云灰 1px 分隔线；宽 / 色均走组件令牌，不写内联色值。 */
@Composable
private fun CharSheetDivider() {
    Canvas(Modifier.fillMaxWidth().height(1.dp)) {
        drawLine(
            color = ComponentTokens.colorDivider,
            start = Offset(0f, 0.5f),
            end = Offset(size.width, 0.5f),
            strokeWidth = 1.dp.toPx(),
        )
    }
}
