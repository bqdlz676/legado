package io.legado.app.core.sky

import io.legado.app.core.observer.Observer

/**
 * 星空层内核入口（装配收口）：观测台 [SkyView] 与实验台 [SkyLab] 的统一调用面。
 *
 * ## 为什么需要它（事故七收口）
 *
 * 星空层曾出现 `enterSky` 零调用、CI 三绿也是死代码的事故：编译与单测都抓不到
 * 「定义存在但没有生产调用方」。本件是新写星空层对外的唯一收口入口——上层内核 / 接线层
 * 只认 [SkyEntry]，不直接零散引用视图与实验台；单测据此自证：入口确实转发到两路内核。
 *
 * ## 职责边界
 *
 * - 只做装配转发：目录、岁差、地平换算、分组均归 [SkyView] / [SkyLab] / catalog 包，
 *   本件不重复实现几何与解析。
 * - 目录句柄懒加载：首次访问才装配注册表；供给未注入时落空表降级态，不崩。
 * - 纯 JVM 零平台依赖；不读时钟、不联网、不取随机。
 */
object SkyEntry {

    /** 观测台实例；懒加载装配，复用同一快照口径。 */
    private val view: SkyView by lazy { SkyView.fromRegistry() }

    /** 实验台实例；懒加载装配，与观测台共用渲染内核。 */
    private val lab: SkyLab by lazy { SkyLab.fromRegistry() }

    /** 观测台入口：观测者 + 时刻 + 历元 → 天球快照（转发 [SkyView.skyOf]）。 */
    fun skyOf(observer: Observer, at: Long, epochYear: Int): SkyView.SkySnapshot =
        view.skyOf(observer, at, epochYear)

    /** 实验台入口：固定赤道观测点，按历元年出快照（转发 [SkyLab.atEpoch]）。 */
    fun atEpoch(year: Int): SkyView.SkySnapshot = lab.atEpoch(year)

    /** 实验台入口：纬度 + 历元 → 可见 / 不可见星官对照（转发 [SkyLab.visibleAsterisms]）。 */
    fun visibleAsterisms(latitude: Double, epochYear: Int): SkyLab.LabReport =
        lab.visibleAsterisms(latitude, epochYear)

    /** 取观测台实例：供接线层复用同一装配口径；不暴露内部目录句柄。 */
    fun view(): SkyView = view

    /** 取实验台实例：供接线层复用同一装配口径；不暴露内部目录句柄。 */
    fun lab(): SkyLab = lab
}
