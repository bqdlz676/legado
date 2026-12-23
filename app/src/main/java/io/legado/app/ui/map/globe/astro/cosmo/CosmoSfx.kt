package io.legado.app.ui.map.globe.astro.cosmo

/**
 * 本层音效槽位契约（冲突 19 第 1 条：「本层契约面预留字符串槽位名 `cosmo_jieqi`」）。
 *
 * 为什么单独一个对象而不是塞进 `CosmoParams`：`CosmoParams` 按 §4.2 的口径是「纯数值常量表」，
 * 一旦混入字符串槽位名，「同名同源」这条边界就糊了（下一个要加字号常量的人会以为这里什么都放）。
 *
 * 为什么本域只留名字、不留播放函数：D27 `InkSoundPool` 在本仓 main 源码里**没有实现类**（冲突 19 第 2 条实测），
 * 本域若自带一个 `play()` 空实现，宿主接线时会误以为「已经有播放器了」，等于给未落地模块造一层假壳。
 * 正确姿势：宿主在律徽点击处调 `InkSoundPool.play(CosmoSfx.JIEQI_SLOT_NAME)`，D27 未就绪时由 D27 侧 no-op；
 * 本域保证的是**名字稳定**——槽位名写错一个字，音效会静默不响且没有任何异常，这类错只能靠常量断言挡。
 *
 * 接线时回填：D27 落地后若槽位枚举改为强类型（如 `enum class SfxSlot`），以 D27 规格为准改这里，
 * 本域不再保留字符串与枚举双轨。
 */
object CosmoSfx {

    /** 节气律音槽位名（冲突 19 预留；逐字 `cosmo_jieqi`，不是 `cosmoJieqi` / `jieqi`）。 */
    const val JIEQI_SLOT_NAME: String = "cosmo_jieqi"
}
