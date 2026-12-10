package io.legado.app.core.host.pressboardblank

/**
 * 纸模参数兜底模型：空纸模、零帘条、负帘目、全 NaN、极巨、极微六种输入各返回确定对象，纯 JVM。
 *
 * 为什么用 Double 入参：兜底层要接住上游可能误传的浮点脏值（含 NaN），判定先于一切计算；
 * 任何分支都不抛异常、不吐 null，拿不到合法值时回落安全常量并留存原始快照供复核。
 */

/** 兜底归因：READY 正常；EMPTY_MOLD 空纸模；ZERO_STRIP 零帘条；NEG_MESH 负值（帘目/幅宽/帘条）；
 *  ALL_NAN 参数全 NaN；OVER_MAX 极巨超上限；UNDER_MIN 极微低于下限。 */
enum class BlankKind {
    READY,
    EMPTY_MOLD,
    ZERO_STRIP,
    NEG_MESH,
    ALL_NAN,
    OVER_MAX,
    UNDER_MIN,
}

/**
 * 兜底结论（禁 null；安全值恒为整数常量，原始值留在快照字符串里）。
 *
 * @property kind 兜底归因。
 * @property reasonCode 归因码；正常态为 0。
 * @property messageKey 文案键。
 * @property adviceKey 处置建议键。
 * @property handled 是否命中兜底分支（正常态为 false）。
 * @property safeWidth 安全幅宽（兜底常量或入参取整）。
 * @property safeStrip 安全帘条数。
 * @property safeMesh 安全帘目数。
 * @property rawSnapshot 原始参数快照，NaN 显式记为 NaN，供回查不丢线索。
 */
data class BlankResolution(
    val kind: BlankKind,
    val reasonCode: Int,
    val messageKey: String,
    val adviceKey: String,
    val handled: Boolean,
    val safeWidth: Int,
    val safeStrip: Int,
    val safeMesh: Int,
    val rawSnapshot: String,
)

/** 事件封闭集合：壳层发动作，兜底规则收口在 [PressboardblankHost]。 */
sealed interface BlankEvent {

    /** 按幅宽、帘条、帘目兜底；六种脏值各落确定分支，正常值直通 Ready。 */
    data class Inspect(
        val width: Double,
        val strip: Double,
        val mesh: Double,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空兜底结论（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：与归因一一对应，便于观测打点。 */
enum class BlankMark {
    READY,
    EMPTY_MOLD,
    ZERO_STRIP,
    NEG_MESH,
    ALL_NAN,
    OVER_MAX,
    UNDER_MIN,
}

/** 宿主显式三态：Ready 正常；Fallback 命中兜底；Empty 空纸模。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Fallback : BlankStage

    data object Empty : BlankStage
}
