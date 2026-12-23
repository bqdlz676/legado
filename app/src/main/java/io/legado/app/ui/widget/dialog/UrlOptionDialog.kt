package io.legado.app.ui.widget.dialog

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import io.legado.app.R
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.ui.components.dialog.UrlOptionState
import io.legado.app.utils.GSON
import io.legado.app.utils.setLayout

/**
 * Url 选项编辑弹窗（旧 `dialog_url_option_edit.xml` / `DialogUrlOptionEditBinding`
 * 链已替换为 Compose [UrlOptionDialog]）。
 *
 * 对外口径保留：`Context, (String) -> Unit` 构造签名不变；确定时整表序列化为 JSON 回传
 * `success`，与旧 `GSON.toJson(getUrlOption())` 一致；初始表单为空（旧链路同样不回填）。
 * 已知缺口：旧 method / charset 两框的下拉建议值（POST/GET、[AppConst.charsets]）在 Compose
 * 组件内无下拉槽位，本批保留纯文本输入，未在宿主伪造下拉按钮。
 */
class UrlOptionDialog(context: Context, private val success: (String) -> Unit) : Dialog(context) {

    private val state = mutableStateOf(
        UrlOptionState(
            useWebView = false,
            method = "",
            charset = "",
            headers = "",
            body = "",
            retry = "",
            type = "",
            webJs = "",
            js = "",
            bodyJs = "",
            dnsIp = "",
        )
    )

    override fun onStart() {
        super.onStart()
        setLayout(1f, ViewGroup.LayoutParams.MATCH_PARENT)
        window?.setBackgroundDrawableResource(R.color.transparent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(
            ComposeView(context).apply {
                setContent {
                    val current by state
                    io.legado.app.ui.components.dialog.UrlOptionDialog(
                        state = current,
                        onUpdate = { state.value = it },
                        onOk = {
                            val option = AnalyzeUrl.UrlOption().apply {
                                useWebView(current.useWebView)
                                setMethod(current.method)
                                setCharset(current.charset)
                                setHeaders(current.headers)
                                setBody(current.body)
                                setRetry(current.retry)
                                setType(current.type)
                                setWebJs(current.webJs)
                                setJs(current.js)
                                setBodyJs(current.bodyJs)
                                setDnsIp(current.dnsIp)
                            }
                            success.invoke(GSON.toJson(option))
                            dismiss()
                        },
                        onDismiss = { dismiss() },
                    )
                }
            }
        )
    }

}
