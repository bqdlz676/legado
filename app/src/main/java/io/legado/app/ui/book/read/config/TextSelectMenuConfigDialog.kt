package io.legado.app.ui.book.read.config

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.DialogFragment
import io.legado.app.R
import io.legado.app.help.TextSelectMenuConfig
import io.legado.app.ui.book.read.TextSelectMenuItem
import io.legado.app.ui.book.read.loadTextSelectMenuConfig
import io.legado.app.ui.book.read.saveTextSelectMenuConfig
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant

/**
 * 长按选中菜单项配置弹窗（C4 Compose 重写，保留无参构造供旧阅读宿主调用）。
 *
 * 旧 Toolbar / RecyclerView / ItemTouchHelper 承载移除，改由 [ComposeView] 自绘：
 * 悬浮栏 / 更多两区条目、区内上移下移、跨区移动、恢复默认全部保留；配置读写仍走
 * [loadTextSelectMenuConfig] / [saveTextSelectMenuConfig]，落盘口径与旧版一致。
 *
 * 交互适配：旧版拖拽手柄排序，本版改为区内上 / 下按钮排序；排序结果与持久化能力不丢，
 * 拖拽手势本身列入降级观察项（与 C3R1 拖拽重排同口径）。
 */
class TextSelectMenuConfigDialog : DialogFragment() {

    /** 悬浮栏条目（Fragment 持有 Compose 状态，提交落盘时与组合层同读一份）。 */
    private var bar by mutableStateOf<List<String>>(emptyList())

    /** 更多区条目。 */
    private var more by mutableStateOf<List<String>>(emptyList())

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val initial = loadTextSelectMenuConfig(requireContext()).normalized()
        bar = initial.bar
        more = initial.more
        return ComposeView(requireContext()).apply {
            setContent { TextSelectMenuContent() }
        }
    }

    @Composable
    private fun TextSelectMenuContent() {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = getString(R.string.text_select_menu_config),
                    modifier = Modifier.weight(1f),
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 18.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                InkButton(
                    getString(R.string.restore_default),
                    variant = InkButtonVariant.GHOST,
                ) {
                    val default = TextSelectMenuConfig.default()
                    bar = default.bar
                    more = default.more
                    persist()
                }
            }

            SectionHeader(getString(R.string.text_menu_zone_bar))
            bar.forEachIndexed { index, key ->
                EntryRow(
                    title = titleOf(key),
                    inBar = true,
                    canMoveUp = index > 0,
                    canMoveDown = index < bar.lastIndex,
                    onMoveUp = { moveWithin(bar, index, -1) },
                    onMoveDown = { moveWithin(bar, index, 1) },
                    onCross = { cross(key) },
                )
            }

            SectionHeader(getString(R.string.text_menu_zone_more))
            more.forEachIndexed { index, key ->
                EntryRow(
                    title = titleOf(key),
                    inBar = false,
                    canMoveUp = index > 0,
                    canMoveDown = index < more.lastIndex,
                    onMoveUp = { moveWithin(more, index, -1) },
                    onMoveDown = { moveWithin(more, index, 1) },
                    onCross = { cross(key) },
                )
            }
        }
    }

    @Composable
    private fun SectionHeader(text: String) {
        BasicText(
            text = text,
            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
            style = TextStyle(
                color = ComponentTokens.stoneBlue,
                fontSize = 14.sp,
                fontFamily = FontFamily.SansSerif,
                letterSpacing = 1.5.sp,
            ),
        )
    }

    @Composable
    private fun EntryRow(
        title: String,
        inBar: Boolean,
        canMoveUp: Boolean,
        canMoveDown: Boolean,
        onMoveUp: () -> Unit,
        onMoveDown: () -> Unit,
        onCross: () -> Unit,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = title,
                modifier = Modifier.weight(1f),
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            InkButton(
                "↑",
                variant = InkButtonVariant.GHOST,
                enabled = canMoveUp,
                onClick = onMoveUp,
            )
            InkButton(
                "↓",
                variant = InkButtonVariant.GHOST,
                enabled = canMoveDown,
                onClick = onMoveDown,
            )
            InkButton(
                if (inBar) getString(R.string.move_to_more) else getString(R.string.move_to_floating_bar),
                variant = InkButtonVariant.SECONDARY,
                onClick = onCross,
            )
        }
    }

    private fun titleOf(key: String): String {
        val titleRes = TextSelectMenuItem.byKey[key]?.titleRes ?: return key
        return requireContext().getString(titleRes)
    }

    private fun moveWithin(source: List<String>, index: Int, delta: Int) {
        val target = (index + delta).coerceIn(0, source.lastIndex)
        if (target == index) return
        val copy = source.toMutableList()
        copy.add(target, copy.removeAt(index))
        if (source === bar) {
            bar = copy
        } else {
            more = copy
        }
        persist()
    }

    private fun cross(key: String) {
        val newBar = bar.toMutableList()
        val newMore = more.toMutableList()
        if (key in newBar) {
            newBar.remove(key)
            newMore.add(0, key)
        } else {
            newMore.remove(key)
            newBar.add(key)
        }
        bar = newBar
        more = newMore
        persist()
    }

    private fun persist() {
        saveTextSelectMenuConfig(
            requireContext(),
            TextSelectMenuConfig(bar, more),
        )
    }
}
