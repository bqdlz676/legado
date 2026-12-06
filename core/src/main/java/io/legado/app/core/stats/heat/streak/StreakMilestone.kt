package io.legado.app.core.stats.heat.streak

/**
 * 连续阅读里程碑档位：3 / 7 / 30 / 100 天。
 *
 * 档位只表达"跨过了哪条线"；一次判定只报最高已达档，跨档不并列报一串——视图层只弹一条
 * 最高档成就，旧档由历史记录另查，不在本次回执里重复。
 *
 * @property days 里程碑阈值天数（含等号：连续天数达到该值即算跨过）
 */
enum class Milestone(val days: Int) {

    /** 连续 3 天。 */
    D3(3),

    /** 连续 7 天。 */
    D7(7),

    /** 连续 30 天。 */
    D30(30),

    /** 连续 100 天。 */
    D100(100);

    companion object {

        /**
         * 按连续天数裁决里程碑；未达 3 天返回 null。
         * 跨档一次只报最高档：100 天不报 30/7/3，30 天不报 7/3。
         */
        fun hit(streak: Int): Milestone? {
            if (streak >= D100.days) return D100
            if (streak >= D30.days) return D30
            if (streak >= D7.days) return D7
            if (streak >= D3.days) return D3
            return null
        }
    }
}
