package io.legado.app.core.chronicle

import io.legado.app.core.chronicle.calendar.CalendarFacade
import io.legado.app.core.data.parse.CalendarTables
import java.time.LocalDate

/**
 * 编年域对外入口：把历法五表查询收口到一个门面，供时间轴 / 观测台 / 实验台同一日期
 * 取同一套干支、节气、月相与术数结论。
 *
 * 本件只做装配转发，不持有查询口径；查表与降级口径全归 `calendar` 子包与
 * [CalendarTables]。层属：编年域只依赖数据解析层只读句柄，不反向依赖平台 / ui 层。
 */
class ChronicleEntry(tables: CalendarTables) {

    private val facade = CalendarFacade(tables)

    /**
     * 一日全量编年画像：委托 [CalendarFacade.describe]，缺字段带原因、不出空白对象。
     */
    fun describe(date: LocalDate) = facade.describe(date)

    companion object {
        /** 注册表装配：五件契约齐备开出门面；任一缺件返回 null，由调用方走降级。 */
        fun fromRegistry(): ChronicleEntry? =
            CalendarTables.fromRegistry()?.let { ChronicleEntry(it) }
    }
}
