package io.legado.app.ui.main.bookshelf

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.components.dialog.DialogSliderRow
import kotlin.math.roundToInt

/**
 * 藏书印半屏：书封闲章 / 名章的真实生产入口。
 *
 * 职责收口：印面钳制、残缺判定、落印拒入、泥色回落、四态迁移规则全部在 core
 * [io.legado.app.core.host.bookseal.BooksealHost]，本件只把真人输入（滑杆 / 泥色 / 落印 / 拖拽 /
 * 撤销 / 复位）经 [BooksealBridge] 事件流进 core，快照与处置标记只读回显，不在 UI 重算第二份规则。
 *
 * 持有口径：桥实例由书架屏 [BookshelfScreen] remember 后注入，半屏与书架拖拽层共读同一座桥；
 * 开合态由宿主内部 remember 布尔持有，本件不接 ViewModel。
 */

/** 泥色展示三档：白名单真值在 core；UI 只渲染这三个已知标签，选中态回读桥快照。 */
private val INK_CHOICES = listOf("朱砂", "花青", "墨")

/** 滑杆偏移下限 mm（与 core SIZE_MIN 对齐；偏移映射 0..32 → 8..40，轨道从 0 起算）。 */
private const val SIZE_MIN_MM = 8

/** 滑杆偏移上限 mm（与 core SIZE_MAX 对齐）。 */
private const val SIZE_MAX_MM = 40

/** 落印槽最小高度 dp：给长按拖拽留出跟手空间，且不低于无障碍触控下限档。 */
private const val DROP_ZONE_MIN_HEIGHT_DP = 96

@Composable
fun BooksealSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    bridge: BooksealBridge,
) {
    // 滑杆草稿为 0..32 偏移，映射到 8..40 mm；钳制 / 残缺判定归 core，草稿只负责手势定位。
    var sizeOffset by remember { mutableIntStateOf(0) }
    // 桥是纯 JVM 可变对象、不发 Compose 状态；每次经桥动作后自增本刻度触发重组，
    // 回显读数仍只回读桥快照，不在 UI 镜像第二份状态。
    var uiTick by remember { mutableIntStateOf(0) }

    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = "藏书印",
        modifier = modifier,
        content = {
            // 读一次 uiTick 建立重组订阅；印面快照取自桥，刻度不参与判定。
            val impression = bridge.snapshot().impression.also { uiTick }
            // 落印前 core 泥色兜底为朱砂；印面未建时回显同一兜底文案，不另立规则。
            val currentInk = impression?.inkKind ?: "朱砂"

            // 经桥动作统一收口：先发事件，再拨动重组刻度；规则判定仍归 core Host。
            fun dispatchSeal(action: BooksealBridge.() -> Unit) {
                bridge.action()
                uiTick++
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DialogSliderRow(
                    title = "印面边长",
                    value = sizeOffset,
                    max = SIZE_MAX_MM - SIZE_MIN_MM,
                    onValueChange = { offset ->
                        sizeOffset = offset
                        dispatchSeal { setSize((offset + SIZE_MIN_MM).toFloat()) }
                    },
                    valueLabel = "${impression?.sizeMm?.toInt() ?: (sizeOffset + SIZE_MIN_MM)} mm",
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    INK_CHOICES.forEach { ink ->
                        InkButton(
                            text = ink,
                            variant = if (currentInk == ink) {
                                InkButtonVariant.PRIMARY
                            } else {
                                InkButtonVariant.SECONDARY
                            },
                            modifier = Modifier.weight(1f),
                            onClick = { dispatchSeal { setInk(ink) } },
                        )
                    }
                }

                SealStatusRow(
                    label = "阶段",
                    value = bridge.stage().name,
                )
                SealStatusRow(
                    label = "印面",
                    value = impression?.let { "${it.sizeMm.toInt()} mm" } ?: "未落印",
                )
                SealStatusRow(
                    label = "泥色",
                    value = currentInk,
                )
                SealStatusRow(
                    label = "处置",
                    value = bridge.lastMark().name,
                )

                // 落印槽：长按印面跟手拖拽，抬手落印；拖出槽界＝取消。落点归一化换算归桥几何，
                // 本层不钳制 / 不去重；core 的拒入 / 钳制 / 残缺规则仍由 Host 收口。
                SealDropZone(
                    bridge = bridge,
                    impression = impression,
                    onChanged = { uiTick++ },
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    InkButton(
                        text = "落印",
                        variant = InkButtonVariant.PRIMARY,
                        modifier = Modifier.weight(1f),
                        onClick = { dispatchSeal { stamp() } },
                    )
                    InkButton(
                        text = "撤销",
                        variant = InkButtonVariant.SECONDARY,
                        // 仅在已成功落印、撤销仍可武装时放行；未落印点不动桥。
                        enabled = bridge.canUndo(),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            dispatchSeal { undo() }
                            // core Reset 已清印面与尺寸草稿；滑杆草稿同步回零，避免 UI 镜像空态漂移。
                            sizeOffset = 0
                        },
                    )
                    InkButton(
                        text = "复位",
                        variant = InkButtonVariant.SECONDARY,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            dispatchSeal { reset() }
                            sizeOffset = 0
                        },
                    )
                }
            }
        },
    )
}

/**
 * 落印拖拽槽：长按印面起手，印面跟手；抬手在槽内＝落印，抬手在槽外 / 被中断＝取消。
 *
 * 手势口径（对照 compose-screens-footguns）：
 * - 触摸端用 after-long-press 检测器（`detectDragGesturesAfterLongPress`），不抢列表滚动；
 * - 拖动事件逐帧 consume，防止父层抢走；
 * - 提交只走 onDragEnd；onDragCancel 只取消草稿，不向 core 发落印事件；
 * - pointerInput 以「印面已配置」为键，块内再判一道闸，避免闭包捕获陈旧布尔。
 * 触控反馈走墨触基类语义（无 Material ripple）；印面 tile 与热区均 ≥48dp。
 */
@Composable
private fun SealDropZone(
    bridge: BooksealBridge,
    impression: io.legado.app.core.host.bookseal.SealImpression?,
    onChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 拖拽中的归一化落点；null 表示未在拖拽。
    var dragPoint by remember { mutableStateOf<SealDropPoint?>(null) }
    // 落印槽自身像素尺寸：首帧未量出为 IntSize.Zero，换算几何内部有 ≤0 兜底。
    var zoneSize by remember { mutableStateOf(IntSize.Zero) }
    // 印面已配置（core 已建印面）才允许起手拖拽；未配置时长按不认领指针。
    val ready = impression != null

    // 泥色 → 墨触字色：白名单真值归 core，这里只做呈现层取色，全部取组件 token，不写裸色。
    val sealTint = when (impression?.inkKind ?: "朱砂") {
        "花青" -> ComponentTokens.stoneBlue
        "墨" -> ComponentTokens.textPrimary
        else -> ComponentTokens.textAccent
    }

    Box(
        modifier = modifier
            .heightIn(min = DROP_ZONE_MIN_HEIGHT_DP.dp)
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .background(ComponentTokens.bgSurface)
            .border(
                ComponentTokens.borderWidth,
                ComponentTokens.colorDivider,
                RoundedCornerShape(ComponentTokens.bubbleRadius),
            )
            // 回写槽位像素尺寸：归一化换算与跟手偏移都以它为分母，首帧未量出时几何内部兜底。
            .onSizeChanged { zoneSize = it }
            .pointerInput(ready) {
                if (!ready) return@pointerInput
                detectDragGesturesAfterLongPress(
                    onDragStart = { start ->
                        bridge.beginDraft()
                        val point = SealDropGeometry.normalize(
                            zoneSize.width.toFloat(),
                            zoneSize.height.toFloat(),
                            start.x,
                            start.y,
                        )
                        bridge.updateDraft(point)
                        dragPoint = point
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val point = SealDropGeometry.normalize(
                            zoneSize.width.toFloat(),
                            zoneSize.height.toFloat(),
                            change.position.x,
                            change.position.y,
                        )
                        bridge.updateDraft(point)
                        dragPoint = point
                    },
                    onDragEnd = {
                        // 抬手提交：界内由桥翻译成 Stamp，界外桥内直接取消；草稿一并清。
                        bridge.commitStamp(dragPoint ?: SealDropPoint(-1f, -1f))
                        dragPoint = null
                        onChanged()
                    },
                    onDragCancel = {
                        bridge.cancelDraft()
                        dragPoint = null
                        onChanged()
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val follower = dragPoint
        Box(
            modifier = Modifier
                .offset {
                    // 偏移在布局相位算：拖拽每帧重组不撑大槽位；槽未量出时回零偏移。
                    if (follower != null && zoneSize.width > 0 && zoneSize.height > 0) {
                        IntOffset(
                            (follower.x * zoneSize.width).roundToInt(),
                            (follower.y * zoneSize.height).roundToInt(),
                        )
                    } else {
                        IntOffset.Zero
                    }
                }
                // 48dp 触达下限：可视印面与热区同档，不按字形收窄。
                .size(48.dp)
                .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
                .background(ComponentTokens.bgPage)
                .border(
                    ComponentTokens.borderWidth,
                    sealTint,
                    RoundedCornerShape(ComponentTokens.buttonRadius),
                ),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "印",
                style = TextStyle(
                    color = sealTint,
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
        }
    }
}

/** 状态读数行：左标签三级墨灰，右值主墨色；纯展示，不参与判定。 */
@Composable
private fun SealStatusRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        BasicText(
            text = value,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}
