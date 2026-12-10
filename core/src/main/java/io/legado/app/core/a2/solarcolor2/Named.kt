package io.legado.app.core.a2.solarcolor2

/**
 * 传统色名查表结果。
 *
 * @param argb 命中色或未知支路的中性灰；未知时为 0xFF808080
 * @param known true＝色名在表内；false＝空名、空白或未收录，走 unknown 支路
 */
data class NamedColor(
    val argb: Int,
    val known: Boolean,
)

/**
 * 传统色名 ↔ RGB 查表。
 *
 * 为什么只收经验值而不挂色值标准：色名多出自诗文与画谱，历代所指本有出入；本表
 * 取通行经验值口径，色板标定后可整体回调 [NAMED]，查询链路不动。未收录色名不抛
 * 异常，回落中性灰，避免上层因一个生僻名断流。
 */
object Named {

    /** 未知支路中性灰；与全灰基准同口径。 */
    private val NEUTRAL = 0xFF808080.toInt()

    /** 传统色名表（色名 → r,g,b）；色值为经验值，可回调。 */
    private val NAMED: Map<String, Triple<Int, Int, Int>> = linkedMapOf(
        "月白" to Triple(226, 230, 236),
        "黛蓝" to Triple(64, 78, 110),
        "绛紫" to Triple(122, 54, 90),
        "缃色" to Triple(226, 196, 110),
        "秋香" to Triple(186, 178, 84),
        "胭脂" to Triple(152, 40, 48),
        "竹青" to Triple(102, 150, 116),
        "藕荷" to Triple(196, 150, 166),
        "黛绿" to Triple(96, 116, 96),
        "柳黄" to Triple(206, 216, 120),
        "赭石" to Triple(150, 92, 66),
        "朱砂" to Triple(184, 56, 44),
        "石青" to Triple(56, 108, 128),
        "石绿" to Triple(96, 146, 104),
        "藤黄" to Triple(226, 178, 72),
        "花青" to Triple(58, 84, 108),
        "天青" to Triple(150, 188, 196),
        "水绿" to Triple(132, 190, 160),
        "虾青" to Triple(150, 166, 150),
        "豆绿" to Triple(148, 186, 120),
        "鸦青" to Triple(72, 78, 86),
        "苍绿" to Triple(92, 130, 96),
        "牙白" to Triple(238, 232, 214),
        "藕色" to Triple(216, 186, 190),
        "檀色" to Triple(138, 92, 70),
        "栗色" to Triple(96, 58, 44),
        "酱色" to Triple(112, 78, 58),
        "茶色" to Triple(128, 96, 66),
        "鹅黄" to Triple(238, 214, 110),
        "缥色" to Triple(158, 180, 190),
        "黛青" to Triple(62, 74, 92),
        "霁蓝" to Triple(74, 104, 150),
        "茜红" to Triple(176, 62, 66),
        "檀棕" to Triple(122, 86, 62),
        "葱白" to Triple(232, 232, 224),
        "缁色" to Triple(46, 44, 42),
        "艾绿" to Triple(158, 186, 128),
        "绯色" to Triple(200, 74, 78),
    )

    /** 收录色名数；测试与画像对账用。 */
    val size: Int get() = NAMED.size

    /** 按名查表；空白或未收录返中性灰并标 known=false。 */
    fun lookup(name: String): NamedColor {
        val key = name.trim()
        val hit = NAMED[key] ?: return NamedColor(NEUTRAL, known = false)
        val argb = (0xFF shl 24) or (hit.first shl 16) or (hit.second shl 8) or hit.third
        return NamedColor(argb, known = true)
    }
}
