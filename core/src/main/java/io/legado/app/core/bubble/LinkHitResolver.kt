package io.legado.app.core.bubble

import io.legado.app.core.text.order.LabelOrder

/**
 * 气泡内多区间点击命中优先级裁决纯 JVM 内核（A 段纯新增，只落判定内核；不接 UI、不触网、
 * 不读时钟、不引平台类型）。
 *
 * 〔职责边界〕本件只回答「一次点击落在气泡正文的哪些子区间上，按什么优先级定落点」：吃上层
 * 注入的区间清单与点击偏移，出密封裁决结论。不做分词、不做几何排布、不打开目标、不内置链接表；
 * 排版测量、跳转动作、气泡展示归后置接线层。
 *
 * 〔裁决次序，固定〕① 区间合法性闸（起止非法 / 目标空白先剔除留痕）→ ② 点击点落入筛选 →
 * ③ 最小可点尺寸闸（不足落 [LinkHitState.TooSmall]，候选不丢弃）→ ④ 类型优先级
 * 链接 > 引用 > 强调 → ⑤ 同类型取区间更短者（更精确）→ ⑥ 仍并列取起点更小者（确定序）→
 * ⑦ 三项全并列落 [LinkHitState.Ambiguous] 列候选，解析层不替选。
 *
 * 〔纯 JVM 口径〕不可变数据 + 纯函数；同输入两次调用结论逐字段一致（幂等），并列按类型 →
 * 长度 → 起点 → 目标字典序收口，禁随机、禁 `null` 兜底、禁静默降级。
 */
object LinkHitResolver {

    /**
     * 裁决入口：对一次点击偏移在给定区间清单上做命中判定。
     *
     * 校验次序：空清单 → 合法性闸（区间非法 / 目标空白）→ 落点击点筛选 → 尺寸闸 → 优先级排序
     * → 唯一命中 / 歧义收口。任一非法维度落封闭 sealed 分支，不抛异常、不补默认目标。
     *
     * @param point 点击点在正文中的偏移；正好落在起点 / 止点上算命中。
     * @param regions 上层注入的可点区间清单；空表表示气泡内无可点子区间。
     * @return 密封结论五分支：[LinkHitState.Hit] / [LinkHitState.Ambiguous] /
     *   [LinkHitState.TooSmall] / [LinkHitState.NoHit] / [LinkHitState.Rejected]。
     */
    fun resolve(point: Int, regions: List<HitRegion>): LinkHitState {
        // 边界一：注入清单为空——气泡内无可点子区间，落无命中缺失态，不造默认目标。
        if (regions.isEmpty()) {
            return LinkHitState.NoHit(
                reason = "可点区间清单为空，气泡内无链接 / 引用 / 强调子区间可点",
            )
        }

        // 合法性闸：起止非法与目标空白分档剔除留痕，不参与后续命中判定也不冒充候选。
        val invalidInterval = mutableListOf<HitRegion>()
        val blankTarget = mutableListOf<HitRegion>()
        val valid = mutableListOf<HitRegion>()
        for (region in regions) {
            when {
                region.start < 0 || region.end < 0 || region.end < region.start ->
                    invalidInterval += region

                region.target.isBlank() -> blankTarget += region

                else -> valid += region
            }
        }

        // 边界二：全部区间非法或目标空白——无可受理对象，落拒绝态并附出局清单。
        if (valid.isEmpty()) {
            return when {
                invalidInterval.isNotEmpty() -> LinkHitState.Rejected(
                    reason = LinkHitRejectReason.INTERVAL_INVALID,
                    message = "区间起止非法（负偏移或起点大于止点），须上层回传合法偏移区间",
                    rejected = invalidInterval + blankTarget,
                )

                else -> LinkHitState.Rejected(
                    reason = LinkHitRejectReason.TARGET_BLANK,
                    message = "区间目标标识为空白，无可跳转对象，须上层补目标标识",
                    rejected = blankTarget,
                )
            }
        }

        // 落点击点筛选：点不在任一合法区间内，落无命中；含起点、含止点。
        val hit = valid.filter { it.contains(point) }
        if (hit.isEmpty()) {
            return LinkHitState.NoHit(
                reason = "点击点 $point 未落在任何合法区间内，点在区间间隙或正文空白处",
            )
        }

        // 尺寸闸：宽 / 高均达最小阈值方可参与落点裁决；不足者保留进 TooSmall 清单不丢弃。
        val minUnits = LinkHitBudget.MIN_TAP_UNITS
        val sized = hit.filter { it.width >= minUnits && it.height >= minUnits }
        if (sized.isEmpty()) {
            val ordered = hit.sortedWith(CANDIDATE_COMPARATOR)
            val first = ordered.first()
            return LinkHitState.TooSmall(
                candidates = ordered,
                actualWidth = first.width,
                actualHeight = first.height,
                minUnits = minUnits,
            )
        }

        // 优先级排序：类型优先级 → 同类型更短区间（更精确）→ 起点更小者 → 目标字典序收口。
        val ordered = sized.sortedWith(CANDIDATE_COMPARATOR)
        val winner = ordered.first()

        // 歧义判定：次席与胜方在类型、长度、起点三项规则上仍并列——不替选，列全部并列候选。
        val runnersUp = ordered.drop(1)
        val tied = runnersUp.filter { sameRankKey(winner, it) }
        if (tied.isNotEmpty()) {
            return LinkHitState.Ambiguous(
                candidates = listOf(winner) + tied,
            )
        }

        return LinkHitState.Hit(region = winner)
    }

    // ---- 内部实现 ----

    /**
     * 并列键：类型优先级、区间长度、起点三项；三项全同才进入歧义，目标字典序只做展示排序收口。
     */
    private fun sameRankKey(a: HitRegion, b: HitRegion): Boolean =
        a.type == b.type && a.length == b.length && a.start == b.start

    /** 候选排序收口：类型优先级升序 → 长度升序（更短更精确）→ 起点升序 → 目标字典序；禁随机。 */
    private val CANDIDATE_COMPARATOR: Comparator<HitRegion> =
        compareBy<HitRegion> { it.type.priority }
            .thenBy { it.length }
            .thenBy { it.start }
            .thenBy(Comparator<HitRegion> { a, b -> LabelOrder.compare(a.target, b.target) })
}
