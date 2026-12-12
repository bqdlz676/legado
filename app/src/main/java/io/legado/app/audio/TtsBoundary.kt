package io.legado.app.audio

/**
 * 朗读边界情形（X74）：无引擎 / 语音包缺失 / 初始化超时 / 初始化失败，各自给出明确、
 * 可操作的提示文案。纯数据枚举，不持 Context、不弹框；提示由壳层面板按 [TtsBoundaryMessage]
 * 渲染横幅或对话框。
 */
enum class TtsIssue {

    /** 系统未安装任何文字转语音引擎（`TextToSpeech.getEngines()` 列表为空）。 */
    NO_ENGINE,

    /** 引擎可用，但目标语言的语音数据缺失或引擎不支持该语言（`isLanguageAvailable` 落空）。 */
    VOICE_PACK_MISSING,

    /** 构造后超时阈值内未收到初始化回调（系统引擎卡住或无响应）。 */
    INIT_TIMEOUT,

    /** 初始化回调返回非 `TextToSpeech.SUCCESS` 的失败状态。 */
    INIT_FAILED,
}

/**
 * 一条边界提示：[title] 短标题上屏首行，[guidance] 告诉用户去哪处理；[detail] 带引擎侧
 * 原始状态码 / 诊断信息，便于排障，可二次折叠。
 */
data class TtsBoundaryMessage(
    val issue: TtsIssue,
    val title: String,
    val guidance: String,
    val detail: String,
)

object TtsBoundary {

    /** 初始化等待阈值：超过此时长未回调即判超时，避免界面无限转圈。 */
    const val DEFAULT_TIMEOUT_MS: Long = 8_000L

    /** 按情形取提示文案；[detail] 接入引擎返回的状态码或诊断串。 */
    fun describe(issue: TtsIssue, detail: String = ""): TtsBoundaryMessage = when (issue) {
        TtsIssue.NO_ENGINE -> TtsBoundaryMessage(
            issue = issue,
            title = "未找到可用的朗读引擎",
            guidance = "系统尚未安装文字转语音引擎。请在系统设置 → 语言和输入法 → 文字转语音" +
                "输出中安装或选择一个引擎，再回到本页重试。",
            detail = detail,
        )

        TtsIssue.VOICE_PACK_MISSING -> TtsBoundaryMessage(
            issue = issue,
            title = "当前语言的语音包缺失",
            guidance = "引擎已就绪，但缺少正文语言的语音数据。请在系统文字转语音设置中下载" +
                "对应语言的语音包，或切换到已安装语音的引擎 / 语言后再试。",
            detail = detail,
        )

        TtsIssue.INIT_TIMEOUT -> TtsBoundaryMessage(
            issue = issue,
            title = "朗读引擎初始化超时",
            guidance = "系统引擎响应过慢（超过 ${DEFAULT_TIMEOUT_MS / 1_000} 秒）。请稍后重试；" +
                "若持续超时，可在系统文字转语音设置中切换默认引擎。",
            detail = detail,
        )

        TtsIssue.INIT_FAILED -> TtsBoundaryMessage(
            issue = issue,
            title = "朗读引擎初始化失败",
            guidance = "引擎返回了失败状态。请检查语音包是否完整、引擎是否被停用，必要时在" +
                "系统文字转语音设置中重新选择引擎。",
            detail = detail,
        )
    }
}
