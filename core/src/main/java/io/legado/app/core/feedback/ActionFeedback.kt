package io.legado.app.core.feedback

/**
 * FEED-TOAST-01 统一动作反馈集内核（toast / 动效日夜成对 / 退化文字 toast）。
 *
 * 规格落点（§6.7 FEED-TOAST-01）：收藏成功 / 已加入稍后再读 / 已切换字体等反馈；动效日夜成对。
 * 断言：每个动作有对应 toast；暗色有配对资源。kill switch：动效失败直接显示文字 toast。
 *
 * 基线差距：`InkToast` / `ToastUtils` 与阅读内分散 `toastOnUi`，无「动作 → 反馈」统一注册表；
 * 收藏、稍后再读、切字体成套文案未集中定义。本件把动作枚举、反馈文案、日夜配对键与退化口径
 * 收口为纯内核，宿主反馈件按注册表出 toast。
 *
 * 二阶影响：
 *  - 动作与反馈一一对应：新增动作只在注册表补一行，不散落到各页面；
 *  - 日夜成对：每个动效键带亮色/暗色配对资源键，缺侧回落文字 toast；
 *  - 退化兜底：动效播放失败不吞提示，直接落文字 toast。
 */
enum class FeedbackAction {

    /** 收藏成功。 */
    FAVORITE,

    /** 加入稍后再读。 */
    ADD_BACKLOG,

    /** 加入追更。 */
    FOLLOW_UP,

    /** 切换字体 / 字号档。 */
    SWITCH_FONT,

    /** 保存 / 导出成功。 */
    SAVE_SUCCESS,

    /** 删除（划线碎墨）。 */
    DELETE,

    /** 加书签。 */
    BOOKMARK,

    /** 听书播放 / 暂停。 */
    TTS_PLAY,
}

/** 反馈强弱配色（对应 InkToast 三色：成功暖金 / 失败朱砂 / 提示石青）。 */
enum class FeedbackTone { SUCCESS, FAILURE, INFO }

/**
 * 动作反馈模型。
 *
 * @param action 动作枚举。
 * @param toastText 文字 toast 正文。
 * @param tone 反馈配色。
 * @param dayNightPairKey 日夜成对动效资源键（亮色/暗色配对前缀）。
 * @param degradeToText 动效失败是否退化文字 toast（规格恒为 true）。
 */
data class ActionFeedback(
    val action: FeedbackAction,
    val toastText: String,
    val tone: FeedbackTone,
    val dayNightPairKey: String,
    val degradeToText: Boolean,
)

/**
 * 动作反馈注册表：动作 → 成套 toast / 动效键。
 */
object FeedbackRegistry {

    private val registry: Map<FeedbackAction, ActionFeedback> = mapOf(
        FeedbackAction.FAVORITE to ActionFeedback(
            action = FeedbackAction.FAVORITE,
            toastText = "已收藏",
            tone = FeedbackTone.SUCCESS,
            dayNightPairKey = "fx_favorite",
            degradeToText = true,
        ),
        FeedbackAction.ADD_BACKLOG to ActionFeedback(
            action = FeedbackAction.ADD_BACKLOG,
            toastText = "已加入稍后再读",
            tone = FeedbackTone.INFO,
            dayNightPairKey = "fx_backlog",
            degradeToText = true,
        ),
        FeedbackAction.FOLLOW_UP to ActionFeedback(
            action = FeedbackAction.FOLLOW_UP,
            toastText = "已加入追更",
            tone = FeedbackTone.INFO,
            dayNightPairKey = "fx_follow_up",
            degradeToText = true,
        ),
        FeedbackAction.SWITCH_FONT to ActionFeedback(
            action = FeedbackAction.SWITCH_FONT,
            toastText = "已切换字体",
            tone = FeedbackTone.INFO,
            dayNightPairKey = "fx_font_switch",
            degradeToText = true,
        ),
        FeedbackAction.SAVE_SUCCESS to ActionFeedback(
            action = FeedbackAction.SAVE_SUCCESS,
            toastText = "已保存",
            tone = FeedbackTone.SUCCESS,
            dayNightPairKey = "fx_save",
            degradeToText = true,
        ),
        FeedbackAction.DELETE to ActionFeedback(
            action = FeedbackAction.DELETE,
            toastText = "已删除",
            tone = FeedbackTone.FAILURE,
            dayNightPairKey = "fx_delete",
            degradeToText = true,
        ),
        FeedbackAction.BOOKMARK to ActionFeedback(
            action = FeedbackAction.BOOKMARK,
            toastText = "已加书签",
            tone = FeedbackTone.INFO,
            dayNightPairKey = "fx_bookmark",
            degradeToText = true,
        ),
        FeedbackAction.TTS_PLAY to ActionFeedback(
            action = FeedbackAction.TTS_PLAY,
            toastText = "朗读开始",
            tone = FeedbackTone.INFO,
            dayNightPairKey = "fx_tts",
            degradeToText = true,
        ),
    )

    /** 取动作反馈；未登记回落通用成功提示（不缺反馈）。 */
    fun feedbackFor(action: FeedbackAction): ActionFeedback =
        registry[action] ?: ActionFeedback(
            action = action,
            toastText = "操作完成",
            tone = FeedbackTone.SUCCESS,
            dayNightPairKey = "fx_generic",
            degradeToText = true,
        )

    /** 注册表收录动作（供覆盖率核对）。 */
    fun registeredActions(): Set<FeedbackAction> = registry.keys

    /**
     * 日夜配对资源键：同一动效出亮色 / 暗色两侧；缺侧回落文字 toast。
     * @param pairKey 配对前缀。
     * @param dark 是否暗色侧。
     */
    fun pairedAssetKey(pairKey: String, dark: Boolean): String =
        if (dark) "${pairKey}_dark" else "${pairKey}_light"
}
