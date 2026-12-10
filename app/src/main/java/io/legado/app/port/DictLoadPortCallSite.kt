package io.legado.app.port

/**
 * [io.legado.app.core.port.DictLoadPort] 待改造调用点登记册（FU-113）。
 *
 * 口径（R3）：本件只登记「当前直调平台 assets 开门读字典字节、日后应改走端口」的位置，
 * 本轮不迁移任何既有文件。登记条目均来自仓内真实 grep 命中行，不虚构文件或行号。
 */
object DictLoadPortCallSite {

    /** 全部待改造点；条目格式：`相对路径:行 现状写法 — 说明`；新增点追加到表尾。 */
    val sites: List<String> = listOf(
        "app/src/main/java/io/legado/app/help/CompactDict.kt:84 fun open(context: Context, name: String): Table? — 紧凑表既有开门件，待桥到 DictLoadPort",
        "app/src/main/java/io/legado/app/help/CompactDict.kt:89 assets.open(name).use { it.readBytes() } — 直读资产字节，字节源句柄改由端口给出",
        "app/src/main/java/io/legado/app/help/ChineseDict.kt:176 CompactDict.open(context.applicationContext, \"zh_ci.bin\") — 中文词表开门调用",
        "app/src/main/java/io/legado/app/help/ChineseDict.kt:126 CompactDict.open(context.applicationContext, \"ci_pinyin.bin\") — 拼音词表开门调用",
        "app/src/main/java/io/legado/app/help/ChineseDict.kt:78 assets.open(\"char_pinyin.txt\") — 旧文本格式拼音表直读",
        "app/src/main/java/io/legado/app/help/ChineseDict.kt:156 assets.open(\"char_dict.txt\") — 旧文本格式字典直读",
        "app/src/main/java/io/legado/app/help/ChineseDict.kt:188 assets.open(\"char_shuowen.txt\") — 旧文本格式说文表直读",
        "app/src/main/java/io/legado/app/help/ChineseDict.kt:214 assets.open(\"char_usage.txt\") — 旧文本格式用例表直读",
        "app/src/main/java/io/legado/app/help/ChineseDict.kt:238 assets.open(\"ci_prefix.txt\") — 旧文本格式前缀表直读",
    )
}
