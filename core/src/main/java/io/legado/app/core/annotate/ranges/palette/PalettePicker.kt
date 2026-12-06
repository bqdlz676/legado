package io.legado.app.core.annotate.ranges.palette

/**
 * 色阶选择纯规则内核（纯 JVM）：按高亮类型选语义色 token 名。
 *
 * 〔口径冻结〕
 * - 输出是 token 名不是颜色值；core 层不解析 ARGB，不碰 android 色值。
 * - 未知类型 / 空串落兜底条目，matchedFallback 标 true，不抛异常、不返回 null。
 * - 同名 token 去重：批量选择按 tokenName 去重，首次出现位置优先，再按 tokenName
 *   升序兜底，结果确定性。
 * - 深浅套配确定性：条目自带 [ShadePair]；兜底条目深浅成对，不临时拼名。
 */
object PalettePicker {

    /**
     * 单选：类型键 → 色阶条目。
     *
     * @param kind 高亮类型键；空串 / 未知落兜底
     * @param scheme 色阶方案；缺省走 [PaletteScheme.defaultScheme]
     */
    fun pick(
        kind: String,
        scheme: PaletteScheme = PaletteScheme.defaultScheme(),
    ): PaletteEntry {
        val spec = scheme.specOf(kind)
        return if (spec != null) {
            PaletteEntry(spec.tokenName, kind, spec.shades, matchedFallback = false)
        } else {
            val fb = scheme.fallback
            PaletteEntry(fb.tokenName, kind, fb.shades, matchedFallback = true)
        }
    }

    /**
     * 批量选择：逐类型挑选后按 tokenName 同名去重。
     *
     * 去重口径：同一 tokenName 保留首次出现的条目（其 kind / 兜底标记随首条）；
     * 最终按 tokenName 升序排列，保证同输入两次调用逐字一致。
     */
    fun pickAll(
        kinds: List<String>,
        scheme: PaletteScheme = PaletteScheme.defaultScheme(),
    ): List<PaletteEntry> {
        val byToken = linkedMapOf<String, PaletteEntry>()
        for (kind in kinds) {
            val entry = pick(kind, scheme)
            if (!byToken.containsKey(entry.tokenName)) {
                byToken[entry.tokenName] = entry
            }
        }
        return byToken.values.sortedBy { it.tokenName }
    }
}
