package io.legado.app.ui.config.b3

import io.legado.app.audio.SfxMode
import io.legado.app.audio.sfx.SfxPlaybackEntry
import io.legado.app.ui.book.read.sharecard.ShareCardSettings

/**
 * B3 设置页 · 纯状态形态（MVI 状态上提，纯 JVM 数据契约，零 Android / Compose 依赖）。
 *
 * 〔状态上提口径〕屏幕内所有从 SharedPreferences / 系统服务 / 静态状态读取的值收口到本数据类：
 * 主题模式、字体大小、阅读字体、WebDAV 三件、音效三态码 / 音量档、系统铃声文案、接线态与诊断
 * 文案、分享卡题字、各开关行当前态、测试连接结果与临时降级提示。宿主桥接层读 SP / 系统态组装
 * 本状态；纯屏幕只读本状态并发 [B3SettingAction]，不直挂任何持久化 / Context 句柄，
 * Paparazzi 离线可渲染。
 *
 * 默认值与页面既有缺省口径一致，不改任何设置项出厂默认；快照三帧直接以本状态构造，
 * 不起 Application / Room / 网络 / 音频服务。
 */
data class B3SettingUiState(

    /** 搜索词；空串 / 纯空白零过滤。属页面态，宿主持有，不落盘。 */
    val query: String = "",

    /** 外观变体：常规 / 墨水屏 / 深色。快照三帧按此取态；真实宿主由 themeMode 偏好映射。 */
    val appearance: B3Appearance = B3Appearance.DEFAULT,

    /** 主题模式落盘值：0 跟随系统 / 1 亮色 / 2 暗色 / 3 墨水屏（与 [b3ThemeValues] 同序）。 */
    val themeMode: String = b3ThemeValues.first(),

    /** 当前界面皮肤 id：空串 / 未知名回落 SkinRegistry.default；摘要名由装配层经注册表解析。 */
    val skinId: String = "",

    /** 字体大小（已钳制到 8–16；缺省回落 10，与旧读取口径一致）。 */
    val fontScale: Int = 10,

    /** 阅读字体档位落盘值（三选一；未知 / 空串 / 旧档值经 b3NormalizeFontPreset 归一到首项默认）。 */
    val fontFolder: String = b3FontValues.first(),

    /** WebDAV 服务器地址；null / 空白由行内回落占位提示文案。 */
    val webDavUrl: String? = null,

    /** WebDAV 账号；null / 空白回落占位提示。 */
    val webDavAccount: String? = null,

    /** WebDAV 密码；渲染时按长度打码，不明文透出。 */
    val webDavPassword: String? = null,

    /** 音效三态码（[SfxMode.code]）；未知 / 越界由宿主侧 `SfxMode.fromCode` 回落全响。 */
    val sfxModeCode: Int = SfxMode.DEFAULT.code,

    /** 音效音量档 0–100；缺省满档 [SfxPlaybackEntry.DEFAULT_VOLUME]。 */
    val sfxVolume: Int = SfxPlaybackEntry.DEFAULT_VOLUME,

    /** 系统铃声态可读文案（宿主经 `SfxPlaybackHint.ringerLabel` 映射后填入，屏内不读音频服务）。 */
    val sfxRingerLabel: String = "",

    /** 音效引擎是否已接线（`SfxPlaybackWiring.isWired()` 快照）；false 时阅读分组顶置未就绪提示行。 */
    val sfxWired: Boolean = true,

    /** 音效一行诊断文案（`SfxPlaybackWiring.diagnostics()` 快照，只读不触发侧效）。 */
    val sfxDiagnostics: String = "",

    /** 分享卡题字；空白回落 [ShareCardSettings.DEFAULT_INSCRIPTION]。 */
    val inscription: String = ShareCardSettings.DEFAULT_INSCRIPTION,

    /** 开关行当前态：偏好键 → checked；键缺省时回落各行自带 def。 */
    val switches: Map<String, Boolean> = emptyMap(),

    /** WebDAV 测试连接结果文案；null = 尚未测试，渲染落占位空态（R9）。 */
    val webDavTestSummary: String? = null,

    /** 最近一轮云同步是否跑完成功；false（未跑 / 在途 / 跳过 / 失败）时「立即同步」行不渲染成功状态点。 */
    val cloudSyncSuccess: Boolean = false,
    /** WebDAV 测试连接是否成功；false = 未测试 / 失败，成功态圆点不亮（R9 成功态暖金点）。 */
    val webDavTestSuccess: Boolean = false,

    /** 最近一次试听的降级原因；放行时为 null（正常发声不刷提示）。宿主本地持有，重组进 state。 */
    val sfxHint: String? = null,

    /**
     * 页面画面档位：[B3VisualState.READY] 正常列表；[B3VisualState.LOADING] 载入占位；
     * [B3VisualState.EMPTY] 搜索无命中 / 无设置项；[B3VisualState.ERROR] 读取失败兜底。
     * 宿主当前同步读偏好，缺省 READY；档位槽位预留给后续异步装配 / 失败回退链路，不在页面自存第二份状态。
     */
    val visualState: B3VisualState = B3VisualState.READY,

    /** ERROR 档兜底文案；null 时回落页面既有提示，不抛空白态。 */
    val errorMessage: String? = null,
) {

    /** 开关取值：state 缺键时回落行内 def；宿主装配侧按各 def 补全，这里只做查表兜底。 */
    fun switchChecked(key: String, def: Boolean): Boolean = switches[key] ?: def
}

/** 外观变体档位：与主题模式 0–3 同序扩出离线三帧；不读 SP，不由屏幕自行切换。 */
enum class B3Appearance {
    /** 常规纸白态。 */
    DEFAULT,

    /** 墨水屏态：关动画 / 高对比灰度；reduceMotion 透传宿主，帧内不跑弹簧。 */
    EINK,

    /** 深色态；深底配色槽位待主题 CompositionLocal 批次落地（见回执缺口）。 */
    DARK,
}

/** 主题档位选项文案（P-13 四套主题）；与 `theme_mode` 数组同序，离线帧直取，不走 stringResource。 */
internal val b3ThemeEntries = listOf("跟随系统", "亮色主题", "暗色主题", "墨水屏模式")

/** 主题档位落盘值；与 [b3ThemeEntries] 一一对应。 */
internal val b3ThemeValues = listOf("0", "1", "2", "3")

/**
 * 阅读字体三选项展示文案（规格切片-03 §5 逐字）：Noto Serif SC 为内置默认；
 * 霞鹜文楷、志安瘦金体首次选择时下载并缓存本地，APK 不自带三款字体。
 * 注音小字维持无衬线，不随正文字体切换。
 */
internal val b3FontEntries = listOf("Noto Serif SC", "霞鹜文楷", "志安瘦金体")

/**
 * 阅读字体落盘值；与 [b3FontEntries] 一一对应，存语义键而非展示文案，
 * 后续改名 / 本地化不动已存偏好。旧档值（旧占位文案 / 字体文件路径）归一化见 b3NormalizeFontPreset。
 */
internal val b3FontValues = listOf("noto-serif-sc", "lxgw-wenkai", "zhian-slender-gold")

/**
 * 设置主屏四档画面枚举：就绪 / 载入中 / 空（搜索无命中或无设置项）/ 读取失败。
 *
 * 为什么页面自持枚举而不直接复用组件库 [io.legado.app.ui.components.contract.ComponentVisualState]：
 * 组件库枚举是交互六态（悬停 / 按压 / 选中 / 禁用…），不含本页「失败兜底」档；本枚举只描述
 * 页面整体画面分派，纯 JVM 零 Compose 依赖，便于单测逐档断言。
 */
enum class B3VisualState {
    /** 就绪：分组列表可浏览、可点按。 */
    READY,

    /** 载入中：偏好 / 分组装配未完成，落占位骨架提示，不压淡列表、不留白页。 */
    LOADING,

    /** 空：搜索无命中或当前无设置项，落共享空态组件兜底。 */
    EMPTY,

    /** 读取失败：偏好 / 底层装配异常，落失败兜底文案，不崩、不半屏。 */
    ERROR,
}
