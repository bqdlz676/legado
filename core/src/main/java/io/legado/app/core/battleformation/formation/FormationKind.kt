package io.legado.app.core.battleformation.formation

/**
 * 列位形制：方阵 / 雁行 / 锋矢三种古阵法（纯 JVM 纯枚举，不持状态、不读时钟）。
 *
 * 为什么形制收在枚举而不是字符串：上层传参若用裸字符串，拼错只能在运行时爆空；枚举把
 * 合法形制列死，编译期即可拦截未知形制，避免「同一阵型两处拼写不一致」。
 * 为什么 [minSoldiers] 挂在形制上：每种阵型成阵所需的最少人数由形制本身决定
 * （方阵需四角成面、雁行需前后错开、锋矢需前锋加两侧翼），人数不足即降级，门槛集中在此。
 */
enum class FormationKind(
    /** 中文形制名，供留痕与展示层回读。 */
    val label: String,
    /** 成阵最少人数；少于此数 [FormationPlanner] 降级为单列纵队。 */
    val minSoldiers: Int,
) {
    /** 方阵：行列齐平、正面等宽，宜居中相持。 */
    SQUARE("方阵", 4),

    /** 雁行：前后列错牙展开，如雁阵斜列，宜宽正面牵制。 */
    WILD_GOOSE("雁行", 5),

    /** 锋矢：前锋居前、两翼向后张开成楔形，宜中央突破。 */
    SPEARHEAD("锋矢", 7);

    companion object {
        /**
         * 按中文名或英文代号解析形制；空白 / 未知一律返回 null，不猜最近形制。
         *
         * 为什么未知返回 null 而不是兜底 SQUARE：阵型选择是上层决策，内核不替上层
         * 猜阵型；null 交上层按「未指定」口径处置，避免把误输入静默排成方阵。
         */
        fun parse(label: String?): FormationKind? {
            val key = label?.trim().orEmpty()
            if (key.isEmpty()) return null
            return entries.firstOrNull { it.label == key || it.name.equals(key, ignoreCase = true) }
        }
    }
}
