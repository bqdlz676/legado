package io.legado.app.ui.map

import io.legado.app.ui.components.InkIconSet

/**
 * 推演/战役回放控制槽位（切片-24 `SIM_CONTROLS` 落点）。
 *
 * 为什么单立槽位枚举：播放与暂停是同一个按钮的两态、单步是暂停态才露出的次按钮，
 * 自转与路线是回放控制行的另外两个槽位；枚举把「槽位」与「运行态」分开，
 * 界面侧按槽位取图标，状态（在播/暂停）只决定选哪一枚。
 */
enum class SimControl {
    /** 播放（▶）。 */
    PLAY,

    /** 暂停（⏸）。 */
    PAUSE,

    /** 下一回合 / 单步前进（▸▸）。 */
    NEXT,

    /** 自动旋转（自转开关）。 */
    AUTOROT,

    /** 行军路线（路线汇总前缀标识）。 */
    ROUTE,
}

/**
 * 推演控制 → 矢量图标映射。
 *
 * 语义对应（切片-24 推演五件：播放 / 暂停 / 下一回合 / 自动旋转 / 路线）：
 *  - [SimControl.PLAY] → [InkIconSet.SIM_PLAY]；[SimControl.PAUSE] → [InkIconSet.SIM_PAUSE]；
 *  - [SimControl.NEXT] → [InkIconSet.SIM_NEXT]；[SimControl.AUTOROT] → [InkIconSet.SIM_AUTOROT]；
 *  - [SimControl.ROUTE] → [InkIconSet.SIM_ROUTE]。
 *
 * 映射收成纯 JVM 对象：回放控制条只做 `painterResource(iconRes)`，枚数/去重由单测钉死。
 */
object SimControlIcons {

    /** 槽位 → 图标；枚举封闭，五枚一一对应，不收尾兜底。 */
    fun iconFor(control: SimControl): Int = when (control) {
        SimControl.PLAY -> InkIconSet.SIM_PLAY
        SimControl.PAUSE -> InkIconSet.SIM_PAUSE
        SimControl.NEXT -> InkIconSet.SIM_NEXT
        SimControl.AUTOROT -> InkIconSet.SIM_AUTOROT
        SimControl.ROUTE -> InkIconSet.SIM_ROUTE
    }

    /** 五槽位按枚举顺序陈列的图标清单，供单测断言枚数、顺序与去重。 */
    val ordered: List<Int> = SimControl.entries.map { iconFor(it) }
}
