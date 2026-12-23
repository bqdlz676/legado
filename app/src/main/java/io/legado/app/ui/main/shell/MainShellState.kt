package io.legado.app.ui.main.shell

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import io.legado.app.audio.SfxAssetKeys
import io.legado.app.audio.sfx.SfxPlaybackEntry

/**
 * B2 壳态持有：当前槽位（配置变更后由 [rememberSaveable] 存活）、幂等切换、双击回顶记账。
 *
 * 〔口径〕壳内只存导航态：当前槽位 / 返回决策 / 重选记账；书源、书籍、备份能力回数据层与业务域，
 * 不进本状态对象（任务书 §3.1）。
 */
class MainShellState internal constructor(
    private val holder: MutableState<ShellTab>,
) {

    /** 当前选中槽位。 */
    val selectedTab: ShellTab get() = holder.value

    // J-3 重选记账：上一次点击的槽位与时刻（uptime 毫秒）；判定纯函数在 [ShellTabReselect]，
    // 本对象只记账，不直接调 Fragment 回顶（动作派发留给壳槽宿主）。
    private var lastClicked: ShellTab? = null
    private var lastClickedAt: Long = 0L

    /**
     * 选中槽位；重复点当前槽位不触发切换（幂等，不起 Activity、不压栈）。
     * 每次点击都更新重选记账，供 [isReselectShelf] 按点击历史判第二击。
     */
    fun select(tab: ShellTab, now: Long = SystemClock.uptimeMillis()) {
        val changed = holder.value != tab
        lastClicked = tab
        lastClickedAt = now
        if (changed) {
            holder.value = tab
            // J-13 Tab 切换音只在状态层发一次（视图层手势回调不再 play）；槽位未变不发声。
            SfxPlaybackEntry.trigger(SfxAssetKeys.SFX_TAB_SWITCH)
        }
    }

    /**
     * J-3 本次点击是否为「双击书架槽」的第二击（400ms 判定窗，纯判定不动作）。
     * 判定口径走点击历史（[ShellTabReselect.isReselectByClickHistory]），不受重组时机影响。
     */
    fun isReselectShelf(tab: ShellTab, now: Long): Boolean =
        ShellTabReselect.isReselectByClickHistory(lastClicked, tab, lastClickedAt, now)

    /**
     * 按位置切槽（旧壳 position 口径回落保留）；越界 / 损坏位置回落书架兜底（C3）。
     * 已在目标槽位时不重复切换。
     */
    fun switchTab(position: Int) {
        if (selectedTab.ordinal != position) {
            holder.value = ShellTab.values().getOrElse(position) { ShellTab.BOOKSHELF }
        }
    }
}

/** 创建壳态；枚举可序列化，配置变更后经 saveable 恢复。初始 / 恢复槽位先过 [ShellRestorePolicy.sanitizeTab] 对照可见集合兜底。 */
@Composable
fun rememberMainShellState(
    initialTab: ShellTab,
    visibleTabs: List<ShellTab> = ShellTab.defaultOrder,
): MainShellState {
    val holder = rememberSaveable { mutableStateOf(ShellRestorePolicy.sanitizeTab(initialTab, visibleTabs)) }
    // 配置变更后保存态可能是上一轮可见、本轮被隐藏的槽位；按当前可见集再钳一次，避免选中无 chip 槽。
    val clamped = ShellRestorePolicy.clampToVisible(holder.value, visibleTabs)
    if (clamped != holder.value) {
        holder.value = clamped
    }
    return remember(holder) { MainShellState(holder) }
}
