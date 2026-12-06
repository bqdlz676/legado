package io.legado.app.ui.login

import android.os.Bundle
import androidx.activity.viewModels
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.components.ComponentTokens

/**
 * 落文 · 登录入口 Activity（C8 Compose 自绘壳）。
 *
 * 旧实现为 `VMBaseActivity` + `activity_source_login.xml` Fragment 容器；迁移后壳只做路由与生命周期：
 * - 有登录表单 → [SourceLoginDialog]（Compose 表单弹窗）；
 * - 仅 WebView 登录 → [WebViewLoginScreen] 内嵌池化 WebView。
 *
 * 保留 AppCompatActivity 宿主仅为承接共享 JS 桥 [SourceLoginJsExtensions] 的历史类型契约；
 * 壳内无 XML / Binding / View 编排。
 */
class SourceLoginActivity : AppCompatActivity() {

    private val viewModel by viewModels<SourceLoginViewModel>()

    private sealed interface Mode {
        data object Loading : Mode
        data object Form : Mode
        data object WebView : Mode
    }

    private var mode by mutableStateOf<Mode>(Mode.Loading)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel.initData(
            intent,
            success = { source ->
                mode = if (source.hasLoginForm()) Mode.Form else Mode.WebView
                if (mode == Mode.Form) {
                    SourceLoginDialog().show(supportFragmentManager, "SourceLoginDialog")
                }
            },
            error = { finish() },
        )
        setContent {
            Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                when (mode) {
                    Mode.Loading -> androidx.compose.foundation.text.BasicText(
                        getString(R.string.loading),
                        style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 14.sp),
                    )

                    Mode.Form -> Unit
                    Mode.WebView -> WebViewLoginScreen(viewModel)
                }
            }
        }
    }

}
