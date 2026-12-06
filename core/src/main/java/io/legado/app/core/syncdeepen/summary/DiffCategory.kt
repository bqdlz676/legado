package io.legado.app.core.syncdeepen.summary

/**
 * 差异类别：新增 / 更新 / 删除。
 * 为什么外露枚举：摘要归集与计数要按类别穷举判定；自由字符串拼错会静默漏算某一类，
 * 编译期枚举兜底更稳。
 */
enum class DiffCategory {
    /** 远端有、本地无的新条目。 */
    Added,

    /** 两侧都有但版本 / 内容不同的条目。 */
    Updated,

    /** 本地有、远端已删除（或反之）的条目。 */
    Deleted,
}
