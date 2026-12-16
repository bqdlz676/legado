package io.legado.app.ui.book.read.annot

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.help.annot.AnnotationLayout
import io.legado.app.help.annot.ChapterAnnotation

/**
 * 注释条壳层状态（规格 §8）：开合态 / 注本勾选 / 当前注文 / 本章有无注。
 *
 * 〔状态边界〕章节注释表与首行偏移真值在 ReadBook / 引擎；本件不镜像第二份数据，
 * 命中与多本拼接由宿主经 [refresh] 回灌。本件只持 Compose 可观察态，不直连引擎、不碰 Activity。
 */
class AnnotationBarState {

    /** 注释条总开关：false 时条体与选择器都收起。 */
    var enabled by mutableStateOf(false)
        private set

    /** 注本选择小面板在场态。 */
    var panelVisible by mutableStateOf(false)
        private set

    /** 已勾选注本标签；空集表示「全选」（默认口径），宿主解析时展开为全部可用注本。 */
    var selectedEditions by mutableStateOf<Set<String>>(emptySet())
        private set

    /** 当前章可用注本（去重保序），供选择器渲染。 */
    var availableEditions by mutableStateOf<List<String>>(emptyList())
        private set

    /** 当前偏移命中后拼接好的条体注文；空串表示条体应收起。 */
    var barText by mutableStateOf("")
        private set

    /** 本章是否有注释数据：决定顶栏注图标亮 / 灰，不代表当前偏移有命中。 */
    var hasNote by mutableStateOf(false)
        private set

    /** 总开关翻转；关闭时连带收起选择面板，不留半开浮层。 */
    fun toggleEnabled() {
        enabled = !enabled
        if (!enabled) panelVisible = false
    }

    /** 长按图标：翻转注本选择面板。 */
    fun togglePanel() {
        panelVisible = !panelVisible
    }

    fun closePanel() {
        panelVisible = false
    }

    /** 勾选 / 反勾选单个注本。 */
    fun toggleEdition(label: String) {
        selectedEditions = if (label in selectedEditions) {
            selectedEditions - label
        } else {
            selectedEditions + label
        }
    }

    /**
     * 宿主回灌当前章注释表与首行偏移。
     *
     * @param annotations 当前章全部注释条目（空表 = 本章无注）。
     * @param offset 当前屏幕首行章节偏移；null（排版未就绪 / 无页）按无命中兜底。
     */
    fun refresh(annotations: List<ChapterAnnotation>, offset: Int?) {
        availableEditions = AnnotationLayout.availableEditions(annotations)
        hasNote = annotations.isNotEmpty()
        val hit = offset?.let { AnnotationLayout.annotationsAt(it, annotations) }.orEmpty()
        // 空集 = 全选；用户手动反选到空集时拼接结果自然为空，条体收起。
        val selected = selectedEditions.ifEmpty { availableEditions.toSet() }
        barText = AnnotationLayout.combineEditions(hit, selected)
    }
}
