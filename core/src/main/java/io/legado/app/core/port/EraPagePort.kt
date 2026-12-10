package io.legado.app.core.port

/**
 * 纪年页接缝端口（FU-208：按公元年出一页纪年展示快照）。
 *
 * 为什么需要它：纪年页此前在渲染件内直读 Intent extra 并内联拼干支 / 朝代标注，纯 JVM
 * 单测无法钉住「给定年份出的干支、生肖、朝代标注是否齐备、越界年是否落显式失败态」。本
 * 端口把「公元年 → 纪年页快照」抽象出去：生产实现桥到既有纪年内核，测试实现落内存登记表。
 *
 * 依赖分工（禁重写干支换算）：
 * - 干支 / 生肖结论复用 FU-107 [io.legado.app.core.chronicle.SexagenaryCycleContract]
 *   的既有换算；本端口不内置十天干 / 十二地支 / 六十甲子表，不做公元年→干支的取模算术。
 * - 朝代标注归既有纪年图层内核；本端口只承载结论字符串，不算年号、不排并立政权。
 *
 * 边界口径：年份 ≤0（含公元前、公元 0 年）不做折算，返回显式失败态页：[EraPage.ganzhi] /
 * [EraPage.zodiac] 留空串，[EraPage.note] 带回拒绝理由；禁 `null` 兜底、禁就近猜测。
 *
 * 零平台包依赖（不引用 android / androidx / ui 包，不接触 Intent extra 句柄）。
 */
interface EraPagePort {

    /**
     * 取给定公元年的纪年页快照。
     *
     * @param year 公元自然年；须为正整数，≤0 落显式失败态页。实现不得抛异常。
     * @return 纪年页快照；越界 / 不可受理时干支生肖为空串、备注带回理由。
     */
    fun page(year: Int): EraPage
}

/**
 * 纪年页纯数据 DTO。
 *
 * @property year 公元自然年（入参原值带回，便于回源定位）。
 * @property ganzhi 年干支串（如「甲子」）；结论取自 FU-107，失败态留空串。
 * @property zodiac 生肖名（如「鼠」）；结论取自 FU-107，失败态留空串。
 * @property dynastyLabel 朝代 / 政权标注文案；无标注时留空串，不由本端口编造。
 * @property note 一句中文备注；正常可留空串，越界 / 不可受理带回拒绝理由。
 */
data class EraPage(
    val year: Int,
    val ganzhi: String,
    val zodiac: String,
    val dynastyLabel: String,
    val note: String,
)
