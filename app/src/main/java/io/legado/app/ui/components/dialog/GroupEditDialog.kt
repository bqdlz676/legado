package io.legado.app.ui.components.dialog

import io.legado.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 分组编辑弹窗（对应旧 `dialog_book_group_edit.xml`）。
 *
 * 旧链路口径（GroupEditDialog.kt）：
 * - 顶栏标题：编辑分组 / 新建分组；
 * - 封面 90×126：点击拉起选图；已有封面时可选清除；封面以路径/URL 表达，不进位图；
 * - 分组名输入框；排序选项（book_sort 数组）；
 * - 下拉刷新开关（默认开）；仅更新已读完开关（默认关）；
 * - 删除按钮仅在编辑已有分组时可见；取消 / 确定落库。
 *
 * 本组件只收纯展示状态与回调；不落 DAO / SP，不接 Context。
 */
data class GroupEditState(
    val title: String,
    val name: String,
    val coverUrl: String?,
    val sortIndex: Int,
    val sortOptions: List<String>,
    val enableRefresh: Boolean,
    val onlyUpdateRead: Boolean,
    val isEditing: Boolean,
    val canDelete: Boolean,
)

@Composable
fun GroupEditDialog(
    state: GroupEditState,
    onNameChange: (String) -> Unit,
    onCoverPick: () -> Unit,
    onCoverClear: () -> Unit,
    onSortChange: (Int) -> Unit,
    onRefreshChange: (Boolean) -> Unit,
    onOnlyReadChange: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
    onOk: () -> Unit,
    /** 封面槽位：宿主注入保留件封面视图（AndroidView）；null 时回落组件内绢帛占位。 */
    coverSlot: @Composable (() -> Unit)? = null,
) {
    DialogPanel {
        DialogHeader(title = state.title)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (coverSlot != null) {
                Box(
                    Modifier
                        .width(90.dp)
                        .aspectRatio(90f / 126f),
                    contentAlignment = Alignment.Center,
                ) {
                    coverSlot()
                }
            } else {
                CoverThumb(
                    coverUrl = state.coverUrl,
                    onClick = onCoverPick,
                    onClear = onCoverClear,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DialogTextField(
                    hint = stringResource(R.string.group_name),
                    value = state.name,
                    onValueChange = onNameChange,
                    singleLine = true,
                )
                DialogSectionLabel(stringResource(R.string.sort))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.sortOptions.forEachIndexed { index, label ->
                        SortChip(
                            label = label,
                            selected = index == state.sortIndex,
                            onClick = { onSortChange(index) },
                        )
                    }
                }
            }
        }

        DialogCheckRow(
            label = stringResource(R.string.allow_drop_down_refresh),
            checked = state.enableRefresh,
            onCheckedChange = onRefreshChange,
        )
        DialogCheckRow(
            label = stringResource(R.string.only_update_read),
            checked = state.onlyUpdateRead,
            onCheckedChange = onOnlyReadChange,
        )

        DialogFooter(
            primaryLabel = stringResource(R.string.ok),
            onPrimary = onOk,
            secondaryLabel = stringResource(R.string.cancel),
            onSecondary = onCancel,
            dangerLabel = if (state.canDelete) stringResource(R.string.delete) else null,
            onDanger = if (state.canDelete) onDelete else null,
        )
    }
}

/** 封面缩略：有图走 URL 槽位（宿主注入），无图绘绢帛占位 + 墨色“封”字。 */
@Composable
private fun CoverThumb(
    coverUrl: String?,
    onClick: () -> Unit,
    onClear: () -> Unit,
) {
    // 为什么在这里读 LocalSkin：封面发丝描边要随当前皮肤色板切换；LocalSkin.current 只允许在 @Composable 组合期求值，本函数即组合期作用域，不进普通 getter / 方法。
    val spec = LocalSkin.current
    Box(
        Modifier
            .width(90.dp)
            .aspectRatio(90f / 126f)
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            // 为什么换 strokeHairline：旧 EasternTokens.goldStroke 是旧体系金 45% 描边，落文契约封面发丝线走当前皮肤 strokeHairline 槽；1dp 线宽与卡片圆角原样保留，点击仍走无涟漪 clickableNoRipple。
            .border(1.dp, Color(spec.palette.strokeHairline), RoundedCornerShape(ComponentTokens.cardRadius))
            .clickableNoRipple { if (coverUrl.isNullOrBlank()) onClick() else onClear() },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            if (coverUrl.isNullOrBlank()) "封" else "封面",
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

@Composable
private fun SortChip(label: String, selected: Boolean, onClick: () -> Unit) {
    // 为什么在这里读 LocalSkin：未选档发丝描边要随当前皮肤色板切换；LocalSkin.current 只允许在 @Composable 组合期求值，本函数即组合期作用域，不进普通 getter / 方法。
    val spec = LocalSkin.current
    Box(
        Modifier
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(if (selected) ComponentTokens.colorGlow else ComponentTokens.bgSurface)
            // 为什么显式补 1.dp：Modifier.border 的“颜色+形状”两参重载并不存在，首参是线宽 Dp；旧档即 1dp 发丝线，补线宽后选中/未选两态观感与旧档一致，也避免把 Color 或 Shape 落进错误重载。
            .border(
                1.dp,
                // 为什么换 brandGold：旧 EasternTokens.gold 是已废弃旧体系暖金，落文契约选中档描边统一走组件库品牌金；未选档走当前皮肤 strokeHairline 发丝线；圆角与内边距原样保留。
                if (selected) ComponentTokens.brandGold else Color(spec.palette.strokeHairline),
                RoundedCornerShape(ComponentTokens.buttonRadius),
            )
            .clickableNoRipple(onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        BasicText(
            label,
            style = TextStyle(
                color = if (selected) ComponentTokens.textPrimary else ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}
