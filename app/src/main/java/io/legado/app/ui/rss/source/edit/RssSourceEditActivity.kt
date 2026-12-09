package io.legado.app.ui.rss.source.edit

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.base.VMBaseActivity
import io.legado.app.data.entities.RssSource
import io.legado.app.databinding.ActivityRssSourceEditBinding
import io.legado.app.ui.qrcode.QrCodeResult
import io.legado.app.ui.rss.source.edit.ink.RssSourceEditShell
import io.legado.app.utils.viewbindingdelegate.viewBinding

/**
 * 订阅源编辑（落文 Compose 表单壳宿主）。
 *
 * 源加载 / 粘贴 / 二维码导入 / 落库仍走 [RssSourceEditViewModel]；本类只替换旧规则编辑器
 * 与代码键盘浮层。规则字段的高阶编辑（JS 库、注入 / 预载脚本、起始页 HTML / 样式 / 脚本、
 * 并发限频、Cookie、登录规则、样式定制等）沿用旧编辑器，本轮 Compose 表单未复刻（见报告）。
 */
class RssSourceEditActivity : VMBaseActivity<ActivityRssSourceEditBinding, RssSourceEditViewModel>() {

    override val binding by viewBinding(ActivityRssSourceEditBinding::inflate)
    override val viewModel by viewModels<RssSourceEditViewModel>()

    private var sourceState by mutableStateOf<RssSource?>(null)

    private val qrCodeResult = registerForActivityResult(QrCodeResult()) {
        it?.let { text ->
            viewModel.importSource(text) { source -> sourceState = source }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        viewModel.initData(intent) {
            sourceState = viewModel.rssSource
        }
        setContent {
            RssSourceEditShell(
                source = sourceState,
                onSave = { edited ->
                    viewModel.save(edited) { finish() }
                },
                onPaste = {
                    viewModel.pasteSource { source -> sourceState = source }
                },
                onImport = { qrCodeResult.launch() },
                onBack = { finish() },
            )
        }
    }
}
