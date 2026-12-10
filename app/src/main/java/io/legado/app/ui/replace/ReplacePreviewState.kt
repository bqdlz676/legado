package io.legado.app.ui.replace

/**
 * 替换规则预览状态机：sealed 状态、事件、命中段快照与拒绝原因码定义（纯 Kotlin，不碰平台 / 视图类型）。
 *
 * 为什么存在：规则编辑期需要在「选规则 → 提交正文 → 命中 / 无命中 / 拒绝 / 超量截断 / 失败」
 * 之间给出可穷尽的出口。若用一个布尔 loading 加可空 error 串州，边界会藏进可空字段；本件把
 * 每个出口钉成 sealed 分支，规则标识、命中段数与是否截断随状态携带，消费方按态穷尽分支，
 * 禁 `null` 兜底、禁静默降级。预览只算不写：本件及其归约器只切命中段、计数与归类，绝不修改
 * 输入正文，也不接 Compose、不接导出（C2R2 / C2R3 / C2R5 不在本单范围）。
 *
 * 〔分工〕本件只定义状态、事件与阈值；状态迁移规则见 [ReplacePreviewReducer]。
 */

/**
 * 预览规则的纯数据镜像：只携带预览判定所需字段，不绑定实体、视图或平台类型。
 *
 * @property ruleKey 规则标识（实体 id 的字符串形式，或编辑期临时键），供状态回挂归属
 * @property pattern 规则模式：正则模式或字面串，空白规则在归约期显式拒绝
 * @property replacement 替换串；预览不执行替换，仅随规则回挂，供后续展示替换后对照
 * @property isRegex `true` 按正则扫描；`false` 按纯字面串扫描，元字符按普通字符
 */
data class PreviewRule(
    val ruleKey: String,
    val pattern: String,
    val replacement: String,
    val isRegex: Boolean,
)

/**
 * 一段命中切片：在预览正文中的起止下标与命中原文。
 *
 * @property start 命中段起始下标（含），按字符计
 * @property end 命中段结束下标（不含），与 [start] 之差即命中字面长度
 * @property matchedText 命中原文片段；原样保留换行、全半角与代理对，不做归一
 */
data class PreviewSegment(
    val start: Int,
    val end: Int,
    val matchedText: String,
)

/**
 * 预览被显式拒绝的原因码；与 sealed 分支一一对应，供上层按码分支提示，不靠匹配字符串猜状态。
 */
enum class PreviewRejectReason {
    /** 规则模式为空白：无扫描对象，不发起预览。 */
    EMPTY_RULE,

    /** 正则模式编译失败或扫描期抛出语法异常：模式非法，不按字面串兜底匹配。 */
    INVALID_REGEX,

    /** 预览正文长度超 [ReplacePreviewLimits.MAX_PREVIEW_TEXT_LENGTH]：显式拒绝，不静默截断正文。 */
    TEXT_TOO_LONG,
}

/**
 * 预览状态机集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object ReplacePreviewLimits {

    /**
     * 预览正文长度上限（字符计，含本值）。
     *
     * 口径锚定：对齐既有样本截断口径 `app/src/main/java/io/legado/app/help/config/ReplacePreviewConfig.kt:11`
     * 的 `MAX_SAMPLE_LENGTH = 300`；本件不引用该偏好对象以保持零平台依赖，数值沿用同一档，
     * 避免预览态与持久化样本两套长度口径。
     */
    const val MAX_PREVIEW_TEXT_LENGTH: Int = 300

    /**
     * 命中段展开上限（段数，含本值）；超过后只留前段并回传真实总数。
     *
     * 兜底说明：规格文件未给预览命中段上限，此处兜底取 50；预览面板为有界列表，超出段数
     * 只计数不展开，避免长文 + 高频规则把留痕列表撑爆。取值与内核留痕上限同档：
     * `core/src/main/java/io/legado/app/core/rule/CleanRuleMatcher.kt:31` 的 `TRACE_LIMIT = 50`。
     */
    const val MAX_PREVIEW_HITS: Int = 50
}

/**
 * 预览链路状态（sealed 八态；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface ReplacePreviewState {

    /** 本轮预览绑定的规则；空闲 / 无规则失败态为 `null`。 */
    val rule: PreviewRule?

    /** 已确认命中段数；非命中态恒为 0。超量截断态记真实命中总数。 */
    val hitCount: Int

    /** 空闲：初始态，未选规则、无在途预览。 */
    data object Idle : ReplacePreviewState {
        override val rule: PreviewRule? = null
        override val hitCount: Int = 0
    }

    /**
     * 待预览：规则已选定，等待提交正文触发扫描。
     *
     * @property rule 本轮绑定规则
     */
    data class AwaitingPreview(
        override val rule: PreviewRule,
    ) : ReplacePreviewState {
        override val hitCount: Int = 0
    }

    /**
     * 预览中：已有在途扫描请求；请求序号用于丢弃迟到的旧结果。
     *
     * @property rule 本轮绑定规则
     * @property requestId 本轮请求序号；回包序号不匹配即判旧结果丢弃，不覆盖新结果
     */
    data class Previewing(
        override val rule: PreviewRule,
        val requestId: Long,
    ) : ReplacePreviewState {
        override val hitCount: Int = 0
    }

    /**
     * 命中 N 段：规则在正文内找到命中，未触及展开上限。
     *
     * @property rule 本轮绑定规则
     * @property segments 命中切片列表，按正文先后顺序排列
     * @property hitCount 命中段数，与 [segments] 长度一致
     * @property truncated `true` 表示命中曾触及截断口径；常规命中恒为 `false`
     */
    data class Matched(
        override val rule: PreviewRule,
        val segments: List<PreviewSegment>,
        override val hitCount: Int,
        val truncated: Boolean = false,
    ) : ReplacePreviewState

    /**
     * 无命中：规则合法但正文内一段未中，进空态提示，不伪装成命中，也不回退模糊匹配。
     *
     * @property rule 本轮绑定规则
     */
    data class NoMatch(
        override val rule: PreviewRule,
    ) : ReplacePreviewState {
        override val hitCount: Int = 0
    }

    /**
     * 显式拒绝：空规则 / 正则非法 / 正文超长，带原因码交上层提示，不静默转空态或缓存兜底。
     *
     * @property rule 本轮绑定规则；规则尚不可知时为 `null`
     * @property reason 拒绝原因码，与 [PreviewRejectReason] 一一对应
     */
    data class Rejected(
        override val rule: PreviewRule?,
        val reason: PreviewRejectReason,
    ) : ReplacePreviewState {
        override val hitCount: Int = 0
    }

    /**
     * 超量截断：命中段数超 [ReplacePreviewLimits.MAX_PREVIEW_HITS]；[segments] 仅保留前段，
     * [hitCount] 为真实命中总数，截断已显式标记，不静默丢候选。
     *
     * @property rule 本轮绑定规则
     * @property segments 截断后保留的前段命中切片
     * @property hitCount 真实命中总数；与 [segments] 长度不一致即表示发生截断
     */
    data class OverflowTruncated(
        override val rule: PreviewRule,
        val segments: List<PreviewSegment>,
        override val hitCount: Int,
    ) : ReplacePreviewState

    /**
     * 失败：扫描过程出现未归类异常，带说明交上层重试；不伪装成无命中。
     *
     * @property rule 本轮绑定规则；规则尚不可知时为 `null`
     * @property message 失败说明，记录异常归类，不抛裸栈给视图层
     */
    data class Failed(
        override val rule: PreviewRule?,
        val message: String,
    ) : ReplacePreviewState {
        override val hitCount: Int = 0
    }
}

/**
 * 预览链路事件（sealed 七类）；归约器按 `(state, event)` 纯函数迁移，不持有可变状态。
 */
sealed interface ReplacePreviewEvent {

    /**
     * 选定 / 切换规则：旧在途结果随之失效。
     *
     * @property rule 新选中的规则
     * @property requestId 本轮规则切换序号，用于后续迟到结果对账
     */
    data class RuleChanged(
        val rule: PreviewRule,
        val requestId: Long,
    ) : ReplacePreviewEvent

    /**
     * 从待预览态发起扫描，进入预览中。
     *
     * @property requestId 本轮请求序号
     */
    data class PreviewStarted(
        val requestId: Long,
    ) : ReplacePreviewEvent

    /**
     * 提交预览正文并同步归类；归约器当场切命中段并给出终端态。
     *
     * @property text 待扫描正文；只读入参，归约器绝不回写
     * @property requestId 本轮请求序号，与在途序号对账用
     */
    data class PreviewRequested(
        val text: String,
        val requestId: Long,
    ) : ReplacePreviewEvent

    /**
     * 扫描成功回包：命中段结果。
     *
     * @property requestId 回包对应的请求序号
     * @property segments 命中切片列表
     * @property totalHits 真实命中总数
     * @property truncated 是否触及截断口径
     */
    data class PreviewSucceeded(
        val requestId: Long,
        val segments: List<PreviewSegment>,
        val totalHits: Int,
        val truncated: Boolean,
    ) : ReplacePreviewEvent

    /**
     * 规则被显式拒绝回包。
     *
     * @property requestId 回包对应的请求序号
     * @property reason 拒绝原因码
     */
    data class PreviewRejected(
        val requestId: Long,
        val reason: PreviewRejectReason,
    ) : ReplacePreviewEvent

    /**
     * 扫描失败回包。
     *
     * @property requestId 回包对应的请求序号
     * @property message 失败说明
     */
    data class PreviewFailed(
        val requestId: Long,
        val message: String,
    ) : ReplacePreviewEvent

    /** 退出预览，回到空闲态。 */
    data object Reset : ReplacePreviewEvent
}
