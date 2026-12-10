package io.legado.app.ui.discover.port

/**
 * FU-107 朝代年表端口。
 *
 * 〔职责〕按公历年份回查所属朝代；按朝代回查起止年区间。端口把年表数据与历法 / 滑条宿主解耦，
 * 生产实现接真实年表，测试实现接内存闭区间表。
 *
 * 〔BCE 口径〕公元前年份以负整数承载（与 `help/chrono` 既有历法件同号口径：天文纪年负年）。
 * 史书「前 n 年」到天文年的换算归历法件，本端口只存带符号年份，不做干支 / 朔望推算。
 *
 * 〔区间口径〕区间端点闭包含义：起 ≤ year ≤ 止。年份不落任何登记区间 → [dynastyOf] 返回 `null`；
 * 朝代未登记 → [yearRange] 返回 `null`；越界不抛、不猜一个就近朝代、不静默归到默认朝。
 */
interface EraTablePort {

    /**
     * 取年份所属朝代名。
     *
     * @param year 公历年；公元前为负年。越界 / 无表返回 `null`。
     */
    fun dynastyOf(year: Int): String?

    /**
     * 取朝代登记的起止闭区间。
     *
     * @param dynasty 朝代名；未登记返回 `null`。
     */
    fun yearRange(dynasty: String): IntRange?
}

/**
 * 内存年表实现：注入「朝代名 → 闭区间」表。
 *
 * @param rows 朝代到年份闭区间的映射；只读持有。区间不重叠为登记方责任，查询按表内顺序首中。
 */
class InMemoryEraTablePort(
    rows: Map<String, IntRange>,
) : EraTablePort {

    private val table: Map<String, IntRange> = rows.toMap()

    override fun dynastyOf(year: Int): String? =
        table.entries.firstOrNull { (_, range) -> year in range }?.key

    override fun yearRange(dynasty: String): IntRange? = table[dynasty]
}
