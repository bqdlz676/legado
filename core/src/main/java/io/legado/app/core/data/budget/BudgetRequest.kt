package io.legado.app.core.data.budget

/**
 * 一个数据域在内存三档（常驻 / 仅索引 / 按需加载）下的诉求快照。
 *
 * 为什么只读：裁决是纯函数，入参集合在 Planner 内复制后排序，调用方原对象不被就地改写；
 * 字节数一律用 Long 实数表达，不写百分比，避免低端机上按比例摊出不可复核的碎片预算。
 *
 * @param domainId 域唯一标识（注疏 / 典故 / 人物出场 / 字典等），裁决与汇报按此回源；
 *   同一批请求内应唯一，[BudgetPlanner] 遇重名只认先登记的一条
 * @param wantResident 是否申请常驻；false 时不参与常驻抢占，直接进索引档候选
 * @param residentBytes 全量常驻字节数；负值在裁决侧钳为 0，不抛异常
 * @param indexOnlyBytes 仅留索引（条目 id + 定位偏移，不含正文与注文）字节数；负值钳为 0
 * @param priority 优先档 0..9，9 最高；越界在裁决侧钳入闭区间
 */
data class BudgetRequest(
    val domainId: String,
    val wantResident: Boolean,
    val residentBytes: Long,
    val indexOnlyBytes: Long,
    val priority: Int,
) {
    companion object {
        /** 优先档下限。 */
        const val PRIORITY_MIN: Int = 0

        /** 优先档上限。 */
        const val PRIORITY_MAX: Int = 9
    }
}
