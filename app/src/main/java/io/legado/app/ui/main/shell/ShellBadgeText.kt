package io.legado.app.ui.main.shell

/**
 * 底栏未读角标文案（纯 JVM）。
 *
 * 为什么单独抽：角标点固定 16dp，旧实现把计数原样 `toString()` 塞进去——
 * 三位数（100+）会在圆点里溢出压到相邻槽位，且 0 时仍会被调用方挂空文本。
 * 收敛到一处后「0 不显示 / 99 以上归并」两口径只有一份，单测可锁。
 */
object ShellBadgeText {

    /** 角标可直接显示的最大计数；超出归并为「99+」。 */
    const val MAX_VISIBLE: Int = 99

    /** 空串表示不显示角标（0 与负数）。 */
    fun of(count: Int): String = when {
        count <= 0 -> ""
        count > MAX_VISIBLE -> "$MAX_VISIBLE+"
        else -> count.toString()
    }
}
