package io.legado.app.help.person

import android.icu.text.Transliterator

/**
 * 人物姓名变体归一工具（Q-841）：只用于**比对 / 去重**，绝不改写上屏原文。
 *
 * 背景：人物「本名 / 别名 / 字号 / 封号」上屏此前是严格字符串比对，同一人被繁简、全半角、
 * 首尾空白、零宽字符差异重复上屏（繁体称呼点入「寶玉」与简体档案本名「宝玉」同屏两行）。
 * 本件把任意写法归一成一个比对键，显示文本一律保留首次出现的原始写法。
 *
 * 归一规则按顺序：
 * 1. [trim] 去首尾空白；
 * 2. 全角转半角（全角 ASCII `U+FF01..U+FF5E` 减 `0xFEE0`；全角空格 `U+3000` 转普通空格）；
 * 3. 去零宽字符（`U+200B`/`U+200C`/`U+200D`/`U+FEFF`）；
 * 4. 繁转简（Android ICU `Traditional-Simplified`；失败 / 结果为空退化为恒等）；
 * 5. 连续空白压成单空格并再次 trim。
 *
 * **不做小写**：中文人名无大小写语义；英文人名大小写属显示差异，保留原样，不归一。
 *
 * 退化口径：JVM 单测 classpath 上 `android.icu` 为 stub，调用抛异常；ICU 取实例与转写全程
 * `runCatching` 包裹，任何异常 / 空结果都退化为恒等（输入串原样进键），单测可跑通，设备上 ICU 可用时繁简同键生效。
 */
object NameVariantKey {

    /**
     * 别称 / 谱系上屏拼接分隔符（Q-861）：阅读页别称行、气泡称谓行、字号别称行、谱系行
     * 共用的**唯一出口**。本常量只服务显示拼接，与下方 [key] 归一键无关；将来按语言环境
     * 切换分隔符，只改这一处，不再逐站点改字面量。
     */
    const val ALIAS_JOINER = "、"

    /** 繁简转写器懒加载；失败置 null 并标记已尝试，避免每次比对重复打 stub 异常。 */
    @Volatile
    private var t2s: Transliterator? = null

    @Volatile
    private var t2sTried = false

    /** 零宽字符集合：零宽空格 / 零宽非断字 / 零宽连字 / BOM。`U+180E`（蒙古文元音分隔符）未纳入，见报告反例节。 */
    private val zeroWidth = setOf('\u200B', '\u200C', '\u200D', '\uFEFF')

    private fun t2sTransliterator(): Transliterator? {
        if (!t2sTried) {
            synchronized(this) {
                if (!t2sTried) {
                    t2s = runCatching {
                        Transliterator.getInstance("Traditional-Simplified")
                    }.getOrNull()
                    t2sTried = true
                }
            }
        }
        return t2s
    }

    /**
     * 计算比对键。返回值**只允许**用于 `==` / `HashSet` 判重，不得回写显示字段。
     * 输入为 null 以外的普通字符串；空白输入归一后为空串。
     */
    fun key(raw: String): String {
        // 1. 首尾空白先裁掉。
        var s = raw.trim()

        // 2. 全角转半角：全角可打印 ASCII 区间平移；全角空格单独转普通空格。
        val half = StringBuilder(s.length)
        for (c in s) {
            when {
                c == '\u3000' -> half.append(' ')
                c.code in 0xFF01..0xFF5E -> half.append((c.code - 0xFEE0).toChar())
                else -> half.append(c)
            }
        }
        s = half.toString()

        // 3. 剔除零宽字符 / BOM（不改变可见字形，仅污染比对键）。
        s = s.filter { it !in zeroWidth }

        // 4. 繁转简：ICU 不可用（JVM stub / 设备缺 ICU）或转写结果为空时退化恒等，不抛异常。
        s = runCatching { t2sTransliterator()?.transliterate(s) }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?: s

        // 5. 连续空白压成单空格；首尾再裁一次（繁转简可能引入新空白）。
        s = s.trim().split(Regex("\\s+")).joinToString(" ")
        return s
    }

    /**
     * 按 [key] 去重：保留**首次出现的原文**（显示不改写），空白项剔除。
     * 同一比对键的后续写法（繁简 / 全半角 / 空白差异）一律丢弃，不替换首现原文。
     */
    fun distinctByKey(items: List<String>): List<String> {
        val seen = HashSet<String>()
        val out = ArrayList<String>()
        for (item in items) {
            if (item.isBlank()) continue
            val k = key(item)
            if (k.isBlank() || !seen.add(k)) continue
            out.add(item)
        }
        return out
    }

    /**
     * 别称 / 封号 / 谱系上屏拼接出口（Q-861 收口）：先按 [key] 去重保留首现原文，
     * 再用 [ALIAS_JOINER] 拼为上屏串。人物卡（PersonSheetSections）、人物详情
     * （PersonDetailActivity）与 help 层称谓 / 气泡 / 谱系共用这一个纯函数，拼接出口唯一；
     * 纯 JVM 可测，不触碰 Android 控件。本函数只服务显示，不参与 [key] 归一键计算。
     */
    fun joinVariants(items: List<String>): String = joinVariants(items, ALIAS_JOINER)

    /**
     * 分隔符可注入的内部拼接口：默认出口走 [ALIAS_JOINER]；重载只供单测反向锁使用，
     * 生产站点不得绕过默认出口自传分隔符。
     */
    internal fun joinVariants(items: List<String>, joiner: String): String =
        distinctByKey(items).joinToString(joiner)
}
