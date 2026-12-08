package io.legado.app.core.host.watchtowerstep

/**
 * 防御层级编排层。
 * 落阶规则：四要素各自对照阈值判定是否命中高阶，最终层级取命中要素的最高阶。
 * 边界归属写死为"达到阈值即归高阶（≥ 计入）"。
 * 为什么从严：防御配置按"达标即拥有"认定，临界样本若被压低一阶，会低估真实火力；
 * 阈值本身已在 Model 层按建筑口径定死，不在 Host 里浮动。
 */
class WatchtowerStepHost {

    /**
     * 对一组防御要素落阶。
     * 为什么阈值对照与最高阶归一只此一处：四要素达标判定与取阶收口在本方法，
     * 外部不就地改命中标记，保证临界归属（≥ 计入高阶）与最终阶位口径一致。
     */
    fun evaluate(input: StepInput): StepOutput {
        // 第一步：负数量校验。防御要素不存在负数，先拦下再谈阈值。
        if (input.wallLayers < 0 || input.towers < 0 ||
            input.loopholes < 0 || input.rings < 0
        ) {
            return fail(StepCode.NEGATIVE_ELEMENT, "防御要素数量不可为负：$input")
        }
        // 第二步：上限校验。超配超出围屋物理可能，按录入错误拒绝；上限口径见 Model。
        if (input.wallLayers > StepSpec.CAP_LAYERS || input.towers > StepSpec.CAP_TOWERS ||
            input.loopholes > StepSpec.CAP_LOOPHOLES || input.rings > StepSpec.CAP_RINGS
        ) {
            return fail(StepCode.ELEMENT_OVER_CAP, "防御要素超出合理上限：$input")
        }

        // 要素一：墙道数。阈值 2：两道墙构成夹墙纵深；恰为 2 归高阶双墙，1 道归单墙。
        val layersHit = ElementHit(
            element = DefenseElement.WALL_LAYERS,
            actual = input.wallLayers,
            reached = input.wallLayers >= StepSpec.DOUBLE_WALL_MIN_LAYERS,
            gap = (StepSpec.DOUBLE_WALL_MIN_LAYERS - input.wallLayers).coerceAtLeast(0),
            threshold = StepSpec.DOUBLE_WALL_MIN_LAYERS,
        )
        // 要素二：角楼数。阈值 2：单座楼只能单面守望，不构成转角互援；2 座起归角楼阶。
        val towersHit = ElementHit(
            element = DefenseElement.TOWERS,
            actual = input.towers,
            reached = input.towers >= StepSpec.TOWER_MIN_COUNT,
            gap = (StepSpec.TOWER_MIN_COUNT - input.towers).coerceAtLeast(0),
            threshold = StepSpec.TOWER_MIN_COUNT,
        )
        // 要素三：枪眼数。阈值 10：十孔成一排火力线；恰 10 孔归高阶枪眼阶，9 孔及以下归低阶。
        val loopholesHit = ElementHit(
            element = DefenseElement.LOOPHOLES,
            actual = input.loopholes,
            reached = input.loopholes >= StepSpec.LOOPHOLE_MIN_COUNT,
            gap = (StepSpec.LOOPHOLE_MIN_COUNT - input.loopholes).coerceAtLeast(0),
            threshold = StepSpec.LOOPHOLE_MIN_COUNT,
        )
        // 要素四：外围重数。阈值 2：单重围是本体，二重起才算纵深；2 重归多重围阶。
        val ringsHit = ElementHit(
            element = DefenseElement.RINGS,
            actual = input.rings,
            reached = input.rings >= StepSpec.MULTI_RING_MIN,
            gap = (StepSpec.MULTI_RING_MIN - input.rings).coerceAtLeast(0),
            threshold = StepSpec.MULTI_RING_MIN,
        )

        val hits = listOf(layersHit, towersHit, loopholesHit, ringsHit)
        val reachedCount = hits.count { it.reached }
        val tier = resolveTier(hits)

        return StepOutput(
            ok = true,
            code = StepCode.OK,
            message = "落阶完成",
            tier = tier,
            tierName = tierName(tier),
            hits = hits,
            reachedElementCount = reachedCount,
        )
    }

    /**
     * 由命中要素解析最终阶位。
     * 为什么取最高阶：围屋防御能力由最强一环决定，多要素并存时不叠加阶数，
     * 只取命中的最高阶，避免双墙加角楼被虚高成两个阶位。
     */
    private fun resolveTier(hits: List<ElementHit>): Int {
        var tier = StepSpec.TIER_PLAIN
        val byElement = hits.associateBy { it.element }
        if (byElement[DefenseElement.WALL_LAYERS]?.reached == true) {
            tier = maxOf(tier, StepSpec.TIER_DOUBLE)
        }
        if (byElement[DefenseElement.TOWERS]?.reached == true) {
            tier = maxOf(tier, StepSpec.TIER_TOWERED)
        }
        if (byElement[DefenseElement.LOOPHOLES]?.reached == true) {
            tier = maxOf(tier, StepSpec.TIER_LOOPHOLED)
        }
        if (byElement[DefenseElement.RINGS]?.reached == true) {
            tier = maxOf(tier, StepSpec.TIER_MULTI)
        }
        return tier
    }

    /**
     * 边界口径表：逐条列出要素阈值、临界归属与理由。
     * 为什么单独成表：验收与文档需要回查"边界值归哪一阶"，表内写死归属方向，
     * 不允许在判定代码里临时解释。
     */
    fun boundaryTable(): List<TierBoundary> = listOf(
        TierBoundary(
            element = DefenseElement.WALL_LAYERS,
            threshold = StepSpec.DOUBLE_WALL_MIN_LAYERS,
            attribution = "墙道数 ≥ 2 归双墙阶，1 道及以下归单墙阶",
            reason = "两道墙构成夹墙纵深，恰为 2 道即拥有该配置，临界值从严计入高阶"
        ),
        TierBoundary(
            element = DefenseElement.TOWERS,
            threshold = StepSpec.TOWER_MIN_COUNT,
            attribution = "角楼数 ≥ 2 归角楼阶，1 座及以下归低阶",
            reason = "单座楼只能单面守望，不构成转角互援，故 1 座留在低阶"
        ),
        TierBoundary(
            element = DefenseElement.LOOPHOLES,
            threshold = StepSpec.LOOPHOLE_MIN_COUNT,
            attribution = "枪眼数 ≥ 10 归枪眼阶，9 孔及以下归低阶",
            reason = "十孔成一排火力线，恰 10 孔达到成排口径，临界值从严计入高阶"
        ),
        TierBoundary(
            element = DefenseElement.RINGS,
            threshold = StepSpec.MULTI_RING_MIN,
            attribution = "外围重数 ≥ 2 归多重围阶，1 重归本体低阶",
            reason = "单重围是围屋本体，二重起才算纵深，临界 2 重计入高阶"
        )
    )

    /** 阶名表：编号与中文阶名一一对应，展示文案集中在此。 */
    fun tierName(tier: Int): String = when (tier) {
        StepSpec.TIER_PLAIN -> "单墙"
        StepSpec.TIER_DOUBLE -> "双墙"
        StepSpec.TIER_TOWERED -> "带角楼"
        StepSpec.TIER_LOOPHOLED -> "带枪眼"
        StepSpec.TIER_MULTI -> "多重围"
        // 防御性兜底：理论上落阶编号只会在 0–4 之间，越界返回未知阶，不抛异常。
        else -> "未知阶($tier)"
    }

    /** 失败结果构造：层级回落 0，要素明细为空，保证调用方拿到确定对象。 */
    private fun fail(code: Int, message: String): StepOutput = StepOutput(
        ok = false,
        code = code,
        message = message,
        tier = StepSpec.TIER_PLAIN,
        tierName = tierName(StepSpec.TIER_PLAIN),
        hits = emptyList(),
        reachedElementCount = 0,
    )
}
