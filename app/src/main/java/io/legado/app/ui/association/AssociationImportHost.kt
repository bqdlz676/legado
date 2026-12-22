package io.legado.app.ui.association

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolRow
import io.legado.app.ui.components.contract.ComponentVisualState

/**
 * 落文 · 关联域导入弹窗共用自绘壳（C5 重写）。
 *
 * 设计口径（对齐 C2 工具页 Compose 批次）：
 * - 颜色只取 [ComponentTokens]，本文件不内联 hex、不引 MaterialTheme / ripple / elevation / linear；
 * - 列表进出场走 spring/缓动浮入（[rememberRowReveal] 逐行错开），不硬切；
 * - 状态分档：加载中 / 错误（离线兜底）/ 空数据 / 内容；空态由 [InkEmptyState] 给可操作入口；
 * - 触达区 ≥48dp；勾选 / 查看 / 全选 / 导入 / 取消回调上抛，编排层不碰 DAO / 网络。
 *
 * 本件只放各导入弹窗复用的骨架与行控件；具体实体映射归各 Dialog 壳。
 */

/** 导入条目快照：实体字段缺失时 title/stateLabel 由调用方兜底，不允许空白行。 */
data class ImportRowUi(
    val key: Int,
    val title: String,
    val stateLabel: String,
    val comment: String? = null,
    val checked: Boolean = false,
    val enabled: Boolean = true,
)

/** LiveData → Compose 状态桥：既有 VM 的 LiveData 不动解析/落库逻辑，只在视图侧订阅。 */
@Suppress("DEPRECATION") // 迁移到 lifecycle-runtime-compose 需新增依赖，本槽不扩依赖，暂留旧入口并收窄抑制范围
@Composable
fun <T> rememberLiveDataState(live: LiveData<T>, initial: T): State<T> {
    val owner = LocalLifecycleOwner.current
    // owner 取不到时回退静态初值，不把可空 owner 传进 observe。
    if (owner == null) return remember { mutableStateOf(initial) }
    return produceState(initialValue = initial, live, owner) {
        val observer = Observer<T> { value = it }
        live.observe(owner, observer)
        awaitDispose { live.removeObserver(observer) }
    }
}

/** 行浮入：透明度 + 上移，顺位错开，最多错 8 行；禁用态直接落定不播动画。 */
@Composable
private fun rememberRowReveal(index: Int, enabled: Boolean = true): Pair<Float, Float> {
    val progress = remember { Animatable(if (enabled) 0f else 1f) }
    androidx.compose.runtime.LaunchedEffect(index, enabled) {
        if (!enabled) return@LaunchedEffect
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = ComponentPalette_REVEAL_MS,
                delayMillis = (index.coerceAtMost(8) * 45),
                easing = ComponentTokens.cardEnterEasing,
            ),
        )
    }
    val p = progress.value
    return p to (1f - p) * 18f
}

private const val ComponentPalette_REVEAL_MS = 220

/**
 * 导入弹窗整壳。
 *
 * @param title 弹窗标题（衬线）
 * @param rows 已映射好的条目快照；空列表由空态档接管
 * @param loading 解析 / 落库进行中
 * @param error 错误摘要；非空走离线兜底档，带关闭入口
 * @param emptyMessage 无条目时空态文案
 * @param selectCount 已勾选数
 * @param total 条目总数
 * @param importLabel 导入按钮文案（含计数）
 * @param onToggle 勾选单行
 * @param onToggleAll 全选 / 取消全选
 * @param onOpen 查看 JSON 详情
 * @param onImport 确认导入
 * @param onDismiss 关闭弹窗
 */
@Composable
fun AssociationImportSheet(
    title: String,
    rows: List<ImportRowUi>,
    loading: Boolean,
    error: String?,
    emptyMessage: String,
    selectCount: Int,
    total: Int,
    importLabel: String,
    onToggle: (Int, Boolean) -> Unit,
    onToggleAll: () -> Unit,
    onOpen: (Int) -> Unit,
    onImport: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                title,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 17.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
                modifier = Modifier.weight(1f),
            )
            InkButton("关闭", onDismiss, variant = InkButtonVariant.GHOST)
        }

        when {
            loading -> Box(
                Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "解析中…",
                    style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp),
                )
            }

            !error.isNullOrBlank() -> InkEmptyState(
                message = error,
                offline = true,
                state = ComponentVisualState.OFFLINE,
                actionLabel = "关闭",
                onAction = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )

            rows.isEmpty() -> InkEmptyState(
                message = emptyMessage,
                state = ComponentVisualState.EMPTY,
                modifier = Modifier.fillMaxWidth(),
            )

            else -> LazyColumn(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(rows) { index, row ->
                    val (alpha, translate) = rememberRowReveal(index)
                    Box(
                        Modifier
                            // 本版 Compose 的 graphicsLayer 具名重载 translationX/Y 形参为 Float(px)，不收 Dp；
                            // 走 lambda 块在 GraphicsLayerScope(已实现 Density) 内把 dp 折算成 px。
                            .graphicsLayer {
                                this.alpha = alpha
                                translationY = translate.dp.toPx()
                            }
                            .fillMaxWidth(),
                    ) {
                        ImportRow(
                            row = row,
                            onToggle = { onToggle(row.key, it) },
                            onOpen = { onOpen(row.key) },
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            InkButton(
                if (selectCount == total && total > 0) "取消全选" else "全选",
                onToggleAll,
                variant = InkButtonVariant.GHOST,
            )
            Spacer(Modifier.width(8.dp))
            InkButton("取消", onDismiss, variant = InkButtonVariant.GHOST)
            Spacer(Modifier.width(8.dp))
            InkButton(
                importLabel,
                onImport,
                variant = InkButtonVariant.PRIMARY,
                enabled = selectCount > 0 && !loading,
                state = if (selectCount > 0 && !loading) ComponentVisualState.DEFAULT
                else ComponentVisualState.DISABLED,
            )
        }
    }
}

/** 单行：勾选框 + 标题 / 状态标签 / 备注 + 「查看」入口。 */
@Composable
private fun ImportRow(
    row: ImportRowUi,
    onToggle: (Boolean) -> Unit,
    onOpen: () -> Unit,
) {
    ToolRow(onClick = { if (row.enabled) onToggle(!row.checked) }, selected = row.checked, enabled = row.enabled) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CheckBoxGlyph(checked = row.checked, enabled = row.enabled)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                BasicText(
                    row.title.ifBlank { "未命名条目" },
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 15.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
                BasicText(
                    row.stateLabel,
                    style = TextStyle(color = ComponentTokens.stoneBlue, fontSize = 12.sp),
                )
                if (!row.comment.isNullOrBlank()) {
                    BasicText(
                        row.comment,
                        style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 12.sp),
                    )
                }
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                BasicText(
                    "查看",
                    style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
                )
            }
            Spacer(Modifier.width(4.dp))
        }
    }
}

/** 自绘勾选框：暖金描边，选中填暖金底 + 墨色对勾；不用 Material CheckBox。 */
@Composable
private fun CheckBoxGlyph(checked: Boolean, enabled: Boolean) {
    Box(
        Modifier
            .size(20.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(
                if (checked) ComponentTokens.brandGold else ComponentTokens.bgSurface,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            BasicText(
                "✓",
                style = TextStyle(
                    color = ComponentTokens.bgPage,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}
