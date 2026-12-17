package io.legado.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.config.settings.rememberSheetExitController
import kotlinx.coroutines.delay

/**
 * 落文 · 文件分发动作面板（透明宿主内的 Compose 弹层）。
 *
 * 列出系统 / 应用内选择器、上传、手动输入等动作；手动输入目录 / 图片链接走独立小弹窗。
 * 触达行 ≥ 48dp，颜色只取 [ComponentTokens]。
 *
 * B29-R1 两段式离场：可见性由复用的 B29 共享离场控制器派生（[rememberSheetExitController]，
 * 其包装 B26 守卫、守卫继承 B30 纯 JVM 基类），不再传常量 `true`。关闭先走 `beginExit()`
 * 进离场段、派生 `visible=false` 播组件内遮罩回亮 / 下降动画；收束延时后 `finishExit()`
 * 再回调 [onCancel] 摘除 Activity 窗口。本文件不另造阶段枚举、不另写迁移规则。
 */
@Composable
fun HandleFileSheet(
    title: String,
    actions: List<SelectItem<Int>>,
    onAction: (SelectItem<Int>) -> Unit,
    onCancel: () -> Unit,
    showManualDir: Boolean,
    showManualImg: Boolean,
    onDismissManualDir: () -> Unit,
    onDismissManualImg: () -> Unit,
    onConfirmDir: (String) -> Unit,
    onConfirmImg: (String) -> Unit,
) {
    // B29-R1：阶段机复用 B29 共享控制器；每个面板实例各持一份，互不串阶段。
    val exit = rememberSheetExitController()
    // 程序化打开唯一过闸入口：仅 REMOVED 段放行并回到在场段；OPEN / EXITING 段拒收。
    LaunchedEffect(Unit) { exit.openIfAllowed() }
    // 第二段收束：离场段按 HalfSheet 两段时长（遮罩 MASK 200ms + 下降 RISE 250ms）等效
    // 延时后收束守卫，再回调 onCancel 摘窗口；非离场段不动作。延时只引组件自有时长常数，
    // 不另造魔法数（口径同 B21 / B26 / B29 各域宿主）。
    LaunchedEffect(exit.isExiting) {
        if (exit.isExiting) {
            delay((HalfSheetAnchors.MASK_DURATION_MS + HalfSheetAnchors.RISE_DURATION_MS).toLong())
            exit.finishExit()
            onCancel()
        }
    }

    InkHalfSheet(visible = exit.visible, onDismiss = { exit.beginExit() }, title = title, content = {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(actions) { item ->
                    // B18：动作行点击走墨触闸，不再裸 clickable；许可由契约 eventsAllowed 裁决。
                    // 当前动作表无禁用 / 离线档，enabled 恒 true；后续若加禁用动作，沿同一闸传入即可。
                    val gesture = rememberInkGesture(enabled = true, onClick = { onAction(item) })
                    val visual = gesture.interaction.resolve()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightInkRow()
                            .then(gesture.gestureModifier)
                            .alpha(visual.contentAlpha)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.foundation.text.BasicText(
                            item.title,
                            style = TextStyle(
                                color = ComponentTokens.textPrimary,
                                fontSize = 15.sp,
                                fontFamily = InkFonts.composeFamily,
                            ),
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                // 取消按钮与遮罩点击 / 下拉关闭同走离场段入口 beginExit，收束后再摘窗口。
                InkButton("取消", { exit.beginExit() }, variant = InkButtonVariant.GHOST)
            }
        }
    })

    if (showManualDir) {
        ManualInputDialog(
            hint = "目录路径",
            onDismiss = onDismissManualDir,
            onConfirm = onConfirmDir,
        )
    }
    if (showManualImg) {
        ManualInputDialog(
            hint = "图片链接或文件路径",
            onDismiss = onDismissManualImg,
            onConfirm = onConfirmImg,
        )
    }
}

private fun Modifier.heightInkRow(): Modifier = this.height(48.dp)

@Composable
private fun ManualInputDialog(
    hint: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var input by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ToolTextField(hint, input, { input = it })
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                InkButton("取消", onDismiss, variant = InkButtonVariant.GHOST)
                Spacer(Modifier.width(8.dp))
                InkButton("确定", { onConfirm(input.trim()) }, variant = InkButtonVariant.PRIMARY)
            }
        }
    }
}
