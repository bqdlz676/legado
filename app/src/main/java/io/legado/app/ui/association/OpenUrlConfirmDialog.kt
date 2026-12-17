package io.legado.app.ui.association

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.utils.toastOnUi
import splitties.init.appCtx

/**
 * 落文 · 外链跳转确认弹窗（Compose 自绘壳，C5 重写）。
 * 保留旧构造口径与跳转 / 禁用 / 删除来源逻辑；旧工具栏 / 视图绑定 / 旧式控件全部移除。
 */
class OpenUrlConfirmDialog() : DialogFragment() {

    constructor(
        uri: String,
        mimeType: String?,
        sourceOrigin: String? = null,
        sourceName: String? = null,
        sourceType: Int
    ) : this() {
        arguments = Bundle().apply {
            putString("uri", uri)
            putString("mimeType", mimeType)
            putString("sourceOrigin", sourceOrigin)
            putString("sourceName", sourceName)
            putInt("sourceType", sourceType)
        }
    }

    val viewModel by viewModels<OpenUrlConfirmViewModel>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val arguments = arguments ?: return ComposeView(requireContext())
        viewModel.initData(arguments)
        if (viewModel.uri.isBlank()) {
            dismiss()
            return ComposeView(requireContext())
        }
        return ComposeView(requireContext()).apply {
            setContent {
                var confirmDelete by remember { mutableStateOf(false) }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(
                            viewModel.sourceName.ifBlank { getString(R.string.draw) },
                            style = TextStyle(
                                color = ComponentTokens.textSecondary,
                                fontSize = 13.sp,
                                fontFamily = InkFonts.composeFamily,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        InkButton(
                            "禁用来源",
                            { viewModel.disableSource { dismiss() } },
                            variant = InkButtonVariant.GHOST,
                        )
                        Spacer(Modifier.width(4.dp))
                        InkButton(
                            "删除来源",
                            { confirmDelete = true },
                            variant = InkButtonVariant.GHOST,
                        )
                    }
                    BasicText(
                        "正在请求跳转链接/应用，是否跳转？",
                        style = TextStyle(
                            color = ComponentTokens.textPrimary,
                            fontSize = 15.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                    if (confirmDelete) {
                        BasicText(
                            getString(R.string.sure_del) + "\n" + viewModel.sourceName,
                            style = TextStyle(
                                color = ComponentTokens.textTertiary,
                                fontSize = 13.sp,
                                fontFamily = InkFonts.composeFamily,
                            ),
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (confirmDelete) {
                            InkButton(
                                "取消",
                                { confirmDelete = false },
                                variant = InkButtonVariant.GHOST,
                            )
                            Spacer(Modifier.width(8.dp))
                            InkButton(
                                "确认删除",
                                { viewModel.deleteSource { dismiss() } },
                                variant = InkButtonVariant.PRIMARY,
                            )
                        } else {
                            InkButton(
                                getString(R.string.cancel),
                                { dismiss() },
                                variant = InkButtonVariant.GHOST,
                            )
                            Spacer(Modifier.width(8.dp))
                            InkButton(
                                "跳转",
                                { openUrl(); dismiss() },
                                variant = InkButtonVariant.PRIMARY,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun openUrl() {
        try {
            val uri = viewModel.uri.toUri()
            val mimeType = viewModel.mimeType
            val targetIntent = Intent(Intent.ACTION_VIEW).apply {
                if (!mimeType.isNullOrBlank()) {
                    setDataAndType(uri, mimeType)
                } else {
                    data = uri
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (targetIntent.resolveActivity(appCtx.packageManager) != null) {
                startActivity(targetIntent)
            } else {
                toastOnUi(R.string.can_not_open)
            }
        } catch (e: Exception) {
            AppLog.put("打开链接失败", e, true)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        activity?.finish()
    }
}
