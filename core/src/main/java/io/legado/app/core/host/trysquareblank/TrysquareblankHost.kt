package io.legado.app.core.host.trysquareblank

/**
 * 六类兜底宿主：识别异常形制输入并回规范化确定对象。
 * 识别顺序刻意固定：先拦非有限值，再判空斗身、零轮径、负槽深，最后比上下限。
 * 顺序理由：NaN 参与大小比较会全部落空，必须最先；几何缺件其次；量级问题最后。
 */
class TrysquareblankHost {

    /**
     * 兜底主入口：四项原始参数进，规范结果出。
     * 任何分支都返回非空 Result；字段按原型归一，不保留裸 NaN 或裸负数。
     */
    fun resolve(
        bodyLength: Double,
        bodyWidth: Double,
        reelDiameter: Double,
        grooveDepth: Double
    ): TrysquareblankResult {
        val finite = bodyLength.isFinite() && bodyWidth.isFinite() &&
            reelDiameter.isFinite() && grooveDepth.isFinite()
        if (!finite) {
            return allNan()
        }
        if (bodyLength <= 0.0 || bodyWidth <= 0.0) {
            return emptyBody(bodyLength, bodyWidth, reelDiameter, grooveDepth)
        }
        if (reelDiameter <= 0.0) {
            return zeroReel(bodyLength, bodyWidth, reelDiameter, grooveDepth)
        }
        if (grooveDepth < 0.0) {
            return negativeGroove(bodyLength, bodyWidth, reelDiameter, grooveDepth)
        }
        if (bodyLength > TrysquareblankConst.MAX_DIM || bodyWidth > TrysquareblankConst.MAX_DIM ||
            reelDiameter > TrysquareblankConst.MAX_DIM || grooveDepth > TrysquareblankConst.MAX_DIM
        ) {
            return oversize(bodyLength, bodyWidth, reelDiameter, grooveDepth)
        }
        if (bodyLength < TrysquareblankConst.MIN_DIM || bodyWidth < TrysquareblankConst.MIN_DIM ||
            reelDiameter < TrysquareblankConst.MIN_DIM || grooveDepth < TrysquareblankConst.MIN_DIM
        ) {
            return undersize(bodyLength, bodyWidth, reelDiameter, grooveDepth)
        }
        return TrysquareblankResult(
            bodyLength = bodyLength,
            bodyWidth = bodyWidth,
            reelDiameter = reelDiameter,
            grooveDepth = grooveDepth,
            archetypeCode = TrysquareblankArchetype.NORMAL.code,
            archetypeLabel = TrysquareblankArchetype.NORMAL.label,
            handled = false,
            note = "参数齐备，无需兜底"
        )
    }

    /** 空斗身原型：长宽落零，轮径与槽深截断到非负，保证对象可被后续流程读取。 */
    fun emptyBody(
        bodyLength: Double,
        bodyWidth: Double,
        reelDiameter: Double,
        grooveDepth: Double
    ): TrysquareblankResult {
        return TrysquareblankResult(
            bodyLength = 0.0,
            bodyWidth = 0.0,
            reelDiameter = reelDiameter.coerceAtLeast(0.0),
            grooveDepth = grooveDepth.coerceAtLeast(0.0),
            archetypeCode = TrysquareblankArchetype.EMPTY_BODY.code,
            archetypeLabel = TrysquareblankArchetype.EMPTY_BODY.label,
            handled = true,
            note = "斗身长宽缺失，按空斗身兜底记档"
        )
    }

    /** 零线轮径原型：轮径落零，其余参数原样保留并保证有限。 */
    fun zeroReel(
        bodyLength: Double,
        bodyWidth: Double,
        reelDiameter: Double,
        grooveDepth: Double
    ): TrysquareblankResult {
        return TrysquareblankResult(
            bodyLength = bodyLength,
            bodyWidth = bodyWidth,
            reelDiameter = 0.0,
            grooveDepth = grooveDepth.coerceAtLeast(0.0),
            archetypeCode = TrysquareblankArchetype.ZERO_REEL.code,
            archetypeLabel = TrysquareblankArchetype.ZERO_REEL.label,
            handled = true,
            note = "线轮径为零，按无轮斗具兜底记档"
        )
    }

    /** 负墨槽深原型：槽深截断到零，避免后续容积算式出现负体积。 */
    fun negativeGroove(
        bodyLength: Double,
        bodyWidth: Double,
        reelDiameter: Double,
        grooveDepth: Double
    ): TrysquareblankResult {
        return TrysquareblankResult(
            bodyLength = bodyLength,
            bodyWidth = bodyWidth,
            reelDiameter = reelDiameter,
            grooveDepth = 0.0,
            archetypeCode = TrysquareblankArchetype.NEGATIVE_GROOVE.code,
            archetypeLabel = TrysquareblankArchetype.NEGATIVE_GROOVE.label,
            handled = true,
            note = "墨槽深为负，按浅槽零深兜底记档"
        )
    }

    /** 全 NaN 原型：四项全部落零，注记标明原始输入不可用。 */
    fun allNan(): TrysquareblankResult {
        return TrysquareblankResult(
            bodyLength = 0.0,
            bodyWidth = 0.0,
            reelDiameter = 0.0,
            grooveDepth = 0.0,
            archetypeCode = TrysquareblankArchetype.ALL_NAN.code,
            archetypeLabel = TrysquareblankArchetype.ALL_NAN.label,
            handled = true,
            note = "参数含 NaN 或无穷，按全空兜底记档"
        )
    }

    /** 极巨原型：各项截断到加工上限，避免后续几何量溢出。 */
    fun oversize(
        bodyLength: Double,
        bodyWidth: Double,
        reelDiameter: Double,
        grooveDepth: Double
    ): TrysquareblankResult {
        val cap = TrysquareblankConst.MAX_DIM
        return TrysquareblankResult(
            bodyLength = bodyLength.coerceAtMost(cap),
            bodyWidth = bodyWidth.coerceAtMost(cap),
            reelDiameter = reelDiameter.coerceAtMost(cap),
            grooveDepth = grooveDepth.coerceAtMost(cap),
            archetypeCode = TrysquareblankArchetype.OVERSIZE.code,
            archetypeLabel = TrysquareblankArchetype.OVERSIZE.label,
            handled = true,
            note = "料件超巨，按上限截断兜底记档"
        )
    }

    /** 极微原型：各项托底到成斗下限，避免除零与体积退化。 */
    fun undersize(
        bodyLength: Double,
        bodyWidth: Double,
        reelDiameter: Double,
        grooveDepth: Double
    ): TrysquareblankResult {
        val floor = TrysquareblankConst.MIN_DIM
        return TrysquareblankResult(
            bodyLength = bodyLength.coerceAtLeast(floor),
            bodyWidth = bodyWidth.coerceAtLeast(floor),
            reelDiameter = reelDiameter.coerceAtLeast(floor),
            grooveDepth = grooveDepth.coerceAtLeast(floor),
            archetypeCode = TrysquareblankArchetype.UNDERSIZE.code,
            archetypeLabel = TrysquareblankArchetype.UNDERSIZE.label,
            handled = true,
            note = "料件过微，按下限托底兜底记档"
        )
    }

    /**
     * 审计留痕：只识别原型并保存原始快照，不做字段归一。
     * 适用条件：落档复核要回看原始输入时用；要读取归一字段仍走 resolve。
     */
    fun audit(
        bodyLength: Double,
        bodyWidth: Double,
        reelDiameter: Double,
        grooveDepth: Double
    ): TrysquareblankAudit {
        val result = resolve(bodyLength, bodyWidth, reelDiameter, grooveDepth)
        return TrysquareblankAudit(
            rawLength = bodyLength,
            rawWidth = bodyWidth,
            rawReel = reelDiameter,
            rawGroove = grooveDepth,
            archetypeCode = result.archetypeCode,
            handled = result.handled
        )
    }

    /** 四项是否全部有限：NaN 与无穷在此一次判尽，供前置过滤调用。 */
    fun allFinite(
        bodyLength: Double,
        bodyWidth: Double,
        reelDiameter: Double,
        grooveDepth: Double
    ): Boolean {
        return bodyLength.isFinite() && bodyWidth.isFinite() &&
            reelDiameter.isFinite() && grooveDepth.isFinite()
    }

    /**
     * 按原型取规范默认对象：注记补档时不必逐条拼字段。
     * NORMAL 返回零值占位；六种兜底原型各走对应工厂的零参口径。
     */
    fun canonicalFor(archetype: TrysquareblankArchetype): TrysquareblankResult {
        return when (archetype) {
            TrysquareblankArchetype.EMPTY_BODY -> emptyBody(0.0, 0.0, 0.0, 0.0)
            TrysquareblankArchetype.ZERO_REEL -> zeroReel(0.0, 0.0, 0.0, 0.0)
            TrysquareblankArchetype.NEGATIVE_GROOVE -> negativeGroove(0.0, 0.0, 0.0, 0.0)
            TrysquareblankArchetype.ALL_NAN -> allNan()
            TrysquareblankArchetype.OVERSIZE -> oversize(0.0, 0.0, 0.0, 0.0)
            TrysquareblankArchetype.UNDERSIZE -> undersize(0.0, 0.0, 0.0, 0.0)
            TrysquareblankArchetype.NORMAL -> TrysquareblankResult(
                0.0, 0.0, 0.0, 0.0,
                TrysquareblankArchetype.NORMAL.code,
                TrysquareblankArchetype.NORMAL.label,
                false,
                "正常占位"
            )
        }
    }

    /** 单值截断到上下限之间：极巨压顶、极微托底，非有限值回落零。 */
    fun clampValue(value: Double): Double {
        if (!value.isFinite()) return 0.0
        return value.coerceIn(TrysquareblankConst.MIN_DIM, TrysquareblankConst.MAX_DIM)
    }
}
