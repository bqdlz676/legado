// 文件：DeskstoneblankStats.kt
// 职责：兜底结果的落盘对象；归一化后的安全值、场景标记与注记，禁止 null。
package io.legado.app.core.host.deskstoneblank

/**
 * 兜底结果。
 * 为什么兜底也回完整对象：上层任何场景都可直接取字段渲染空态，无需再判 nullable；
 * 适用条件：fallback 为真表示原值经过兜底归一化，注记写明触发场景与处置口径。
 */
data class DeskstoneblankStats(
    val width: Double,            // 归一化后面阔，安全有限数
    val depth: Double,             // 归一化后进深
    val seats: Int,               // 归一化后座席数，非负
    val books: Int,                // 归一化后藏书量，非负
    val scenarioCode: Int,         // 场景码位，见 DeskstoneblankScenario
    val scenarioLabel: String,     // 场景名
    val fallback: Boolean,         // 是否经过兜底归一化
    val countsSafe: Boolean,       // 归一化后席藏是否均为非负计数
    val trigger: String,           // 触发字段简述：哪个口径落入兜底场景
    val issueCode: Int,            // 错误码：0 正常，其余同场景码位
    val note: String               // 处置注记
) {
    // 是否为正常口径：仅 NORMAL 场景可直接采用，其余走空态展示
    val valid: Boolean get() = scenarioCode == DeskstoneblankScenario.NORMAL.code

    companion object {
        // 统一构造入口：Host 各场景共用同一份安全字段口径，避免兜底值彼此不一致
        fun safe(
            width: Double,
            depth: Double,
            seats: Int,
            books: Int,
            scenario: DeskstoneblankScenario,
            fallback: Boolean,
            trigger: String,
            note: String
        ): DeskstoneblankStats = DeskstoneblankStats(
            width = width,
            depth = depth,
            seats = seats,
            books = books,
            scenarioCode = scenario.code,
            scenarioLabel = scenario.label,
            fallback = fallback,
            countsSafe = seats >= 0 && books >= 0,
            trigger = trigger,
            issueCode = if (scenario == DeskstoneblankScenario.NORMAL) 0 else scenario.code,
            note = note
        )
    }
}
