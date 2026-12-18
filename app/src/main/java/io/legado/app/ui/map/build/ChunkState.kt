package io.legado.app.ui.map.build

/**
 * 区块状态位：存档与管线共用。
 *
 * Default 为未生成占位：首次进入或存档缺记录时回落此态，断点恢复会补齐。
 * Ok 为已生成且摘要有效；Failed 为本次生成失败、已隔离；Stale 为旧版产物待重算。
 */
enum class ChunkState {
    Default,
    Ok,
    Failed,
    Stale;

    /** 断点恢复口径：只有 Ok 块保留，其余状态都需重算。 */
    fun needsRegeneration(): Boolean = this != Ok
}
