package io.legado.app.ui.rss.subscription

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.R
import io.legado.app.base.BaseActivity
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.RuleSub
import io.legado.app.databinding.ActivityRuleSubBinding
import io.legado.app.databinding.DialogRuleSubEditBinding
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.association.ImportBookSourceDialog
import io.legado.app.ui.association.ImportReplaceRuleDialog
import io.legado.app.ui.association.ImportRssSourceDialog
import io.legado.app.ui.rss.subscription.ink.RuleSubShell
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 规则订阅（落文 Compose 书卷壳宿主）。
 *
 * 规则订阅的增删改 / 导入分流仍直接走 `ruleSubDao`；本类只替换旧 RecyclerView。编辑弹窗
 * 沿用旧 Alert 表单（规则字段较多，本轮 Compose 未复刻），拖拽排序回写 [upOrder] 保留。
 */
class RuleSubActivity : BaseActivity<ActivityRuleSubBinding>() {

    override val binding by viewBinding(ActivityRuleSubBinding::inflate)

    private val subsState = mutableStateListOf<RuleSub>()
    private var groups by mutableStateOf(emptyList<String>())

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        lifecycleScope.launch {
            appDb.ruleSubDao.flowAll().catch {
                AppLog.put("规则订阅界面获取数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).conflate().collect { list ->
                subsState.clear()
                subsState.addAll(list)
            }
        }
        setContent {
            RuleSubShell(
                subs = subsState,
                onAdd = ::addRuleSub,
                onOpen = ::openSubscription,
                onEdit = ::editSubscription,
                onDelete = ::delSubscription,
            )
        }
    }

    private fun addRuleSub() {
        lifecycleScope.launch {
            val order = appDb.ruleSubDao.maxOrder + 1
            editSubscription(RuleSub(customOrder = order))
        }
    }

    private fun openSubscription(ruleSub: RuleSub) {
        when (ruleSub.type) {
            0 -> showDialogFragment(ImportBookSourceDialog(ruleSub.url))
            1 -> showDialogFragment(ImportRssSourceDialog(ruleSub.url))
            2 -> showDialogFragment(ImportReplaceRuleDialog(ruleSub.url))
        }
    }

    private fun editSubscription(ruleSub: RuleSub) {
        alert(R.string.rule_subscription) {
            val alertBinding = DialogRuleSubEditBinding.inflate(layoutInflater).apply {
                if (ruleSub.type !in 0 until spType.count) ruleSub.type = 0
                spType.setSelection(ruleSub.type)
                etName.setText(ruleSub.name)
                etUrl.setText(ruleSub.url)
                autoUpdate.isChecked = ruleSub.autoUpdate
                silentUpdate.isChecked = ruleSub.silentUpdate
                etUpdateInterval.setText(ruleSub.updateInterval.toString())
                etUpdateInterval.isEnabled = ruleSub.autoUpdate
                if (ruleSub.updateInterval > 0) silentUpdate.isEnabled = true
                autoUpdate.setOnCheckedChangeListener { _, isChecked ->
                    if (isChecked && ruleSub.updateInterval == 0) etUpdateInterval.setText("24")
                    else if (!isChecked) etUpdateInterval.setText("0")
                    etUpdateInterval.isEnabled = isChecked
                    silentUpdate.isEnabled = isChecked
                }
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
                    ruleSub.updateInterval = intervalText?.toIntOrNull() ?: 0
                    if (ruleSub.url.isBlank()) {
                        toastOnUi(getString(R.string.null_url))
                        return@launch
                    }
                    val rs = withContext(IO) { appDb.ruleSubDao.findByUrl(ruleSub.url) }
                    if (rs != null && rs.id != ruleSub.id) {
                        toastOnUi("${getString(R.string.url_already)}(${rs.name})")
                        return@launch
                    }
                    withContext(IO) { appDb.ruleSubDao.insert(ruleSub) }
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

    /** 拖拽排序回写：旧 ItemTouchHelper 解绑后，顺序修正入口保留。 */
    private fun upOrder() {
        lifecycleScope.launch(IO) {
            val sourceSubs = appDb.ruleSubDao.all
            for ((index, ruleSub) in sourceSubs.withIndex()) {
                ruleSub.customOrder = index + 1
            }
            appDb.ruleSubDao.update(*sourceSubs.toTypedArray())
        }
    }
}
