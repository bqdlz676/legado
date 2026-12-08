package io.legado.app.core.host.statusblank

/**
 * 顶栏空态模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径约定：
 * - 覆盖三种空态：时刻缺失、电量未知、时长非法；
 * - 每种空态收口一条文案键与一条处理建议；
 * - 结果走封闭四态 [BlankOutcome]，禁止用 null 兜底空态或失败态。
 */

/** 空态种类枚举：与顶栏三个状态位一一对应。 */
enum class BlankKind {

    /** 时刻读数缺失，顶栏时钟留空。 */
    TIME_MISSING,

    /** 电量读数未知，电量图标留空。 */
    BATT_UNKNOWN,

    /** 阅读时长读数非法，休息提示留空。 */
    DURATION_ILLEGAL,
}

/** 空态宿主显式四态：Ready / Degraded / Empty / Failed。 */
sealed interface BlankOutcome {

    /** 常规：空态种类已登记，给出文案键与建议。 */
    data class Ready(
        val kind: BlankKind,
        val reasonKey: String,
        val suggestion: String,
    ) : BlankOutcome

    /** 降级：类型码未登记，按通用留白兜底，note 供回查。 */
    data class Degraded(
        val reasonKey: String,
        val suggestion: String,
        val note: String,
    ) : BlankOutcome

    /** 空态：描述符本身缺失，使用兜底留白建议。 */
    data class Empty(
        val reasonKey: String,
        val suggestion: String,
    ) : BlankOutcome

    /** 失败：类型码损坏，丢弃本次空态请求。 */
    data class Failed(
        val errorKey: String,
        val suggestion: String,
    ) : BlankOutcome
}

/** 空态包内固定常量：类型码与哨兵值。 */
object BlankConst {

    /** 类型码：时刻缺失。 */
    const val CODE_TIME: Int = 0

    /** 类型码：电量未知。 */
    const val CODE_BATT: Int = 1

    /** 类型码：时长非法。 */
    const val CODE_DURATION: Int = 2

    /** 哨兵：描述符缺失，命中走 Empty。 */
    const val CODE_MISSING: Int = -1

    /** 哨兵：类型码损坏，命中走 Failed。 */
    const val CODE_CORRUPT: Int = -99
}
