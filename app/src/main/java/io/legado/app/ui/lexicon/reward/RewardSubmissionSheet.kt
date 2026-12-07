package io.legado.app.ui.lexicon.reward

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.ToolSectionLabel
import io.legado.app.ui.components.ToolTextField

/**
 * 提交解答表单骨架（开放考据用法②）。
 *
 * 条目背景只读回显：subject / domain / ledgerId；解答字段：定位出处（必填）、逐字摘录（必填）、
 * 贡献者别名（可选）。出处或摘录为空时提交按钮禁用并显示拦阻提示，不生成半成品记录
 * （方案 §4.5「无出处提交」口径）。提交成功后由主控写入应用私有出站箱，不回写台账 / 主表。
 */
@Composable
fun RewardSubmissionSheet(
    target: RewardItem,
    onDismiss: () -> Unit,
    onSubmit: (claimant: String, sourceLocation: String, excerpt: String) -> Unit,
) {
    var claimant by remember { mutableStateOf("") }
    var sourceLocation by remember { mutableStateOf("") }
    var excerpt by remember { mutableStateOf("") }

    val locationBlank = sourceLocation.isBlank()
    val excerptBlank = excerpt.isBlank()
    val canSubmit = !locationBlank && !excerptBlank

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ToolSectionLabel("提交解答 · ${target.subject}")
            BasicText(
                "${target.domain} · ${target.ledgerId}",
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.SansSerif,
                ),
            )

            ToolTextField(
                label = "定位出处 *（书名 + 卷篇章回 / 页码行号，或可复核 URL）",
                value = sourceLocation,
                onChange = { sourceLocation = it },
                placeholder = "例：《水浒传》第四十八回 / https://…",
            )
            ToolTextField(
                label = "逐字摘录原文 *（不许只填摘要）",
                value = excerpt,
                onChange = { excerpt = it },
                multiLine = true,
                placeholder = "照录书证原文片段，便于机核逐字命中",
            )
            ToolTextField(
                label = "贡献者别名（留名，可选实名）",
                value = claimant,
                onChange = { claimant = it },
                placeholder = "采纳后随条目留名",
            )

            if (!canSubmit) {
                BasicText(
                    "请补全必填项：至少一条可复核出处（定位 + 逐字摘录），否则不能提交。",
                    style = TextStyle(
                        color = ComponentTokens.textAccent,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.SansSerif,
                        lineHeight = 18.sp,
                    ),
                )
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                InkButton("取消", onDismiss, variant = InkButtonVariant.GHOST)
                Spacer(Modifier.width(8.dp))
                InkButton(
                    "提交复核",
                    onClick = { onSubmit(claimant, sourceLocation, excerpt) },
                    variant = InkButtonVariant.PRIMARY,
                    enabled = canSubmit,
                )
            }
        }
    }
}
