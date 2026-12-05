package io.legado.app.ui.main.view

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.main.host.EntrySource
import io.legado.app.ui.main.host.SettingsEntryState

/**
 * FU-253 设置齿轮入口视觉层（乙-6 发现页与导航，挂载 D25）。
 *
 * 〔同一入口件〕三 Tab（阅读 / 发现 / 书架）与阅读页共用**同一个**入口件，不各写一份；
 * 来源切换只更新方案内 [SettingsEntryPlan.source]，入口组件不重建。
 * 〔返回保持〕进入设置前保存的原位置随方案回读，从设置返回后不丢滚动 / 选中结论。
 *
 * 〔消费契约〕只读引用 [SettingsEntryState]；打开设置的跳转归装配层，本件不持 View、
 * 不 startActivity、不直触设置存储。
 */

/** FU-253 设置入口视觉决策纯函数件（不依赖 Compose / Android 运行时，JVM 可单测）。 */
object SettingsEntryVisualPlan {

    /** 入口文案（齿轮旁标签）。 */
    const val ENTRY_LABEL: String = "设置"

    /**
     * 共享宿主标识：与 host 侧 `SettingsEntryStore.sharedHostMarker()` 同一凭据；
     * 四处装配层拿到的入口件据此证明未各写一份。
     */
    const val SHARED_HOST_MARKER: String = "settings-entry-host-single"

    /** 入口排布决策（不可变）。 */
    data class SettingsEntryPlan(
        val visible: Boolean,
        val source: EntrySource,
        val sourceLabel: String,
        val entered: Boolean,
        val returnPosition: Int,
        val disabled: Boolean,
        val errorMessage: String?,
    )

    /** 由 host 不可变快照推导入口排布。 */
    fun plan(state: SettingsEntryState): SettingsEntryPlan {
        val failed = state.error != null
        return SettingsEntryPlan(
            visible = state.visible,
            source = state.source,
            sourceLabel = sourceLabel(state.source),
            entered = state.entered,
            returnPosition = state.returnPosition,
            disabled = failed,
            errorMessage = state.error,
        )
    }

    /** 入口来源中文标签。 */
    fun sourceLabel(source: EntrySource): String = when (source) {
        EntrySource.READ_TAB -> "阅读 Tab"
        EntrySource.DISCOVER_TAB -> "发现 Tab"
        EntrySource.SHELF_TAB -> "书架 Tab"
        EntrySource.READER_PAGE -> "阅读页"
    }

    /** 共享宿主标识回读凭据。 */
    fun hostMarker(): String = SHARED_HOST_MARKER

    /** 入口是否可点：可见且未置灰。 */
    fun clickable(plan: SettingsEntryPlan): Boolean = plan.visible && !plan.disabled

    /** 进入设置前保存的原位置（返回保持）。 */
    fun savedReturnPosition(state: SettingsEntryState): Int = state.returnPosition.coerceAtLeast(0)
}

/**
 * FU-253 设置齿轮入口 Composable。
 *
 * @param state host 侧不可变快照。
 * @param onOpenSettings 打开设置意图回调；跳转归装配层。
 */
@Composable
fun SettingsEntryView(
    state: SettingsEntryState,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit = {},
) {
    val plan = SettingsEntryVisualPlan.plan(state)
    if (plan.visible) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clickable(enabled = SettingsEntryVisualPlan.clickable(plan)) { onOpenSettings() }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            BasicText(text = SettingsEntryVisualPlan.ENTRY_LABEL)
            BasicText(
                text = "　${plan.sourceLabel}",
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        plan.errorMessage?.let { message ->
            BasicText(
                text = message,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}
