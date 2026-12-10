package io.legado.app.ui.rss

/**
 * RSS 未读角标展示裁决纯函数内核（无状态、无平台依赖；同输入两次调用结论逐字段一致，幂等）。
 *
 * 为什么存在：把「单源计数 / 多源合计 → [RssBadgeState] 终态」的守卫与裁决从展示层抽成
 * 可纯 JVM 单测的规则：不联网、不读系统时钟、不持有可变状态、不就地改入参；计数与上限均由
 * 入参传入，本件不回读写死的全局阈值（[RssBadgeLimits.DEFAULT_DISPLAY_LIMIT] 仅作缺省值）。
 *
 * 〔守卫顺序，固定，任一闸命中即整案拒绝〕
 * 单源 [format]：上限非正 → 计数为负 → 计数为 0 → 超上限 → 区间内展示；
 * 多源 [aggregate]：上限非正 → 缺失计数 → 负数 → Int 溢出 → 合计后交 [format]。
 * 空列表合计为 0，落 [RssBadgeState.Hidden]；不猜默认值、不静默夹取、不回绕溢出。
 *
 * 〔分工〕台账迁移归 [UnreadCounter]，分组桶快照归 [UnreadGroupState]；本件只做展示口径
 * 裁决，不改台账、不算分组归属。
 */
object RssBadgeFormatter {

    /**
     * 单源计数裁决：纯函数，计数与上限均由入参传入。
     *
     * @param count 单源未读数（完整口径，未截断）
     * @param limit 展示上限；缺省取 [RssBadgeLimits.DEFAULT_DISPLAY_LIMIT]
     * @return 四态之一：[RssBadgeState.Hidden] / [RssBadgeState.Shown] /
     *   [RssBadgeState.Capped] / [RssBadgeState.Rejected]
     */
    fun format(count: Int, limit: Int = RssBadgeLimits.DEFAULT_DISPLAY_LIMIT): RssBadgeState {
        if (limit <= 0) {
            return RssBadgeState.Rejected(
                RssBadgeRejectKind.LIMIT_NON_POSITIVE,
                "展示上限 $limit 非正，角标裁决被拒绝",
            )
        }
        if (count < 0) {
            return RssBadgeState.Rejected(
                RssBadgeRejectKind.NEGATIVE_COUNT,
                "未读数 $count 为负，角标裁决被拒绝",
            )
        }
        if (count == 0) {
            return RssBadgeState.Hidden
        }
        return if (count > limit) {
            RssBadgeState.Capped(
                total = count,
                limit = limit,
                label = "${limit}+",
            )
        } else {
            RssBadgeState.Shown(
                count = count,
                limit = limit,
                label = count.toString(),
            )
        }
    }

    /**
     * 多源合计裁决：逐源校验缺失 / 负数，合计走 Long 防 Int 溢出，再交 [format] 裁决。
     *
     * @param sources 各源未读数；`null` 表示该源计数缺失，不按 0 补值
     * @param limit 展示上限；缺省取 [RssBadgeLimits.DEFAULT_DISPLAY_LIMIT]
     * @return 四态之一；缺失 / 负数 / 溢出 / 上限非法落 [RssBadgeState.Rejected]
     */
    fun aggregate(
        sources: List<Int?>,
        limit: Int = RssBadgeLimits.DEFAULT_DISPLAY_LIMIT,
    ): RssBadgeState {
        if (limit <= 0) {
            return RssBadgeState.Rejected(
                RssBadgeRejectKind.LIMIT_NON_POSITIVE,
                "展示上限 $limit 非正，多源合计被拒绝",
            )
        }
        sources.forEachIndexed { index, value ->
            if (value == null) {
                return RssBadgeState.Rejected(
                    RssBadgeRejectKind.MISSING_SOURCE_COUNT,
                    "第 $index 个源计数缺失，多源合计被拒绝",
                )
            }
            if (value < 0) {
                return RssBadgeState.Rejected(
                    RssBadgeRejectKind.NEGATIVE_COUNT,
                    "第 $index 个源未读数 $value 为负，多源合计被拒绝",
                )
            }
        }
        var sum: Long = 0
        for (value in sources) {
            // null 与负数已在上一轮守卫拒绝；此处只做 Long 累加，避免 Int 回绕。
            sum += value!!
            if (sum > Int.MAX_VALUE) {
                return RssBadgeState.Rejected(
                    RssBadgeRejectKind.INT_OVERFLOW,
                    "多源合计 $sum 溢出 Int 范围，合计被拒绝",
                )
            }
        }
        return format(sum.toInt(), limit)
    }
}
