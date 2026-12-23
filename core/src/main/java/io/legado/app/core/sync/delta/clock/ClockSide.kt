package io.legado.app.core.sync.delta.clock

/**
 * 冲突裁决的归属侧别：本机本地、对端远端。
 * 为什么外露枚举：裁决结论要回源说明「哪一侧胜出、哪一侧需重拉」，枚举可穷举、可断言；
 * 与 changeset 包的 [ChangeSide] 简单名相近但分属不同 FQN，禁止跨包互相引用。
 */
enum class ClockSide {
    /** 本机本地版本。 */
    Local,

    /** 云端 / 另一台设备的远端版本。 */
    Remote,
}
