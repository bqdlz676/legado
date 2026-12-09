package io.legado.app.ui.book.read.ink

import android.provider.Settings
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookHighlight
import io.legado.app.ui.book.read.page.entities.TextPage

/**
 * 阅读页注释条宿主：把既有批注折算的 [NoteEntry] 装配进 [NoteFooterBar]，并在条内槽位
 * 内嵌字源形变卡 [EtymologyMorphCard]。
 *
 * 〔职责边界〕批注 → 条目的折算口径收敛在纯函数 [noteEntriesForCurrent]，可离线单测；
 * 本件只做展示装配。空条目由 [NoteFooterBar] 自身整条不渲染，本件不补空白占位、不预留空条高度。
 */

/** 字源卡槽位宽度（dp）：折叠条内紧凑展示，不抢注释正文列宽；高度随注释条行高自适应。 */
private const val ETYMOLOGY_SLOT_WIDTH_DP = 52

/** 注本名兜底文案：当前批注实体无独立来源 / 注本列，无可读归属来源时统一用此名。 */
private const val FALLBACK_EDITION_NAME = "批注"

/**
 * 既有批注 → 注释条目折算（纯函数，不碰 Compose 运行时）。
 *
 * 过滤口径：
 *  - 仅取当前书：按 bookUrl 比对；
 *  - 章节命中：章节 URL 相同，或章节序号相同（legacy 记录 URL 为空时退回序号比对）；
 *  - 页范围收窄：当前页行信息就绪时按 [TextPage.containPos] 判位置；页未就绪退回章节级，
 *    不因页面尚未测量丢批注；
 *  - 正文：备注优先，备注为空回落摘录；两者皆空的条目不进列表。
 *
 * 注本名（来源）：[BookHighlight] 实体当前无独立来源 / 注本列，可读到的归属字段（书名 / 作者 /
 * 章节名）都不构成注本来源，故统一兜底 [FALLBACK_EDITION_NAME]；后续实体补 source 字段时，
 * 只在本函数收口读取，映射口径不散落到组件层。
 */
internal fun noteEntriesForCurrent(
    highlights: List<BookHighlight>,
    bookUrl: String?,
    chapter: BookChapter?,
    page: TextPage?,
): List<NoteEntry> {
    if (bookUrl.isNullOrBlank()) return emptyList()
    val pageReady = page != null && page.lines.isNotEmpty()
    return highlights.asSequence()
        .filter { it.bookUrl == bookUrl }
        .filter { h ->
            chapter == null ||
                (h.chapterUrl.isNotBlank() && h.chapterUrl == chapter.url) ||
                h.chapterIndex == chapter.index
        }
        .filter { h -> !pageReady || page!!.containPos(h.chapterPos) }
        .map { h ->
            val text = h.note.ifBlank { h.bookText }
            NoteEntry(editionName = FALLBACK_EDITION_NAME, text = text)
        }
        .filter { it.text.isNotBlank() }
        .toList()
}

/**
 * 字源选字规则：按条目顺序扫描注释正文，取第一个字源表可查（[EtymologyGlyphs.isKnown]）的
 * 汉字；全文无汉字或全部未命中时返回空串，由 [EtymologyMorphCard] 走「暂无字源」兜底分支，
 * 不许因挑不到字而隐藏整条注释。
 *
 * 只收常用简体区间 [\u4e00-\u9fa5]：注音 / 异体 / 扩展区冷字即便入串也不强行塞给字源表，
 * 未命中即按空串回落，避免卡片显示一个查不到字形的生僻字。
 */
internal fun pickEtymologyChar(notes: List<NoteEntry>): String {
    notes.forEach { entry ->
        entry.text.forEach { ch ->
            if (ch.isCJKIdeograph() && EtymologyGlyphs.isKnown(ch.toString())) {
                return ch.toString()
            }
        }
    }
    return ""
}

/** 常用简体汉字区间判定；区间外字符（标点、注音、扩展区）不作为字源候选。 */
private fun Char.isCJKIdeograph(): Boolean = this.code in 0x4E00..0x9FA5

/**
 * 减少动效档：阅读页无应用内开关，取系统动画时长尺度（ANIMATOR_DURATION_SCALE == 0 视为
 * 系统已关闭动画），与 MainActivity.reduceMotion 同口径；读取异常兜底 false，宁可保留动效
 * 也不误关。系统档只在组合进入时读一次，运行中切系统开关随重建生效。
 */
@Composable
internal fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        } catch (_: Throwable) {
            false
        }
    }
}

/**
 * 注释条可组合宿主。
 *
 * @param notes 折算后的注释条目；空列表时内层 [NoteFooterBar] 整条不占位。
 * @param reduceMotion 减少动效档：透传给注释条展开动效与字源卡形变动效。
 * @param modifier 外层修饰符；吸底摆放由宿主布局决定，本件不固定对齐。
 */
@Composable
fun ReadNoteFooterHost(
    notes: List<NoteEntry>,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    // 选字结果按条目清单缓存：条目不变时不重复扫字源表，避免每次重组都遍历全量注释正文。
    val etymologyChar = remember(notes) { pickEtymologyChar(notes) }
    NoteFooterBar(
        notes = notes,
        showEditionPrefix = true,
        leadingSlot = {
            EtymologyMorphCard(
                char = etymologyChar,
                reduceMotion = reduceMotion,
                modifier = Modifier
                    .width(ETYMOLOGY_SLOT_WIDTH_DP.dp)
                    .fillMaxHeight(),
            )
        },
        modifier = modifier,
        reduceMotion = reduceMotion,
    )
}
