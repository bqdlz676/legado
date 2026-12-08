package io.legado.app.core.host.sailclothstep

/**
 * 风阶判定主机：把风速读数归入五档风阶，回写档名、区间边界与海面注记。
 * 边界口径：每档「下界闭、上界开」；边界读数归高一档，
 * 即 3.0→轻风、6.0→和风、10.0→劲风、17.0→狂风，此归属在表内写死，不做四舍五入。
 */
class SailclothStepHost {

    /** 一档风阶的静态注记：序号、档名、区间上下界、海面征象描述。 */
    private data class Band(
        val index: Int,
        val name: String,
        val lower: Double,
        val upper: Double,
        val seaNote: String
    )

    // 五档按风速升序排列；判定时按表序取首个满足下界闭、上界开的档位。
    private val bands: List<Band> = listOf(
        Band(
            SailclothStepModel.BAND_CALM, "软风", 0.0, SailclothStepModel.EDGE_LIGHT,
            "水面平滑如镜，帆面仅微动"
        ),
        Band(
            SailclothStepModel.BAND_LIGHT, "轻风", SailclothStepModel.EDGE_LIGHT, SailclothStepModel.EDGE_GENTLE,
            "水面起细皱，帆角渐张"
        ),
        Band(
            SailclothStepModel.BAND_GENTLE, "和风", SailclothStepModel.EDGE_GENTLE, SailclothStepModel.EDGE_FRESH,
            "波纹成列，帆面吃满推力"
        ),
        Band(
            SailclothStepModel.BAND_FRESH, "劲风", SailclothStepModel.EDGE_FRESH, SailclothStepModel.EDGE_STORM,
            "白波初现，须主动控制帆角"
        ),
        Band(
            SailclothStepModel.BAND_STORM, "狂风", SailclothStepModel.EDGE_STORM, Double.POSITIVE_INFINITY,
            "浪沫成片，应收帆避险"
        )
    )

    /** 全部边界值集合：用于判定读数是否恰落在阶界上。 */
    private val edges = setOf(
        SailclothStepModel.EDGE_LIGHT,
        SailclothStepModel.EDGE_GENTLE,
        SailclothStepModel.EDGE_FRESH,
        SailclothStepModel.EDGE_STORM
    )

    /**
     * 主入口：先判非数值与负值，再落阶。非法读数返回错误模型，不抛异常；
     * 狂风档上界用无穷大，注记时由展示层格式化。
     */
    fun classify(windSpeed: Double): SailclothStepModel {
        if (!windSpeed.isFinite()) {
            return fail(windSpeed, "风速为非数值或无穷大")
        }
        if (windSpeed < SailclothStepModel.SPEED_MIN) {
            return fail(windSpeed, "风速为负，超出读数范围")
        }
        val band = bands.first { windSpeed >= it.lower && windSpeed < it.upper }
        val boundary = edges.contains(windSpeed)
        return SailclothStepModel(
            windSpeed = windSpeed,
            bandIndex = band.index,
            bandName = band.name,
            lowerBound = band.lower,
            upperBound = band.upper,
            isBoundary = boundary,
            seaNote = band.seaNote,
            errorCode = SailclothStepModel.CODE_OK,
            note = "落阶：${band.name}（区间 [${band.lower}, ${band.upper})）"
        )
    }

    /** 非法结果构造：档序号记 -1，区间归零，便于下游识别未归类读数。 */
    private fun fail(windSpeed: Double, note: String): SailclothStepModel {
        return SailclothStepModel(
            windSpeed = windSpeed,
            bandIndex = -1,
            bandName = "未归类",
            lowerBound = 0.0,
            upperBound = 0.0,
            isBoundary = false,
            seaNote = "无海面注记",
            errorCode = SailclothStepModel.CODE_INVALID,
            note = note
        )
    }

    /** 批量落阶：顺序与输入一致；单条非法不影响其余条目。 */
    fun classifyAll(speeds: List<Double>): List<SailclothStepModel> {
        return speeds.map { classify(it) }
    }

    /** 阶名直查：供统计层按序号取档名；越界序号回退「未归类」。 */
    fun bandNameOf(index: Int): String {
        return bands.firstOrNull { it.index == index }?.name ?: "未归类"
    }

    /** 海面征象直查：越界序号回退通用注记。 */
    fun seaNoteOf(index: Int): String {
        return bands.firstOrNull { it.index == index }?.seaNote ?: "无海面注记"
    }

    /** 上一阶序号：已是最低档返回 null；非法序号也返回 null。 */
    fun previousBand(index: Int): Int? {
        return if (index in 1..4) index - 1 else null
    }

    /** 下一阶序号：已是最高档返回 null；非法序号也返回 null。 */
    fun nextBand(index: Int): Int? {
        return if (index in 0..3) index + 1 else null
    }

    /**
     * 阶次跳变数：遍历相邻读数，档序号发生变化即计一次。
     * 非法条目按 -1 参与比较，与合法档不同也算一次跳变，反映读数波动。
     */
    fun countTransitions(models: List<SailclothStepModel>): Int {
        if (models.size < 2) return 0
        var transitions = 0
        for (i in 1 until models.size) {
            if (models[i].bandIndex != models[i - 1].bandIndex) transitions += 1
        }
        return transitions
    }

    /** 边界读数条数：恰落四档分界值之一的计数。 */
    fun countBoundary(models: List<SailclothStepModel>): Int {
        return models.count { it.isBoundary }
    }

    /** 单条综合注记：档名、区间与海面征象拼成一句，供展示层直接落文案。 */
    fun describe(model: SailclothStepModel): String {
        if (!model.isValid) return model.note
        return "${model.bandName}：${model.seaNote}；风速 ${model.windSpeed}"
    }

    /** 指定档内平均风速：该档无有效条目返回零。 */
    fun averageOfBand(models: List<SailclothStepModel>, bandIndex: Int): Double {
        val inBand = models.filter { it.isValid && it.bandIndex == bandIndex }
        if (inBand.isEmpty()) return 0.0
        return inBand.sumOf { it.windSpeed } / inBand.size
    }

    /** 整批众数档序号：空批或全非法返回 -1；并列取序号靠前者。 */
    fun dominantBand(models: List<SailclothStepModel>): Int {
        val counts = IntArray(5)
        models.filter { it.isValid }.forEach { counts[it.bandIndex] += 1 }
        var dominant = -1
        var top = 0
        counts.forEachIndexed { index, count ->
            if (count > top) {
                top = count
                dominant = index
            }
        }
        return dominant
    }

    /** 是否狂风档：供告警层只对最高档触发避险提示。 */
    fun isStorm(model: SailclothStepModel): Boolean {
        return model.isValid && model.bandIndex == SailclothStepModel.BAND_STORM
    }

    /** 风速极差：最大减最小；不足两条有效读数返回零。 */
    fun speedSpread(models: List<SailclothStepModel>): Double {
        val valid = models.filter { it.isValid }
        if (valid.size < 2) return 0.0
        return valid.maxOf { it.windSpeed } - valid.minOf { it.windSpeed }
    }

    /** 是否软风档：供低速档专门展示帆面微动的注记。 */
    fun isCalm(model: SailclothStepModel): Boolean {
        return model.isValid && model.bandIndex == SailclothStepModel.BAND_CALM
    }

    /** 五档档名按阶序输出：供图例层一次性渲染风阶标尺。 */
    fun allBandNames(): List<String> {
        return bands.map { it.name }
    }

    /** 档次序号是否合法：0..4 为合法阶，-1 为未归类。 */
    fun isKnownBand(index: Int): Boolean {
        return index in 0..4
    }
}
