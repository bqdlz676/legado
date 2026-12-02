package io.legado.app.core.badge

/**
 * 书架「书籍状态角标」裁决与排布纯 JVM 内核件（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么存在：书架卡片上要挂哪几枚短角标（文件缺失 / 弃读 / 已读完 / 有更新 /
 * 有批注 / 停读已久 / 在读）、各自排哪个角、容量不够时挤掉谁，是一条可复现的规则；
 * 视觉层只读本件输出的描述去绘制，内核不碰任何 Canvas / View / 平台类型。
 *
 * 〔分工边界〕
 * - 本件只做：状态互斥与包含裁决、候选优先级排序、四角位排布、容量取舍与落选留痕、
 *   文案键解析与兜底。不写库、不联网、不读系统时钟、不做绘制、不碰 `core/shelf`、
 *   `core/sort`、`core/health`、`core/component` 等既有目录。
 * - 时间一律由入参 `now`（epoch 毫秒）传入；生产侧接时钟端口，测试侧固定毫秒值。
 *
 * 〔规格回源〕`docs/落文-规格切片/切片-10-书架页.md` 与 `切片-25-卡片设计规格.md`
 * 只定义了进度竖线（朱砂=已读 / 云灰=未读）与右下金点，未给角标清单、优先级、同屏
 * 数量上限与停读阈值；下列候选类型、优先级、角位、容量与阈值均为**兜底口径**，
 * 取值理由逐条写在常量与类型 KDoc；配色语义位只取 P1 规格色板五槽（墨 / 石青 /
 * 落文金 / 绢帛 / 纸白），禁紫靛（样板 P1）。规格补出条文后，只改本件常量表与枚举。
 *
 * 〔边界口径〕sealed 结果态，禁 `null`、禁抛异常、禁静默降级：
 * - 不在书架 → [BadgeResult.NotInShelf]；
 * - 容量非法（maxCount < 0）→ [BadgeResult.InvalidCapacity]；
 * - 进度越界（非有限数 / 不在 0..1）→ [BadgeResult.InvalidProgress]；
 * - 时刻倒流（最后打开时刻晚于现在或为负）→ [BadgeResult.ClockBackward]；
 * - 其余入参合法但无状态 → [BadgeResult.Ready] 内 `selected` 为空，不算错误态。
 *
 * 〔纯函数承诺〕同输入同输出：不读系统时钟、不联网、不持有可变状态；时间只从 `now`
 * 入参取；10 万次批量调用逐项相等。
 */
object BookStateBadge {

    /** 兜底：停读阈值（天）。理由：切片未给；取 30 天——跨过一个自然月未续读才提示，
     *  既不漏掉长期搁置的书，也不对几天没读的书频繁打扰。改口径只改本常量。 */
    const val STALE_WINDOW_DAYS: Long = 30L

    /** 兜底：同封面允许悬挂的角标数上限。理由：四角各一，取 4；超出即按优先级挤低留痕。 */
    const val DEFAULT_MAX_COUNT: Int = 4

    /** 毫秒 / 天；内部时间换算唯一来源，不读时区、不读系统时钟。 */
    private const val MILLIS_PER_DAY: Long = 24L * 60L * 60L * 1000L

    /**
     * 裁决入口：一本书的状态快照 + 现在时刻 + 容量 → 入选角标 / 落选留痕 / 兜底文案键。
     *
     * @param state 书籍状态快照（不可变；本函数不改入参）
     * @param now 当前时刻（epoch 毫秒，调用方传入；本件不读系统时钟）
     * @param capacity 角标容量：同屏数量上限 + 可用角位；不传取 [BadgeCapacity.default]
     * @param textOverrides 文案键覆盖表：键 = [BadgeType.textKey]，值 = 文案；
     *  缺键或空串回落类型内置兜底文案，并把兜底键登记进 [BadgeResult.Ready.fallbackTextKeys]
     * @return 五态之一；正常裁决为 [BadgeResult.Ready]
     */
    fun adjudicate(
        state: BookStateSnapshot,
        now: Long,
        capacity: BadgeCapacity = BadgeCapacity.default(),
        textOverrides: Map<String, String> = emptyMap(),
    ): BadgeResult {
        if (capacity.maxCount < 0) return BadgeResult.InvalidCapacity
        if (!state.inShelf) return BadgeResult.NotInShelf
        if (!state.progress.isFinite() || state.progress < 0.0 || state.progress > 1.0) {
            return BadgeResult.InvalidProgress
        }
        val opened = state.lastOpenedAt
        if (opened != null && (opened < 0L || opened > now)) {
            return BadgeResult.ClockBackward
        }

        val finishedEffective = state.finished || state.progress >= 1.0
        val abandoned = state.abandoned
        val staleDays = if (opened != null && now >= opened) {
            (now - opened) / MILLIS_PER_DAY
        } else {
            -1L
        }
        val wouldBeStale = opened != null && staleDays >= STALE_WINDOW_DAYS
        val reading = state.progress > 0.0 && state.progress < 1.0

        val qualified = mutableListOf<Qualified>()
        val excluded = mutableListOf<DroppedBadge>()

        // 异常态强制入选：文件缺失优先级最高，不因容量互斥被规则压制（容量不足仍挤低留痕）。
        if (state.fileMissing) qualified += Qualified(BadgeType.FILE_MISSING, detail = null)
        if (abandoned) qualified += Qualified(BadgeType.ABANDONED, detail = null)

        // 已读完与在读互斥；弃读与已读完互斥（用户已判弃，不再同时标「读完」）。
        if (finishedEffective) {
            if (abandoned) {
                excluded += DroppedBadge(
                    type = BadgeType.FINISHED,
                    priority = BadgeType.FINISHED.priority,
                    reason = BadgeDropReason.MUTUAL_EXCLUSION,
                )
            } else {
                qualified += Qualified(BadgeType.FINISHED, detail = null)
            }
        }
        if (state.hasUnreadUpdate) qualified += Qualified(BadgeType.UNREAD_UPDATE, detail = null)
        if (state.hasAnnotation) qualified += Qualified(BadgeType.ANNOTATION, detail = null)

        // 停读提示：读完 / 弃读的书不再提示搁置；其余达标才入选。
        if (wouldBeStale && !finishedEffective && !abandoned) {
            qualified += Qualified(BadgeType.STALE, detail = "${staleDays} 天")
        } else if (wouldBeStale) {
            excluded += DroppedBadge(
                type = BadgeType.STALE,
                priority = BadgeType.STALE.priority,
                reason = BadgeDropReason.MUTUAL_EXCLUSION,
            )
        }

        // 在读：进度开区间 (0,1)；读完 / 弃读状态下被抑制，留痕互斥原因。
        if (reading && !finishedEffective && !abandoned) {
            qualified += Qualified(BadgeType.READING, detail = null)
        } else if (reading && (finishedEffective || abandoned)) {
            excluded += DroppedBadge(
                type = BadgeType.READING,
                priority = BadgeType.READING.priority,
                reason = BadgeDropReason.MUTUAL_EXCLUSION,
            )
        }

        // 排序：优先级降序；同优先级并列按类型声明序决胜（稳定序，同输入两次调用一致）。
        qualified.sortWith(
            compareByDescending<Qualified> { it.type.priority }
                .thenBy { it.type.ordinal },
        )

        val available = capacity.corners.distinct()
        val slotCount = minOf(capacity.maxCount, available.size)
        val chosen = qualified.take(slotCount)
        val rest = qualified.drop(slotCount)

        val dropped = excluded + rest.mapIndexed { i, q ->
            val originalIndex = slotCount + i
            val reason = if (originalIndex >= available.size) {
                BadgeDropReason.CORNER_UNAVAILABLE
            } else {
                BadgeDropReason.CAPACITY_EXCEEDED
            }
            DroppedBadge(type = q.type, priority = q.type.priority, reason = reason)
        }

        val selected = assignCorners(chosen, available, textOverrides)
        val fallbackTextKeys = selected.filter { it.resolvedText == it.type.fallbackText }
            .map { it.textKey }

        return BadgeResult.Ready(
            selected = selected,
            dropped = dropped,
            fallbackTextKeys = fallbackTextKeys,
        )
    }

    /**
     * 角位排布：按入选顺序先占偏好角位；偏好位被占则沿可用角位序取第一个空位；
     * 全部占满仍落到偏好位（`displaced = true`），由视觉层决定叠放或二次避让。
     */
    private fun assignCorners(
        chosen: List<Qualified>,
        available: List<BadgeCorner>,
        textOverrides: Map<String, String>,
    ): List<BookBadge> {
        val used = mutableSetOf<BadgeCorner>()
        return chosen.map { q ->
            val type = q.type
            val preferred = type.preferredCorner
            val corner = if (preferred in available && preferred !in used) {
                preferred
            } else {
                available.firstOrNull { it !in used } ?: preferred
            }
            used += corner
            val override = textOverrides[type.textKey]?.takeIf { it.isNotBlank() }
            BookBadge(
                type = type,
                priority = type.priority,
                corner = corner,
                preferredCorner = preferred,
                displaced = corner != preferred,
                textKey = type.textKey,
                resolvedText = override ?: type.fallbackText,
                tone = type.tone,
                detail = q.detail,
            )
        }
    }

    /** 内部合格候选：类型 + 可选细节串（如停读天数）；不对外暴露。 */
    private data class Qualified(val type: BadgeType, val detail: String?)
}

/**
 * 角位枚举：封面四角。内核只记槽位标识；dp / px 坐标与叠放归视觉层。
 */
enum class BadgeCorner {
    /** 左上：异常 / 警示类角标偏好位。 */
    TOP_LEFT,

    /** 右上：状态变更类（弃读 / 有更新）偏好位。 */
    TOP_RIGHT,

    /** 左下：批注 / 搁置类偏好位。 */
    BOTTOM_LEFT,

    /** 右下：进度 / 完结类偏好位（对齐切片-25 右下金点约定）。 */
    BOTTOM_RIGHT,
}

/**
 * 配色语义位：只取样板 P1 规格色板五槽。具体色值由视觉层令牌解析，内核不持裸色值。
 */
enum class BadgeTone {
    /** 墨色：异常态（文件缺失）主位。 */
    INK,

    /** 石青：次要状态（弃读 / 批注 / 在读）。 */
    STONE_BLUE,

    /** 落文金：正向状态（已读完 / 有更新）。 */
    GOLD,

    /** 绢帛：弱提示（停读已久）。 */
    SILK,

    /** 纸白：留白 / 反白槽位预留。 */
    PAPER_WHITE,
}

/**
 * 落选留痕原因：可回源解释该候选为何没进入选列表。
 */
enum class BadgeDropReason {
    /** 同屏数量容量不足：优先级较低被挤掉。 */
    CAPACITY_EXCEEDED,

    /** 可用角位不足：数量没超但四角已占满。 */
    CORNER_UNAVAILABLE,

    /** 状态互斥被抑制：与更高优先级状态不相容。 */
    MUTUAL_EXCLUSION,
}

/**
 * 角标类型封闭集合：类型码 / 优先级 / 偏好角位 / 配色语义位 / 文案键 / 兜底文案一处定义。
 *
 * @property code 类型码（接线层持久化 / 日志用，稳定不变）
 * @property priority 裁决优先级：数值越大越先入选；兜底梯度 100→40，异常态居顶
 * @property preferredCorner 偏好角位；冲突时由 [BookStateBadge] 排布到空位
 * @property tone 配色语义位（P1 五槽，禁紫靛）
 * @property textKey 文案键；缺覆盖时回落 [fallbackText]
 * @property fallbackText 内置兜底文案；规格文案表补齐后由接线层覆盖
 */
enum class BadgeType(
    val code: String,
    val priority: Int,
    val preferredCorner: BadgeCorner,
    val tone: BadgeTone,
    val textKey: String,
    val fallbackText: String,
) {
    /** 本地文件缺失：异常态，强制候选，优先级最高。 */
    FILE_MISSING(
        code = "file_missing",
        priority = 100,
        preferredCorner = BadgeCorner.TOP_LEFT,
        tone = BadgeTone.INK,
        textKey = "badge.file_missing",
        fallbackText = "文件缺失",
    ),

    /** 弃读：用户主动搁置，与读完 / 在读 / 停读提示互斥。 */
    ABANDONED(
        code = "abandoned",
        priority = 90,
        preferredCorner = BadgeCorner.TOP_RIGHT,
        tone = BadgeTone.STONE_BLUE,
        textKey = "badge.abandoned",
        fallbackText = "弃读",
    ),

    /** 已读完：进度 ≥ 1 或标记读完；弃读状态下被互斥抑制。 */
    FINISHED(
        code = "finished",
        priority = 80,
        preferredCorner = BadgeCorner.BOTTOM_RIGHT,
        tone = BadgeTone.GOLD,
        textKey = "badge.finished",
        fallbackText = "已读完",
    ),

    /** 有未读更新：书源侧有新章节可提示。 */
    UNREAD_UPDATE(
        code = "unread_update",
        priority = 70,
        preferredCorner = BadgeCorner.TOP_RIGHT,
        tone = BadgeTone.GOLD,
        textKey = "badge.unread_update",
        fallbackText = "有更新",
    ),

    /** 有批注：画板 / 文段批注存在。 */
    ANNOTATION(
        code = "annotation",
        priority = 60,
        preferredCorner = BadgeCorner.BOTTOM_LEFT,
        tone = BadgeTone.STONE_BLUE,
        textKey = "badge.annotation",
        fallbackText = "有批注",
    ),

    /** 停读已久：超过 [BookStateBadge.STALE_WINDOW_DAYS] 未打开；读完 / 弃读不提示。 */
    STALE(
        code = "stale",
        priority = 50,
        preferredCorner = BadgeCorner.BOTTOM_LEFT,
        tone = BadgeTone.SILK,
        textKey = "badge.stale",
        fallbackText = "停读已久",
    ),

    /** 在读：进度开区间 (0,1)；读完 / 弃读状态下被互斥抑制。 */
    READING(
        code = "reading",
        priority = 40,
        preferredCorner = BadgeCorner.BOTTOM_RIGHT,
        tone = BadgeTone.STONE_BLUE,
        textKey = "badge.reading",
        fallbackText = "在读",
    ),
}

/**
 * 书籍状态快照（不可变）：裁决的唯一输入面。字段语义以本件 KDoc 为准；
 * 落库 / 网络层在此之上拼装，本件不反向依赖它们。
 *
 * @param progress 阅读进度 0..1；越界由裁决落 [BadgeResult.InvalidProgress]
 * @param hasUnreadUpdate 是否有未读更新
 * @param finished 是否标记已读完（与进度 ≥ 1 任一成立即按读完处理）
 * @param abandoned 是否弃读
 * @param inShelf 是否在书架；不在书架不出角标
 * @param hasAnnotation 是否有批注
 * @param fileMissing 本地文件是否缺失（异常态，强制候选）
 * @param lastOpenedAt 最后打开时刻（epoch 毫秒）；null = 从未打开；晚于 now 落倒流态
 */
data class BookStateSnapshot(
    val progress: Double,
    val hasUnreadUpdate: Boolean,
    val finished: Boolean,
    val abandoned: Boolean,
    val inShelf: Boolean,
    val hasAnnotation: Boolean,
    val fileMissing: Boolean,
    val lastOpenedAt: Long?,
)

/**
 * 角标容量：同屏数量上限 + 可用角位集合。
 *
 * @param maxCount 同封面允许悬挂的角标数；0 = 不挂角标（合格候选全部留痕）；< 0 非法
 * @param corners 可用角位；缺省四角全开放；重复角位去重，空列表等同角位全满
 */
data class BadgeCapacity(
    val maxCount: Int,
    val corners: List<BadgeCorner>,
) {
    companion object {
        /** 默认容量：[BookStateBadge.DEFAULT_MAX_COUNT] 枚、四角全开放。 */
        fun default(): BadgeCapacity = BadgeCapacity(
            maxCount = BookStateBadge.DEFAULT_MAX_COUNT,
            corners = BadgeCorner.values().toList(),
        )
    }
}

/**
 * 入选角标描述：内核输出面，视觉层只据此绘制，不反查状态字段。
 *
 * @property type 角标类型（含类型码 / 优先级 / 偏好角位 / 配色语义位 / 文案键）
 * @property priority 裁决优先级冗余副本，便于接线层二次排序不回查枚举
 * @property corner 最终排布角位
 * @property preferredCorner 偏好角位；与 [corner] 不一致说明发生过角位避让
 * @property displaced 偏好角位被占、已改排空位
 * @property textKey 文案键（覆盖表缺键时回落 [type] 内置兜底文案）
 * @property resolvedText 解析后文案：覆盖表命中非空串用覆盖值，否则兜底文案
 * @property tone 配色语义位（P1 五槽）
 * @property detail 可选细节串（停读天数等）；无细节为 null
 */
data class BookBadge(
    val type: BadgeType,
    val priority: Int,
    val corner: BadgeCorner,
    val preferredCorner: BadgeCorner,
    val displaced: Boolean,
    val textKey: String,
    val resolvedText: String,
    val tone: BadgeTone,
    val detail: String?,
)

/**
 * 落选候选留痕：合格但未入选（容量 / 角位不足），或被互斥规则抑制。
 *
 * @property type 候选角标类型
 * @property priority 该类型优先级冗余副本
 * @property reason 落选原因
 */
data class DroppedBadge(
    val type: BadgeType,
    val priority: Int,
    val reason: BadgeDropReason,
)

/**
 * 裁决结果封闭集合：正常 [Ready] + 四个边界态。禁 `null`、禁抛异常、禁静默降级。
 */
sealed interface BadgeResult {

    /**
     * 正常裁决结果。
     *
     * @property selected 入选角标，按优先级降序、并列按类型声明序
     * @property dropped 落选留痕：互斥抑制在前，其后为容量 / 角位不足挤掉的候选
     * @property fallbackTextKeys 入选角标中走了内置兜底文案的文案键（覆盖表缺键留痕）
     */
    data class Ready(
        val selected: List<BookBadge>,
        val dropped: List<DroppedBadge>,
        val fallbackTextKeys: List<String>,
    ) : BadgeResult

    /** 不在书架：书架卡片不挂任何角标；不是错误态，是入口前置过滤。 */
    data object NotInShelf : BadgeResult

    /** 容量非法：maxCount < 0；调用方需修容量入参，本件不猜默认值。 */
    data object InvalidCapacity : BadgeResult

    /** 进度越界：非有限数或不在 [0,1]；不落截断默认值，交上层修状态。 */
    data object InvalidProgress : BadgeResult

    /** 时刻倒流：最后打开时刻晚于现在或为负；不回拨时钟，交上层修时间戳。 */
    data object ClockBackward : BadgeResult
}
