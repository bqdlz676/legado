package io.legado.app.core.host.reliefdepthweight

/**
 * 双权重排序宿主：批量校验 → 归一化 → 双权重打分 → 截取 TopK。
 *
 * 所有维度先做 min-max 归一化到 [0,1]，剔料量与工时量纲不同，
 * 不归一化会让数值大的一维压过另一维；归一后再按方案权重合成总分。
 *
 * 收口取舍：批量校验先于归一化，脏单件不参与 min-max 折算；全同值维度取中性 0.5 而不是压零，避免除零后偏向任意一侧；TopK 小于 1 不取前列、大于总数取全量，不抛越界；总分为 0 时两段占比记 0，禁除零；同分按编号升序兜底，同批两次排序顺序确定。
 */
class ReliefdepthWeightHost {

    private var lastState: ReliefdepthWeightState = ReliefdepthWeightState.Invalid(
        RELIEFDEPTH_WEIGHT_ERR_NAN, "尚未提交雕件"
    )

    private var rankCalls: Int = 0
    private var invalidCalls: Int = 0
    private var lastNorm: ReliefdepthWeightNormalization? = null

    /** 最近一次排序状态。 */
    fun state(): ReliefdepthWeightState = lastState

    /**
     * 主入口：空列表直接给空排序结果；非空先整批校验，再打分。
     * TopK 小于 1 视为不取前列；大于总数时取全量，不报错。
     */
    fun rank(
        pieces: List<ReliefdepthWeightPiece>,
        scheme: ReliefdepthWeightScheme,
        topK: Int
    ): ReliefdepthWeightState {
        val code = validate(pieces)
        if (code != RELIEFDEPTH_WEIGHT_OK) {
            return adoptInvalid(code)
        }
        if (pieces.isEmpty()) {
            rankCalls += 1
            lastState = ReliefdepthWeightState.Ranked(emptyList(), emptyList(), scheme)
            return lastState
        }
        val normalized = normalize(pieces)
        val scores = pieces.mapIndexed { index, piece ->
            score(piece, normalized[index], scheme)
        }
        // 排序先按总分降序；同分按编号升序兜底，保证同输入两次结果完全一致（幂等）。
        val sorted = scores.sortedWith(
            compareByDescending<ReliefdepthWeightScore> { it.totalScore }
                .thenBy { it.pieceId }
        )
        val k = when {
            topK < 1 -> 0
            topK >= sorted.size -> sorted.size
            else -> topK
        }
        val top = sorted.take(k)
        rankCalls += 1
        lastState = ReliefdepthWeightState.Ranked(sorted, top, scheme)
        return lastState
    }

    /** 整批校验：编号非空、两维有限且非负；任一不合规整批复非法。 */
    private fun validate(pieces: List<ReliefdepthWeightPiece>): Int {
        for (piece in pieces) {
            if (piece.id.isBlank()) {
                return RELIEFDEPTH_WEIGHT_ERR_BLANK_ID
            }
            if (piece.carvingVolume.isNaN() || piece.laborHours.isNaN()) {
                return RELIEFDEPTH_WEIGHT_ERR_NAN
            }
            if (piece.carvingVolume.isInfinite() || piece.laborHours.isInfinite()) {
                return RELIEFDEPTH_WEIGHT_ERR_INFINITE
            }
            if (piece.carvingVolume < 0.0 || piece.laborHours < 0.0) {
                return RELIEFDEPTH_WEIGHT_ERR_NEGATIVE
            }
        }
        return RELIEFDEPTH_WEIGHT_OK
    }

    /**
     * 逐维 min-max 归一化。某一维 max==min 时（全批相同），区分度为零，
     * 统一取中性值 0.5，既避免除零，又不让该维在合成时偏向任意一侧。
     */
    private fun normalize(pieces: List<ReliefdepthWeightPiece>): List<Pair<Double, Double>> {
        val volumes = pieces.map { it.carvingVolume }
        val hours = pieces.map { it.laborHours }
        val vMin = volumes.minOrNull() ?: 0.0
        val vMax = volumes.maxOrNull() ?: 0.0
        val hMin = hours.minOrNull() ?: 0.0
        val hMax = hours.maxOrNull() ?: 0.0
        lastNorm = ReliefdepthWeightNormalization(vMin, vMax, hMin, hMax)
        return pieces.map { piece ->
            val nv = if (vMax > vMin) {
                (piece.carvingVolume - vMin) / (vMax - vMin)
            } else {
                0.5
            }
            val nh = if (hMax > hMin) {
                (piece.laborHours - hMin) / (hMax - hMin)
            } else {
                0.5
            }
            nv to nh
        }
    }

    /** 合成总分并分解两段贡献；总分为 0 时占比记 0，禁除零。 */
    private fun score(
        piece: ReliefdepthWeightPiece,
        norm: Pair<Double, Double>,
        scheme: ReliefdepthWeightScheme
    ): ReliefdepthWeightScore {
        val volumePart = scheme.volumeWeight * norm.first
        val laborPart = scheme.laborWeight * norm.second
        val total = volumePart + laborPart
        val volumeShare = if (total > 0.0) volumePart / total else 0.0
        val laborShare = if (total > 0.0) laborPart / total else 0.0
        return ReliefdepthWeightScore(
            pieceId = piece.id,
            totalScore = total,
            volumePart = volumePart,
            laborPart = laborPart,
            volumeShare = volumeShare,
            laborShare = laborShare
        )
    }

    /** 记录非法态并累计计数。 */
    private fun adoptInvalid(code: Int): ReliefdepthWeightState {
        invalidCalls += 1
        lastState = ReliefdepthWeightState.Invalid(code, reasonOf(code))
        return lastState
    }

    /** 错误码到中文原因映射。 */
    private fun reasonOf(code: Int): String = when (code) {
        RELIEFDEPTH_WEIGHT_OK -> "批量合法"
        RELIEFDEPTH_WEIGHT_ERR_NAN -> "雕件含非数值（NaN）"
        RELIEFDEPTH_WEIGHT_ERR_NEGATIVE -> "剔料量或工时不能为负"
        RELIEFDEPTH_WEIGHT_ERR_BLANK_ID -> "雕件编号不能为空"
        RELIEFDEPTH_WEIGHT_ERR_INFINITE -> "雕件含无穷大"
        else -> "未知非法批量"
    }

    /** 复位：清空状态、计数与归一极值记录。 */
    fun reset() {
        rankCalls = 0
        invalidCalls = 0
        lastNorm = null
        lastState = ReliefdepthWeightState.Invalid(
            RELIEFDEPTH_WEIGHT_ERR_NAN, "尚未提交雕件"
        )
    }

    /** 最近一次归一极值记录；非法态返回 null。 */
    fun normalization(): ReliefdepthWeightNormalization? = lastNorm

    /** 成功态全批平均分；空批或非法态返回 0.0。 */
    fun averageScore(): Double = when (lastState) {
        is ReliefdepthWeightState.Ranked -> {
            val scores = (lastState as ReliefdepthWeightState.Ranked).scores
            if (scores.isEmpty()) 0.0 else scores.map { it.totalScore }.average()
        }
        is ReliefdepthWeightState.Invalid -> 0.0
    }

    /** 当前排名首位雕件；空批或非法态返回 null。 */
    fun topPiece(): ReliefdepthWeightScore? = rankedScores().firstOrNull()

    /** 当前排名末位雕件；空批或非法态返回 null。 */
    fun bottomPiece(): ReliefdepthWeightScore? = rankedScores().lastOrNull()

    /** 按名次（0 起）取打分；越界返回 null，不抛异常。 */
    fun scoreAt(rank: Int): ReliefdepthWeightScore? =
        rankedScores().getOrNull(rank)

    /** 方案权重对：剔料权重在前，工时权重在后。 */
    fun schemeWeights(scheme: ReliefdepthWeightScheme): Pair<Double, Double> =
        scheme.volumeWeight to scheme.laborWeight

    /** 剔料维是否有区分度：max 大于 min 才存在拉开差距的空间。 */
    fun volumeHasSpread(): Boolean = lastNorm?.let {
        it.volumeMax > it.volumeMin
    } ?: false

    /** 工时维是否有区分度：口径同剔料维。 */
    fun laborHasSpread(): Boolean = lastNorm?.let {
        it.laborMax > it.laborMin
    } ?: false

    /** 最近一次方案名称；非法态返回空串。 */
    fun schemeLabel(): String = currentSchemeLabel()

    /** 可切换的全部方案，供方案选择器列举。 */
    fun availableSchemes(): List<ReliefdepthWeightScheme> =
        ReliefdepthWeightScheme.values().toList()

    /** 按编号查找打分明细；未命中返回 null。 */
    fun findPiece(pieceId: String): ReliefdepthWeightScore? =
        rankedScores().firstOrNull { it.pieceId == pieceId }

    /** 某件剔料段得分直读；未命中返回 0.0。 */
    fun volumePartOf(pieceId: String): Double =
        findPiece(pieceId)?.volumePart ?: 0.0

    /** 某件工时段得分直读；未命中返回 0.0。 */
    fun laborPartOf(pieceId: String): Double =
        findPiece(pieceId)?.laborPart ?: 0.0

    /** 某件总分直读；未命中返回 0.0。 */
    fun totalScoreOf(pieceId: String): Double =
        findPiece(pieceId)?.totalScore ?: 0.0

    /** 内部统一取全量打分明细；非法态返回空表。 */
    private fun rankedScores(): List<ReliefdepthWeightScore> = when (lastState) {
        is ReliefdepthWeightState.Ranked ->
            (lastState as ReliefdepthWeightState.Ranked).scores
        is ReliefdepthWeightState.Invalid -> emptyList()
    }

    /** 成功排序次数。 */
    fun rankCallCount(): Int = rankCalls

    /** 非法批量次数。 */
    fun invalidCallCount(): Int = invalidCalls

    /** 最近一批打分明细条数；非法态返回 0。 */
    fun currentPieceCount(): Int = when (lastState) {
        is ReliefdepthWeightState.Ranked ->
            (lastState as ReliefdepthWeightState.Ranked).scores.size
        is ReliefdepthWeightState.Invalid -> 0
    }

    /** 最近一次 TopK 条数；非法态返回 0。 */
    fun currentTopKSize(): Int = when (lastState) {
        is ReliefdepthWeightState.Ranked ->
            (lastState as ReliefdepthWeightState.Ranked).topK.size
        is ReliefdepthWeightState.Invalid -> 0
    }

    /** 最近一次方案名称；非法态返回空串。 */
    fun currentSchemeLabel(): String = when (lastState) {
        is ReliefdepthWeightState.Ranked ->
            (lastState as ReliefdepthWeightState.Ranked).scheme.label
        is ReliefdepthWeightState.Invalid -> ""
    }
}
