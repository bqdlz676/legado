package io.legado.app.ui.book.import.remote

import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.Toolbar
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.data.entities.Server
import io.legado.app.data.entities.rule.RowUi
import io.legado.app.databinding.DialogWebdavServerBinding
import io.legado.app.lib.theme.primaryColor
import io.legado.app.ui.components.dialog.DialogTextField
import io.legado.app.utils.GSON
import io.legado.app.utils.applyTint
import io.legado.app.utils.setLayout
import io.legado.app.utils.viewbindingdelegate.viewBinding
import org.json.JSONObject

/**
 * WebDAV 服务器配置弹窗。
 *
 * 口径：服务器名 / 类型选择仍走旧 [DialogWebdavServerBinding]；url / username / password 三行
 * 旧 `item_source_edit.xml` 已退役，改由共享 Compose 行件 [DialogTextField] 渲染，
 * 业务链路（读配置、回填、保存）只搬调用不改实现。
 */
class ServerConfigDialog() : BaseDialogFragment(R.layout.dialog_webdav_server, true),
    Toolbar.OnMenuItemClickListener {

    constructor(id: Long) : this() {
        arguments = Bundle().apply {
            putLong("id", id)
        }
    }

    private val binding by viewBinding(DialogWebdavServerBinding::bind)
    private val viewModel by viewModels<ServerConfigViewModel>()

    private val webDavServerUi = listOf(
        RowUi("url"),
        RowUi("username"),
        RowUi("password", RowUi.Type.password)
    )

    /** 回填到保存链路上的配置键值；Compose 行件改写时同步回写本图。 */
    private val webDavConfig = LinkedHashMap<String, String>()

    override fun onStart() {
        super.onStart()
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        binding.toolBar.setBackgroundColor(primaryColor)
        binding.toolBar.inflateMenu(R.menu.server_config)
        binding.toolBar.menu.applyTint(requireContext())
        binding.toolBar.setOnMenuItemClickListener(this)
        viewModel.init(arguments?.getLong("id")) {
            upConfigView(viewModel.mServer)
        }
    }

    override fun onMenuItemClick(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.menu_save -> getServer().let {
                viewModel.save(it) {
                    dismissAllowingStateLoss()
                }
            }
        }
        return true
    }

    private fun upConfigView(server: Server?) {
        binding.etName.setText(server?.name)
        binding.spType.setSelection(
            when (server?.type) {
                else -> 0
            }
        )
        when (server?.type) {
            else -> upWebDavServerUi(server?.getConfigJsonObject())
        }
    }

    private fun upWebDavServerUi(config: JSONObject?) {
        webDavConfig.clear()
        webDavServerUi.forEach { rowUi ->
            webDavConfig[rowUi.name] = config?.optString(rowUi.name).orEmpty()
        }
        binding.flexbox.removeAllViews()
        val rows = webDavServerUi.map { rowUi ->
            RowState(
                name = rowUi.name,
                password = rowUi.type == RowUi.Type.password,
                value = mutableStateOf(webDavConfig[rowUi.name].orEmpty()),
            )
        }
        binding.flexbox.addView(
            ComposeView(requireContext()).apply {
                setContent {
                    Column(modifier = androidx.compose.ui.Modifier.fillMaxWidth()) {
                        rows.forEach { row ->
                            DialogTextField(
                                label = row.name,
                                hint = "",
                                value = row.value,
                                onValueChange = { row.value = it; webDavConfig[row.name] = it },
                                singleLine = true,
                                visualTransformation = if (row.password) {
                                    PasswordVisualTransformation()
                                } else {
                                    VisualTransformation.None
                                },
                            )
                        }
                    }
                }
            }
        )
    }

    private fun getServer(): Server {
        val server = viewModel.mServer?.copy() ?: Server()
        server.name = binding.etName.text.toString()
        server.type = when (binding.spType.selectedItemPosition) {
            else -> Server.TYPE.WEBDAV
        }
        server.config = when (server.type) {
            else -> GSON.toJson(getWebDavConfig())
        }
        return server
    }

    private fun getWebDavConfig(): HashMap<String, String> {
        val data = hashMapOf<String, String>()
        webDavServerUi.forEach { rowUi ->
            data[rowUi.name] = webDavConfig[rowUi.name].orEmpty()
        }
        return data
    }

    private class RowState(
        val name: String,
        val password: Boolean,
        value: androidx.compose.runtime.MutableState<String>,
    ) {
        var value by value
    }

}
