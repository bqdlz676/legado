package io.legado.app.ui.clip

/**
 * 剪贴板复制动作受理与超长截断判定的模型、拒绝原因、集中阈值与 sealed 出口（纯 Kotlin，
 * 不碰平台 / 视图类型、不读系统剪贴板、不做 IO）。
 *
 * 为什么存在：阅读侧把条文 / 人名 / 地名复制到剪贴板前，需要一份与平台剪贴板无关的受理口径：
 * 空串与纯空白要不要受理、长度上限为 0 或为负怎么判、超长文本是整段拒绝还是按前缀截断并留痕、
 * 与上一轮完全相同的连续复制要不要重复计次。若用可空串加布尔兜底，这些边界会藏进默认值；本件
 * 把每个出口钉成 sealed 分支，消费方按态穷尽，不读成 `null` 兜底，也不静默降级。
 *
 * 〔分工〕本件只定义快照模型、拒绝原因码、阈值与状态出口；受理 / 截断 / 合并 / 拒绝的纯裁决规则
 * 见 [ClipCopyPlanner]。本件不写剪贴板、不读剪贴板、不联网、不读时钟；平台读写由后置接线层接
 * `core/port/ClipboardPort` 完成，本域不引用端口类型。
 */

/**
 * 当前复制快照：上一轮被受理（含截断受理）落库的文本与累计受理次数。
 *
 * 为什么用快照而不是把「上一轮文本」散进调用方布尔：重复复制判重必须能回看上一轮落库文本；
 * 快照是不可变纯数据，裁决器不就地改它，下一快照由裁决结论派生。
 *
 * @property lastText 上一轮受理落库的文本；空串表示尚无受理记录（初始快照口径）。
 * @property acceptedCount 累计受理次数（受理 + 截断受理各计一次）；同内容连续复制不递增。
 */
data class ClipCopySnapshot(
    val lastText: String,
    val acceptedCount: Int,
) {

    companion object {

        /** 初始快照：无历史文本，受理次数为 0。 */
        val initial: ClipCopySnapshot = ClipCopySnapshot("", 0)
    }
}

/**
 * 复制受理拒绝原因码：与 [ClipCopyState.Rejected] 一一对应，供上层按码分流提示，不靠匹配
 * 人读字符串猜原因。
 */
enum class ClipCopyRejectReason {

    /** 内容为空串：长度 0，不发起受理。 */
    EMPTY_CONTENT,

    /** 内容为纯空白：去空白后长度 0（空格 / 制表 / 换行等），不发起受理。 */
    BLANK_CONTENT,

    /** 长度上限为 0：没有任何字符可受理，整段拒绝。 */
    LIMIT_ZERO,

    /** 长度上限为负：上限不是合法正整数，整段拒绝，不静默按 0 或兜底上限处理。 */
    LIMIT_NEGATIVE,
}

/**
 * 复制受理集中阈值：默认长度上限只在此处出现一次，改口径只改本对象；裁决器主入口仍由调用方
 * 显式传 `limit`，本常量仅供未传上限的调用方兜底。
 *
 * 〔规格出处〕规格切片与既有编辑器安全件均未列「剪贴板单条复制文本」长度口径；下列默认值为边界
 * 兜底（取值理由见交付报告 §交付）。长度一律按 UTF-16 码元（`String.length`）计，不按字节、
 * 不按码点；阈值类型固定 [Int]，裁决器显式判正。
 */
object ClipCopyLimits {

    /**
     * 默认复制文本长度上限（UTF-16 码元计）：4000。
     *
     * 兜底理由：面向剪贴板单条粘贴，量级与词典复制输出同档（`app/src/main/java/io/legado/app/ui/dict/DictCopyState.kt:96`
     * `DictCopyLimits.MAX_TOTAL_LENGTH = 4000`）；超长走 [ClipCopyState.Clamped] 前缀截断并留痕，
     * 不在本域整段拒绝。规格后续给出口径时先回本常量，再同步测试夹具。
     */
    const val DEFAULT_MAX_LENGTH: Int = 4000
}

/**
 * 复制受理全部出口；消费方按态穷尽分支，禁止把拒绝读成 `null` 或静默兜底。
 *
 * 四族互斥：[Accepted] 新内容在限内受理；[Clamped] 超长按前缀截断受理并留痕；[Merged] 与快照
 * 同内容，合并入既有记录、不重复计次；[Rejected] 空 / 纯空白 / 上限为 0 / 上限为负，不降级。
 */
sealed interface ClipCopyState {

    /**
     * 已受理：新内容与快照不同且长度在限内，原样落库，受理次数 +1。
     *
     * @property text 受理落库文本（原样保留，未裁剪）。
     * @property length 文本字符数（UTF-16 码元计），恒等于 `text.length`。
     * @property acceptedCount 本结论后的累计受理次数。
     */
    data class Accepted(
        val text: String,
        val length: Int,
        val acceptedCount: Int,
    ) : ClipCopyState

    /**
     * 截断受理：新内容超长，按上限取前段落库，被裁部分显式留痕；受理次数 +1。
     *
     * @property text 截断后落库文本（前段，长度恒为上限值）。
     * @property originalLength 原始新内容字符数（UTF-16 码元计），恒大于 `keptLength`。
     * @property keptLength 截断后保留字符数，恒等于上限值。
     * @property truncated 截断留痕标志；本族恒为 `true`。
     * @property acceptedCount 本结论后的累计受理次数。
     */
    data class Clamped(
        val text: String,
        val originalLength: Int,
        val keptLength: Int,
        val truncated: Boolean,
        val acceptedCount: Int,
    ) : ClipCopyState

    /**
     * 合并（重复复制抑制）：新内容与上一轮快照完全相同，并入既有记录，受理次数不递增，
     * 不产生第二条复制记录。
     *
     * @property lastText 既有快照文本（原样回带，未加工）。
     * @property acceptedCount 快照原累计受理次数（未递增）。
     */
    data class Merged(
        val lastText: String,
        val acceptedCount: Int,
    ) : ClipCopyState

    /**
     * 拒绝：空串 / 纯空白 / 上限为 0 / 上限为负；不降级为空文本，也不返回空串剪贴板内容。
     *
     * @property reason 拒绝类别，供 `when` 穷尽判定。
     * @property detail 人读说明留痕，带上限数值或空白判定口径，非空。
     * @property rawContent 被拒新内容原文（原样回带，未加工）；上限类拒绝为传入原值。
     */
    data class Rejected(
        val reason: ClipCopyRejectReason,
        val detail: String,
        val rawContent: String,
    ) : ClipCopyState
}
