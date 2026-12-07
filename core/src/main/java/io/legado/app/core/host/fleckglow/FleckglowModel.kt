package io.legado.app.core.host.fleckglow

/**
 * 洒金纸面·金片反光模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明相、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：金片角度与光照（0–1000）推导反光强度，强度越过 900 判闪白，
 * 并给出建议角度。
 * 角度 0..359，光照 0..1000，反光强度 0..1000；时刻 nowMs 由入参携带。
 */

/** 反光相处置标记：初始占位 / 就绪 / 闪白 / 空态 / 非法入参。 */
enum class FleckglowMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 事件封闭集合：壳层把原始观测换算成事件，迁移收口在 [FleckglowHost]。 */
sealed interface FleckglowEvent {

    /** 一次观测：金片角度（度）、光照强度（0–1000），nowMs 入参代替系统钟。 */
    data class Glow(
        val angle: Int,
        val light: Int,
        val nowMs: Long,
    ) : FleckglowEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : FleckglowEvent
}

/** 一张反光装配面孔（不可变，外部只读）。 */
data class FleckglowFace(
    val angle: Int,
    val light: Int,
    val reflect: Int,
    val flashWhite: Boolean,
    val suggestedAngle: Int,
    val copyKey: String,
    val prompt: String,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 反光落在温润区间；
 * - [Degraded] 反光强度越过 900，判闪白，需要压光；
 * - [Empty] 尚未观测过任何一片金屑；
 * - [Failed] 入参破坏状态不变量（角度越界、光照越界、时刻为负）。
 */
sealed interface FleckglowStage {
    data object Ready : FleckglowStage
    data object Degraded : FleckglowStage
    data object Empty : FleckglowStage
    data object Failed : FleckglowStage
}
