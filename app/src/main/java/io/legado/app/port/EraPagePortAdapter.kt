package io.legado.app.port

import io.legado.app.core.chronicle.SexagenaryCycleAdvisor
import io.legado.app.core.chronicle.SexagenaryCycleContract
import io.legado.app.core.port.EraPage
import io.legado.app.core.port.EraPagePort
import io.legado.app.help.chrono.Chronology

/**
 * [EraPagePort] 的唯一生产实现：纪年页快照桥到既有干支内核与纪年图层。
 *
 * 为什么放在 app 层：本类是端口在 app 层的唯一装配点；core 侧功能器官只依赖
 * [EraPagePort] 接口，不读 Intent extra、不直绑渲染件（R4：调用方 grep 不到实现类名）。
 *
 * 干支 / 生肖分工：复用 FU-107 [SexagenaryCycleAdvisor] 正推结论，本 Adapter 不内置
 * 天干地支表、不做年干支取模算术；朝代 / 年份标签取既有纪年图层 [Chronology.yearTitle]。
 *
 * 被调用既有 API 回源（grep 命中行，禁止编造方法名）：
 *  - 纪年页入参由 Intent extra `year` 传入，缺省取共享锚点年：
 *    `app/src/main/java/io/legado/app/ui/book/read/ink/InkTimelineActivity.kt:59`
 *    `val year = intent.getIntExtra(EXTRA_YEAR, Int.MIN_VALUE)`
 *  - 标签装配后喂给时间轴渲染件：
 *    `app/src/main/java/io/legado/app/ui/book/read/ink/InkTimelineActivity.kt:63`
 *    `InkTimelineScreen(initialYear = year, label = label)`
 *  - 既有纪年图层内朝代 DTO（对照口径，本 Adapter 不复制其字段）：
 *    `app/src/main/java/io/legado/app/help/chrono/Chronology.kt:46`
 *    `data class Era(val name: String, val dynasty: String, val startYear: Int, val endYear: Int)`
 *
 * 失败口径：年份 ≤0 或装配环节抛异常，在实现内收敛为显式失败态页（干支 / 生肖空串，备注
 * 带回理由），不外抛、不就近猜测干支。
 */
class EraPagePortAdapter : EraPagePort {

    override fun page(year: Int): EraPage = runCatching {
        if (year <= 0) {
            return EraPage(
                year = year,
                ganzhi = "",
                zodiac = "",
                dynastyLabel = "",
                note = "公元年非法（$year ≤ 0），本端口不做公元前纪年折算",
            )
        }
        val cycle = SexagenaryCycleAdvisor.resolveYear(year)
        val (ganzhi, zodiac) = when (cycle) {
            is SexagenaryCycleContract.CycleResult.Resolved -> cycle.ganzhi to cycle.zodiac
            else -> "" to ""
        }
        EraPage(
            year = year,
            ganzhi = ganzhi,
            zodiac = zodiac,
            dynastyLabel = Chronology.yearTitle(year),
            note = "",
        )
    }.getOrElse {
        EraPage(
            year = year,
            ganzhi = "",
            zodiac = "",
            dynastyLabel = "",
            note = "纪年页装配失败：${it.message ?: "未指明原因"}",
        )
    }
}
