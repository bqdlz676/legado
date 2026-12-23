package io.legado.app.ui.about

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.fragment.app.DialogFragment
import io.legado.app.R
import io.legado.app.help.FeedbackDiagnostics
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.config.settings.InkSwitch
import io.legado.app.utils.sendToClip
import io.legado.app.utils.share
import io.legado.app.utils.toastOnUi
import java.io.File

/**
 * 问题反馈弹窗（新写 Compose 宿主，供设置页 `actions.showDialog(FeedbackDialog::class.java)` 拉起）。
 *
 * 本地闭环：描述 + 可选诊断信息打包 zip，走系统分享；摘要可复制到剪贴板。无后端、不联网上传。
 * 打包 / 分享 / 拷贝三步各自 runCatching，失败 toast 提示，不崩弹窗。
 */
class FeedbackDialog : DialogFragment() {

    private var description by mutableStateOf("")
    private var includeDiag by mutableStateOf(true)
    private var working by mutableStateOf(false)
    private var lastZip: File? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = ComposeView(requireContext()).apply {
        setContent {
            FeedbackContent(
                description = description,
                onDescriptionChange = { description = it },
                includeDiag = includeDiag,
                onIncludeDiagChange = { includeDiag = it },
                working = working,
                onShare = ::sharePackage,
                onCopy = ::copySummary,
                onDismiss = { dismiss() },
            )
        }
    }

    private fun sharePackage() {
        if (working) return
        val text = description.trim()
        if (text.isBlank()) {
            requireContext().toastOnUi(R.string.feedback_no_description)
            return
        }
        working = true
        val zip = FeedbackDiagnostics.collectPackage(requireContext(), text, includeDiag)
        working = false
        if (zip == null) {
            requireContext().toastOnUi(R.string.feedback_package_failed)
            return
        }
        lastZip = zip
        runCatching { requireContext().share(zip, "application/zip") }
            .onFailure { requireContext().toastOnUi(R.string.feedback_share_failed) }
    }

    private fun copySummary() {
        if (working) return
        val text = description.trim()
        if (text.isBlank()) {
            requireContext().toastOnUi(R.string.feedback_no_description)
            return
        }
        runCatching {
            val zip = lastZip ?: if (includeDiag) {
                FeedbackDiagnostics.collectPackage(requireContext(), text, true)
            } else {
                null
            }
            lastZip = zip
            val summary = FeedbackDiagnostics.buildSummary(text, includeDiag, zip?.absolutePath)
            requireContext().sendToClip(summary)
        }.onFailure { requireContext().toastOnUi(R.string.feedback_copy_failed) }
    }
}

@Composable
private fun FeedbackContent(
    description: String,
    onDescriptionChange: (String) -> Unit,
    includeDiag: Boolean,
    onIncludeDiagChange: (Boolean) -> Unit,
    working: Boolean,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            BasicText(
                text = context.getString(R.string.feedback_title),
                style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 18.sp18()),
            )
            Spacer(Modifier.weight(1f))
            InkButton(
                text = context.getString(R.string.dialog_close),
                variant = InkButtonVariant.GHOST,
                onClick = onDismiss,
            )
        }

        BasicTextField(
            value = description,
            onValueChange = onDescriptionChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .height(120.dp),
            textStyle = TextStyle(color = ComponentTokens.textPrimary, fontSize = 14.sp14()),
            decorationBox = { inner ->
                if (description.isBlank()) {
                    BasicText(
                        text = context.getString(R.string.feedback_description_hint),
                        style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp14()),
                    )
                }
                inner()
            },
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        ) {
            InkSwitch(
                checked = includeDiag,
                enabled = true,
                onCheckedChange = onIncludeDiagChange,
                label = context.getString(R.string.feedback_include_diag),
            )
            Spacer(Modifier.width(12.dp))
            Column {
                BasicText(
                    text = context.getString(R.string.feedback_include_diag),
                    style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 14.sp14()),
                )
                BasicText(
                    text = context.getString(R.string.feedback_include_diag_summary),
                    style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 12.sp12()),
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            InkButton(
                text = context.getString(R.string.feedback_copy_summary),
                variant = InkButtonVariant.SECONDARY,
                modifier = Modifier.weight(1f),
                enabled = !working,
                onClick = onCopy,
            )
            InkButton(
                text = context.getString(R.string.feedback_share_package),
                modifier = Modifier.weight(1f),
                enabled = !working,
                onClick = onShare,
            )
        }
    }
}

private fun Int.sp18() = androidx.compose.ui.unit.TextUnit(this.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)
private fun Int.sp14() = androidx.compose.ui.unit.TextUnit(this.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)
private fun Int.sp12() = androidx.compose.ui.unit.TextUnit(this.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)
