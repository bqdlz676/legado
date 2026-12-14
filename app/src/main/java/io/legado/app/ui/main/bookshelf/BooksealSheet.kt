package io.legado.app.ui.main.bookshelf

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.components.dialog.DialogSliderRow

/**
 * 藏书印半屏：书封闲章 / 名章的真实生产入口。
 *
 * 职责收口：印面钳制、残缺判定、落印拒入、泥色回落、四态迁移规则全部在 core
 * [io.legado.app.core.host.bookseal.BooksealHost]，本件只把真人输入（滑杆 / 泥色 / 落印 / 复位）
 * 经 [BooksealBridge] 事件流进 core，快照与处置标记只读回显，不在 UI 重算第二份规则。
 *
 * 持有口径：桥实例随半屏组合 remember；不读系统时钟、不建随机源、不碰容器 / Dispatcher。
 * 开合态由宿主 [BookshelfScreen] 内部 remember 布尔持有，本件不接 ViewModel。
 */

/** 泥色展示三档：白名单真值在 core；UI 只渲染这三个已知标签，选中态回读桥快照。 */
private val INK_CHOICES = listOf("朱砂", "花青", "墨")

/** 滑杆偏移下限 mm（与 core SIZE_MIN 对齐；偏移映射 0..32 → 8..40，轨道从 0 起算）。 */
private const val SIZE_MIN_MM = 8

/** 滑杆偏移上限 mm（与 core SIZE_MAX 对齐）。 */
private const val SIZE_MAX_MM = 40

@Composable
fun BooksealSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 桥实例：半屏在场期间复用；构造缝测试可替换，生产走默认 Host。
    val bridge = remember { BooksealBridge() }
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
                        text = "复位",
                        variant = InkButtonVariant.SECONDARY,
                        modifier = Modifier.weight(1f),
                        onClick = { dispatchSeal { reset() } },
                    )
                }
            }
        },
    )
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
                fontFamily = FontFamily.Serif,
            ),
        )
        BasicText(
            text = value,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 13.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}
