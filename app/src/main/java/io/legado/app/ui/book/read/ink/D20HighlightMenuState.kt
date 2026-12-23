package io.legado.app.ui.book.read.ink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.help.HighlightStyle

/**
 * D20 高亮类型选择 · 壳层状态（交付 5 接线）。
 *
 * 菜单只在基线 [HighlightKind] 五档内选档；默认样式实例由 [HighlightKind.defaultStyle]
 * 装配，映射既有 [HighlightStyle] 族，不另造几何 / 第二套高亮结构。
 * 落实体（BookHighlight.style / color）的数据写入链路属域外，由既有高亮提交通道承接。
 */
class D20HighlightMenuState {

    /** 当前选中档位；缺省常规高亮（PLAIN_FILL）。 */
    var kind by mutableStateOf(HighlightKind.PLAIN_FILL)
        private set

    /** 当前档位对应的既有高亮样式实例（顶层色列 0 = 跟随样式内颜色）。 */
    val style: HighlightStyle get() = kind.defaultStyle(0)

    fun select(kind: HighlightKind) {
        this.kind = kind
    }

    /** 由偏好 / 历史记录裸串回选；非法值回落常规高亮。 */
    fun selectName(raw: String?) {
        select(fromName(raw))
    }

    /** 取消选择后回到缺省档，不残留上一次类型。 */
    fun reset() {
        kind = HighlightKind.PLAIN_FILL
    }

    private fun fromName(raw: String?): HighlightKind {
        val name = raw?.trim().orEmpty()
        return HighlightKind.entries.firstOrNull { it.name == name } ?: HighlightKind.PLAIN_FILL
    }
}
