package io.legado.app.ui.card

import io.legado.app.ui.components.InkIconSet

/**
 * 专题/名物入口槽位（切片-24 `TOPIC_MARX` / `TOPIC_BATTLE` / `CAT_ALLUSION` 落点）。
 *
 * 为什么单立槽位枚举：马克思卡、战役横卡、典故通栏卡分属发现页三个卡片宿主，
 * 枚举把槽位与卡片宿主解耦，映射关系由普通 JVM 单测钉死。
 */
enum class TopicSlot {
    /** 马克思人物卡（双竖线 + 中间双尖角）。 */
    MARX,

    /** 战役横卡（交叉双剑 + 描边五星）。 */
    BATTLE,

    /** 典故专题通栏卡（毛笔 + 墨迹）。 */
    ALLUSION,
}

/**
 * 专题入口 → 矢量图标映射。
 *
 * 语义对应：
 *  - [TopicSlot.MARX] → [InkIconSet.TOPIC_MARX]；
 *  - [TopicSlot.BATTLE] → [InkIconSet.TOPIC_BATTLE]；
 *  - [TopicSlot.ALLUSION] → [InkIconSet.CAT_ALLUSION]。
 */
object TopicIcons {

    /** 槽位 → 图标；枚举封闭，三枚一一对应，不收尾兜底。 */
    fun iconFor(slot: TopicSlot): Int = when (slot) {
        TopicSlot.MARX -> InkIconSet.TOPIC_MARX
        TopicSlot.BATTLE -> InkIconSet.TOPIC_BATTLE
        TopicSlot.ALLUSION -> InkIconSet.CAT_ALLUSION
    }

    /** 三槽位按枚举顺序陈列的图标清单，供单测断言枚数、去重。 */
    val ordered: List<Int> = TopicSlot.entries.map { iconFor(it) }
}
