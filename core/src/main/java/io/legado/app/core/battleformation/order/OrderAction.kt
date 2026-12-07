package io.legado.app.core.battleformation.order

/**
 * 行动指令动作：推进 / 固守 / 包抄 / 撤退 / 突击（纯 JVM 纯枚举）。
 *
 * 为什么动作收枚举：与 [FormationKind] 同理，合法动作列死在编译期，避免上层裸字符串拼错；
 * 冲突判定也集中在本枚举内，不在各调用点散落「哪两个动作互斥」的私货。
 */
enum class OrderAction(val label: String) {
    /** 推进：向敌方向前压上。 */
    ADVANCE("推进"),

    /** 固守：就地坚守阵地。 */
    HOLD("固守"),

    /** 包抄：侧向迂回敌翼。 */
    FLANK("包抄"),

    /** 撤退：脱离接触向后转进。 */
    RETREAT("撤退"),

    /** 突击：集中兵力猛击一点。 */
    ASSAULT("突击");

    /**
     * 与另一动作是否互斥（冲突）。
     *
     * 为什么互斥表写死在枚举内：互斥关系是军事动作的固有属性，与队列 / 目标无关；
     * 集中一处便于复核，新增动作时只需补 [CONFLICT_PAIRS]，不必改冲突判定调用点。
     */
    fun conflictsWith(other: OrderAction): Boolean = CONFLICT_PAIRS.any { (left, right) ->
        (this == left && other == right) || (this == right && other == left)
    }

    companion object {
        /**
         * 互斥动作对：方向相反或意图不可并行的组合。
         * 条目对称声明，判定时双向匹配；新增互斥对只在此处追加。
         */
        private val CONFLICT_PAIRS: List<Pair<OrderAction, OrderAction>> = listOf(
            ADVANCE to RETREAT,   // 前进与撤退方向相反，不可同时生效
            ASSAULT to HOLD,      // 突击求动与固守求稳不可并行
            FLANK to HOLD,        // 包抄求展开与固守求驻止不可并行
            FLANK to RETREAT,     // 包抄迂回与撤退脱离不可并行
        )

        /** 按中文名 / 英文代号解析动作；空白 / 未知返回 null，不兜底默认动作。 */
        fun parse(label: String?): OrderAction? {
            val key = label?.trim().orEmpty()
            if (key.isEmpty()) return null
            return entries.firstOrNull { it.label == key || it.name.equals(key, ignoreCase = true) }
        }
    }
}
