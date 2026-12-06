package io.legado.app.ui2.skin.spec

import io.legado.app.ui2.skin.model.SkinId

/**
 * 内置皮肤注册表：查找失败回落 [default] 并记一次 miss，不崩。
 * miss 计数供灰度观测「未知皮肤 id」的调用面，测试与上层可 reset。
 */
object SkinRegistry {

    /** 全部内置皮肤，顺序即切换器展示顺序。 */
    val all: List<SkinSpec> = BuiltinSkins.all

    /** 缺省皮肤：绢帛墨金。 */
    val default: SkinSpec get() = BuiltinSkins.silkInkGold

    private var missCount: Int = 0

    /** 按 id 查皮肤；未命中回落 [default]，并把 miss 计数 +1。 */
    fun byId(id: SkinId): SkinSpec =
        all.firstOrNull { it.id == id } ?: default.also { missCount++ }

    /** 累计未命中次数（自上次 reset 起）。 */
    fun misses(): Int = missCount

    /** 清零 miss 计数，供测试与会话切换使用。 */
    fun resetMisses() {
        missCount = 0
    }
}
