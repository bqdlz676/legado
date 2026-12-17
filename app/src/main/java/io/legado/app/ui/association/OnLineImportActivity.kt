package io.legado.app.ui.association

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentActivity
import io.legado.app.R
import io.legado.app.ui.autoTask.ImportAutoTaskDialog
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant

/**
 * 网络一键导入（路由壳，C5 重写）。
 * 格式: legado://import/{path}?src={url}
 * 旧宿主基类 / 视图绑定 / 旧式对话框包装移除；类型判定 / 抓取 / 落库归 [OnLineImportViewModel]。
 */
class OnLineImportActivity : FragmentActivity() {

    // 父类 FragmentActivity 没有 open viewModel 可覆写；去掉 override，按既有 Activity 口径私有委托。
    private val viewModel by viewModels<OnLineImportViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        var readConfigPending by mutableStateOf<ByteArray?>(null)
        var result by mutableStateOf<Pair<String, String>?>(null)

        viewModel.successLive.observe(this) {
            if (supportFragmentManager.fragments.any { fragment -> fragment is DialogFragment }) {
                return@observe
            }
            when (it.first) {
                "bookSource" -> showDialog(ImportBookSourceDialog(it.second, true))
                "rssSource" -> showDialog(ImportRssSourceDialog(it.second, true))
                "replaceRule" -> showDialog(ImportReplaceRuleDialog(it.second, true))
                "highlightRule" -> showDialog(ImportHighlightRuleDialog(it.second, true))
                "httpTts" -> showDialog(ImportHttpTtsDialog(it.second, true))
                "theme" -> showDialog(ImportThemeDialog(it.second, true))
                "txtRule" -> showDialog(ImportTxtTocRuleDialog(it.second, true))
                "dictRule" -> showDialog(ImportDictRuleDialog(it.second, true))
                "autoTask" -> showDialog(ImportAutoTaskDialog(it.second, true))
                "bookshelf" -> {
                    startActivity(
                        Intent(this, FileAssociationActivity::class.java)
                            .setAction(Intent.ACTION_VIEW).setData(Uri.parse(it.second))
                    )
                    finish()
                }

                "readConfig" -> result = getString(R.string.success) to it.second
            }
        }
        viewModel.readConfigLive.observe(this) { bytes ->
            if (bytes != null) readConfigPending = bytes
        }
        viewModel.errorLive.observe(this) { msg ->
            result = getString(R.string.error) to msg
        }

        setContentView(ComposeView(this).apply {
            setContent {
                val pending = readConfigPending
                val outcome = result
                Box(
                    Modifier.fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        pending != null -> Column(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            BasicText(
                                getString(R.string.import_str),
                                style = TextStyle(
                                    color = ComponentTokens.textPrimary,
                                    fontSize = 17.sp,
                                    fontFamily = InkFonts.composeTitleFamily,
                                ),
                            )
                            BasicText(
                                getString(R.string.confirm_read_config_import),
                                style = TextStyle(
                                    color = ComponentTokens.textSecondary,
                                    fontSize = 14.sp,
                                    fontFamily = InkFonts.composeFamily,
                                ),
                            )
                            InkButton(
                                getString(R.string.ok),
                                {
                                    viewModel.importReadConfig()
                                    readConfigPending = null
                                },
                                variant = InkButtonVariant.PRIMARY,
                            )
                            InkButton(
                                getString(R.string.cancel),
                                {
                                    viewModel.cancelReadConfigImport()
                                    finish()
                                },
                                variant = InkButtonVariant.GHOST,
                            )
                        }

                        outcome != null -> Column(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            BasicText(
                                outcome.first,
                                style = TextStyle(
                                    color = ComponentTokens.textPrimary,
                                    fontSize = 17.sp,
                                    fontFamily = InkFonts.composeTitleFamily,
                                ),
                            )
                            BasicText(
                                outcome.second,
                                style = TextStyle(
                                    color = ComponentTokens.textSecondary,
                                    fontSize = 14.sp,
                                    fontFamily = InkFonts.composeFamily,
                                ),
                            )
                            InkButton(
                                getString(R.string.ok),
                                { finish() },
                                variant = InkButtonVariant.PRIMARY,
                            )
                        }

                        else -> BasicText(
                            "解析中…",
                            style = TextStyle(
                                color = ComponentTokens.textTertiary,
                                fontSize = 14.sp,
                                fontFamily = InkFonts.composeFamily,
                            ),
                        )
                    }
                }
            }
        })

        if (viewModel.intentHandled) return
        viewModel.intentHandled = true
        intent.data?.let { uri ->
            val url = uri.getQueryParameter("src")
            if (url.isNullOrEmpty()) {
                finish()
                return
            }
            when (uri.path) {
                "/bookSource" -> showDialog(ImportBookSourceDialog(url, true))
                "/rssSource" -> showDialog(ImportRssSourceDialog(url, true))
                "/replaceRule" -> showDialog(ImportReplaceRuleDialog(url, true))
                "/textTocRule" -> showDialog(ImportTxtTocRuleDialog(url, true))
                "/httpTTS" -> showDialog(ImportHttpTtsDialog(url, true))
                "/dictRule" -> showDialog(ImportDictRuleDialog(url, true))
                "/theme" -> showDialog(ImportThemeDialog(url, true))
                "/autoTask" -> showDialog(ImportAutoTaskDialog(url, true))
                "/auto" -> viewModel.determineType(url)
                "/readConfig" -> viewModel.getReadConfig(url)
                "/addToBookshelf" -> showDialog(AddToBookshelfDialog(url, true))
                "/importonline" -> when (uri.host) {
                    "booksource" -> showDialog(ImportBookSourceDialog(url, true))
                    "rsssource" -> showDialog(ImportRssSourceDialog(url, true))
                    "replace" -> showDialog(ImportReplaceRuleDialog(url, true))
                    else -> viewModel.determineType(url)
                }

                else -> viewModel.determineType(url)
            }
        }
    }

    private fun showDialog(dialog: DialogFragment) {
        dialog.show(supportFragmentManager, dialog::class.simpleName)
    }
}
