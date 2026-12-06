package io.legado.app.core.host.progressrepair.detect

/**
 * 进度异常四类封闭集合（纯 JVM 纯数据；本层只做异常识别与修复建议，不回写表内记录）。
 */
enum class AnomalyKind {
    /** 章序倒退：新快照章序早于旧快照，或同章下标退步达到滞后阈值。 */
    CHAPTER_BACKWARD,

    /** 下标越界：章序 / 字符下标为负，或章序超出已知总章数。 */
    INDEX_OUT_OF_RANGE,

    /** 进度停滞：相隔达到停滞窗口仍停在同一位置，没有推进。 */
    STALLED,

    /** 章数缩水：新快照登记的总章数少于旧快照，目录被截断或重建。 */
    CHAPTER_SHRINK,
}
