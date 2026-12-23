package io.legado.app.ui.config.b3

import io.legado.app.ui.config.backuptool.BackupToolRoute
import io.legado.app.ui.config.diag.DiagnosticPanelRoute
import io.legado.app.ui.config.readercore.ReaderCorePanelRoute

/**
 * B3 设置页 · MVI 动作契约（纯 JVM，零 Android / Compose 依赖）。
 *
 * 〔状态上提口径〕纯屏幕 [B3SettingScreen] 只消费 [B3SettingUiState] 并向下发动作；
 * 落盘（SP）、系统服务、数据库（Room）、Intent / 文件系统等侧效全部由宿主桥接层实现本契约，
 * 屏幕内不出现 SharedPreferences / Room / Context 句柄，Paparazzi 离线可渲染。
 *
 * 动作粒度对齐面板上每一个可点项：开关翻转、单选落盘、步进盘确认 / 复位、WebDAV 三件保存、
 * 测试连接、外链、备份、音效三态 / 音量 / 题字、星图与战役入口、三族面板导航、三类危险动作。
 * 不新增设置项，不改各项目前的默认值与落盘键位。
 */
sealed interface B3SettingAction {

    /** 搜索词输入变化；纯页面态，宿主只回写状态，不落盘。 */
    data class QueryChange(val query: String) : B3SettingAction

    /** 开关行翻转：[key] 为既有偏好键，[next] 为翻后的目标态；宿主落盘后回读刷新 state。 */
    data class SwitchToggle(val key: String, val next: Boolean) : B3SettingAction

    /** 主题模式单选落盘（值 0–3，与 [B3SettingUiState.themeMode] 同序）。 */
    data class PickThemeMode(val value: String) : B3SettingAction

    /** 阅读字体档位落盘（三选一；[value] 为 b3FontValues 语义键，落盘前经归一化）。 */
    data class PickFontFolder(val value: String) : B3SettingAction

    /** 字体大小步进盘确认落盘（8–16，宿主侧再钳制）。 */
    data class ConfirmFontScale(val value: Int) : B3SettingAction

    /** 字体大小恢复默认（10）。 */
    object ResetFontScale : B3SettingAction

    /** WebDAV 地址保存；保存后由宿主触发授权配置刷新。 */
    data class SaveWebDavUrl(val value: String) : B3SettingAction

    /** WebDAV 账号保存；保存后由宿主触发授权配置刷新。 */
    data class SaveWebDavAccount(val value: String) : B3SettingAction

    /** WebDAV 密码保存；保存后由宿主触发授权配置刷新。 */
    data class SaveWebDavPassword(val value: String) : B3SettingAction

    /** 测试 WebDAV 连接；结果文案由宿主回写 state.webDavTestSummary。 */
    object TestWebDav : B3SettingAction

    /** 打开外部链接（坚果云注册页 / Google Play）；无浏览器时宿主回落 toast，不崩。 */
    data class OpenUrl(val url: String) : B3SettingAction

    /** 本地备份（不附加上传 WebDAV）；失败回吐文案。 */
    object BackupNow : B3SettingAction

    /** 立即执行一次云同步（手动触发，规格 §1「手动下拉书架页触发」的设置页挂载点）。 */
    object SyncNow : B3SettingAction

    /** 清除书籍图片与缓存目录（确认层通过后调用）。 */
    object ClearCache : B3SettingAction

    /** 清除 WebView 数据并重启应用（确认层通过后调用）。 */
    object ClearWebViewData : B3SettingAction

    /** 收缩数据库 VACUUM（确认层通过后调用）。 */
    object ShrinkDatabase : B3SettingAction

    /** 点按「音效反馈」：循环切三态、观测桥 toggle、回写降级提示；落盘仍归偏好键 sfxMode。 */
    object TapSfxFeedback : B3SettingAction

    /** 音效档位单选：直接指定三态并落盘（code 为 [io.legado.app.audio.SfxMode.code]）。 */
    data class PickSfxMode(val code: Int) : B3SettingAction

    /** 音效音量档确认：0–100 钳制后落盘 sfxVolume，并即时试听一次。 */
    data class SetSfxVolume(val level: Int) : B3SettingAction

    /** 分享卡题字保存；空串 / 纯空格等于清空，下次读取回落默认题字。 */
    data class PickInscription(val value: String) : B3SettingAction

    /** 打开星图 Activity（天文投影 · 星表 / 节气 / 月建）。 */
    object OpenSkyActivity : B3SettingAction

    /** 打开战役回放 Activity（长平之战 · 回合 / 士气 / 告警）。 */
    object OpenReplayActivity : B3SettingAction

    /** 打开阅读核心面板；面板槽位由纯屏幕本地持有，宿主不渲染面板本体。 */
    data class OpenReaderCorePanel(val route: ReaderCorePanelRoute) : B3SettingAction

    /** 打开备份工具面板；面板槽位由纯屏幕本地持有。 */
    data class OpenBackupToolPanel(val route: BackupToolRoute) : B3SettingAction

    /** 打开诊断面板；面板槽位由纯屏幕本地持有。 */
    data class OpenDiagPanel(val route: DiagnosticPanelRoute) : B3SettingAction

    /** 打开皮肤选择屏；选屏槽位由纯屏幕本地持有，宿主不渲染选屏本体。 */
    object OpenSkinPicker : B3SettingAction

    /** 打开问题反馈弹窗（本地打包诊断包分享；无后端、不联网上传）。 */
    object OpenFeedback : B3SettingAction

    /** 手动检查更新：拉取更新清单，命中新版本挂起既有更新弹窗，否则 toast 提示已是最新。 */
    object CheckUpdate : B3SettingAction

    /** 展示 assets 内 Markdown 合规文档（隐私协议 / 开源许可 / 免责声明）；[asset] 文件名，[titleRes] 标题串。 */
    data class OpenMdAsset(val asset: String, val titleRes: Int) : B3SettingAction

    /**
     * 高风险开关二次确认：[next] 为开启时先弹确认层，确认后才落盘 [key]；
     * 关闭不拦截。屏幕层拦截本动作并挂确认弹层，确认回调内再发 [SwitchToggle]。
     */
    data class RequestSwitchConfirm(val key: String, val next: Boolean) : B3SettingAction
}
