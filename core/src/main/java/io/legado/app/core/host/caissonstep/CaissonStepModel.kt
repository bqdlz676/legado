package io.legado.app.core.host.caissonstep

/**
 * 藻井层数切阶的输入模型。
 *
 * 藻井按奇数制叠层：一、三、五、七、九。本模型只做录入与合法性判定，
 * 落阶判定在宿主层；偶数层数不判死刑，只挂形制提示，仍按区间落阶。
 */
data class CaissonStepModel(
    /** 叠层数；合法区间 1..9，奇数制。 */
    val layers: Int
) {

    // 是否落在 1..9 区间内。区间外的值不是“少一层”，而是图样录错，回错误码。
    val inRange: Boolean
        get() = layers in MIN_LAYERS..MAX_LAYERS

    // 是否奇数层。藻井用奇数制；偶数层提示形制不合，但不阻断落阶。
    val isOdd: Boolean
        get() = layers % 2 == 1

    // 区间与奇偶同时成立才算形制完全合法；奇偶只影响提示，不影响错误码。
    val valid: Boolean
        get() = inRange && isOdd

    companion object {
        // 层数下限：单层藻井。
        const val MIN_LAYERS = 1
        // 层数上限：九重藻井，宫廷最高等级。
        const val MAX_LAYERS = 9
        // 阶数：五层。
        const val STEP_COUNT = 5

        // 各阶代表层数，按下界写死；等值归属规则：下界闭区间归本阶。
        // 为什么用代表层数而不是连续公式：五阶边界在形制上是定数，查表最不易起歧义。
        val STEP_REPRESENTATIVES = intArrayOf(1, 3, 5, 7, 9)

        // 各阶名分回显，与代表层数一一对应；改动名分不动算律。
        val STEP_NAMES = arrayOf(
            "单层藻井", "三叠藻井", "五叠藻井", "七叠藻井", "九叠藻井"
        )

        // 各阶闭区间下界，与代表层数同序。
        val STEP_LOWER = intArrayOf(1, 3, 5, 7, 9)

        // 各阶闭区间上界：偶数档并入相邻阶，故二、四、六、八各归其所在阶。
        val STEP_UPPER = intArrayOf(2, 4, 6, 8, 9)

        // 按下界取阶号（1 起算）；越界回 0，由宿主层判错。
        fun stepIndexOfRepresentative(representative: Int): Int {
            STEP_REPRESENTATIVES.forEachIndexed { i, v ->
                if (v == representative) return i + 1
            }
            return 0
        }

        // 按阶号取名分；阶号越界回“未定阶”，保证回显恒非空。
        fun stepNameOf(stepIndex: Int): String {
            if (stepIndex < 1 || stepIndex > STEP_NAMES.size) return "未定阶"
            return STEP_NAMES[stepIndex - 1]
        }

        // 标准奇数层序列：与代表层数表同序，供形制校验逐值比对。
        val STANDARD_LAYERS = intArrayOf(1, 3, 5, 7, 9)

        // 是否标准奇数层；偶数或越界回 false，不抛异常。
        fun isStandardLayer(layers: Int): Boolean = STANDARD_LAYERS.contains(layers)

        // 录入原因回显：合法回“合制”，下限越界回“低于单层”，上限越界回“超过九重”，
        // 偶数回“偶数层非奇数制”。文本固定，便于测试与提示层直接比对。
        fun reasonOf(layers: Int): String = when {
            layers < MIN_LAYERS -> "低于单层"
            layers > MAX_LAYERS -> "超过九重"
            layers % 2 == 0 -> "偶数层非奇数制"
            else -> "合制"
        }

        // 各阶等级名分：阶序越高等级越尊，仅回显用，不参与区间判定。
        val STEP_GRADES = arrayOf("初阶", "中阶", "高阶", "极阶", "顶级")

        // 按阶号取等级名；越界回“未定级”。
        fun stepGradeOf(stepIndex: Int): String {
            if (stepIndex < 1 || stepIndex > STEP_GRADES.size) return "未定级"
            return STEP_GRADES[stepIndex - 1]
        }
    }
}

/**
 * 单阶静态元数据。
 * 为什么把区间、代表层数、名分收成一条记录：阶表是定数，
 * 一行一条便于宿主侧整表导出，也便于测试逐阶比对边界。
 */
data class CaissonStepMeta(
    /** 阶号 1..5。 */
    val index: Int,
    /** 阶名回显。 */
    val name: String,
    /** 区间下界（含）。 */
    val lower: Int,
    /** 区间上界（含）。 */
    val upper: Int,
    /** 代表奇数层数。 */
    val representative: Int,
    /** 等级名分回显。 */
    val grade: String
) {
    // 层数是否落在本阶闭区间内；等值归属：上下界都算本阶。
    fun contains(layers: Int): Boolean = layers in lower..upper
}

/** 阶表装配：五阶一一对应，顺序与代表层数表一致。 */
fun caissonStepMetas(): List<CaissonStepMeta> {
    val out = ArrayList<CaissonStepMeta>(CaissonStepModel.STEP_COUNT)
    for (i in 0 until CaissonStepModel.STEP_COUNT) {
        out.add(
            CaissonStepMeta(
                index = i + 1,
                name = CaissonStepModel.STEP_NAMES[i],
                lower = CaissonStepModel.STEP_LOWER[i],
                upper = CaissonStepModel.STEP_UPPER[i],
                representative = CaissonStepModel.STEP_REPRESENTATIVES[i],
                grade = CaissonStepModel.STEP_GRADES[i]
            )
        )
    }
    return out
}
