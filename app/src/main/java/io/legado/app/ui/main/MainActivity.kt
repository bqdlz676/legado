@file:Suppress("DEPRECATION")

package io.legado.app.ui.main

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.BuildConfig
import io.legado.app.R
import io.legado.app.constant.EventBus
import io.legado.app.constant.PreferKey
import io.legado.app.data.entities.Book
import io.legado.app.help.SourceSharePassphrase
import io.legado.app.help.SourceSharePassphraseImportPolicy
import io.legado.app.help.book.BookHelp
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.storage.Backup
import io.legado.app.lib.permission.Permissions
import io.legado.app.lib.permission.PermissionsCompat
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.autoTask.ImportAutoTaskDialog
import io.legado.app.ui.association.ImportBookSourceDialog
import io.legado.app.ui.association.ImportDictRuleDialog
import io.legado.app.ui.association.ImportHttpTtsDialog
import io.legado.app.ui.association.ImportReplaceRuleDialog
import io.legado.app.ui.association.ImportRssSourceDialog
import io.legado.app.ui.association.ImportTxtTocRuleDialog
import io.legado.app.ui.main.bookshelf.ShelfSearchHandoff
import io.legado.app.ui.main.shell.MainShell
import io.legado.app.ui.main.shell.ShellRestorePolicy
import io.legado.app.ui.main.shell.ShellTab
import io.legado.app.ui.main.shell.rememberMainShellState
import io.legado.app.ui.onboarding.OnboardingActivity
import io.legado.app.ui.onboarding.PrivacyConsentActivity
import io.legado.app.ui.components.motion.LocalReduceMotion
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.model.SkinId
import io.legado.app.ui2.skin.spec.SkinRegistry
import io.legado.app.utils.clearClip
import io.legado.app.utils.getClipText
import io.legado.app.utils.observeEvent
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val NOTIFICATION_PROMPT_DELAY_MS = 450L
private const val PERMISSION_PROMPT_PREFS = "permission_prompt"
private const val KEY_NOTIFICATION_ASKED = "notification_asked"

/**
 * 落文 · 主壳宿主（B2）。
 *
 * 〔壳口径〕界面层全部由 Compose 主壳 [MainShell] 承接：三槽导航（书架 / 发现 / 设置）、
 * 磨砂底栏、槽位转场动画；本类只保留宿主职责——壳态挂载、返回 / 退出判定、口令导入、
 * 目录刷新观察者、销毁兜底。旧 ViewPager + Material BottomNavigationView 编排随本提交迁出，
 * 旧 Fragment / XML / 菜单物理清退归 B9 旧面清退批次（A3 先接后删）。
 *
 * 〔能力归属〕书源 / 书籍 / 备份能力仍在 [MainViewModel] 与对应业务域；壳内不读业务数据，
 * 能力迁出壳类归后续批次（见实现报告挂账条目）。
 */
@Suppress("PrivatePropertyName")
class MainActivity : AppCompatActivity(), MainViewModel.CallBack {

    private val viewModel: MainViewModel by viewModels()

    /** 双击退出间隔（ms）。 */
    private val exitInterval = EXIT_INTERVAL_MS
    private var exitTime: Long = 0

    /** 书架未读角标计数（LiveData 推送落点；壳内只显示，数据归书架域）。 */
    private var badgeCount by mutableStateOf(0)

    /** Activity 侧下发的目标槽位；仅活进程内显式请求（newIntent 检索改道）才同步进壳态。 */
    private var requestedTab: ShellTab = ShellTab.BOOKSHELF

    /**
     * 宿主显式请求代次（O1 恢复顺序锁）：0 = 首 composition，不覆盖 rememberSaveable 恢复态；
     * 活进程内 [switchTab] 自增后，同步回路才允许把请求槽位切进壳态。
     */
    private var shellRequestGeneration by mutableStateOf(0)

    /** 壳面刷新闸：偏好 / 菜单事件到达后自增，驱动重组重算可见槽位。 */
    private var shellRevision by mutableStateOf(0)

    private var lastPassphraseText: String? = null
    private var pendingPassphraseRead = false
    private var passphraseReadGeneration = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 隐私同意闸：未同意（或政策版本升高）先落同意页，不进主壳；同意完成由同意页回跳本页，
        // 再走下方 onboardingSeen 引导判定。读偏好失败按未同意兜底，不崩、不死循环。
        if (!AppConfig.privacyConsentAgreed) {
            startActivity(Intent(this, PrivacyConsentActivity::class.java))
            finish()
            return
        }
        // 首启三步速览：未看过先落引导页；引导完成回写偏好后再进主壳。启动动画收口链路不在此拦截。
        if (!AppConfig.onboardingSeen) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }
        // 偏好默认槽先对照可见槽位集合钳制：默认发现但发现页被关时落到首个可见槽，不落隐藏槽。
        requestedTab = ShellRestorePolicy.clampToVisible(
            ShellTab.initialTab(AppConfig.defaultHomePage),
            visibleTabs(),
        )
        // D-10 全局边到边：壳根统一开 edge-to-edge，内容区安全区由 MainShell / 底栏分层补 padding。
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            shellRevision // 事件到达后驱动重组，重算可见槽位 / 角标
            // 皮肤宿主：全 App 只在壳根注入一次 LocalSkin；未选过皮肤时为空串，由注册表回落绢帛墨金。
            val skin = SkinRegistry.byId(SkinId(AppConfig.uiSkinId))
            SkinProvider(skin = skin) {
            // D-4 减少动效单点注入：系统档 OR 皮肤 reduced 档，组件经 LocalReduceMotion 读取。
            CompositionLocalProvider(LocalReduceMotion provides (reduceMotion() || LocalSkin.current.motion.reduced)) {
            val state = rememberMainShellState(initialTab = requestedTab, visibleTabs = visibleTabs())
            // O1 恢复顺序：首 composition（代次 0）不覆盖 rememberSaveable 恢复态；
            // 无保存态时默认槽已由 initialTab 兜底。仅活进程显式请求代次自增后才同步进壳态。
            LaunchedEffect(shellRequestGeneration) {
                if (ShellRestorePolicy.shouldApplyHostRequest(shellRequestGeneration)) {
                    state.switchTab(requestedTab.ordinal)
                }
            }
            MainShell(
                state = state,
                visibleTabs = visibleTabs(),
                badgeCount = badgeCount,
                reduceMotion = reduceMotion(),
                onExit = ::onShellExit,
            )
            }
            }
        }
        observeLiveBus()
        // 通知权限首启弹窗：隐私同意 + 引导完成后进主壳时弹一次；已授权 / 已问过跳过，不反复打扰。
        lifecycleScope.launch {
            delay(NOTIFICATION_PROMPT_DELAY_MS)
            requestNotificationPermissionOnce()
        }
        // 数据包巡检后台拉起 + 数据馆跳转事件订阅（延迟首帧后执行，不阻塞壳首帧）。
        PackAutoPilotConnector.attach(this)
        lifecycleScope.launch {
            viewModel.setActivityCallback(this@MainActivity)
            // 自动更新书源（延迟回落口径沿旧壳，不阻塞壳首帧）。
            delay(1000)
            viewModel.ruleSubsUp()
            scheduleSourceSharePassphraseRead(1500)
            val isAutoRefreshedBook = savedInstanceState?.getBoolean(KEY_AUTO_REFRESHED_BOOK) ?: false
            if (AppConfig.autoRefreshBook && !isAutoRefreshedBook) {
                delay(2000)
                viewModel.upAllBookToc()
            }
            delay(3000)
            viewModel.postLoad()
        }
        // 跨页检索改道：外部分享 / 其他页面经 Intent extras 带词进入时，切回书架槽打开浮层。
        handleSearchIntent(intent)
    }

    /**
     * Android 13+ 通知运行时权限首启问一次。
     *
     * 为什么在 MainActivity 补：BaseService 只在朗读/下载等前台服务启动时请求，普通进壳不弹；
     * 走既有 PermissionsCompat 链路，先展示应用内理由说明再唤起系统授权，不新造权限栈。
     * 一次性标记落独立 SharedPreferences：拒绝后不每次启动追着弹，用户仍可从系统设置改授权。
     */
    private fun requestNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Permissions.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED
        ) return
        val prefs = getSharedPreferences(PERMISSION_PROMPT_PREFS, MODE_PRIVATE)
        if (prefs.getBoolean(KEY_NOTIFICATION_ASKED, false)) return
        prefs.edit().putBoolean(KEY_NOTIFICATION_ASKED, true).apply()
        PermissionsCompat.Builder()
            .addPermissions(Permissions.POST_NOTIFICATIONS)
            .rationale(R.string.notification_permission_rationale)
            .request()
    }

    @Suppress("DEPRECATION")
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSearchIntent(intent)
    }

    /**
     * 消费跨页检索 extras：有词 / 有范围时排队到 [ShelfSearchHandoff] 并切回书架槽。
     * 书架槽页面尚未接线（B3）时请求留在单例，由书架批次挂载位消费，避免外部唤起后浮层不弹。
     */
    private fun handleSearchIntent(intent: Intent?) {
        val key = intent?.getStringExtra(EXTRA_SEARCH_KEY)
        val scope = intent?.getStringExtra(EXTRA_SEARCH_SCOPE)
        if (key.isNullOrBlank() && scope.isNullOrBlank()) return
        ShelfSearchHandoff.enqueue(key, scope)
        switchTab(0)
    }

    /**
     * 幂等切槽：已在目标槽位不重复切换、不起 Activity、不压栈；越界位置回落书架兜底（C3）。
     * 自增请求代次，驱动同步回路把显式请求切进壳态（首 composition 代次 0 不触发覆盖）。
     */
    private fun switchTab(position: Int): Boolean {
        if (position < 0) return false
        requestedTab = ShellTab.values().getOrElse(position) { ShellTab.BOOKSHELF }
        shellRequestGeneration++
        return true
    }

    override fun onResume() {
        super.onResume()
        if (SourceSharePassphraseImportPolicy.shouldScheduleOnResume(
                privacyPolicyOk = LocalConfig.privacyPolicyOk
            )
        ) {
            scheduleSourceSharePassphraseRead(500)
        }
    }

    override fun onPause() {
        super.onPause()
        pendingPassphraseRead = false
        passphraseReadGeneration++
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && pendingPassphraseRead && canAwaitPassphraseWindowFocus()) {
            readSourceSharePassphrase(200)
        } else if (hasFocus) {
            pendingPassphraseRead = false
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (AppConfig.autoRefreshBook) {
            outState.putBoolean(KEY_AUTO_REFRESHED_BOOK, true)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Coroutine.async {
            BookHelp.clearInvalidCache()
        }
        if (!BuildConfig.DEBUG) {
            Backup.autoBack(this)
        }
    }

    /** 壳书架槽请求退出：双击间隔判定；朗读暂停时直接 finish，否则回落后台。 */
    private fun onShellExit() {
        if (System.currentTimeMillis() - exitTime > exitInterval) {
            toastOnUi(R.string.double_click_exit)
            exitTime = System.currentTimeMillis()
        } else {
            if (BaseReadAloudService.pause) {
                finish()
            } else {
                moveTaskToBack(true)
            }
        }
    }

    private fun visibleTabs(): List<ShellTab> {
        // 发现页显隐仍走既有偏好（开关在 C1 配置域，本单不改动）；槽位集合固定书架 / 发现 / 设置。
        return if (AppConfig.showDiscovery) {
            ShellTab.defaultOrder
        } else {
            ShellTab.defaultOrder.filter { it != ShellTab.EXPLORE }
        }
    }

    /** 系统 reduce-motion（动画时长尺度为 0）→ 壳内转场 / 按压回落同步归零。 */
    private fun reduceMotion(): Boolean = try {
        val scale = Settings.Global.getFloat(
            contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
        scale == 0f
    } catch (_: Throwable) {
        false
    }

    private fun observeLiveBus() {
        viewModel.onUpBooksLiveData.observe(this) {
            badgeCount = it
        }
        observeEvent<String>(EventBus.RECREATE) {
            recreate()
        }
        observeEvent<Boolean>(EventBus.NOTIFY_MAIN) {
            // 偏好变更后刷新可见槽位；旧底栏菜单重建 / 皮肤挂载随新壳收口，见挂账条目。
            shellRevision++
            upBottomBarSkin()
        }
        observeEvent<String>(EventBus.BOTTOM_BAR_SKIN) {
            upBottomBarSkin()
        }
        observeEvent<String>(PreferKey.threadCount) {
            viewModel.upPool()
        }
        observeEvent<List<Book>>(EventBus.UP_BOOKS_TOC) {
            viewModel.upToc(
                it,
                onlyUpdateRead = false,
                policy = TocUpdatePolicy.SKIP_PRE_DOWNLOAD,
                refreshBookInfo = true,
            )
        }
    }

    /**
     * 旧 Material 底栏皮肤挂载钩子：新 Compose 壳不走皮肤槽位；本方法保留为事件接收落点，
     * 皮肤外观迁移到组件层 frostedSurface 时随 B1 批次收口（N6 挂账），当前为空实现不留兼容层。
     */
    private fun upBottomBarSkin() {
        // 预留：组件层磨砂 / 皮肤定型后在此取 active 皮肤映射；当前不读旧底栏视图。
    }

    private fun scheduleSourceSharePassphraseRead(delayMillis: Long) {
        passphraseReadGeneration++
        pendingPassphraseRead = true
        if (hasWindowFocus()) {
            readSourceSharePassphrase(delayMillis, passphraseReadGeneration)
        }
    }

    private fun canAwaitPassphraseWindowFocus(): Boolean {
        return SourceSharePassphraseImportPolicy.canAwaitWindowFocus(
            privacyPolicyOk = LocalConfig.privacyPolicyOk,
            isFinishing = isFinishing,
            isResumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED),
            isFragmentStateSaved = supportFragmentManager.isStateSaved,
        )
    }

    private fun readSourceSharePassphrase(
        delayMillis: Long,
        generation: Int = passphraseReadGeneration,
    ) {
        pendingPassphraseRead = false
        lifecycleScope.launch {
            delay(delayMillis)
            if (generation != passphraseReadGeneration) return@launch
            val hasWindowFocus = hasWindowFocus()
            if (!hasWindowFocus) {
                pendingPassphraseRead = canAwaitPassphraseWindowFocus()
            }
            if (!SourceSharePassphraseImportPolicy.canReadClipboard(
                    privacyPolicyOk = LocalConfig.privacyPolicyOk,
                    isFinishing = isFinishing,
                    isResumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED),
                    isFragmentStateSaved = supportFragmentManager.isStateSaved,
                    hasWindowFocus = hasWindowFocus,
                )
            ) {
                return@launch
            }
            val text = getClipText()?.takeIf { it.isNotBlank() } ?: return@launch
            if (text == lastPassphraseText) return@launch
            when (val result = SourceSharePassphrase.decode(text)) {
                SourceSharePassphrase.DecodeResult.NotFound -> {
                    lastPassphraseText = null
                }

                SourceSharePassphrase.DecodeResult.Invalid -> {
                    lastPassphraseText = text
                    toastOnUi(R.string.shibboleth_invalid)
                }

                SourceSharePassphrase.DecodeResult.Expired -> {
                    lastPassphraseText = text
                    toastOnUi(R.string.shibboleth_expired)
                }

                is SourceSharePassphrase.DecodeResult.Success -> {
                    lastPassphraseText = text
                    clearClip()
                    val value = result.value
                    when (value.type) {
                        SourceSharePassphrase.Type.BOOK_SOURCE ->
                            showDialogFragment(ImportBookSourceDialog(value.url))

                        SourceSharePassphrase.Type.RSS_SOURCE ->
                            showDialogFragment(ImportRssSourceDialog(value.url))

                        SourceSharePassphrase.Type.DICT_RULE ->
                            showDialogFragment(ImportDictRuleDialog(value.url))

                        SourceSharePassphrase.Type.REPLACE_RULE ->
                            showDialogFragment(ImportReplaceRuleDialog(value.url))

                        SourceSharePassphrase.Type.TOC_RULE ->
                            showDialogFragment(ImportTxtTocRuleDialog(value.url))

                        SourceSharePassphrase.Type.TTS_RULE ->
                            showDialogFragment(ImportHttpTtsDialog(value.url))

                        SourceSharePassphrase.Type.AUTO_TASK ->
                            showDialogFragment(ImportAutoTaskDialog(value.url))
                    }
                }
            }
        }
    }

    override fun openImportUi(type: Int, source: String) {
        when (type) {
            0 -> showDialogFragment(ImportBookSourceDialog(source))
            1 -> showDialogFragment(ImportRssSourceDialog(source))
            2 -> showDialogFragment(ImportReplaceRuleDialog(source))
        }
    }

    companion object {
        /** 跨页检索改道 extras：初始关键词 / 搜索范围串（口径同 ShelfSearchRouter）。 */
        const val EXTRA_SEARCH_KEY = "shelfSearchKey"
        const val EXTRA_SEARCH_SCOPE = "shelfSearchScope"

        private const val EXIT_INTERVAL_MS: Long = 2000L
        private const val KEY_AUTO_REFRESHED_BOOK = "isAutoRefreshedBook"
    }
}
