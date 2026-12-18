package io.legado.app.core.downloadstate

/**
 * 可关闭的自动行为（FEED-STATE-01 / DL-NET-01，P0-D）。
 *
 * 覆盖后台自动下载、自动清理、自动播放三类；每类独立开关，配置缺失 / 读不到时
 * 回落保守默认（关闭），不静默替用户跑后台动作。
 */
enum class AutoBehavior(
    /** 展示标签，直接进提示文案。 */
    val label: String,
    /** 修改路径：关闭时提示用户前往的设置位置。 */
    val settingsPath: String,
) {
    /** 后台自动下载（离线包 / 语音包等）。 */
    AUTO_DOWNLOAD("自动下载", "设置-下载管理"),

    /** 自动清理到期缓存。 */
    AUTO_CLEANUP("自动清理缓存", "设置-存储与缓存"),

    /** 后台自动播放 / 续播。 */
    AUTO_PLAY("自动播放", "设置-播放与听书"),
}

/**
 * 自动行为配置源：由接线层注入（设置存储 / 同步配置等），本件不绑定任何平台 API。
 *
 * 返回 null 表示配置未知 / 缺失；状态层按 [AutoBehaviorPolicy.safeDefault] 收口，
 * 不把「读不到」误判成「用户已开启」。
 */
fun interface BehaviorConfigSource {
    fun raw(behavior: AutoBehavior): Boolean?
}

/**
 * 单项自动行为的裁决结论。
 *
 * @param enabled 是否允许执行该自动行为
 * @param disabledHint 关闭时的提示文案（含修改路径）；开启为 null
 */
data class BehaviorDecision(
    val enabled: Boolean,
    val disabledHint: String?,
)

/**
 * 自动行为策略内核：开关读取 + 保守默认 + 关闭提示路径。
 *
 * 判定口径：
 * - 配置显式布尔值 → 以该值为准；
 * - 配置缺失 / 未知（null）→ 回落 [safeDefault]，保守默认关闭；
 * - 行为关闭时，提示文案必须带上 [AutoBehavior.settingsPath]，让用户知道去哪改。
 */
class AutoBehaviorPolicy(
    private val source: BehaviorConfigSource,
) {

    /**
     * 安全默认值：保守口径一律关闭。
     *
     * 为什么默认关：后台自动动作涉及流量 / 存储 / 续播，误开代价高于漏一次预取；
     * 显式开启由用户在设置里确认。
     */
    fun safeDefault(behavior: AutoBehavior): Boolean = false

    /** 该行为是否被允许；缺失配置回落安全默认。 */
    fun isEnabled(behavior: AutoBehavior): Boolean =
        source.raw(behavior) ?: safeDefault(behavior)

    /**
     * 关闭提示文案：行为名 + 修改路径，路径固定取枚举登记值，不在分支里拼。
     */
    fun disabledHint(behavior: AutoBehavior): String =
        "「${behavior.label}」已关闭；如需开启，前往 ${behavior.settingsPath}"

    /** 出裁决：enabled + 关闭提示；开启时不带提示。 */
    fun decide(behavior: AutoBehavior): BehaviorDecision {
        val enabled = isEnabled(behavior)
        return BehaviorDecision(
            enabled = enabled,
            disabledHint = if (enabled) null else disabledHint(behavior),
        )
    }

    companion object {
        /** 从布尔表构造一个内存策略（测试 / 首启兜底用）；键缺省即 null。 */
        fun fromMap(values: Map<AutoBehavior, Boolean>): AutoBehaviorPolicy =
            AutoBehaviorPolicy(BehaviorConfigSource { values[it] })
    }
}
