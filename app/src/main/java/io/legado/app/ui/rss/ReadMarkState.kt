package io.legado.app.ui.rss

/**
 * RSS 条目已读判定与可见区批量标记链路的 sealed 状态、事件、条目快照与阈值定义
 * （纯 Kotlin，不碰平台 / 视图类型）。
 *
 * 为什么存在：条目「单条已读 / 可见区批量已读 / 全部已读 / 部分失败 / 非法拒绝」
 * 有多条出口。若用一个可空 Boolean 加两个计数器，已读再标的幂等跳过、批量里个别
 * 条目失败、空集合、超批量上限都会藏进默认值兜底；本件把每个出口钉成 sealed 分支，
 * 标记数 / 跳过数 / 失败 id 清单随态携带，消费方按态穷尽，禁 `null` 兜底、禁静默降级。
 *
 * 〔分工〕本件只定义条目模型、状态、事件与阈值；判定与逐条迁移规则见 [ReadMarkMachine]。
 * 未读计数的递减归 WB25 `UnreadCounter`，本件只产出标记结果，不直接改未读计数。
 */

/**
 * 已读标记链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object ReadMarkLimits {

    /**
     * 单次可见区批量标记的条目数上限；超过此值整批拒绝（[ReadMarkState.Rejected]），
     * 不逐条落地、不静默截断。
     *
     * 〔W21 锚点〕规格切片 `docs/落文-规格切片/` 全目录检索无 RSS 条目批量标记条数上限条目
     * （切片-10 书架页、切片-25 卡片设计规格只定阅读进度色态，不定批量条数）；仓内亦无 RSS
     * 批量标记既有常量。兜底取 200：对齐仓内 `app/src/main/java/io/legado/app/help/person/
     * AppearanceTable.kt:55` `APPEARANCE_PER_PERSON_MAX = 200` 同量级的单屏可勾选集合上限，
     * 待规格件确认后回源改一处。
     */
    const val MAX_BATCH_SIZE: Int = 200
}

/**
 * 单条 RSS 条目的已读快照：稳定标识、发布时间、已读标记。只携纯数据字段，不挂视图对象、
 * 数据库实体或源引用。
 *
 * @property id 条目稳定标识（源链接或原始标识的归一形式），供去重与批量匹配使用
 * @property publishTime 发布时间（epoch 毫秒）；本链路只原样保留，不据此重排列表
 * @property isRead `true` 表示条目已读；未读条目参与标记，已读条目重复标记按幂等跳过
 */
data class ReadMarkEntry(
    val id: String,
    val publishTime: Long,
    val isRead: Boolean,
)

/** 状态原因码：与 sealed 分支一一对应，供上层按码分支提示，不靠匹配字符串猜状态。 */
enum class ReadMarkReasonCode {
    /** 无变更：空集合、已读再标幂等跳过、全读再标，快照原样保留。 */
    NO_CHANGE,

    /** 已标记：本轮有新标读条目，携带标记数与幂等跳过数。 */
    MARKED,

    /** 全已读：全部已读事件落地后，快照内无未读条目。 */
    ALL_READ,

    /** 批量部分失败：批量中有条目失败，失败 id 清单与成功数随态携带，不影响其余条目。 */
    PARTIAL_FAILURE,

    /** 拒绝：入参被守卫挡回（id 空 / 条目不存在 / 超批量上限），快照原样保留。 */
    REJECTED,
}

/** 拒绝细分码：单条 / 批量入口的可归类出口；与 [ReadMarkState.Rejected] 一一对应。 */
enum class ReadMarkRejectReason {
    /** 标识为空白串（归一前显式拒绝，不落空白桶）。 */
    BLANK_ID,

    /** 操作落在快照中不存在的条目 id。 */
    UNKNOWN_ENTRY,

    /** 批量条目数超 [ReadMarkLimits.MAX_BATCH_SIZE]，整批拒绝不落地。 */
    BATCH_LIMIT,
}

/**
 * 批量中单个条目的失败记录：失败 id 与细分原因；部分失败分支必须逐条列出，不用计数顶替清单。
 *
 * @property id 失败条目标识（空白 id 原样保留以便上层定位）
 * @property reason 失败细分码
 */
data class ReadMarkFailure(
    val id: String,
    val reason: ReadMarkRejectReason,
)

/**
 * 已读标记链路状态（sealed 五态；调用方按原因码 / 按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface ReadMarkState {

    /** 状态原因码；与本分支一一对应。 */
    val reasonCode: ReadMarkReasonCode

    /** 无变更：空集合、已读再标幂等、全读再标；条目快照原样返回，不产生任何写回。 */
    data object NoChange : ReadMarkState {
        override val reasonCode: ReadMarkReasonCode = ReadMarkReasonCode.NO_CHANGE
    }

    /**
     * 已标记：本轮有新标读条目。
     *
     * @property markedCount 本次新标读的条目数（从未读翻为已读）
     * @property skippedCount 幂等跳过数：传入时已读、重复标记未产生变更的条目数
     */
    data class Marked(
        val markedCount: Int,
        val skippedCount: Int,
    ) : ReadMarkState {
        override val reasonCode: ReadMarkReasonCode = ReadMarkReasonCode.MARKED
    }

    /** 全已读：全部已读事件落地后快照内无未读条目；条目顺序与发布时间原样保留。 */
    data object AllRead : ReadMarkState {
        override val reasonCode: ReadMarkReasonCode = ReadMarkReasonCode.ALL_READ
    }

    /**
     * 批量部分失败：批量逐条处理后存在失败条目；失败清单与成功数随态携带，失败条目不影响
     * 其他条目标记，成功条目已落地。
     *
     * @property failures 失败条目清单（逐条带 id 与原因；部分失败必须列 id，禁只给计数）
     * @property failedIds 失败 id 清单（[failures] 中 id 的去重顺序投影，便于上层重试集取用）
     * @property successCount 本批成功新标读的条目数
     */
    data class BatchPartialFailure(
        val failures: List<ReadMarkFailure>,
        val failedIds: List<String>,
        val successCount: Int,
    ) : ReadMarkState {
        override val reasonCode: ReadMarkReasonCode = ReadMarkReasonCode.PARTIAL_FAILURE
    }

    /**
     * 拒绝：入参被守卫挡回；不写回快照，迁移前条目列表原样保留。
     *
     * @property reason 拒绝细分码
     * @property reasonText 可展示的拒绝原因说明
     */
    data class Rejected(
        val reason: ReadMarkRejectReason,
        val reasonText: String,
    ) : ReadMarkState {
        override val reasonCode: ReadMarkReasonCode = ReadMarkReasonCode.REJECTED
    }
}

/**
 * 已读标记链路事件（sealed 四类：单条标记、可见区批量、全部已读、失败集重试）。
 */
sealed interface ReadMarkEvent {

    /**
     * 单条标记已读：幂等——已读条目再标返回无变更，不产生计数变更。
     *
     * @property id 条目稳定标识；空白 / 不存在落 [ReadMarkState.Rejected]
     */
    data class MarkSingle(
        val id: String,
    ) : ReadMarkEvent

    /**
     * 可见区批量标记：只标记传入的 id 集合，不去拉取全量条目；集合外条目原样保留。
     *
     * @property ids 可见区待标记条目 id 集合；空集合返回无变更，超 [ReadMarkLimits.MAX_BATCH_SIZE]
     * 整批拒绝
     */
    data class MarkVisible(
        val ids: List<String>,
    ) : ReadMarkEvent

    /** 全部已读：快照内所有条目置为已读；条目顺序与发布时间不变，已全读时返回无变更。 */
    data object MarkAllRead : ReadMarkEvent

    /**
     * 失败集重试：仅重提上次部分失败遗留的失败 id 清单；本链路不持有历史台账，重试集合由
     * 调用方从上次 [ReadMarkState.BatchPartialFailure.failedIds] 取来传入。
     *
     * @property failedIds 待重试的失败 id 清单；空集合返回无变更，超批量上限整批拒绝
     */
    data class RetryFailed(
        val failedIds: List<String>,
    ) : ReadMarkEvent
}

/**
 * 标记迁移结果：更新后的条目快照 + 对应状态；拒绝 / 无变更分支快照原样返回，不修改入参列表。
 *
 * @property entries 迁移后条目快照（顺序、发布时间原样保留，仅已读标记可能翻转）
 * @property state 本次迁移落定的 sealed 状态
 */
data class ReadMarkResult(
    val entries: List<ReadMarkEntry>,
    val state: ReadMarkState,
)
