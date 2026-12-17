package io.legado.app.ui.association

import android.content.DialogInterface
import android.net.Uri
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.activityViewModels
import io.legado.app.R
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.utils.FileDoc

/**
 * 落文 · 书架 / 备份导入确认弹窗（Compose 自绘壳，C5 重写）。
 * 保留旧构造口径与 onDismiss 收尾逻辑；导入执行归 [FileAssociationViewModel]。
 */
class ImportDataDialog() : DialogFragment() {

    constructor(type: String, source: String) : this() {
        arguments = Bundle().apply {
            putString("type", type)
            putString("source", source)
        }
    }

    private val viewModel by activityViewModels<FileAssociationViewModel>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val type = requireArguments().getString("type").orEmpty()
        val source = requireArguments().getString("source").orEmpty()
        val backup = type == "backup"

        return ComposeView(requireContext()).apply {
            setContent {
                // remember / rememberLiveDataState 是 @Composable，只能在 setContent 的 Composable 作用域内调用。
                val name = remember(source) {
                    runCatching { FileDoc.fromUri(Uri.parse(source), false).name }.getOrNull() ?: source
                }
                val importing by rememberLiveDataState(viewModel.importingData, false)
                val imported by rememberLiveDataState(viewModel.importedData, false)
                LaunchedEffect(imported) {
                    if (imported) dismissAllowingStateLoss()
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    BasicText(
                        if (backup) getString(R.string.restore_confirmation)
                        else getString(R.string.import_bookshelf),
                        style = TextStyle(
                            color = ComponentTokens.textPrimary,
                            fontSize = 17.sp,
                            fontFamily = InkFonts.composeTitleFamily,
                        ),
                    )
                    BasicText(
                        if (backup) "$name\n${getString(R.string.restore_message)}" else name,
                        style = TextStyle(
                            color = ComponentTokens.textSecondary,
                            fontSize = 14.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        InkButton(
                            getString(R.string.cancel),
                            { dismissAllowingStateLoss() },
                            variant = InkButtonVariant.GHOST,
                            enabled = !importing,
                        )
                        Spacer(Modifier.width(8.dp))
                        InkButton(
                            if (importing) getString(R.string.importing) else getString(R.string.ok),
                            { viewModel.importData(type, source) },
                            variant = InkButtonVariant.PRIMARY,
                            enabled = !importing,
                        )
                    }
                }
            }
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        if (activity?.isChangingConfigurations != true) activity?.finish()
    }
}
