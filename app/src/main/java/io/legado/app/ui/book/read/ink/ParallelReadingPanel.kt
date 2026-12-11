package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
// 为什么不用 min()/max()：Kotlin 2.x 已移除 Iterable.min()/max()，只留 minOrNull()/maxOrNull()。
// 保留 roundToInt 是因为差异高亮的 dp→px 换算要用。

/**
 * 对照阅读纯组件（Y-04）：左列底本、右列当前选中注本，逐字 LCS 对齐后把异文以暖金薄染标出。
 *
 * 边界口径：
 * - 本件是纯展示组件，不接阅读页 ViewModel / 路由 / 书签，接线由调度方统一处理；
 * - 不套 MaterialTheme，颜色只取 [InkTokens] 12 色语义 token，几何 / 文案 / 阈值收口在
 *   [ParallelReadingTokens]，组件内不写字面量；
 * - 空态兜底：无注本右列给绢帛提示块并保留左列；底本无正文给提示块；任一侧为空都不崩、不留空白。
 *
 * 布局口径：可用宽度 ≥ [ParallelReadingTokens.SPLIT_BREAKPOINT_DP] 左右并排，否则上下堆叠；
 * 断点判定抽成纯函数 [shouldSplitHorizontally] 供单测直打。
 *
 * 滚动口径：两列各自可滚，一列滚动时另一列按条目数比例跟随（按 LazyColumn 首条 index 同步，
 * 不做绝对像素对齐），避免两版长短差异造成逐像素错位跳变。
 */

/** 对照单条文本：@param id 版本稳定标识；@param editionName 展示用注本名（chip 与列头显示）；@param body 正文。 */
data class ParallelText(
    val id: String,
    val editionName: String,
    val body: String,
)

/**
 * 对照阅读域视觉 / 阈值 token（本域唯一允许集中出现数值与文案的地方）。
 *
 * 为什么数值收口：与 ShelfTokens / InkTokens 同一惯例——断点、高亮不透明度、标记高度、chip 圆角
 * 散落组件内后，调色与改版必然出现「同一规格两套值」；本对象是本域单一出处，组件只读不改。
 * 颜色不另造 hex，全部转发 [InkTokens] 12 色语义 token，避免双份色值漂移。
 */
object ParallelReadingTokens {

    /** 宽屏断点（dp）：可用宽度 ≥ 此值左右并排，否则上下堆叠。 */
    const val SPLIT_BREAKPOINT_DP: Int = 600

    /** 差异高亮底色不透明度：暖金 8% 薄染，只衬底不盖字形。 */
    const val HIGHLIGHT_ALPHA: Float = 0.08f

    /** 差异段起点短横线高度（dp）。 */
    const val MARKER_HEIGHT_DP: Float = 2f

    /** 差异段起点短横线宽度（dp）：短记号线，不拖满整行。 */
    const val MARKER_WIDTH_DP: Float = 16f

    /** 记号线与正文之间的间距（dp）。 */
    const val MARKER_GAP_DP: Float = 2f

    /** 注本 chip 圆角（dp）。 */
    const val CHIP_RADIUS_DP: Float = 14f

    /** 提示块 / 列卡片圆角（dp）。 */
    const val CARD_RADIUS_DP: Float = 16f

    /** 左右列间距（dp）。 */
    const val COLUMN_GAP_DP: Float = 12f

    /** 上下堆叠行距（dp）。 */
    const val ROW_GAP_DP: Float = 10f

    /** 面板内边距（dp）。 */
    const val PANEL_PADDING_DP: Float = 12f

    /** 正文字号（sp）。 */
    const val TEXT_SP: Float = 15f

    /** 正文行高（sp）。 */
    const val LINE_HEIGHT_SP: Float = 23f

    /** 列头 / 注本名字号（sp）。 */
    const val LABEL_SP: Float = 11f

    /** chip 水平内边距（dp）。 */
    const val CHIP_HORIZONTAL_PAD_DP: Float = 12f

    /** chip 垂直内边距（dp）。 */
    const val CHIP_VERTICAL_PAD_DP: Float = 6f

    /** 空态提示块最小高度（dp）：保证兜底块有可视面积，不塌成一条线。 */
    const val BLOCK_MIN_HEIGHT_DP: Float = 96f

    /**
     * 字符级 LCS 中段长度上限：两侧中段都不超过才走字符级 DP；超过则退回句级对齐。
     *
     * 为什么要限：朴素 LCS 回溯表是 O(n·m) 内存，5000 字段落进整表约百 MB 量级；
     * 字符级 DP 只对剪枝后的短中段开表，超长段落改按句对齐，公共句整体保留、句间差异整句落标，
     * 内存降到 O(n)，不随段长平方膨胀。
     */
    internal const val LCS_MIDDLE_CHAR_LIMIT: Int = 768

    // ── 空态 / 列头文案（集中收口，组件内不裸写中文）──

    /** 无注本时右列提示。 */
    const val EMPTY_VARIANT_LABEL: String = "暂无对照本"

    /** 底本正文为空时左列提示。 */
    const val EMPTY_BASE_LABEL: String = "底本无正文"

    /** 选中注本正文为空时右列提示。 */
    const val EMPTY_VARIANT_BODY_LABEL: String = "对照本无正文"

    /** 左列固定列头。 */
    const val BASE_LABEL: String = "底本"
}

/**
 * 宽 / 窄屏布局断点纯函数：可用宽度（dp）≥ 断点返回 true（左右并排），否则 false（上下堆叠）。
 * 负宽按 0 收敛，防御异常测量值；抽成纯函数是为单测直打边界值。
 */
fun shouldSplitHorizontally(widthDp: Int): Boolean =
    widthDp.coerceAtLeast(0) >= ParallelReadingTokens.SPLIT_BREAKPOINT_DP

/**
 * 注本选中初始下标纯函数：空列表返回 -1（右列走空态），非空默认选中第 0 个；
 * 后续由组件内部状态承接切换，本函数只定初始值。
 */
fun initialVariantIndex(variants: List<ParallelText>): Int =
    if (variants.isEmpty()) -1 else 0

/** 两侧配对的差异段：[left] 区间相对 [a]，[right] 区间相对 [b]；纯插入 / 删除侧为 [IntRange.EMPTY]。 */
internal data class DiffPair(
    val left: IntRange,
    val right: IntRange,
)

/**
 * 纯函数：返回 [a] 侧未与 [b] 对齐的字符闭区间列表（下标相对 [a] 自身）。
 * 右列对照请把参数对调调用 [diffRanges]，两侧区间各自相对自身字符串。
 *
 * 对齐口径：先剥公共前缀 / 公共后缀，中段按长度选字符级 LCS 或句级对齐（见
 * [ParallelReadingTokens.LCS_MIDDLE_CHAR_LIMIT] 的剪枝理由）；同输入结果确定，不依赖 IO。
 */
fun diffRanges(a: String, b: String): List<IntRange> =
    alignedDiffPairs(a, b).map { it.left }.filter { !it.isEmpty() }

/** 内部对齐入口：产出两侧配对的差异段，供组件双侧高亮；纯函数、无状态。 */
internal fun alignedDiffPairs(a: String, b: String): List<DiffPair> {
    if (a == b) return emptyList()
    val n = a.length
    val m = b.length

    // 一侧为空：非空侧整段落标，空侧留空区间，不除零、不抛异常。
    if (n == 0 || m == 0) {
        return buildList {
            if (n > 0) add(DiffPair(0..n - 1, IntRange.EMPTY))
            if (m > 0) add(DiffPair(IntRange.EMPTY, 0..m - 1))
        }
    }

    // 公共前缀剪枝：逐字吃掉开头一致的部分，这部分两侧必然无差异，不进中段对齐。
    var prefix = 0
    val prefixLimit = minOf(n, m)
    while (prefix < prefixLimit && a[prefix] == b[prefix]) prefix++

    // 公共后缀剪枝：从尾向头吃掉结尾一致的部分，且不越过已剥掉的前缀。
    var suffix = 0
    val suffixLimit = minOf(n - prefix, m - prefix)
    while (suffix < suffixLimit && a[n - 1 - suffix] == b[m - 1 - suffix]) suffix++

    val aMid = a.substring(prefix, n - suffix)
    val bMid = b.substring(prefix, m - suffix)

    return if (
        aMid.length <= ParallelReadingTokens.LCS_MIDDLE_CHAR_LIMIT &&
        bMid.length <= ParallelReadingTokens.LCS_MIDDLE_CHAR_LIMIT
    ) {
        alignMiddleCharLevel(aMid, bMid, prefix, prefix)
    } else {
        alignMiddleSentenceLevel(aMid, bMid, prefix, prefix)
    }
}

/** 中段字符级 LCS：DP 求最长公共子序列，回溯出保留 / 删 / 增，相邻非保留操作合并为一段。 */
private fun alignMiddleCharLevel(
    aMid: String,
    bMid: String,
    aOffset: Int,
    bOffset: Int,
): List<DiffPair> {
    val n = aMid.length
    val m = bMid.length
    val dp = Array(n + 1) { IntArray(m + 1) }
    for (i in 1..n) {
        for (j in 1..m) {
            dp[i][j] = if (aMid[i - 1] == bMid[j - 1]) {
                dp[i - 1][j - 1] + 1
            } else {
                maxOf(dp[i - 1][j], dp[i][j - 1])
            }
        }
    }

    val ops = mutableListOf<MidOp>()
    var i = n
    var j = m
    while (i > 0 || j > 0) {
        when {
            i > 0 && j > 0 && aMid[i - 1] == bMid[j - 1] -> {
                ops.add(MidOp.Keep(i - 1, j - 1)); i--; j--
            }
            i > 0 && (j == 0 || dp[i - 1][j] >= dp[i][j - 1]) -> {
                ops.add(MidOp.Delete(i - 1)); i--
            }
            else -> {
                ops.add(MidOp.Insert(j - 1)); j--
            }
        }
    }
    ops.reverse()

    val pairs = mutableListOf<DiffPair>()
    var pendingA = mutableListOf<Int>()
    var pendingB = mutableListOf<Int>()

    fun flush() {
        if (pendingA.isEmpty() && pendingB.isEmpty()) return
        val left = if (pendingA.isEmpty()) {
            IntRange.EMPTY
        } else {
            (pendingA.minOrNull()!! + aOffset)..(pendingA.maxOrNull()!! + aOffset)
        }
        val right = if (pendingB.isEmpty()) {
            IntRange.EMPTY
        } else {
            (pendingB.minOrNull()!! + bOffset)..(pendingB.maxOrNull()!! + bOffset)
        }
        pairs.add(DiffPair(left, right))
        pendingA = mutableListOf()
        pendingB = mutableListOf()
    }

    ops.forEach { op ->
        when (op) {
            is MidOp.Keep -> flush()
            is MidOp.Delete -> pendingA.add(op.aIndex)
            is MidOp.Insert -> pendingB.add(op.bIndex)
        }
    }
    flush()
    return pairs
}

/** 中段回溯操作中间态：保留 / 删（a 侧脱落）/ 增（b 侧多出）。 */
private sealed interface MidOp {
    data class Keep(val aIndex: Int, val bIndex: Int) : MidOp
    data class Delete(val aIndex: Int) : MidOp
    data class Insert(val bIndex: Int) : MidOp
}

/** 句级切片：文本与在中段内的起止下标（endExclusive）。 */
private data class SentenceSlice(val text: String, val start: Int, val endExclusive: Int)

/**
 * 句级兜底对齐：中段超长时不再开字符级整表，按句切分后双指针对序匹配；
 * 完全相同的句整体保留，配不上的句整句落差异标。换句级是用「整句保真」换内存，
 * 避免 O(n·m) 回溯表；句内一字之差的异文在本档降级为整句高亮，属规格允许的超长兜底。
 */
private fun alignMiddleSentenceLevel(
    aMid: String,
    bMid: String,
    aOffset: Int,
    bOffset: Int,
): List<DiffPair> {
    val aSlices = splitSlices(aMid)
    val bSlices = splitSlices(bMid)
    val pairs = mutableListOf<DiffPair>()
    var pendingA = mutableListOf<IntRange>()
    var pendingB = mutableListOf<IntRange>()

    fun flush() {
        if (pendingA.isEmpty() && pendingB.isEmpty()) return
        val left = pendingA.mergeRanges(aOffset)
        val right = pendingB.mergeRanges(bOffset)
        pairs.add(DiffPair(left, right))
        pendingA = mutableListOf()
        pendingB = mutableListOf()
    }

    var i = 0
    var j = 0
    while (i < aSlices.size && j < bSlices.size) {
        if (aSlices[i].text == bSlices[j].text) {
            flush()
            i++; j++
        } else {
            var hit = -1
            for (k in j until bSlices.size) {
                if (bSlices[k].text == aSlices[i].text) {
                    hit = k
                    break
                }
            }
            if (hit >= 0) {
                for (k in j until hit) pendingB.add(bSlices[k].localRange())
                j = hit
            } else {
                pendingA.add(aSlices[i].localRange())
                i++
            }
        }
    }
    for (k in i until aSlices.size) pendingA.add(aSlices[k].localRange())
    for (k in j until bSlices.size) pendingB.add(bSlices[k].localRange())
    flush()
    return pairs
}

/** 句切分：按句读标点 / 换行断句，保留标点在句尾，记录中段内起止偏移。 */
private fun splitSlices(s: String): List<SentenceSlice> {
    if (s.isEmpty()) return emptyList()
    val delimiters = charArrayOf('。', '！', '？', '；', '!', '?', ';', '\n')
    val slices = mutableListOf<SentenceSlice>()
    var start = 0
    for (idx in s.indices) {
        if (s[idx] in delimiters) {
            val end = idx + 1
            if (end > start) slices.add(SentenceSlice(s.substring(start, end), start, end))
            start = end
        }
    }
    if (start < s.length) {
        slices.add(SentenceSlice(s.substring(start), start, s.length))
    }
    return slices
}

private fun SentenceSlice.localRange(): IntRange = start..endExclusive - 1

/** 相邻区间合并后整体加偏移；空表返回 [IntRange.EMPTY]。 */
private fun List<IntRange>.mergeRanges(offset: Int): IntRange {
    if (isEmpty()) return IntRange.EMPTY
    val start = minOf { it.first } + offset
    val end = maxOf { it.last } + offset
    return start..end
}

/** 段落：文本与在整篇正文内的起始偏移，供差异区间按段落标。 */
private data class Paragraph(val text: String, val offset: Int)

/** 按换行切段落并记录偏移；正文无换行时整段一条。 */
private fun splitParagraphs(body: String): List<Paragraph> {
    val out = mutableListOf<Paragraph>()
    var offset = 0
    body.split("\n").forEach { para ->
        out.add(Paragraph(para, offset))
        offset += para.length + 1
    }
    return out
}

/**
 * 联动滚动比例换算纯函数：按来源条目数与目标条目数把首条 index 折算到目标列；
 * 目标列不足 2 条钉在 0，越界收敛到合法区间。不做像素对齐，只按条目比例跟随。
 */
internal fun proportionalIndex(current: Int, fromCount: Int, toCount: Int): Int {
    if (toCount <= 1) return 0
    val from = fromCount.coerceAtLeast(1)
    return (current.coerceAtLeast(0) * toCount / from).coerceIn(0, toCount - 1)
}

/** 对外入口：底本 + 可选注本列表；注本多于 1 个时顶部出 chip 切换右列。 */
@Composable
fun ParallelReadingPanel(
    base: ParallelText,
    variants: List<ParallelText>,
    modifier: Modifier = Modifier,
) {
    var selectedIndex by remember(variants.size) { mutableStateOf(initialVariantIndex(variants)) }
    val current = variants.getOrNull(selectedIndex)

    val baseState = rememberLazyListState()
    val variantState = rememberLazyListState()
    var syncGuard by remember { mutableStateOf(false) }

    val baseParagraphs = splitParagraphs(base.body)
    val variantParagraphs = current?.let { splitParagraphs(it.body) } ?: emptyList()
    val baseCount = maxOf(1, baseParagraphs.size)
    val variantCount = maxOf(1, variantParagraphs.size)

    // 联动滚动：左列滚动 → 右列按条目比例跟；guard 阻断回调回环，避免两列互相拉扯抖动。
    LaunchedEffect(baseState.firstVisibleItemIndex, baseState.firstVisibleItemScrollOffset) {
        if (syncGuard) return@LaunchedEffect
        val target = proportionalIndex(baseState.firstVisibleItemIndex, baseCount, variantCount)
        if (target != variantState.firstVisibleItemIndex) {
            syncGuard = true
            variantState.animateScrollToItem(target)
            syncGuard = false
        }
    }
    LaunchedEffect(variantState.firstVisibleItemIndex, variantState.firstVisibleItemScrollOffset) {
        if (syncGuard) return@LaunchedEffect
        val target = proportionalIndex(variantState.firstVisibleItemIndex, variantCount, baseCount)
        if (target != baseState.firstVisibleItemIndex) {
            syncGuard = true
            baseState.animateScrollToItem(target)
            syncGuard = false
        }
    }

    // 两侧差异区间：各自相对自身正文下标；注本为空时两侧都不落标。
    val baseRanges = if (current != null) diffRanges(base.body, current.body) else emptyList()
    val variantRanges = if (current != null) diffRanges(current.body, base.body) else emptyList()

    BoxWithConstraints(modifier = modifier) {
        val widthDp = maxWidth.value.roundToInt()
        val split = shouldSplitHorizontally(widthDp)

        Column(
            modifier = Modifier.padding(ParallelReadingTokens.PANEL_PADDING_DP.dp),
            verticalArrangement = Arrangement.spacedBy(ParallelReadingTokens.ROW_GAP_DP.dp),
        ) {
            if (variants.size > 1) {
                VariantChipRow(
                    variants = variants,
                    selectedIndex = selectedIndex,
                    onSelect = { selectedIndex = it },
                )
            }

            if (split) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ParallelReadingTokens.COLUMN_GAP_DP.dp),
                ) {
                    ReadingColumn(
                        label = ParallelReadingTokens.BASE_LABEL,
                        paragraphs = baseParagraphs,
                        ranges = baseRanges,
                        state = baseState,
                        emptyLabel = ParallelReadingTokens.EMPTY_BASE_LABEL,
                        modifier = Modifier.weight(1f),
                    )
                    ReadingColumn(
                        label = current?.editionName?.ifBlank { current.id } ?: ParallelReadingTokens.EMPTY_VARIANT_LABEL,
                        paragraphs = variantParagraphs,
                        ranges = variantRanges,
                        state = variantState,
                        emptyLabel = if (current == null) {
                            ParallelReadingTokens.EMPTY_VARIANT_LABEL
                        } else {
                            ParallelReadingTokens.EMPTY_VARIANT_BODY_LABEL
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                ReadingColumn(
                    label = ParallelReadingTokens.BASE_LABEL,
                    paragraphs = baseParagraphs,
                    ranges = baseRanges,
                    state = baseState,
                    emptyLabel = ParallelReadingTokens.EMPTY_BASE_LABEL,
                )
                ReadingColumn(
                    label = current?.editionName?.ifBlank { current.id } ?: ParallelReadingTokens.EMPTY_VARIANT_LABEL,
                    paragraphs = variantParagraphs,
                    ranges = variantRanges,
                    state = variantState,
                    emptyLabel = if (current == null) {
                        ParallelReadingTokens.EMPTY_VARIANT_LABEL
                    } else {
                        ParallelReadingTokens.EMPTY_VARIANT_BODY_LABEL
                    },
                )
            }
        }
    }
}

/** 注本切换 chip 行：多于 1 个注本才出；chip 显示 editionName，选中态暖金薄染。 */
@Composable
private fun VariantChipRow(
    variants: List<ParallelText>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(ParallelReadingTokens.COLUMN_GAP_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        variants.forEachIndexed { index, variant ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(ParallelReadingTokens.CHIP_RADIUS_DP.dp))
                    .clickable { onSelect(index) }
                    .then(
                        if (selected) {
                            Modifier.background(InkTokens.BRAND_GOLD.copy(alpha = ParallelReadingTokens.HIGHLIGHT_ALPHA))
                        } else {
                            Modifier.background(InkTokens.BG_SURFACE)
                        },
                    )
                    .padding(
                        horizontal = ParallelReadingTokens.CHIP_HORIZONTAL_PAD_DP.dp,
                        vertical = ParallelReadingTokens.CHIP_VERTICAL_PAD_DP.dp,
                    ),
            ) {
                BasicText(
                    text = variant.editionName.ifBlank { variant.id },
                    style = TextStyle(
                        fontFamily = InkFonts.composeSansFamily,
                        fontSize = ParallelReadingTokens.LABEL_SP.sp,
                        color = if (selected) InkTokens.BRAND_COPPER else InkTokens.TEXT_SECONDARY,
                    ),
                )
            }
        }
    }
}

/** 单列阅读区：列头 + 可滚正文；正文为空走提示块兜底，不留空白、不崩。 */
@Composable
private fun ReadingColumn(
    label: String,
    paragraphs: List<Paragraph>,
    ranges: List<IntRange>,
    state: LazyListState,
    emptyLabel: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(ParallelReadingTokens.ROW_GAP_DP.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = ParallelReadingTokens.LABEL_SP.sp,
                color = InkTokens.TEXT_TERTIARY,
            ),
        )
        if (paragraphs.isEmpty() || paragraphs.all { it.text.isBlank() }) {
            HintBlock(text = emptyLabel)
        } else {
            LazyColumn(
                state = state,
                verticalArrangement = Arrangement.spacedBy(ParallelReadingTokens.ROW_GAP_DP.dp),
            ) {
                items(paragraphs) { paragraph ->
                    HighlightedParagraph(
                        paragraph = paragraph,
                        ranges = ranges,
                    )
                }
            }
        }
    }
}

/** 单段正文：落在差异区间内的字衬暖金 8% 底色；段首有差异段起点时先画 2dp 短横线标记。 */
@Composable
private fun HighlightedParagraph(
    paragraph: Paragraph,
    ranges: List<IntRange>,
) {
    val inRange: (Int) -> Boolean = { globalIndex -> ranges.any { globalIndex in it } }
    val annotated: AnnotatedString = buildAnnotatedString {
        paragraph.text.forEachIndexed { local, ch ->
            val global = paragraph.offset + local
            if (inRange(global)) {
                withStyle(
                    SpanStyle(
                        background = InkTokens.BRAND_GOLD.copy(alpha = ParallelReadingTokens.HIGHLIGHT_ALPHA),
                    ),
                ) {
                    append(ch)
                }
            } else {
                append(ch)
            }
        }
    }
    // 差异段起点落在本段内才画记号线：起点对齐段首，不重复画在每个差异字上。
    val marksStart = ranges.any { it.first in paragraph.offset until paragraph.offset + paragraph.text.length }

    Column(verticalArrangement = Arrangement.spacedBy(ParallelReadingTokens.MARKER_GAP_DP.dp)) {
        if (marksStart) {
            Box(
                modifier = Modifier
                    .width(ParallelReadingTokens.MARKER_WIDTH_DP.dp)
                    .height(ParallelReadingTokens.MARKER_HEIGHT_DP.dp)
                    .background(InkTokens.BRAND_GOLD),
            )
        }
        BasicText(
            text = annotated,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = ParallelReadingTokens.TEXT_SP.sp,
                lineHeight = ParallelReadingTokens.LINE_HEIGHT_SP.sp,
                color = InkTokens.TEXT_PRIMARY,
            ),
        )
    }
}

/** 绢帛底提示块：空态兜底用，保持卡片可视面积，文案走 tertiary 灰褐。 */
@Composable
private fun HintBlock(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(ParallelReadingTokens.BLOCK_MIN_HEIGHT_DP.dp)
            .clip(RoundedCornerShape(ParallelReadingTokens.CARD_RADIUS_DP.dp))
            .background(InkTokens.BG_SURFACE)
            .padding(ParallelReadingTokens.PANEL_PADDING_DP.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = ParallelReadingTokens.TEXT_SP.sp,
                color = InkTokens.TEXT_TERTIARY,
            ),
        )
    }
}
