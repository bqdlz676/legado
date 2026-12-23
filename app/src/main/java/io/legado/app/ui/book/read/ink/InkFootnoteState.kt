package io.legado.app.ui.book.read.ink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 脚注面板壳层状态。
 *
 * 登记表由宿主从章节内容回灌（锚点抽取依赖引擎排版层，当前为壳层登记口）；
 * 开启 / 关闭状态机收口在 [InkFootnoteCore]，本件只持有 Compose 可观察态。
 */
class InkFootnoteState(initial: List<FootnoteEntry> = emptyList()) {

    /** 已登记脚注表：id → 条目。 */
    var register by mutableStateOf<Map<String, FootnoteEntry>>(
        InkFootnoteCore.register(initial),
    )
        private set

    /** 当前面板状态：隐藏 / 已打开。 */
    var state by mutableStateOf<FootnoteState>(FootnoteState.Hidden)
        private set

    /** 重新登记脚注表；面板当前打开的条目若已失效则回落隐藏。 */
    fun replace(list: List<FootnoteEntry>) {
        register = InkFootnoteCore.register(list)
        val opened = state as? FootnoteState.Opened
        if (opened != null && !register.containsKey(opened.entry.id)) {
            state = FootnoteState.Hidden
        }
    }

    /** 打开指定脚注；id 不存在回落隐藏。 */
    fun open(id: String) {
        state = InkFootnoteCore.open(register, id)
    }

    /** 关闭面板。 */
    fun close() {
        state = InkFootnoteCore.close()
    }
}
