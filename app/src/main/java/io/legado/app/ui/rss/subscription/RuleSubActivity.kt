package io.legado.app.ui.rss.subscription

import android.annotation.SuppressLint
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateListOf
import androidx.viewbinding.ViewBinding
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.BaseActivity
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.RuleSub
import io.legado.app.databinding.DialogRuleSubEditBinding
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.association.ImportBookSourceDialog
import io.legado.app.ui.association.ImportRssSourceDialog
import io.legado.app.ui.association.ImportReplaceRuleDialog
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 规则订阅（落文 Compose 壳宿主）。
 *
 * 订阅数据流 / 增删改 / 导入分流 / 排序回写的库操作原样保留，仍直接走 `ruleSubDao`；
 * 旧 RecyclerView + RuleSubAdapter 由 Compose 条目列表替换。编辑表单沿用旧 Alert 自定义视图
 * （`DialogRuleSubEditBinding` 保留在仓内，随旧布局批次一并回收）。类名与 Manifest 入口不变。
 */
class RuleSubActivity : BaseActivity<ViewBinding>() {

    override val isComposeContentView = true

    private val rulesState = mutableStateListOf<RuleSub>()

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        lifecycleScope.launch {
            appDb.ruleSubDao.flowAll().catch {
                AppLog.put("规则订阅界面获取数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).conflate().collect { list ->
                rulesState.clear()
                rulesState.addAll(list)
            }
        }
    }

    override fun renderCompose() {
        setContent {
            RuleSubScreen(
                rules = rulesState,
                addLabel = getString(R.string.add),
                onBack = { onBackPressedDispatcher.onBackPressed() },
                onAdd = ::addRuleSub,
                onOpen = ::openSubscription,
                onEdit = ::editSubscription,
                onDelete = ::delSubscription,
                onReorder = ::reorder,
            )
        }
    }

    private fun addRuleSub() {
        lifecycleScope.launch {
            val order = withContext(IO) { appDb.ruleSubDao.maxOrder + 1 }
            editSubscription(RuleSub(customOrder = order))
        }
    }

    private fun openSubscription(ruleSub: RuleSub) {
        when (ruleSub.type) {
            0 -> showDialogFragment(
                ImportBookSourceDialog(ruleSub.url)
            )
            1 -> showDialogFragment(
                ImportRssSourceDialog(ruleSub.url)
            )
            2 -> showDialogFragment(
                ImportReplaceRuleDialog(ruleSub.url)
            )
        }
    }

    @SuppressLint("SetTextI18n")
    private fun editSubscription(ruleSub: RuleSub) {
        alert(R.string.rule_subscription) {
            val alertBinding = DialogRuleSubEditBinding.inflate(layoutInflater).apply {
                if (ruleSub.type !in 0..<spType.count) {
                    ruleSub.type = 0
                }
                spType.setSelection(ruleSub.type)
                etName.setText(ruleSub.name)
                etUrl.setText(ruleSub.url)
                autoUpdate.isChecked = ruleSub.autoUpdate
                silentUpdate.isChecked = ruleSub.silentUpdate
                etUpdateInterval.setText(ruleSub.updateInterval.toString())
                etUpdateInterval.isEnabled = ruleSub.autoUpdate
                if (ruleSub.updateInterval > 0) {
                    silentUpdate.isEnabled = true
                }
                autoUpdate.setOnCheckedChangeListener { _, isChecked ->
                    if (isChecked && ruleSub.updateInterval == 0) {
                        etUpdateInterval.setText("24")
                    } else if (!isChecked) {
                        etUpdateInterval.setText("0")
                    }
                    etUpdateInterval.isEnabled = isChecked
                    silentUpdate.isEnabled = isChecked
                }
                etUpdateInterval.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                    }

                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    }

                    override fun afterTextChanged(s: Editable?) {
                        if (s.toString().toIntOrNull() == 0) {
                            silentUpdate.isChecked = false
                            autoUpdate.isChecked = false
                            silentUpdate.isEnabled = false
                        } else {
                            silentUpdate.isEnabled = true
                        }
                    }
                })
            }
            customView { alertBinding.root }
            okButton {
                lifecycleScope.launch {
                    ruleSub.type = alertBinding.spType.selectedItemPosition
                    ruleSub.name = alertBinding.etName.text?.toString() ?: ""
                    ruleSub.url = alertBinding.etUrl.text?.toString() ?: ""
                    ruleSub.autoUpdate = alertBinding.autoUpdate.isChecked
                    ruleSub.silentUpdate = alertBinding.silentUpdate.isChecked
                    val intervalText = alertBinding.etUpdateInterval.text?.toString()
                    ruleSub.updateInterval = if (intervalText.isNullOrEmpty()) {
                        0
                    } else {
                        intervalText.toIntOrNull() ?: 0
                    }
                    if (ruleSub.url.isBlank()) {
                        toastOnUi(getString(R.string.null_url))
                        return@launch
                    }
                    val rs = withContext(IO) {
                        appDb.ruleSubDao.findByUrl(ruleSub.url)
                    }
                    if (rs != null && rs.id != ruleSub.id) {
                        toastOnUi("${getString(R.string.url_already)}(${rs.name})")
                        return@launch
                    }
                    withContext(IO) {
                        appDb.ruleSubDao.insert(ruleSub)
                    }
                }
            }
            cancelButton()
        }
    }

    private fun delSubscription(ruleSub: RuleSub) {
        lifecycleScope.launch(IO) {
            appDb.ruleSubDao.delete(ruleSub)
        }
    }

    /** Compose 重排回调：交换后按位置重排 customOrder 并回写，等价旧 ItemTouchHelper 拖拽落盘。 */
    private fun reorder(from: Int, to: Int) {
        val moved = rulesState.toMutableList()
        if (from !in moved.indices || to !in moved.indices) return
        val item = moved.removeAt(from)
        moved.add(to, item)
        moved.forEachIndexed { index, ruleSub -> ruleSub.customOrder = index + 1 }
        rulesState.clear()
        rulesState.addAll(moved)
        lifecycleScope.launch(IO) {
            appDb.ruleSubDao.update(*moved.toTypedArray())
        }
    }
}
