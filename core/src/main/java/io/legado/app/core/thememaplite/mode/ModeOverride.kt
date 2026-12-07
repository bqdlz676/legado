package io.legado.app.core.thememaplite.mode

/**
 * 模式覆盖表：模式 → 令牌键 → ARGB；键用字符串以保持本包自包含，
 * 与 token 包枚举解耦（跨包只传键名，不互引类型）。
 *
 * 为什么只读快照：覆盖表装配一次后解析层只查不改；可变 Map 外泄会让
 * 同模式两次取色不一致。色值口径 Int 0xAARRGGBB，入参高位脏位先掩码。
 */
data class ModeOverrideTable(val entries: Map<ThemeMode, Map<String, Int>>) {

    /** 取某模式某键覆盖色；未配返回 null，不就近猜邻键。 */
    fun overrideFor(mode: ThemeMode, tokenKey: String): Int? =
        entries[mode]?.get(tokenKey.trim())

    /** 某模式全量覆盖键值快照；未配模式返回空 Map。 */
    fun overrideMap(mode: ThemeMode): Map<String, Int> = entries[mode].orEmpty()

    /** 已配覆盖的模式集合；供画像与测试回源。 */
    fun modes(): Set<ThemeMode> = entries.keys

    companion object {
        /** 四字节掩码：全 1 位，清 Int 高位脏位；-1 是合法常量表达式。 */
        private const val ARGB_MASK: Int = -1

        /** 装配入口：逐模式逐键掩码后入不可变 Map。 */
        fun of(vararg pairs: Pair<ThemeMode, Map<String, Int>>): ModeOverrideTable =
            ModeOverrideTable(
                pairs.associate { (mode, map) ->
                    mode to map.mapValues { (_, value) -> value and ARGB_MASK }
                },
            )

        /** 空表：任何模式都无覆盖，交上层令牌层回退。 */
        fun empty(): ModeOverrideTable = ModeOverrideTable(emptyMap())
    }
}
