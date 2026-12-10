package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 阅读页注释条宿主：把既有批注折算的 [NoteEntry] 装配进 [NoteFooterBar]，并在条内槽位
 * 内嵌字源形变卡 [EtymologyMorphCard]。
 *
 * 〔职责边界〕条目与批注的折算在宿主 Activity 完成，本件只做展示装配；字源选字规则收敛在
 * [pickEtymologyChar] 纯函数，可离线单测。空条目由 [NoteFooterBar] 自身整条不渲染，本件不补
 * 空白占位、不预留空条高度。
 */

/** 字源卡槽位宽度（dp）：折叠条内紧凑展示，不抢注释正文列宽；高度随注释条行高自适应。 */
private const val ETYMOLOGY_SLOT_WIDTH_DP = 52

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
