package io.legado.app.ui.components.viewlayer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkLoadingDots
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberInkGesture
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 视图层栏位 / 动态槽族 · 归并自旧布局：
 *  - [InkTitleBar]：`view_title_bar` / `view_title_bar_dark`（亮 / 暗两档顶栏）；
 *  - [InkSelectActionBar]：`view_select_action_bar`（多选操作条：全选 / 反选 / 主动作 / 更多）；
 *  - [InkFastScroller]：`view_fastscroller`（字母索引气泡 + 轨道 / 手柄自绘）；
 *  - [InkDynamicSlot]：`view_dynamic`（内容 / 错误 / 加载三态槽，内含 `view_error`、`view_loading`）。
 *
 * 形参只收状态与回调；自绘几何走 [Canvas] / drawBehind，不接旧自定义 View 嵌套。
 * 颜色只取当前皮肤 [LocalSkin] 色板与 [ComponentTokens]，屏内不内联 hex、不造色值；
 * 进场动效走 [InkMotion] 弹簧 + [rememberSpringEnter] / [springEnter]，不挂 Material ripple。
 */

/** 顶栏：返回 + 衬线标题 + 右侧动作；[dark] 档底色压深，正文反白。 */
@Composable
fun InkTitleBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = false,
    actions: List<ToolAction> = emptyList(),
) {
    val palette = LocalSkin.current.palette
    // 进场弹簧：走 InkMotion 错峰浮入档，透明度 / 微缩放 / 上浮由弹簧进度派生，不挂 ripple
    val enter = rememberSpringEnter(visible = true, spec = InkMotion.revealSpring())
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            // 底色：明档绢帛页面底 paperBase；dark 档压深到凹陷面 paperSunken（承旧墨色面板）
            .background(if (dark) Color(palette.paperSunken) else Color(palette.paperBase))
            .springEnter(enter)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val backGesture = rememberInkGesture(enabled = true, onClick = onBack)
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
                .then(backGesture.gestureModifier),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "←",
                style = TextStyle(
                    // 箭头：dark 档反白主文字 textPrimary；明档次阶文字 textSecondary（承旧 muted）
                    color = if (dark) Color(palette.textPrimary) else Color(palette.textSecondary),
                    fontSize = 18.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
        }
        BasicText(
            text = title,
            style = TextStyle(
                // 标题：dark 档反白 textPrimary；明档主文字沿用 ComponentTokens.textPrimary
                color = if (dark) Color(palette.textPrimary) else ComponentTokens.textPrimary,
                fontSize = 17.sp,
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        actions.forEach { action ->
            val gesture = rememberInkGesture(enabled = action.enabled, onClick = action.onClick)
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
                    .then(gesture.gestureModifier)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = action.label,
                    style = TextStyle(
                        color = when {
                            !action.enabled -> ComponentTokens.textTertiary
                            action.danger -> ComponentTokens.textAccent
                            // 动作文案：dark 档反白 textPrimary；明档次阶文字 ComponentTokens.textSecondary
                            else -> if (dark) Color(palette.textPrimary) else ComponentTokens.textSecondary
                        },
                        fontSize = 14.sp,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                )
            }
        }
    }
}

/** 多选操作条状态：[allChecked] 全选勾选；[primaryLabel] 主动作文案，null 不画。 */
@Composable
fun InkSelectActionBar(
    allChecked: Boolean,
    onCheckAll: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    primaryLabel: String? = null,
    revertVisible: Boolean = true,
    moreVisible: Boolean = false,
    onRevert: () -> Unit = {},
    onPrimary: () -> Unit = {},
    onMore: () -> Unit = {},
) {
    val palette = LocalSkin.current.palette
    // 进场弹簧：走 InkMotion 错峰浮入档，不挂 ripple
    val enter = rememberSpringEnter(visible = true, spec = InkMotion.revealSpring())
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            // 条底：绢帛页面底 paperBase（承旧 paper 铺底）
            .background(Color(palette.paperBase))
            .springEnter(enter)
            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val checkGesture = rememberInkGesture(enabled = true, onClick = { onCheckAll(!allChecked) })
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
                .then(checkGesture.gestureModifier)
                .padding(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(18.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (allChecked) ComponentTokens.textAccent else ComponentTokens.bgSurface),
                contentAlignment = Alignment.Center,
            ) {
                if (allChecked) {
                    // 勾选：朱砂底上反白主文字 textPrimary（承旧 paper 反白）
                    BasicText("✓", style = TextStyle(color = Color(palette.textPrimary), fontSize = 12.sp))
                }
            }
            Spacer(Modifier.width(6.dp))
            BasicText(
                text = "全选",
                style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 14.sp),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (revertVisible) {
                BarAction("反选", onRevert)
            }
            if (primaryLabel != null) {
                BarAction(primaryLabel, onPrimary, danger = false)
            }
            if (moreVisible) {
                BarAction("⋮", onMore)
            }
        }
    }
}

@Composable
private fun BarAction(label: String, onClick: () -> Unit, danger: Boolean = false) {
    val gesture = rememberInkGesture(enabled = true, onClick = onClick)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .then(gesture.gestureModifier)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = if (danger) ComponentTokens.textAccent else ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}

/**
 * 快速滚动条：轨道 + 手柄 + 章节字母气泡，全部 Canvas 自绘。
 *
 * @param progress 滚动位置 0f..1f，自动夹取。
 * @param visible 是否显示轨道 / 手柄。
 * @param sectionLabel 字母索引气泡文案；null 不画气泡。
 * @param onScrolled 拖拽 / 点按回调归一化后的 0f..1f 位置。
 */
@Composable
fun InkFastScroller(
    progress: Float,
    visible: Boolean,
    modifier: Modifier = Modifier,
    sectionLabel: String? = null,
    onScrolled: (Float) -> Unit = {},
) {
    if (!visible) return
    val palette = LocalSkin.current.palette
    val fraction = progress.coerceIn(0f, 1f)
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        Canvas(Modifier.fillMaxSize()) {
            val trackWidth = 4.dp.toPx()
            val trackX = size.width - trackWidth - 8.dp.toPx()
            drawRoundRect(
                // 轨道：暖金细线 strokeHairline（承旧 goldStroke 金边口径，不再另算 alpha）
                color = Color(palette.strokeHairline),
                topLeft = Offset(trackX, 0f),
                size = androidx.compose.ui.geometry.Size(trackWidth, size.height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackWidth / 2),
            )
            val handleHeight = size.height * 0.18f
            val handleY = fraction * (size.height - handleHeight)
            drawRoundRect(
                // 手柄：沿用 ComponentTokens.brandCopper 古铜
                color = ComponentTokens.brandCopper,
                topLeft = Offset(trackX, handleY),
                size = androidx.compose.ui.geometry.Size(trackWidth, handleHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackWidth / 2),
            )
        }
        if (!sectionLabel.isNullOrBlank()) {
            Box(
                Modifier
                    .padding(end = 24.dp)
                    .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                    // 气泡底：凹陷面 paperSunken（承旧墨色气泡）
                    .background(Color(palette.paperSunken))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = sectionLabel,
                    // 气泡文案：反白主文字 textPrimary（承旧 paper），衬线
                    style = TextStyle(color = Color(palette.textPrimary), fontSize = 14.sp, fontFamily = InkFonts.composeFamily),
                )
            }
        }
    }
}

/** 动态槽三态：内容态画 [content]，错误态走 [InkEmptyState]，加载态画三点。 */
enum class DynamicSlotState { CONTENT, ERROR, LOADING }

@Composable
fun InkDynamicSlot(
    state: DynamicSlotState,
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {},
) {
    val palette = LocalSkin.current.palette
    // 进场弹簧：走 InkMotion 错峰浮入档，三态槽整体落定，不挂 ripple
    val enter = rememberSpringEnter(visible = true, spec = InkMotion.revealSpring())
    Box(
        modifier = modifier.fillMaxSize().springEnter(enter),
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            DynamicSlotState.CONTENT -> content()
            DynamicSlotState.ERROR -> InkEmptyState(
                message = message,
                actionLabel = "重试",
                onAction = onRetry,
            )
            DynamicSlotState.LOADING -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                InkLoadingDots()
                Spacer(Modifier.height(12.dp))
                BasicText(
                    text = message.ifBlank { "加载中" },
                    style = TextStyle(
                        color = ComponentTokens.textTertiary,
                        fontSize = 13.sp,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                )
            }
        }
    }
}
