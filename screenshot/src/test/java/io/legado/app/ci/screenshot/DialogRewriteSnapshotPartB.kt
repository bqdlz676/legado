package io.legado.app.ci.screenshot

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.book.manga.config.MangaColorFilterConfig
import io.legado.app.ui.book.manga.config.MangaColorFilterPanel
import io.legado.app.ui.book.manga.config.MangaEpaperPanel
import io.legado.app.ui.book.manga.config.MangaFooterConfig
import io.legado.app.ui.book.manga.config.MangaFooterSettingPanel
import io.legado.app.ui.book.read.HighlightChannelUi
import io.legado.app.ui.book.read.HighlightStylePanel
import io.legado.app.ui.book.read.HighlightStyleState
import io.legado.app.ui.book.read.config.BgImageUi
import io.legado.app.ui.book.read.config.BgTextConfigPanel
import io.legado.app.ui.book.read.config.BgTextConfigState
import io.legado.app.ui.book.read.config.ReviewSvgTemplateUi
import io.legado.app.ui.book.read.config.HttpTtsEditPanel
import io.legado.app.ui.book.read.config.HttpTtsEditState
import io.legado.app.ui.book.read.config.PageAnim
import io.legado.app.ui.book.read.config.PageKeyPanel
import io.legado.app.ui.book.read.config.PageKeyState
import io.legado.app.ui.book.read.config.PaddingRegion
import io.legado.app.ui.book.read.config.ReadAloudActions
import io.legado.app.ui.book.read.config.ReadAloudLabels
import io.legado.app.ui.book.read.config.ReadAloudPanel
import io.legado.app.ui.book.read.config.ReadAloudState
import io.legado.app.ui.book.read.config.ReadPaddingPanel
import io.legado.app.ui.book.read.config.ReadPaddingState
import io.legado.app.ui.book.read.config.ReadStylePanel
import io.legado.app.ui.book.read.config.ReadStyleState
import io.legado.app.ui.book.read.config.ReaderInfoTemplatePanel
import io.legado.app.ui.book.read.config.ReaderInfoTemplateState
import io.legado.app.ui.book.read.config.StylePresetUi
import io.legado.app.ui.components.dialog.MultipleEditFieldUi
import io.legado.app.ui.components.dialog.MultipleEditTextPanel
import io.legado.app.ui.components.dialog.MultipleEditTextState
import io.legado.app.ui.components.dialog.NumberPickerPanel
import io.legado.app.ui.components.dialog.NumberPickerState
import io.legado.app.ui.font.FontItemUi
import io.legado.app.ui.font.FontSelectPanel
import io.legado.app.ui.font.FontSelectState
import io.legado.app.ui.highlight.edit.HighlightRuleEditPanel
import io.legado.app.ui.highlight.edit.HighlightRuleEditState
import io.legado.app.ui.login.LoginMenuAction
import io.legado.app.ui.login.LoginRowKind
import io.legado.app.ui.login.LoginRowUi
import io.legado.app.ui.login.SourceLoginPanel
import io.legado.app.ui.login.SourceLoginState
import io.legado.app.ui.widget.dialog.PhotoViewerPanel
import org.junit.Rule
import org.junit.Test

/**
 * Dialog 重写快照帧 · PartB（第二批弹窗 Compose 面板）。
 *
 * 出帧口径与 [DialogsSnapshotPartA] / [BasicComponentsSnapshotTest] 一致：只灌纯展示模型与空
 * 回调，不起 ViewModel / Room / 网络 / 路由，不读 SP / appCtx / 平台位图；形参名 / 类型 / 必填
 * 逐项对齐各面板签名，不猜默认值。帧文件名由 Paparazzi 按 包名_类名_方法名 生成。
 *
 * 本批只写 Dialog 域；`ScreensSnapshot*`、`SheetsPagesSnapshot*` 系列既有文件由并行单负责，本件不读不碰。
 */
class DialogRewriteSnapshotPartB {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** 字体选择面板：两行条目（外部目录选中态 + 私有目录常态）。 */
    @Test
    fun fontSelectPanel() {
        paparazzi.snapshot {
            Centered {
                FontSelectPanel(
                    state = FontSelectState(
                        title = "Select fonts",
                        items = listOf(
                            FontItemUi(
                                key = "/sdcard/Fonts/NotoSerifSC.ttf",
                                name = "NotoSerifSC.ttf",
                                sourceLabel = "External",
                                selected = true,
                            ),
                            FontItemUi(
                                key = "font://private/LanTing.ttf",
                                name = "LanTing.ttf",
                                sourceLabel = "Private",
                                selected = false,
                            ),
                        ),
                    ),
                    onSelect = {},
                    onDefault = {},
                    onOpenFolder = {},
                    onImport = {},
                    onDismiss = {},
                )
            }
        }
    }

    /** 高亮规则编辑面板：表单 + 勾选 + 样式预览行。 */
    @Test
    fun highlightRuleEditPanel() {
        paparazzi.snapshot {
            Centered {
                HighlightRuleEditPanel(
                    state = HighlightRuleEditState(
                        name = "批注·兰亭",
                        group = "文集",
                        pattern = "之|乎",
                        isRegex = true,
                        applyToBody = true,
                        applyToTitle = false,
                        scope = "兰亭集序",
                        styleLabel = "Style",
                        previewText = "Highlight",
                        previewFill = true,
                        previewColor = 0x80FFF176.toLong(),
                        okEnabled = true,
                    ),
                    onName = {},
                    onGroup = {},
                    onPattern = {},
                    onScope = {},
                    onRegex = {},
                    onBody = {},
                    onTitle = {},
                    onOpenStyle = {},
                    onCancel = {},
                    onOk = {},
                )
            }
        }
    }

    /** 高亮样式面板：预设色板 + 通道列 + 字体 / 字号 / 内边距 / 字距入口。 */
    @Test
    fun highlightStylePanel() {
        paparazzi.snapshot {
            Centered {
                HighlightStylePanel(
                    state = HighlightStyleState(
                        presets = listOf(0x80FFF176.toLong(), 0xFFE53935.toLong(), 0xFF888888.toLong()),
                        channels = listOf(
                            HighlightChannelUi(
                                id = 8101,
                                label = "Background",
                                enabled = true,
                                swatchColor = 0x80FFF176.toLong(),
                                extra = "Pill",
                                tuneLabel = "Padding",
                            ),
                            HighlightChannelUi(
                                id = 8102,
                                label = "Text color",
                                enabled = true,
                                swatchColor = 0xFFE53935.toLong(),
                                extra = null,
                                tuneLabel = null,
                            ),
                            HighlightChannelUi(
                                id = -1,
                                label = "Bold",
                                enabled = true,
                                swatchColor = null,
                                extra = null,
                                tuneLabel = null,
                            ),
                            HighlightChannelUi(
                                id = 8103,
                                label = "Underline",
                                enabled = false,
                                swatchColor = null,
                                extra = "Solid",
                                tuneLabel = "Adjust",
                            ),
                        ),
                        fontLabel = "Default font",
                        fontSizeLabel = "16",
                        letterSpacingLabel = "0%",
                        paddingLabel = "12 dp",
                        reserveSpace = false,
                        reserveSpaceEnabled = true,
                    ),
                    onPreset = {},
                    onToggleChannel = { _, _ -> },
                    onPickChannelColor = {},
                    onCycleExtra = {},
                    onTuneChannel = {},
                    onSelectFont = {},
                    onFontSize = {},
                    onLetterSpacing = {},
                    onPadding = {},
                    onReserveSpace = {},
                )
            }
        }
    }

    /** 源登录面板：文本 / 密码 / 单选 / 开关 / 按钮五行 + 顶栏动作。 */
    @Test
    fun sourceLoginPanel() {
        paparazzi.snapshot {
            Centered {
                SourceLoginPanel(
                    state = SourceLoginState(
                        title = "Login · 源",
                        rows = listOf(
                            LoginRowUi(
                                key = "account",
                                kind = LoginRowKind.TEXT,
                                label = "Account",
                                value = "reader",
                            ),
                            LoginRowUi(
                                key = "password",
                                kind = LoginRowKind.PASSWORD,
                                label = "Password",
                                value = "••••",
                            ),
                            LoginRowUi(
                                key = "channel",
                                kind = LoginRowKind.SELECT,
                                label = "Channel",
                                value = "Main",
                                options = listOf("Main", "Beta"),
                            ),
                            LoginRowUi(
                                key = "agree",
                                kind = LoginRowKind.TOGGLE,
                                label = "Agree",
                                value = "✓",
                            ),
                            LoginRowUi(
                                key = "login",
                                kind = LoginRowKind.BUTTON,
                                label = "Sign in",
                                value = "",
                            ),
                        ),
                        loading = false,
                    ),
                    onTextChange = { _, _ -> },
                    onSelect = { _, _ -> },
                    onAction = {},
                    onToggle = {},
                    onMenu = { _: LoginMenuAction -> },
                    onDismiss = {},
                )
            }
        }
    }

    /** 漫画颜色滤镜面板：亮度 + RGBA 五条滑杆。 */
    @Test
    fun mangaColorFilterPanel() {
        paparazzi.snapshot {
            Centered {
                MangaColorFilterPanel(
                    config = MangaColorFilterConfig(r = 40, g = 20, b = 10, a = 255, l = 120),
                    onChange = {},
                )
            }
        }
    }

    /** 漫画墨水屏阈值面板：单条滑杆。 */
    @Test
    fun mangaEpaperPanel() {
        paparazzi.snapshot {
            Centered {
                MangaEpaperPanel(threshold = 150, onChange = {})
            }
        }
    }

    /** 漫画页脚配置面板：三组隐藏勾选 + 显隐 / 对齐单选。 */
    @Test
    fun mangaFooterSettingPanel() {
        paparazzi.snapshot {
            Centered {
                MangaFooterSettingPanel(
                    config = MangaFooterConfig(),
                    onChange = {},
                )
            }
        }
    }

    /** 多字段文本编辑面板：最小 / 最大两槽。 */
    @Test
    fun multipleEditTextPanel() {
        paparazzi.snapshot {
            Centered {
                MultipleEditTextPanel(
                    state = MultipleEditTextState(
                        title = "Word count filter",
                        fields = listOf(
                            MultipleEditFieldUi(hint = "Minimum", value = "1000", numeric = true),
                            MultipleEditFieldUi(hint = "Maximum", value = "5000", numeric = true),
                        ),
                    ),
                    onFieldChange = { _, _ -> },
                    onCancel = {},
                    onOk = {},
                )
            }
        }
    }

    /** 数值选择面板：原生滚轮承载 + 中性恢复按钮。 */
    @Test
    fun numberPickerPanel() {
        paparazzi.snapshot {
            Centered {
                NumberPickerPanel(
                    state = NumberPickerState(
                        title = "Text size",
                        min = 5,
                        max = 100,
                        value = 16,
                        neutralLabel = "Default",
                    ),
                    onValueChange = {},
                    onNeutral = {},
                    onCancel = {},
                    onOk = {},
                )
            }
        }
    }

    /** 图片查看全屏面板：茶玻遮罩 + 图片槽占位。 */
    @Test
    fun photoViewerPanel() {
        paparazzi.snapshot {
            Centered {
                PhotoViewerPanel(onDismiss = {}) {
                    Box(Modifier.padding(20.dp)) {
                        androidx.compose.foundation.text.BasicText("Preview")
                    }
                }
            }
        }
    }

    /** HTTP TTS 编辑面板：十槽规则表单 + 保存 Cookie 勾选。 */
    @Test
    fun httpTtsEditPanel() {
        paparazzi.snapshot {
            Centered {
                HttpTtsEditPanel(
                    state = HttpTtsEditState(
                        name = "Edge-TTS",
                        pauseDuration = "300",
                        url = "https://tts.example/tts",
                        contentType = "audio/mpeg",
                        concurrentRate = "3",
                        loginUrl = "",
                        loginUi = "",
                        loginCheckJs = "",
                        headers = "",
                        jsLib = "",
                        enabledCookieJar = false,
                    ),
                    onName = {},
                    onPauseDuration = {},
                    onUrl = {},
                    onContentType = {},
                    onConcurrentRate = {},
                    onLoginUrl = {},
                    onLoginUi = {},
                    onLoginCheckJs = {},
                    onHeaders = {},
                    onJsLib = {},
                    onCookieJar = {},
                    onShowLoginHeader = {},
                )
            }
        }
    }

    /** 朗读面板：引擎行 + 传输键 + 定时 / 语速滑杆 + 底部入口。 */
    @Test
    fun readAloudPanel() {
        paparazzi.snapshot {
            Centered {
                ReadAloudPanel(
                    state = ReadAloudState(
                        engineName = "System default",
                        playing = true,
                        timerMinutes = 20,
                        timerLabel = "20 m",
                        speechRate = 15,
                        speechRateLabel = "1.5",
                        followSystem = false,
                    ),
                    labels = ReadAloudLabels(
                        playingTitle = "Reading",
                        pausedTitle = "Paused",
                        engineTitle = "Engine",
                        timerTitle = "Timer",
                        timerOpenLabel = "Sleep timer",
                        speedTitle = "Speed",
                        followSystem = "Follow system",
                        reduceLabel = "Slower",
                        addLabel = "Faster",
                        prevChapter = "Prev chapter",
                        prevSentence = "Prev sentence",
                        playLabel = "Play",
                        pauseLabel = "Pause",
                        stopLabel = "Stop",
                        nextSentence = "Next sentence",
                        nextChapter = "Next chapter",
                        catalog = "Catalog",
                        mainMenu = "Menu",
                        backstage = "Backstage",
                        setting = "Setting",
                    ),
                    actions = ReadAloudActions(
                        onPickEngine = {},
                        onPrevChapter = {},
                        onPrevSentence = {},
                        onPlayPause = {},
                        onStop = {},
                        onNextSentence = {},
                        onNextChapter = {},
                        onTimerChange = {},
                        onTimerLabelClick = {},
                        onFollowSystemChange = {},
                        onSpeechRateChange = {},
                        onSpeechReduce = {},
                        onSpeechAdd = {},
                        onOpenCatalog = {},
                        onOpenMainMenu = {},
                        onOpenBackstage = {},
                        onOpenSetting = {},
                        onDismiss = {},
                    ),
                )
            }
        }
    }

    /** 背景 / 文字配置面板：样式名 + 下划线 + 颜色 + 批注图标 + 背景图条。 */
    @Test
    fun bgTextConfigPanel() {
        paparazzi.snapshot {
            Centered {
                BgTextConfigPanel(
                    state = BgTextConfigState(
                        styleName = "文字",
                        darkStatusIcon = false,
                        underlineKindLabel = "Solid",
                        underlineBody = true,
                        underlineTitle = false,
                        underlineWidth = 2,
                        underlineDistance = 4,
                        bgAlpha = 100,
                        underlineColorLabel = "Underline",
                        textColorLabel = "Text",
                        bgColorLabel = "Bg",
                        accentColorLabel = "Accent",
                        reviewSvgLabel = "Icon",
                        reviewSizeLabel = "Size",
                        reviewColorLabel = "Color",
                        reviewSvgTemplates = listOf(ReviewSvgTemplateUi(name = "Default", svg = "", selected = true)),
                        bgImages = listOf(BgImageUi("Default", true), BgImageUi("Paper", false)),
                    ),
                    onEditName = {},
                    onRestore = {},
                    onDarkStatusIcon = {},
                    onPickUnderlineKind = {},
                    onUnderlineBody = {},
                    onUnderlineTitle = {},
                    onUnderlineWidth = {},
                    onUnderlineDistance = {},
                    onPickUnderlineColor = {},
                    onPickTextColor = {},
                    onPickBgColor = {},
                    onPickAccentColor = {},
                    onPickReviewSvg = {},
                    onPickReviewSize = {},
                    onPickReviewColor = {},
                    // 长按批注颜色：恢复跟随主题（色值清零）。静态帧不挂侧效，空 lambda 与其余回调同口径。
                    onLongClickReviewColor = {},
                    onApplyReviewSvgTemplate = {},
                    onLongClickReviewSvgTemplate = {},
                    onSaveReviewSvgTemplate = {},
                    onImport = {},
                    onExport = {},
                    onDelete = {},
                    onBgAlpha = {},
                    onSelectBgImage = {},
                )
            }
        }
    }

    /** 书籍样式面板：工具条 + 四条滑杆 + 翻页动画单选 + 预设条。 */
    @Test
    fun readStylePanel() {
        paparazzi.snapshot {
            Centered {
                ReadStylePanel(
                    state = ReadStyleState(
                        textSize = 16,
                        letterSpacing = 0,
                        lineSize = 10,
                        paragraphSpacing = 2,
                        pageAnim = PageAnim.COVER,
                        shareLayout = false,
                        presets = listOf(StylePresetUi("Default", true), StylePresetUi("Sepia", false)),
                    ),
                    onOpenFontWeight = {},
                    onOpenFont = {},
                    onOpenIndent = {},
                    onOpenChineseConverter = {},
                    onOpenPadding = {},
                    onOpenTip = {},
                    onTextSize = {},
                    onLetterSpacing = {},
                    onLineSize = {},
                    onParagraphSpacing = {},
                    onPageAnim = {},
                    onShareLayout = {},
                    onSelectPreset = {},
                )
            }
        }
    }

    /** 边距面板：区域切换 + 四边滑杆 + 两组锁定开关。 */
    @Test
    fun readPaddingPanel() {
        paparazzi.snapshot {
            Centered {
                ReadPaddingPanel(
                    state = ReadPaddingState(
                        region = PaddingRegion.BODY,
                        top = 20,
                        bottom = 20,
                        left = 12,
                        right = 12,
                        lockLR = false,
                        lockTB = false,
                    ),
                    onRegion = {},
                    onTop = {},
                    onBottom = {},
                    onLeft = {},
                    onRight = {},
                    onLockLR = {},
                    onLockTB = {},
                    onReset = {},
                )
            }
        }
    }

    /** 阅读页信息模板面板：模板编辑框 + 占位符芯片。 */
    @Test
    fun readerInfoTemplatePanel() {
        paparazzi.snapshot {
            Centered {
                ReaderInfoTemplatePanel(
                    state = ReaderInfoTemplateState(
                        template = "第 {chapter} 章 · {progress}%",
                        placeholders = listOf("{chapter}", "{title}", "{progress}", "{author}"),
                    ),
                    onTemplateChange = {},
                    onInsertPlaceholder = {},
                    onCancel = {},
                    onOk = {},
                )
            }
        }
    }

    /** 翻页键面板：上一页 / 下一页两槽 + 恢复。 */
    @Test
    fun pageKeyPanel() {
        paparazzi.snapshot {
            Centered {
                PageKeyPanel(
                    state = PageKeyState(prev = "VolumeDown", next = "VolumeUp"),
                    onPrevChange = {},
                    onNextChange = {},
                    onReset = {},
                    onCancel = {},
                    onOk = {},
                )
            }
        }
    }

    @Composable
    private fun Centered(content: @Composable () -> Unit) {
        Box(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                content()
            }
        }
    }
}
