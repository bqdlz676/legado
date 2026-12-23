package io.legado.app.core.host.reviewcard

/**
 * 短评卡片装配模型（包 · reviewcard）。
 *
 * 解决什么：把一条原始短评（作者 / 正文 / 星级 / 阅读时长）收敛为一张不可变卡片快照，
 * 按字数截断、附评分与阅读时长参数，由宿主维护卡片序列；面板只消费快照，不做规则判断。
 * 本件纯 JVM 纯数据，不读系统时钟，nowMs 仅由入参透传留痕，可离线单测。
 *
 * 判据对齐：
 * - 正文超 MAX_CHARS 截断并补省略号，记录 truncated（判据①）；
 * - 星级钳到 [1, 5]，负入参归零侧记 invalid，超 5 记 capped（判据②）；
 * - 阅读分钟钳到 [0, MAX_MIN]，负入参记 invalid，超上限记 capped（判据③）；
 * - 序列按装配先后排列，被拒条目不进序列（判据④）；
 * - reviewKey 为空视为非法条目，拒绝装配并记 rejected（判据⑤）；
 * - 宿主四态 Ready / Degraded / Empty / Failed（判据⑥）。
 */

/** 卡片处置标记：供观测打点与单测断言。 */
enum class CardMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 收到非法数值被钳制。 */
    INVALID,

    /** 数值超上限被钳到上限。 */
    CAPPED,

    /** 正文超长被截断。 */
    TRUNCATED,

    /** 条目被拒（空 reviewKey / 空正文等）。 */
    REJECTED,

    /** 条目被撤回。 */
    RETIRED,
}

/**
 * 短评卡片快照（不可变，外部只读）。
 *
 * @property reviewKey 短评唯一键；空串表示空卡片。
 * @property author 作者名；空白入参回退为「匿名」。
 * @property excerpt 截断后的正文。
 * @property score 已钳制的星级，1–5。
 * @property readMinutes 已钳制的阅读时长（分钟）。
 * @property timeMs 装配时刻留痕，由入参透传。
 * @property truncated 正文是否发生过截断。
 */
data class CardItem(
    val reviewKey: String,
    val author: String,
    val excerpt: String,
    val score: Int,
    val readMinutes: Int,
    val timeMs: Long,
    val truncated: Boolean,
) {

    companion object {
        /** 正文展示字数上限，超出截断并补省略号。 */
        const val MAX_CHARS: Int = 60

        /** 阅读时长上限（分钟），超出按上限展示。 */
        const val MAX_MIN: Int = 1_440

        /** 作者空白时的回退署名。 */
        const val ANONYMOUS: String = "匿名"

        /** 空卡片：无键、无正文、零分零时长。 */
        val Empty: CardItem = CardItem(
            reviewKey = "",
            author = "",
            excerpt = "",
            score = 0,
            readMinutes = 0,
            timeMs = 0L,
            truncated = false,
        )
    }
}

/** 短评卡片事件封闭集合：迁移规则收口在 [ReviewcardHost]。 */
sealed interface ReviewcardEvent {

    /** 装配一条短评卡片；nowMs 仅留痕，不参与取钟。 */
    data class Assemble(
        val reviewKey: String,
        val author: String,
        val text: String,
        val score: Int,
        val readMinutes: Int,
        val nowMs: Long,
    ) : ReviewcardEvent

    /** 撤回指定短评卡片；其余卡片保持顺序不变。 */
    data class Retire(val reviewKey: String) : ReviewcardEvent

    /** 全量复位：清空卡片序列；累计统计不清零。 */
    data object Reset : ReviewcardEvent
}

/**
 * 宿主显式状态。
 * [Ready] 序列正常；[Degraded] 出现过 invalid / capped / truncated；
 * [Empty] 尚未装配任何卡片；[Failed] 保留供后续扩展。
 */
enum class ReviewcardStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
