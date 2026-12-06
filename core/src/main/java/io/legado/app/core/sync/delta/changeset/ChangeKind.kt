package io.legado.app.core.sync.delta.changeset

/**
 * 变更种类：新增/修改 与 删除。
 * 为什么外露枚举：归并时「删除优先于修改」要按种类穷举判定；自由字符串无法在编译期兜底，
 * 拼错的种类名会静默漏判删除优先规则。
 */
enum class ChangeKind {
    /** 新增或修改实体（携带最终态载荷）。 */
    Upsert,

    /** 删除实体；归并时任何一侧出现删除，最终态即删除，不被另一侧的修改覆盖。 */
    Delete,
}

/**
 * 变更来源侧别：本机本地、对端远端。
 * 为什么单独成枚：同实体多变更折叠时同刻定序要按来源做确定性兜底；跨包若出现同名简单符号，
 * 一律以 FQN（io.legado.app.core.sync.delta.changeset.ChangeSide）隔离，不做跨包复用。
 */
enum class ChangeSide {
    /** 本机产生的变更。 */
    Local,

    /** 云端 / 另一台设备上报的变更。 */
    Remote,
}
