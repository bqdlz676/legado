package io.legado.app.ui.rss.source.edit

import android.os.Bundle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.viewbinding.ViewBinding
import io.legado.app.base.BaseActivity
import io.legado.app.data.entities.RssSource
import io.legado.app.ui.qrcode.QrCodeResult
import io.legado.app.ui.rss.source.debug.RssSourceDebugActivity
import io.legado.app.ui.rss.source.edit.ink.RssSourceEditShell
import io.legado.app.utils.startActivity

/**
 * 订阅源编辑（落文 Compose 表单壳宿主）。
 *
 * 走 [BaseActivity] 双路分派：[isComposeContentView] = true，根视图由 [renderCompose] 的
 * `setContent` 装配。源加载 / 粘贴 / 二维码导入 / 落库仍走 [RssSourceEditViewModel]；本类只
 * 替换旧规则编辑器与代码键盘浮层。规则字段的高阶编辑（JS 库、注入 / 预载脚本、起始页 HTML /
 * 样式 / 脚本、并发限频、Cookie、登录规则、样式定制等）沿用旧编辑器，本轮 Compose 表单未复刻
 * （见报告）。
 */
class RssSourceEditActivity : BaseActivity<ViewBinding>() {

    override val isComposeContentView = true

    private val viewModel by viewModels<RssSourceEditViewModel>()

    private var sourceState by mutableStateOf<RssSource?>(null)

    private val qrCodeResult = registerForActivityResult(QrCodeResult()) {
        it?.let { text ->
            viewModel.importSource(text) { source -> sourceState = source }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        // 返回键收口到本宿主：先经过 Activity 回调再 finish，不把返回处理漏给系统默认路径，
        // 与其它编辑宿主同一 lifecycle 契约；草稿脏态离场确认待 Compose 表单状态上提后补（见报告缺口表）。
        onBackPressedDispatcher.addCallback(this) { finish() }
        viewModel.initData(intent) {
            sourceState = viewModel.rssSource
        }
    }

    override fun renderCompose() {
        setContent {
            RssSourceEditShell(
                source = sourceState,
                onSave = { edited ->
                    viewModel.save(edited) { finish() }
                },
                onDebug = { edited ->
                    // 承接旧编辑器菜单「调试源」：先落库再拉起调试页，extra 键为源地址（与旧版 "key" 口径一致）。
                    viewModel.save(edited) { saved ->
                        startActivity<RssSourceDebugActivity> {
                            putExtra("key", saved.sourceUrl)
                        }
                    }
                },
                onPaste = {
                    viewModel.pasteSource { source -> sourceState = source }
                },
                onImport = { qrCodeResult.launch(null) },
                onBack = { finish() },
            )
        }
    }
}
