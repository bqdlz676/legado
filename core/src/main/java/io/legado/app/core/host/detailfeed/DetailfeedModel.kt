package io.legado.app.core.host.detailfeed

/**
 * 详情条目流装配契约：章节 / 简介 / 标签三组条目按权重排序并编号，
 * 纯 JVM ViewState，不碰 Compose、不碰文件；本包与其他 host 子目录互不 import。
 */

/** 条目来源分组：章节正文入口、简介摘录、标签。 */
enum class FeedKind {
    /** 章节入口条目。 */
    Chapter,

    /** 简介摘录条目。 */
    Synopsis,

    /** 标签条目。 */
    Tag,
}

/**
 * 装配前的原始条目（不可变，外部只读）。
 *
 * @property id 条目唯一标识；空白视为非法输入（判据③）。
 * @property kind 来源分组。
 * @property weight 排序权重，钳到 [0, 1000]（判据①）。
 * @property title 展示标题；空白视为非法输入（判据③）。
 */
data class FeedEntry(
    val id: String,
    val kind: FeedKind,
    val weight: Int,
    val title: String,
)

/**
 * 装配后的有序条目：[rank] 从 1 开始编号（判据②）。
 *
 * @property rank 装配序号，按权重降序回填。
 * @property entry 权重归一化之后的条目。
 */
data class AssembledItem(
    val rank: Int,
    val entry: FeedEntry,
)

/**
 * 条目流快照（不可变，外部只读）。
 *
 * @property items 权重降序、同权重按入流先后稳定排序后的编号条目。
 * @property accepted 被接受入流的条目数。
 * @property dropped 被拒入丢弃的条目数。
 * @property totalWeight 被接受条目的权重之和（判据④）。
 */
data class FeedSnapshot(
    val items: List<AssembledItem>,
    val accepted: Int,
    val dropped: Int,
    val totalWeight: Int,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed；不使用 null 兜底。 */
sealed interface DetailfeedStage {

    /** 条目齐全、无降级痕迹。 */
    data object Ready : DetailfeedStage

    /** 条目可用但权重曾被钳制，渲染时给出弱化提示。 */
    data object Degraded : DetailfeedStage

    /** 流中尚无被接受条目。 */
    data object Empty : DetailfeedStage

    /** 不可恢复的装配失败；[reason] 为非空描述。 */
    data class Failed(val reason: String) : DetailfeedStage
}

/** 事件封闭集合：追加条目、整批替换、复位；迁移收口在 [DetailfeedHost]。 */
sealed interface DetailfeedEvent {

    /** 追加单条条目；权重越界钳制，标识或标题空白拒入。 */
    data class AddEntry(
        val id: String,
        val kind: FeedKind,
        val weight: Int,
        val title: String,
    ) : DetailfeedEvent

    /** 整批替换现有条目；逐条校验后重新装配。 */
    data class ReplaceAll(val entries: List<FeedEntry>) : DetailfeedEvent

    /** 复位到空流。 */
    data object Reset : DetailfeedEvent
}

/** 处置标记：常规 / 钳制 / 拒入 / 降级 / 非法输入。 */
enum class DetailfeedMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 权重越界被钳回（判据①）。 */
    CLAMPED,

    /** 条目非法被丢弃。 */
    REJECTED,

    /** 整批替换中出现过钳制，进入 Degraded。 */
    DEGRADED,

    /** 状态机内部不变量失守，进 Failed。 */
    INVALID,
}
