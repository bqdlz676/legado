package io.legado.app.core.a2.unit2

/**
 * 单位登记表（辅助件）。
 *
 * 系数口径：长度折米、重量折克、容量折升；古制系数取通行教材约值，年代未明时
 * 由内核记 ASSUMED，不在登记表内混入年代分支。别名与规范名统一小写匹配。
 */
object UnitTable2 {

    /** 全量单位登记。 */
    val entries: List<UnitDef2> = listOf(
        // 长度（基准：米）
        UnitDef2("公里", UnitKind2.LENGTH, Era2.MODERN, 1000.0, listOf("km", "千米")),
        UnitDef2("米", UnitKind2.LENGTH, Era2.MODERN, 1.0, listOf("m")),
        UnitDef2("厘米", UnitKind2.LENGTH, Era2.MODERN, 0.01, listOf("cm")),
        UnitDef2("毫米", UnitKind2.LENGTH, Era2.MODERN, 0.001, listOf("mm")),
        UnitDef2("里", UnitKind2.LENGTH, Era2.MODERN, 500.0, listOf("市里")),
        UnitDef2("丈", UnitKind2.LENGTH, Era2.ANCIENT, 10.0 / 3.0, listOf()),
        UnitDef2("尺", UnitKind2.LENGTH, Era2.ANCIENT, 1.0 / 3.0, listOf()),
        UnitDef2("寸", UnitKind2.LENGTH, Era2.ANCIENT, 1.0 / 30.0, listOf()),
        UnitDef2("分", UnitKind2.LENGTH, Era2.ANCIENT, 1.0 / 300.0, listOf()),
        // 重量（基准：克）
        UnitDef2("吨", UnitKind2.WEIGHT, Era2.MODERN, 1_000_000.0, listOf("t")),
        UnitDef2("千克", UnitKind2.WEIGHT, Era2.MODERN, 1000.0, listOf("kg", "公斤")),
        UnitDef2("克", UnitKind2.WEIGHT, Era2.MODERN, 1.0, listOf("g")),
        UnitDef2("斤", UnitKind2.WEIGHT, Era2.ANCIENT, 500.0, listOf()),
        UnitDef2("两", UnitKind2.WEIGHT, Era2.ANCIENT, 50.0, listOf()),
        UnitDef2("钱", UnitKind2.WEIGHT, Era2.ANCIENT, 5.0, listOf()),
        UnitDef2("铢", UnitKind2.WEIGHT, Era2.ANCIENT, 50.0 / 24.0, listOf()),
        // 容量（基准：升）
        UnitDef2("石", UnitKind2.CAPACITY, Era2.ANCIENT, 100.0, listOf()),
        UnitDef2("斗", UnitKind2.CAPACITY, Era2.ANCIENT, 10.0, listOf()),
        UnitDef2("升", UnitKind2.CAPACITY, Era2.MODERN, 1.0, listOf("l")),
        UnitDef2("合", UnitKind2.CAPACITY, Era2.ANCIENT, 0.1, listOf()),
        UnitDef2("毫升", UnitKind2.CAPACITY, Era2.MODERN, 0.001, listOf("ml")),
    )

    /** 按规范名或别名查找单位；未收录返回 null。 */
    fun lookup(token: String): UnitDef2? {
        val key = token.trim().lowercase()
        return entries.firstOrNull {
            it.symbol == key || it.aliases.any { alias -> alias == key }
        }
    }
}
