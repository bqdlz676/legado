package io.legado.app.ui.lexicon.reward

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.fragment.app.FragmentActivity

/**
 * 开放考据（悬赏）宿主骨架。
 *
 * 列表编排归 [RewardScreen]，提交表单归 [RewardSubmissionSheet]，数据主控归 [RewardViewModel]；
 * reader 只读装配与出站箱落盘均在 VM / Store 内完成，本件不碰 assets 台账 / 主表 / manifest。
 * manifest 注册与导航入口接线随后续批次补登（本轮为界面骨架，不改 Manifest）。
 */
class RewardHostActivity : FragmentActivity() {

    private val viewModel: RewardViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val state by viewModel.uiState.collectAsState()
            val draftTarget = remember { mutableStateOf<RewardItem?>(null) }

            RewardScreen(
                state = state,
                items = viewModel.visibleItems(),
                domains = viewModel.availableDomains(),
                onBack = { finish() },
                onQueryChange = viewModel::setQuery,
                onDomainChange = viewModel::setDomain,
                onRetry = viewModel::retry,
                onOpenSubmit = { draftTarget.value = it },
            )

            draftTarget.value?.let { target ->
                RewardSubmissionSheet(
                    target = target,
                    onDismiss = { draftTarget.value = null },
                    onSubmit = { claimant, sourceLocation, excerpt ->
                        if (viewModel.submit(target, claimant, sourceLocation, excerpt)) {
                            draftTarget.value = null
                        }
                    },
                )
            }
        }
    }
}
