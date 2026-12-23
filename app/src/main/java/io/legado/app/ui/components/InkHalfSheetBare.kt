package io.legado.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.host.SheetHostContract
import io.legado.app.core.host.SheetHostContract.HostAction
import io.legado.app.core.host.SheetHostContract.HostState
import io.legado.app.core.host.SheetHostReducer
import kotlin.math.roundToInt

/**
 * U6 半屏 Sheet · 极简默认渲染（去视觉重做样板，接替冻结件 [InkHalfSheet] 的视觉面）。
 *
 * 〔这条线证明什么〕交互状态机全部收口在 [SheetHostContract] / [SheetHostReducer]
 * （core/host，零 android import）；本文件只做四件最小的事：
 *  1. 单色中性面板，按内容槽顺序渲染（§5.2 / §5.3 顺序由模型 `sections` 原样给出）；
 *  2. 拖拽手势翻译成 [HostAction.Drag] / [HostAction.Release] 接到 reducer；
 *  3. 展开态返回键走 [HostAction.BackPressed]，吞并后回调 [onDismiss]；
 *  4. 宿主槽 [host] 原样透传，不读写宿主滚动 / 选中 / 高亮状态（§5.4）。
 *
 * 〔刻意不带的视觉面〕无图片、无图标、无自定义字体 / 衬线、无品牌金 / 石青 / 链接色、
 * 无圆角裁剪、无边框、无阴影 / elevation、无模糊毛玻璃、无动效曲线 / 弹簧规格、无辉光。
 * 颜色只取现有 token 的中性值：面板 [ComponentTokens.bgSurface]、正文
 * [ComponentTokens.textPrimary]、次级 / 拖拽条 [ComponentTokens.textTertiary]；
 * 纯中性灰 token 当前缺失，已在实现报告「新发现问题」节登记为待补 token。
 *
 * 〔与旧件并存〕旧 [InkHalfSheet] / [HalfSheetModel] 视觉面已冻结留作对照参考，
 * 不删、不改逻辑；本默认实现是「使用者可自贴外观」的空壳基线，不是最终美术稿。
 */
@Composable
fun InkHalfSheetBare(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "",
    model: HalfSheetContent? = null,
    host: @Composable () -> Unit = {},
    content: @Composable () -> Unit = {},
) {
    // 内容槽顺序标识：直接取模型分区枚举名；§5.4 开合前后由 reducer 保证不丢不重排。
    val slots = model?.sections?.map { it.kind.name }.orEmpty()

    var state by remember {
        mutableStateOf(
            HostState(
                open = visible,
                progress = if (visible) 1f else 0f,
                closable = true,
                contentSlots = slots,
            ),
        )
    }
    var dragOffsetPx by remember { mutableStateOf(0f) }

    // 外部可见性翻转（打开 / 关闭）→ 翻译成契约动作；槽位顺序不动。
    LaunchedEffect(visible) {
        val action = if (visible) HostAction.Open else HostAction.Close
        state = SheetHostReducer.reduce(state, action).next
    }

    // 展开态返回键吞并：reducer 判定 consumeBack 后才回调宿主关闭。
    BackHandler(enabled = state.open) {
        val result = SheetHostReducer.reduce(state, HostAction.BackPressed)
        state = result.next
        if (result.consumeBack) onDismiss()
    }

    if (!state.open && state.progress == 0f) return

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxHeightPx = with(LocalDensity.current) { maxHeight.toPx() }
        val maxSheetHeightPx = maxHeightPx * SheetHostContract.Contract.MAX_HEIGHT_FRACTION
        val maxSheetHeightDp =
            with(LocalDensity.current) { maxSheetHeightPx.toDp() }

        // 宿主槽原样透传：不做下沉、不做遮罩压暗（外观归视觉侧，本壳不碰宿主状态）。
        Box(Modifier.fillMaxSize()) { host() }

        // 中性遮罩层：点击关闭；颜色取正文墨色压透明度，不引茶玻 / 金色 token。
        Box(
            Modifier
                .fillMaxSize()
                .background(ComponentTokens.textPrimary.copy(alpha = 0.25f))
                .then(rememberInkGesture(enabled = true, onClick = onDismiss).gestureModifier),
        )

        val draggableState = rememberDraggableState { delta ->
            // 跟手：只允许向下拖出（delta>0 压低），口径同旧件手势方向。
            if (delta > 0f) dragOffsetPx += delta
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = maxSheetHeightDp)
                .offset { IntOffset(0, dragOffsetPx.roundToInt()) }
                .background(ComponentTokens.bgSurface)
                .padding(bottom = 12.dp),
        ) {
            // 拖拽条：中性灰纯条，仅作手势落点；无金杠、无端点金点、无圆角。
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .background(ComponentTokens.textTertiary.copy(alpha = 0.35f))
                    .draggable(
                        state = draggableState,
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity ->
                            // 分母兜底 1px：测量高度尚未成型/被压成 0 的坏帧避免除零出 ±Inf（core 的 Drag 守卫只挡 NaN，不挡 Inf）。
                            val fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx.coerceAtLeast(1f)
                            state = SheetHostReducer
                                .reduce(state, HostAction.Drag(fraction, velocity))
                                .next
                            val result = SheetHostReducer
                                .reduce(state, HostAction.Release(velocity))
                            state = result.next
                            dragOffsetPx = 0f
                            if (!result.next.open) onDismiss()
                        },
                    ),
            )

            if (title.isNotBlank()) {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    BasicText(
                        text = title,
                        style = TextStyle(
                            color = ComponentTokens.textPrimary,
                            fontSize = 16.sp,
                        ),
                    )
                }
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
            ) {
                if (model != null) {
                    BareSectionList(model)
                } else {
                    content()
                }
            }
        }
    }
}

/**
 * 裸壳分区列表：严格按模型 `sections` 给定顺序逐槽渲染标题与行文本。
 * 不做链接着色、不加粗、不套衬线；行内点击跳转接线属后续视觉 / 交互补强项（见报告
 * 「新发现问题」节）。
 */
@Composable
private fun BareSectionList(model: HalfSheetContent) {
    Column {
        model.sections.forEach { section ->
            if (section.title.isNotBlank()) {
                BasicText(
                    text = section.title,
                    style = TextStyle(
                        color = ComponentTokens.textTertiary,
                        fontSize = 14.sp,
                    ),
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            section.lines.forEach { line ->
                BasicText(
                    text = line,
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 16.sp,
                        lineHeight = ComponentTokens.lineHeight24,
                    ),
                    modifier = Modifier.padding(vertical = 2.dp),
                )
            }
        }
    }
}
