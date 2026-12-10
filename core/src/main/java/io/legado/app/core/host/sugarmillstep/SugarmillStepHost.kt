package io.legado.app.core.host.sugarmillstep

/**
 * 熬煮分阶主持：按锤度把糖膏判入五道阶，并给出该阶火候注记。
 *
 * 边界归属写死：下界含、上界不含，恰在边界值归入高阶。
 * 理由：古法以勺滴挂线、勺底砂感为准，到达边界即视为已入该阶火候；
 * 若归低阶，刚起砂的料会被误判回密泡段，搅勺与加料时机都会偏晚，
 * 故临界值一律靠高阶一侧，便于提前备勺、备料。
 * 适用条件：锤度为 0–100 之间的有限数；越界返回错误模型，不抛异常。
 */
object SugarmillStepHost {

    /** 锤度纯糖上限：Brix 以纯水为零、纯糖为一百，超出即口径崩坏。 */
    private const val SUGAR_MAX = 100.0

    /** 各阶经验熬煮时长（分钟）：清汁升温慢，起锅收火快，按时段注记取值。 */
    private val STAGE_DURATION = mapOf(
        SugarmillStepModel.STAGE_CLEAR to 18,
        SugarmillStepModel.STAGE_FOAM to 15,
        SugarmillStepModel.STAGE_DENSE to 12,
        SugarmillStepModel.STAGE_GRAIN to 10,
        SugarmillStepModel.STAGE_READY to 6
    )

    /** 五阶顺序表：供工序链完整性核对，阶号与表内次序一致。 */
    private val STAGE_ORDER = listOf(
        SugarmillStepModel.STAGE_CLEAR,
        SugarmillStepModel.STAGE_FOAM,
        SugarmillStepModel.STAGE_DENSE,
        SugarmillStepModel.STAGE_GRAIN,
        SugarmillStepModel.STAGE_READY
    )

    /**
     * 判阶入口。
     * 校验顺序：先拦非有限数（无法比较），再拦负值，再拦超 100；
     * 合法区间内按四条边界由低到高落阶。
     */
    fun classify(brix: Double): SugarmillStepModel {
        if (!brix.isFinite()) {
            return SugarmillStepModel.invalid(
                SugarmillStepModel.CODE_NON_FINITE,
                "锤度为 NaN 或无穷，无法判阶",
                brix
            )
        }
        if (brix < 0.0) {
            return SugarmillStepModel.invalid(
                SugarmillStepModel.CODE_NEGATIVE,
                "锤度不能为负，当前 $brix",
                brix
            )
        }
        if (brix > SUGAR_MAX) {
            return SugarmillStepModel.invalid(
                SugarmillStepModel.CODE_OVER_LIMIT,
                "锤度超出纯糖上限 ${SUGAR_MAX.toInt()}，当前 $brix",
                brix
            )
        }

        val code = resolveStageCode(brix)
        val bounds = boundsFor(code)
        return SugarmillStepModel(
            brix = brix,
            stageCode = code,
            stageName = nameOf(code),
            lowerBound = bounds.first,
            upperBound = bounds.second,
            note = noteOf(code),
            errorCode = 0,
            errorMsg = ""
        )
    }

    /**
     * 落阶判定：四条边界把 0–100 切成五段。
     * 比较用「达到边界即入高阶」：先比最高边界往下落，
     * 命中第一条不高于锤度的边界，即进入对应高阶段。
     */
    private fun resolveStageCode(brix: Double): Int = when {
        brix >= SugarmillStepModel.BOUND_FOUR -> SugarmillStepModel.STAGE_READY
        brix >= SugarmillStepModel.BOUND_THREE -> SugarmillStepModel.STAGE_GRAIN
        brix >= SugarmillStepModel.BOUND_TWO -> SugarmillStepModel.STAGE_DENSE
        brix >= SugarmillStepModel.BOUND_ONE -> SugarmillStepModel.STAGE_FOAM
        else -> SugarmillStepModel.STAGE_CLEAR
    }

    /** 各阶区间：末阶上界记为无穷大，表示起锅之后再无更高熬煮段。 */
    private fun boundsFor(code: Int): Pair<Double, Double> = when (code) {
        SugarmillStepModel.STAGE_CLEAR -> 0.0 to SugarmillStepModel.BOUND_ONE
        SugarmillStepModel.STAGE_FOAM -> SugarmillStepModel.BOUND_ONE to SugarmillStepModel.BOUND_TWO
        SugarmillStepModel.STAGE_DENSE -> SugarmillStepModel.BOUND_TWO to SugarmillStepModel.BOUND_THREE
        SugarmillStepModel.STAGE_GRAIN -> SugarmillStepModel.BOUND_THREE to SugarmillStepModel.BOUND_FOUR
        else -> SugarmillStepModel.BOUND_FOUR to Double.POSITIVE_INFINITY
    }

    /** 阶名对照：与工序台账抄写一致，不用别称以免对不上档。 */
    private fun nameOf(code: Int): String = when (code) {
        SugarmillStepModel.STAGE_CLEAR -> "清汁"
        SugarmillStepModel.STAGE_FOAM -> "开泡"
        SugarmillStepModel.STAGE_DENSE -> "密泡"
        SugarmillStepModel.STAGE_GRAIN -> "砂粒"
        SugarmillStepModel.STAGE_READY -> "起锅"
        else -> "未定阶"
    }

    /** 各阶火候注记：写清该段看什么相、怎么搅，供锅边师傅照档操作。 */
    private fun noteOf(code: Int): String = when (code) {
        SugarmillStepModel.STAGE_CLEAR -> "薄汁去泡，缓火升温，撇去浮沫"
        SugarmillStepModel.STAGE_FOAM -> "大泡涌起，勤搅防溢，留意汁面翻滚"
        SugarmillStepModel.STAGE_DENSE -> "泡转细密，汁渐浓稠，保持火候均匀"
        SugarmillStepModel.STAGE_GRAIN -> "起砂返砂，看勺底砂感，准备收火"
        SugarmillStepModel.STAGE_READY -> "挂线成糖，及时起锅，免得过火返沙"
        else -> "火候未定，继续观察"
    }

    /**
     * 下一阶阶号：起锅之后返回 null，表示熬煮到头。
     * 适用条件：用于排工序先后；非法阶号也返回 null，避免顺延出空号。
     */
    fun nextStageCode(current: Int): Int? = when (current) {
        SugarmillStepModel.STAGE_CLEAR -> SugarmillStepModel.STAGE_FOAM
        SugarmillStepModel.STAGE_FOAM -> SugarmillStepModel.STAGE_DENSE
        SugarmillStepModel.STAGE_DENSE -> SugarmillStepModel.STAGE_GRAIN
        SugarmillStepModel.STAGE_GRAIN -> SugarmillStepModel.STAGE_READY
        else -> null
    }

    /**
     * 距下一阶还差多少锤度；已是末阶返回零。
     * 为什么给差值：锅边要判断还有多久加料，只看当前阶不够，
     * 到下一边界的余量比绝对锤度更直接。
     */
    fun marginToNext(model: SugarmillStepModel): Double {
        if (!model.isValid) return 0.0
        if (model.stageCode == SugarmillStepModel.STAGE_READY) return 0.0
        return model.upperBound - model.brix
    }

    /** 各阶经验时长：非法阶号返回零，台账照表排火候。 */
    fun durationMinutes(stageCode: Int): Int = STAGE_DURATION[stageCode] ?: 0

    /**
     * 距目标阶还差几阶：按顺序表位次相减。
     * 为什么按位次而不是阶号差：阶号本身连续，位次与阶号一致，
     * 位次相减可直接对应还要搅几段火候；已过目标阶返回零。
     */
    fun stagesToTarget(current: Int, target: Int): Int {
        val curIdx = STAGE_ORDER.indexOf(current)
        val tgtIdx = STAGE_ORDER.indexOf(target)
        if (curIdx < 0 || tgtIdx < 0) return 0
        return if (tgtIdx > curIdx) tgtIdx - curIdx else 0
    }

    /**
     * 全阶边界表导出：供台账抄写五段锤度区间。
     * 为什么导出成对区间：判阶口径集中在 Host，边界表从同一常量生成，
     * 不会出现注释里写一套、代码里判另一套。
     */
    fun boundaryTable(): List<Triple<Int, Double, Double>> {
        return STAGE_ORDER.map { code ->
            val bounds = boundsFor(code)
            Triple(code, bounds.first, bounds.second)
        }
    }

    /**
     * 锤度浓淡注记：薄汁 / 稠汁 / 膏料三档观感。
     * 用途：锅边不看锤度计时，凭观感对档；注记只作辅助，落阶仍以锤度为准。
     */
    fun densityLabel(model: SugarmillStepModel): String {
        if (!model.isValid) return "观感未定"
        return when (model.stageCode) {
            SugarmillStepModel.STAGE_CLEAR, SugarmillStepModel.STAGE_FOAM -> "薄汁"
            SugarmillStepModel.STAGE_DENSE, SugarmillStepModel.STAGE_GRAIN -> "稠汁"
            else -> "膏料"
        }
    }

    /**
     * 工序链是否连续：传入阶号列表，检查是否按清汁到起锅顺序出现。
     * 理由：跳阶熬糖容易夹生，台账要能看出有没有跨过中间段；
     * 重复出现同一阶不算断链，回退才记为不连续。
     */
    fun isChainContinuous(stageCodes: List<Int>): Boolean {
        var prevIdx = -1
        for (code in stageCodes) {
            val idx = STAGE_ORDER.indexOf(code)
            if (idx < 0) return false
            if (idx < prevIdx) return false
            prevIdx = idx
        }
        return true
    }
}
