package io.legado.app.core.lang

/**
 * 语言标签模型与「判定 → 逐级父语言 → 默认语言」回退状态机的封闭结论类型（纯数据、
 * 纯 JVM、零平台依赖、不读时钟 / 网络 / 资源文件）。
 *
 * 为什么单列本件：[LanguageFallbackResolver] 只负责解析、规范化与逐级下探；标签结构、
 * 四态结论与事件轨迹属于对外契约，先在本件钉死，接线层（i18n / TTS / 字体等）只认这组
 * sealed 分支，不许另造一套回退级别名。本件不做翻译、不查候选文案、不加载系统 Locale 隐式解析。
 *
 * 〔回退层级（自上而下，命中即停，禁止主语言直跳默认）〕完整标签（语言-脚本-地区）→
 * 去地区（语言-脚本）→ 去脚本（仅主语言）→ 默认语言。链上无任何祖先命中支持集时，
 * 显式落到默认标签并标记 unknown；标签本身非法（空 / 全空白 / 超长 / 非法字符 / 主语言非法）
 * 落 [LanguageFallbackState.Unparseable]，不猜默认、不静默降级。
 *
 * 〔边界口径〕四态互斥，结论一律带原因或已尝试链路；禁 `null`、禁空白态、禁静默吞异常。
 */

/**
 * 子标签被丢弃的层级：回退链每下探一级记一条事件，level 标明丢掉的是哪一段。
 */
enum class DropLevel {
    /** 丢弃地区子标签（如 `zh-Hant-TW` → `zh-Hant`）。 */
    REGION,

    /** 丢弃脚本子标签（如 `zh-Hant` → `zh`）。 */
    SCRIPT,

    /** 丢弃变体 / 扩展子标签（非语言、非脚本、非地区的其余段）。 */
    VARIANT,
}

/**
 * 结构化语言标签：按 BCP-47 书写序拆为主语言、脚本、地区、变体四段。
 *
 * @property primary 主语言段（首个 `-` 前），恒为小写，如 `zh` / `en`。
 * @property script 脚本子标签，首字母大写其余小写，如 `Hant` / `Hans`；无则为 `null`。
 * @property region 地区子标签，恒为大写，如 `TW` / `US`；无则为 `null`。
 * @property variants 变体 / 扩展子标签，恒为小写，按原始出现序保留；无则为空表。
 */
data class LanguageTag(
    val primary: String,
    val script: String?,
    val region: String?,
    val variants: List<String>,
) {
    /**
     * 规范化标签串：`primary[-script][-region][-variants...]`，段间以 `-` 连接；
     * 大小写口径见各字段说明。同结构标签两次拼接逐字一致（幂等）。
     */
    fun canonical(): String {
        val parts = mutableListOf(primary)
        script?.let(parts::add)
        region?.let(parts::add)
        parts.addAll(variants)
        return parts.joinToString("-")
    }
}

/**
 * 状态机事件轨迹：解析接受、逐级丢弃子标签、命中父语言、切换默认、拒绝各记一条；
 * 结论分支内带完整事件表，便于上层留痕、回放与定位是哪一级下探。
 */
sealed interface FallbackEvent {

    /** 标签解析通过并完成规范化；[canonical] 为规范化后完整标签。 */
    data class TagAccepted(val canonical: String) : FallbackEvent

    /** 回退下探一级：从 [from] 丢掉 [level] 段得到 [to]。 */
    data class DroppedSubtag(
        val level: DropLevel,
        val from: String,
        val to: String,
    ) : FallbackEvent

    /** 在祖先标签 [parentTag] 上命中支持集；本件是父语言级回退落点。 */
    data class MatchedParent(val parentTag: String) : FallbackEvent

    /** 链上无祖先命中，切到默认标签 [defaultTag]；[unknown] 标主语言未在支持集内识别。 */
    data class SwitchedToDefault(val defaultTag: String, val unknown: Boolean) : FallbackEvent

    /** 标签被拒绝；[reason] 为拒绝原因（空 / 空白 / 超长 / 非法字符 / 主语言非法）。 */
    data class Rejected(val reason: String) : FallbackEvent
}

/**
 * 回退结论四态封闭集：已判定 / 回退到父语言 / 回退到默认 / 无法判定。
 *
 * 消费方按 `when` 穷尽四支；新增层级必须先扩本 sealed，禁止在分支外补 `else` 静默兜底。
 */
sealed interface LanguageFallbackState {

    /**
     * 已判定：结构化标签解析通过；若调用方给了支持集，完整标签精确命中，未给支持集则
     * 结构合法即判已判定。
     *
     * @property tag 解析后的结构化标签。
     * @property canonical 规范化完整标签。
     * @property fallbackChain 从完整标签逐级下探到主语言的候选链（含完整标签本身）。
     * @property events 本次判定的事件轨迹。
     */
    data class Determined(
        val tag: LanguageTag,
        val canonical: String,
        val fallbackChain: List<String>,
        val events: List<FallbackEvent>,
    ) : LanguageFallbackState

    /**
     * 回退到父语言：完整标签未入支持集，命中去地区 / 去脚本后的某一级祖先标签。
     *
     * @property requested 请求标签的结构化形态。
     * @property parentTag 命中祖先的结构化形态。
     * @property parentCanonical 命中祖先的规范化标签串。
     * @property fallbackChain 已按序尝试过的候选链（完整标签在前，主语言在后）。
     * @property events 本次回退的事件轨迹。
     */
    data class FallbackToParent(
        val requested: LanguageTag,
        val parentTag: LanguageTag,
        val parentCanonical: String,
        val fallbackChain: List<String>,
        val events: List<FallbackEvent>,
    ) : LanguageFallbackState

    /**
     * 回退到默认：整条候选链无任何祖先命中支持集，落到默认标签。
     *
     * @property requestedCanonical 请求标签的规范化形态；非法到无法规范化时回写原始串。
     * @property defaultTag 实际采用的默认标签。
     * @property unknown 请求主语言未在支持集内识别，需上层按未知语种留痕。
     * @property attemptedChain 已按序尝试过的候选链（不含默认标签本身）。
     * @property reason 落到默认的原因说明。
     * @property events 本次判定的事件轨迹。
     */
    data class FallbackToDefault(
        val requestedCanonical: String,
        val defaultTag: String,
        val unknown: Boolean,
        val attemptedChain: List<String>,
        val reason: String,
        val events: List<FallbackEvent>,
    ) : LanguageFallbackState

    /**
     * 无法判定：标签空 / 全空白 / 超长 / 含非法字符 / 主语言段非法；带原始串与原因，
     * 不猜测主语言、不落默认标签。
     *
     * @property raw 原始输入串（原样带回，不做裁剪清洗）。
     * @property reason 无法判定的具体原因。
     * @property events 本次判定的事件轨迹（拒绝事件在末位）。
     */
    data class Unparseable(
        val raw: String,
        val reason: String,
        val events: List<FallbackEvent>,
    ) : LanguageFallbackState
}
