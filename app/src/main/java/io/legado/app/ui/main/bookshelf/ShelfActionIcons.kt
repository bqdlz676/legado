package io.legado.app.ui.main.bookshelf

import io.legado.app.ui.components.InkIconSet

/**
 * 书架页眉动作 → 矢量图标映射（切片-24 `SYNC` 落点）。
 *
 * 为什么单立槽位：页眉既有「痕 / 图 / 组 / 印」四枚汉字印信，同步是一枚矢量同步环，
 * 图标与印信分列两个槽位；映射收成纯 JVM 对象，枚数与对应关系由单测钉死，界面侧只做 `painterResource`。
 */
object ShelfActionIcons {

    /** 同步入口图标（同步环，`InkIconSet.SYNC`）。 */
    val sync: Int get() = InkIconSet.SYNC
}

/**
 * 书架同步入口闸门（纯 JVM）。
 *
 * 现状：仓内尚未实现云端书架同步（无账号 / WebDAV 书卷与进度同步链路），页眉入口保留可见，
 * 点击只给明确「未开启」提示，不装成假按钮；同步动作链路落地后，把 [enabled] 翻真并接同步回调即可。
 *
 * 为什么单立闸门而不是把禁用判断写进 Composable：禁用态与提示文案要能在普通 JVM 单测里断言，
 * 不把「能不能同步」藏进 Compose 运行时状态。
 */
object ShelfSyncGate {

    /** 当前是否已接通云端同步；false = 占位提示态，点击不触发任何同步动作。 */
    const val enabled: Boolean = false

    /** 未开启时的点击提示文案；链路落地后退役。 */
    const val HINT: String = "云端书架同步尚未开启，当前仅支持本地刷新"
}
