package io.legado.app.ui.security

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import io.legado.app.model.ContentGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 落文 · 安全台宿主（R16）。
 *
 * 只承载 Compose 屏与状态装配；数据读写收口到 [SecurityRepository]。
 * 进入页面先聚合威胁档案 / 隔离台账；书源体检由用户手动触发，不在进入时批量跑。
 */
class SecurityConsoleActivity : AppCompatActivity() {

    private var state by mutableStateOf(ConsoleState(loading = true))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SecurityConsoleScreen(
                state = state,
                onBack = { finish() },
                onReload = ::reload,
                onRunScan = ::runScan,
                onWhitelist = ::addToWhitelist,
                onClean = ::confirmClean,
                onRestore = ::restore,
                onRevokeWhitelist = ::revokeWhitelist,
                onClearWhitelist = ::clearWhitelist,
                onAllowReview = ::allowReview,
                onDropReview = ::dropReview,
                onIgnoreReview = ::ignoreReview,
            )
        }
        reload()
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun reload() {
        lifecycleScope.launch {
            state = withContext(Dispatchers.IO) {
                runCatching {
                    ConsoleState(
                        loading = false,
                        threats = SecurityRepository.loadThreats(),
                        isolation = SecurityRepository.loadIsolation(),
                        scan = state.scan,
                        scanning = state.scanning,
                        onlyHighRisk = state.onlyHighRisk,
                        whitelist = SecurityRepository.loadWhitelist(),
                        reviews = SecurityRepository.loadReviewQueue(),
                    )
                }.getOrElse {
                    state.copy(loading = false, error = it.message ?: "安全台加载失败")
                }
            }
        }
    }

    private fun runScan() {
        if (state.scanning) return
        state = state.copy(scanning = true, error = null)
        lifecycleScope.launch {
            val scan = withContext(Dispatchers.IO) {
                runCatching { SecurityRepository.scanSources() }.getOrDefault(emptyList())
            }
            state = state.copy(scanning = false, scan = scan)
        }
    }

    private fun addToWhitelist(record: ThreatRecord) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { SecurityRepository.addToWhitelist(record) }
            reload()
        }
    }

    private fun confirmClean(record: ThreatRecord) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { SecurityRepository.confirmClean(record) }
            reload()
        }
    }

    private fun restore(entry: IsolationEntry) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { SecurityRepository.restore(entry) }
            reload()
        }
    }

    private fun revokeWhitelist(entry: ContentGate.WhitelistEntry) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                SecurityRepository.revokeWhitelist(ThreatKind.fromGateKind(entry.kind), entry.key)
            }
            reload()
        }
    }

    private fun clearWhitelist() {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { SecurityRepository.clearWhitelist() }
            reload()
        }
    }

    private fun allowReview(entry: ReviewQueueEntry) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { SecurityRepository.allowReview(entry) }
            reload()
        }
    }

    private fun dropReview(entry: ReviewQueueEntry) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { SecurityRepository.dropReview(entry) }
            reload()
        }
    }

    private fun ignoreReview(entry: ReviewQueueEntry) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { SecurityRepository.ignoreReview(entry) }
            reload()
        }
    }
}
