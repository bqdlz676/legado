package io.legado.app.port

/**
 * [io.legado.app.core.port.DataLoadPort] 待改造调用点登记册（FU-128）。
 *
 * 口径（R3）：本件只登记「当前直调平台 assets 读表 / 走注册表工厂取数、日后应改走端口」
 * 的位置，本轮不迁移任何既有文件。登记条目均来自仓内真实 grep 命中行，不虚构文件或行号。
 */
object DataLoadPortCallSite {

    /** 全部待改造点；条目格式：`相对路径:行 现状写法 — 说明`；新增点追加到表尾。 */
    val sites: List<String> = listOf(
        "app/src/main/java/io/legado/app/help/PlaceDict.kt:91 assets.open(\"place.txt\") — 地名表直读，改走 DataRowKind.GEO_PLACE",
        "app/src/main/java/io/legado/app/help/PlaceDict.kt:101 assets.open(\"world_place.txt\") — 外地名表直读，改走 DataRowKind.GEO_PLACE",
        "app/src/main/java/io/legado/app/help/AllusionDict.kt:50 assets.open(\"allusion.txt\") — 典故表直读，改走 DataRowKind.ALLUSION",
        "app/src/main/java/io/legado/app/help/ChineseDict.kt:156 assets.open(\"char_dict.txt\") — 单字典义直读，改走 DataRowKind.DICT_CHAR",
        "app/src/main/java/io/legado/app/help/ChineseDict.kt:78 assets.open(\"char_pinyin.txt\") — 拼音表直读，改走 DataRowKind.DICT_PINYIN",
        "app/src/main/java/io/legado/app/help/ChineseDict.kt:214 assets.open(\"char_usage.txt\") — 用例表直读，改走 DataRowKind.DICT_USAGE",
        "core/src/main/java/io/legado/app/core/data/parse/CalendarTables.kt:198 fun fromRegistry() — 历法表工厂，行序列改由 DataRowKind.CALENDAR 注入",
        "core/src/main/java/io/legado/app/core/data/parse/MeasureCurrencyTables.kt:114 fun fromRegistry() — 度量 / 货币表工厂，行序列改由 MEASURE / CURRENCY 注入",
        "core/src/main/java/io/legado/app/core/data/parse/AncientCoords.kt:105 fun fromRegistry() — 古地名坐标工厂，行序列改由 GEO_PLACE 注入",
        "core/src/main/java/io/legado/app/core/data/parse/AsterismCatalog.kt:87 fun fromRegistry() — 星官目录工厂，行序列改由 ASTERISM 注入",
    )
}
