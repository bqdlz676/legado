package io.legado.app.help.annot

import androidx.fragment.app.FragmentActivity
import io.legado.app.ui.dict.DictDialog
import io.legado.app.utils.toastOnUi

/**
 * 注释条关键词 · 检索 / 词典链路复用口。
 *
 * 〔为什么放 help/annot〕注释条（页内批注 / 注本拼接条）里点选或长按一个关键词时，不新建检索器、
 * 不另造词典；统一收口到这里把裸选中文本规整成干净词条，再交给既有链路：
 *  - 词典：既有 [DictDialog]（阅读页气泡 / 取词弹窗同一通道）；
 *  - 书内检索：由阅读页既有 [io.legado.app.ui.book.read.ReadBookActivity.openSearchActivity] 链路承担，
 *    本对象不直连 Activity，避免把阅读页状态机绑进帮助层。
 *
 * 〔缺数据确定性表现〕取不出干净词条（空选 / 纯标点 / 纯空白）→ 不弹窗、不崩，给一句轻提示；
 * 链路打开异常被 runCatching 兜住，不向注释条抛。
 */
object AnnotationKeywordRouter {

    /** CJK 统一表意文字区段；注释条关键词优先按中文词取最长连续汉字串。 */
    private val CJK_RANGE = '\u4e00'..'\u9fff'

    /**
     * 规整选中文本为可检索词条：去首尾空白与引号 / 括号 / 标点；含中文取最长连续汉字串，
     * 否则取连续字母数字串。结果为空串表示取不到关键词，调用方不要再下发链路。
     */
    fun normalizeKeyword(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim().trim('"', '“', '”', '‘', '’', '【', '】', '《', '》', '（', '）', '(', ')', '[', ']', ' ', '　')
        if (trimmed.isEmpty()) return ""
        val cjkRun = longestRun(trimmed) { it in CJK_RANGE }
        if (cjkRun.isNotEmpty()) return cjkRun
        val latinRun = longestRun(trimmed) { it.isLetterOrDigit() }
        return latinRun
    }

    /**
     * 以既有词典弹窗查词；词条为空时轻提示并不弹窗。
     *
     * @param activity 宿主 Activity；为空（极端预览 / 测试环境）直接返回，不抛。
     * @param raw 注释条里被长按 / 选中的原文片段。
     */
    fun openDict(activity: FragmentActivity?, raw: String?) {
        val host = activity ?: return
        val keyword = normalizeKeyword(raw)
        if (keyword.isEmpty()) {
            host.toastOnUi("未取到可检索的关键词")
            return
        }
        runCatching {
            DictDialog(keyword).show(host.supportFragmentManager, "annotation_dict")
        }
    }

    /** 取文本中最长的连续同类字符段；匹配不到返空串。 */
    private fun longestRun(text: String, match: (Char) -> Boolean): String {
        var best = ""
        var start = -1
        text.forEachIndexed { index, ch ->
            if (match(ch)) {
                if (start < 0) start = index
            } else {
                if (start >= 0) {
                    text.substring(start, index).takeIf { it.length > best.length }?.let { best = it }
                    start = -1
                }
            }
        }
        if (start >= 0) text.substring(start).takeIf { it.length > best.length }?.let { best = it }
        return best
    }
}
