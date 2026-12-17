package io.legado.app.help.chrono

/**
 * 纪年 / 朝代 / 年代数据双引擎共享 Store（切片-21 · 21-4）。
 *
 * 为什么需要这一层：阅读引擎（纪年气泡 / 时间轴）与地图引擎（水系叠层 / 道相）原先各自
 * 直调 [Chronology]，审计口径要求「两引擎引用同一单例、朝代/年代枚举单一来源、无第二份
 * 年代映射表」。本对象是唯一对外门面：底层换算与朝代区间表仍归纯逻辑内核 [Chronology]，
 * Store 不复制任何朝代带 / 年号 / 干支映射，只做单点入口与共享实例登记。
 *
 * 契约：
 * - 进程内唯一实例（Kotlin object），阅读侧与地图侧经 [instance] 拿到的恒为同一对象；
 * - 朝代带序列、年号候选、干支换算全部透传 [Chronology]，映射表定义点仍只有内核一处；
 * - 纯 JVM：不碰 Android Context / 资源，可在 JVM 单测环境直接引用；
 * - 应用切后台再回前台，本单例不重建（object 生命周期随进程），年代数据跨引擎一致。
 */
object ChronologyStore {

    /** 共享实例：两侧引擎经同一引用取数，避免各持一份副本导致跨引擎年代不一致。 */
    val instance: ChronologyStore get() = this

    /** 18 朝代互斥区间序列（单一来源：[Chronology.bands]，本层不另建第二份映射）。 */
    val bands: List<Chronology.Band> get() = Chronology.bands

    /** 朝代标签枚举名序列（供朝代滑条等枚举 UI 从单一来源取数，不在 UI 层手写朝代清单）。 */
    val dynastyLabels: List<String> get() = bands.map { it.era }

    /** 按公元年判朝代；[-1046, 1911] 内逐年唯一命中，1912 以后兜底「近现代」，更早返回 null。 */
    fun dynastyOf(year: Int): String? = Chronology.dynastyOf(year)

    /** 年号 → 重名全部候选（不默认取第一条；建元 / 太平 / 永平 / 显德等重名并列保留）。 */
    fun eraCandidates(name: String): List<Chronology.Era> = Chronology.eraCandidates(name)

    /** 年号 → 首条候选；无命中返回 null。 */
    fun eraOf(name: String): Chronology.Era? = Chronology.eraOf(name)

    /** 公元年 → 干支年（天文纪年口径，干支公式全仓只此一处，不在本层重写）。 */
    fun yearGanzhi(year: Int): String = Chronology.yearGanzhi(year)

    /** 公元年 → 展示标签（公元前/公元 + 干支 + 距今）。 */
    fun yearLabel(year: Int): String = Chronology.yearLabel(year)

    /** 同年多政权对照富结构：公元年 + 干支 + 距今 + 各政权在位行。 */
    fun timelineReport(year: Int): Chronology.TimelineReport = Chronology.timelineReport(year)
}
