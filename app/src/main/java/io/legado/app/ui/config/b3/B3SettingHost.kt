package io.legado.app.ui.config.b3

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import io.legado.app.R
import io.legado.app.audio.SfxAssetKeys
import io.legado.app.audio.SfxMode
import io.legado.app.audio.SfxModePrefStore
import io.legado.app.audio.SfxPlaybackWiring
import io.legado.app.audio.VolumeTriStateBridge
import io.legado.app.audio.sfx.SfxPlaybackEntry
import io.legado.app.audio.sfx.SfxPlaybackHint
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.help.UpdateChecker
import io.legado.app.help.UpdateManifest
import io.legado.app.help.SystemClockPort
import io.legado.app.help.cloudread.CloudReadSync
import io.legado.app.help.cloudread.CloudReadSyncStatus
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.No3DRuntimeState
import io.legado.app.help.config.NoParticleRuntimeState
import io.legado.app.ui.about.FeedbackDialog
import io.legado.app.ui.about.UpdateCheckDialog
import io.legado.app.ui.book.read.sharecard.ShareCardSettings
import io.legado.app.ui.config.sound.rememberSfxRingerMode
import io.legado.app.ui.main.search.SettingHintBridge
import io.legado.app.ui.map.astro.SkyActivity
import io.legado.app.ui.map.replay.ReplayActivity
import io.legado.app.ui.widget.dialog.TextDialog
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt
import io.legado.app.utils.putPrefString
import kotlinx.coroutines.launch

/**
 * B3 设置页宿主桥接层：读 SharedPreferences / 系统服务 / 静态状态组装 [B3SettingUiState]，
 * 并实现 [B3SettingAction] 的全部侧效落盘 / 外链 / 备份 / 数据库收缩 / Activity 拉起。
 *
 * 〔状态上提口径〕纯屏幕 [B3SettingScreen] 不碰 SP / Room / Context；本桥接层是唯一持有
 * 偏好句柄与 [B3SettingActions] 侧效契约的位置。快照测试不起本桥，直接以纯 state 构造屏幕。
 *
 * 行为零变化：读取键位、缺省回落、钳制区间、落盘路径、动作次序、观测桥持有方式全部沿用
 * 旧 Groups / Screen 既有口径；本层只做搬运，不改任何设置项默认值。
 */
@Composable
fun B3SettingHost(
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
) {
    val context = LocalContext.current
    val actions = rememberB3SettingActions()
    val scope = rememberCoroutineScope()

    // B-2 / B-16：检查更新在途态与新版本清单；命中新版本挂既有 UpdateCheckDialog，否则 toast 已是最新。
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateManifest by remember { mutableStateOf<UpdateManifest?>(null) }

    // ── 偏好读取（桥监听重组：键位变更后本层重读并刷新下发 state）──
    val themeMode = rememberB3String(PreferKey.themeMode, "0") ?: "0"
    val skinId = rememberB3String(PreferKey.uiSkinId, "") ?: ""
    val fontScaleRaw = rememberB3Int(PreferKey.fontScale, 0)
    // O-15：读取路径越界高值一并钳制到 8–16；非正回落默认 10，再走区间钳制。
    val fontScale = clampB3Int(fontScaleRaw.takeIf { it > 0 } ?: 10, 8, 16)
    val fontStored = rememberB3String(PreferKey.fontFolder, b3FontValues.first())
    // 旧占位文案 / 旧字体路径 / 空值归一到内置默认档；旧值不回读正文 typeface（缺口归阅读排版批次）。
    val fontFolder = b3NormalizeFontPreset(fontStored)
    val webDavUrl = rememberB3String(PreferKey.webDavUrl, null)
    val webDavAccount = rememberB3String(PreferKey.webDavAccount, null)
    val webDavPassword = rememberB3String(PreferKey.webDavPassword, null)

    val sfxModeCode = rememberB3Int(SfxModePrefStore.PREF_KEY, SfxMode.DEFAULT.code)
    val sfxVolume = rememberB3Int(SfxPlaybackEntry.PREF_VOLUME_KEY, SfxPlaybackEntry.DEFAULT_VOLUME)
    // 系统铃声态：监听 RINGER_MODE_CHANGED，随系统实时刷新（判定项 E6），不再是一次性快照。
    val sfxRinger = rememberSfxRingerMode()
    // 接线态 / 一行诊断：只读快照，不建池、不预加载、不写偏好（H3 诊断可见）。
    val sfxWired = SfxPlaybackWiring.isWired()
    val sfxDiagnostics = SfxPlaybackWiring.diagnostics()
    val inscription = ShareCardSettings.inscription()

    val einkEnabled = rememberB3Boolean(PreferKey.enableMangaEInk, false)
    val noAnimEnabled = rememberB3Boolean(PreferKey.noAnimScrollPage, false)
    val noParticleEnabled = rememberB3Boolean(PreferKey.noParticle, false)
    val no3DEnabled = rememberB3Boolean(PreferKey.no3D, false)
    val grayEnabled = rememberB3Boolean(PreferKey.enableMangaGray, false)

    // patch142 接线：音量三态桥 / 设置提示桥由设置分组并行持有；事件单向进桥做规则观测，
    // 不改写归约态，状态源唯一落在 InkSoundPool 同源状态位。
    val volumeBridge = remember { VolumeTriStateBridge() }
    val settingHintBridge = remember { SettingHintBridge(SystemClockPort) }
    // 设置提示桥收录音效镜像行别名，供设置页混排提示候选复用。
    settingHintBridge.input("音效反馈")

    // R9 测试连接结果文案：null = 尚未测试；动作回调内回写，重组进 state。
    var webDavTestSummary by rememberSaveable { mutableStateOf<String?>(null) }
    // 测试连接成功态：仅回调 ok=true 置真，失败 / 未测试保持 false，成功态圆点不亮。
    var webDavTestSuccess by rememberSaveable { mutableStateOf(false) }
    // H-13：测试连接在途闸；协程未回结果前拒收重复触发，避免连点并发探测。
    var webDavTesting by remember { mutableStateOf(false) }

    // 云同步状态流：只订阅编排层公开快照，成功才把状态点透到「立即同步」行；在途 / 跳过 / 失败不亮点。
    val cloudSyncStatus by CloudReadSync.status.collectAsState()
    val cloudSyncSuccess = cloudSyncStatus == CloudReadSyncStatus.SUCCESS
    // 最近一次试听的降级原因；放行时为 null（正常发声不刷提示）。
    var sfxHint by remember { mutableStateOf<String?>(null) }

    val state = B3SettingUiState(
        appearance = appearanceForThemeMode(themeMode),
        themeMode = themeMode,
        skinId = skinId,
        fontScale = fontScale,
        fontFolder = fontFolder,
        webDavUrl = webDavUrl,
        webDavAccount = webDavAccount,
        webDavPassword = webDavPassword,
        sfxModeCode = sfxModeCode,
        sfxVolume = sfxVolume,
        sfxRingerLabel = SfxPlaybackHint.ringerLabel(sfxRinger),
        sfxWired = sfxWired,
        sfxDiagnostics = sfxDiagnostics,
        inscription = inscription,
        switches = mapOf(
            PreferKey.enableMangaEInk to einkEnabled,
            PreferKey.noAnimScrollPage to noAnimEnabled,
            PreferKey.noParticle to noParticleEnabled,
            PreferKey.no3D to no3DEnabled,
            PreferKey.enableMangaGray to grayEnabled,
        ),
        webDavTestSummary = webDavTestSummary,
        cloudSyncSuccess = cloudSyncSuccess,
        webDavTestSuccess = webDavTestSuccess,
        sfxHint = sfxHint,
    )

    // 显式标签 dispatch@：赋值给局部 val 的 lambda 不会自动获得与 val 同名的隐式标签，
    // return@dispatch 需要 lambda 前缀显式标签才能在流式早退时解析（验收 B1）。
    val dispatch: (B3SettingAction) -> Unit = dispatch@{ action ->
        when (action) {
            is B3SettingAction.QueryChange -> Unit

            is B3SettingAction.SwitchToggle -> {
                context.putPrefBoolean(action.key, action.next)
                // 关 3D / 关粒子落盘即刷新渲染实时态：已打开的地球仪 / 沙盘 / 粒子层当场跟随，不待重组合。
                if (action.key == PreferKey.no3D) No3DRuntimeState.setNo3D(action.next)
                if (action.key == PreferKey.noParticle) NoParticleRuntimeState.setNoParticle(action.next)
            }

            // H-6：确认请求不在此落盘——屏幕层先挂确认弹层，用户确认后才回发 SwitchToggle；
            // 取消即不落盘。本分支只占穷尽分支，不写偏好、不刷实时态。
            is B3SettingAction.RequestSwitchConfirm -> Unit

            is B3SettingAction.PickThemeMode -> context.putPrefString(PreferKey.themeMode, action.value)

            is B3SettingAction.PickFontFolder ->
                context.putPrefString(PreferKey.fontFolder, b3NormalizeFontPreset(action.value))

            is B3SettingAction.ConfirmFontScale -> context.putPrefInt(PreferKey.fontScale, action.value)

            B3SettingAction.ResetFontScale -> context.putPrefInt(PreferKey.fontScale, 10)

            is B3SettingAction.SaveWebDavUrl -> {
                context.putPrefString(PreferKey.webDavUrl, action.value)
                // 凭据已变：上一次测试结论（成功圆点 / 已连接文案）对新凭据失效，复位到未测试态，避免旧成功态误展示。
                webDavTestSummary = null
                webDavTestSuccess = false
                actions.saveWebDavConfig()
            }

            is B3SettingAction.SaveWebDavAccount -> {
                context.putPrefString(PreferKey.webDavAccount, action.value)
                // 同上：账号变更后旧测试结论失效，复位摘要与成功态，留待下一次测试连接回填。
                webDavTestSummary = null
                webDavTestSuccess = false
                actions.saveWebDavConfig()
            }

            is B3SettingAction.SaveWebDavPassword -> {
                context.putPrefString(PreferKey.webDavPassword, action.value)
                // 同上：密码变更后旧测试结论失效，复位摘要与成功态，留待下一次测试连接回填。
                webDavTestSummary = null
                webDavTestSuccess = false
                actions.saveWebDavConfig()
            }

            B3SettingAction.TestWebDav -> {
                if (webDavTesting) return@dispatch
                webDavTesting = true
                actions.testWebDav { ok ->
                    webDavTestSummary = b3WebDavTestSummary(ok)
                    webDavTestSuccess = ok
                    webDavTesting = false
                }
            }

            is B3SettingAction.OpenUrl -> actions.openUrl(action.url)

            B3SettingAction.BackupNow -> actions.backupNow()

            B3SettingAction.SyncNow -> actions.syncNow()

            B3SettingAction.ClearCache -> actions.clearCache()

            B3SettingAction.ClearWebViewData -> actions.clearWebViewData()

            B3SettingAction.ShrinkDatabase -> actions.shrinkDatabase()

            B3SettingAction.TapSfxFeedback -> {
                // 同源循环切态：落盘后桥监听重读偏好，底栏与本页跟随同一值（双向同步）。
                SfxPlaybackEntry.cycleMode()
                // core 观测桥同源跟随（不落盘，落盘仍归偏好键 sfxMode）；点一下切一态走 toggle。
                volumeBridge.toggle()
                sfxHint = SfxPlaybackHint.of(SfxPlaybackEntry.trigger(SfxAssetKeys.SFX_TAP_BUTTON))
            }

            is B3SettingAction.PickSfxMode -> {
                SfxPlaybackEntry.selectMode(SfxMode.fromCode(action.code))
                sfxHint = SfxPlaybackHint.of(SfxPlaybackEntry.trigger(SfxAssetKeys.SFX_TAB_SWITCH))
            }

            is B3SettingAction.SetSfxVolume -> {
                SfxPlaybackEntry.setVolume(action.level)
                // 改档即试听：能当场听出音量差异，不是调完没反应。
                sfxHint = SfxPlaybackHint.of(SfxPlaybackEntry.trigger(SfxAssetKeys.SFX_TAP_BUTTON))
            }

            is B3SettingAction.PickInscription -> ShareCardSettings.setInscription(action.value)

            B3SettingAction.OpenSkyActivity -> runCatching {
                context.startActivity(Intent(context, SkyActivity::class.java))
            }

            B3SettingAction.OpenReplayActivity -> runCatching {
                context.startActivity(Intent(context, ReplayActivity::class.java))
            }

            is B3SettingAction.OpenFeedback -> {
                // 反馈弹窗为既有 DialogFragment；宿主 Activity 须为 FragmentActivity，否则收口 toast 不崩。
                runCatching {
                    (context as? FragmentActivity)?.supportFragmentManager
                        ?.let { fm -> FeedbackDialog().show(fm, FeedbackDialog::class.java.simpleName) }
                }.onFailure { e ->
                    AppLog.put("问题反馈弹窗拉起失败", e)
                    actions.toast(context.getString(R.string.tip_cannot_jump_setting_page))
                }
            }

            is B3SettingAction.CheckUpdate -> {
                val url = AppConfig.updateCheckUrl.trim()
                when {
                    checkingUpdate -> Unit
                    url.isBlank() -> actions.toast(context.getString(R.string.update_source_not_configured))
                    else -> {
                        checkingUpdate = true
                        scope.launch {
                            runCatching { UpdateChecker.fetch(url) }
                                .onSuccess { manifest ->
                                    if (UpdateChecker.isNewer(manifest, AppConst.appInfo.versionCode)) {
                                        updateManifest = manifest
                                    } else {
                                        actions.toast(context.getString(R.string.update_already_latest))
                                    }
                                }
                                .onFailure { e ->
                                    AppLog.put("手动检查更新失败", e)
                                    actions.toast(context.getString(R.string.update_check_failed))
                                }
                            checkingUpdate = false
                        }
                    }
                }
            }

            is B3SettingAction.OpenMdAsset -> {
                // 合规文档：读取 assets 内 MD 后走既有 TextDialog（MD 模式），与旧关于页同一渲染通道。
                runCatching {
                    val md = String(context.assets.open(action.asset).readBytes())
                    val dialog = TextDialog(context.getString(action.titleRes), md, TextDialog.Mode.MD)
                    (context as? FragmentActivity)?.supportFragmentManager
                        ?.let { fm -> dialog.show(fm, action.asset) }
                }.onFailure { e ->
                    AppLog.put("合规文档打开失败: ${action.asset}", e)
                    actions.toast(context.getString(R.string.tip_cannot_jump_setting_page))
                }
            }

            // 三族面板与皮肤选屏槽位由纯屏幕本地拦截；宿主无需侧效，分支留空以保持 when 穷尽。
            is B3SettingAction.OpenReaderCorePanel,
            is B3SettingAction.OpenBackupToolPanel,
            is B3SettingAction.OpenDiagPanel,
            is B3SettingAction.OpenSkinPicker -> Unit
        }
    }

    B3SettingScreen(
        state = state,
        onAction = dispatch,
        modifier = modifier,
        reduceMotion = reduceMotion,
    )

    updateManifest?.let { manifest ->
        UpdateCheckDialog(
            manifest = manifest,
            onDismiss = { updateManifest = null },
        )
    }
}

/** 主题模式值 → 外观变体：0 跟随 / 1 亮色落 DEFAULT；2 暗色落 DARK；3 墨水屏落 EINK。 */
private fun appearanceForThemeMode(themeMode: String): B3Appearance = when (themeMode) {
    "2" -> B3Appearance.DARK
    "3" -> B3Appearance.EINK
    else -> B3Appearance.DEFAULT
}
