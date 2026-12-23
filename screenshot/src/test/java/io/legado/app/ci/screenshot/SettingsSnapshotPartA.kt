package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.constant.PreferKey
import io.legado.app.ui.config.b3.B3Appearance
import io.legado.app.ui.config.b3.B3SettingAction
import io.legado.app.ui.config.b3.B3SettingScreen
import io.legado.app.ui.config.b3.B3SettingUiState
import org.junit.Rule
import org.junit.Test

/**
 * B3 设置页快照帧 · A 组（常规 / 墨水屏 / 深色三态）。
 *
 * 出帧口径：纯状态构造 [B3SettingUiState] + 空动作回调，不起 Application / Room / SP / 网络 /
 * 音频服务；不拉起弹层、不进入三族面板 / 器谱覆盖层；数据管理域贡献组 `renderDomainGroups=false`
 * 不装配（该组内部自读 Context / Room，解耦归数据管理批次）。参数逐项对齐主源
 * `B3SettingScreen(state, onAction, ...)` 签名。
 * 三态差异全部落在状态字段上：外观变体、主题模式值、开关行当前态；离线帧不读偏好。
 *
 * 帧文件名由 Paparazzi 按 包名_类名_方法名 生成，落 `screenshot/src/test/snapshots/images/`。
 *
 * 已知边界（见接线回执缺口）：深色 / 墨水屏的配色反相槽位尚未接入主题 CompositionLocal，
 * 本批三帧先证明纯状态屏幕可离线渲染；纸底 / 字色仍取既有浅色 token，深底配色待主题批次落地。
 */
class SettingsSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** 常规默认态：主题跟随系统，三枚墨水屏开关均关，WebDAV 未填、未测试连接。 */
    @Test
    fun settingsDefault() {
        paparazzi.snapshot {
            B3SettingScreen(
                state = defaultState(),
                onAction = noopAction,
                renderDomainGroups = false,
            )
        }
    }

    /** 墨水屏态：主题档位 3，关翻页动画 / 黑白灰配色 / 墨水屏模式三开关开启；reduceMotion 透传。 */
    @Test
    fun settingsEink() {
        paparazzi.snapshot {
            B3SettingScreen(
                state = B3SettingUiState(
                    appearance = B3Appearance.EINK,
                    themeMode = "3",
                    sfxRingerLabel = "正常响铃 · 音效按三态发声",
                    sfxDiagnostics = "已接线 · 登记 0 段 · 三态「全响」· 系统铃声「正常响铃」",
                    switches = mapOf(
                        PreferKey.enableMangaEInk to true,
                        PreferKey.noAnimScrollPage to true,
                        PreferKey.enableMangaGray to true,
                    ),
                ),
                onAction = noopAction,
                reduceMotion = true,
                renderDomainGroups = false,
            )
        }
    }

    /** 深色态：主题档位 2；开关态与常规一致，配色反相槽位待主题批次（回执缺口）。 */
    @Test
    fun settingsDark() {
        paparazzi.snapshot {
            B3SettingScreen(
                state = B3SettingUiState(
                    appearance = B3Appearance.DARK,
                    themeMode = "2",
                    sfxRingerLabel = "正常响铃 · 音效按三态发声",
                    sfxDiagnostics = "已接线 · 登记 0 段 · 三态「全响」· 系统铃声「正常响铃」",
                    switches = mapOf(
                        PreferKey.enableMangaEInk to false,
                        PreferKey.noAnimScrollPage to false,
                        PreferKey.enableMangaGray to false,
                    ),
                ),
                onAction = noopAction,
                renderDomainGroups = false,
            )
        }
    }

    /** 搜索无命中边界态：查询词不落任何设置行，整组裁剪后落空态引导，不留白页。 */
    @Test
    fun settingsNoMatch() {
        paparazzi.snapshot {
            B3SettingScreen(
                state = defaultState().copy(query = "qxzvw"),
                onAction = noopAction,
                renderDomainGroups = false,
            )
        }
    }

    /** 常规态夹具：缺省回落口径与宿主装配一致（三枚墨水屏开关缺省关）。 */
    private fun defaultState(): B3SettingUiState = B3SettingUiState(
        sfxRingerLabel = "正常响铃 · 音效按三态发声",
        sfxDiagnostics = "已接线 · 登记 0 段 · 三态「全响」· 系统铃声「正常响铃」",
        switches = mapOf(
            PreferKey.enableMangaEInk to false,
            PreferKey.noAnimScrollPage to false,
            PreferKey.enableMangaGray to false,
        ),
    )

    /** 空动作回调：离线帧不发侧效；所有动作在宿主桥接层实现。 */
    private val noopAction: (B3SettingAction) -> Unit = {}
}
