# 交接·数据落位迁移的 Kotlin 读取点清单（A→B，2026-12-02）

> 用途：A 线把 `assets/` 根目录平铺数据迁进 `map/ people/ dict/ books/` 时，B 线要改这些读取点。
> 口径：只列会因路径变化而失效的读取——资产名字面量、`DataAssetRegistry` 注册键、`readAsset(...)` 调用；注释、文档串、断言文本已剔除。
> 为什么由 A 出这份单：文件在 A 域，只有 A 知道每个文件迁去哪；B 照单改读取点即可，不用反推。

## 汇总

受影响文件 22 个，读取点 57 处：`person_l1.txt` 6；`person_core.txt` 9；`person_alias.txt` 5；`person_dup.txt` 4；`person_terms.txt` 2；`princes.txt` 1；`char_dict.txt` 3；`char_shuowen.txt` 1；`char_usage.txt` 2；`char_pinyin.txt` 3；`allusion.txt` 2；`era.json` 1；`place_entity.txt` 3；`place_name.txt` 3；`world_place.txt` 1；`place_geo.json` 1；`st.txt` 3；`ts.txt` 1；`zh_ci.bin` 1；`en_dict.bin` 1；`ci_pinyin.bin` 1；`person.txt` 3

## `person_l1.txt`（6 处）
- `app/src/test/java/io/legado/app/help/person/PersonPreloadTest.kt:34` → `l1Lines = readAsset("person_l1.txt"),`
- `app/src/test/java/io/legado/app/help/person/PersonPreloadBenchTest.kt:36` → `val l1Lines = readAsset("person_l1.txt")`
- `app/src/test/java/io/legado/app/help/person/PersonBackfillTest.kt:38` → `val supp = PersonAssets.parseL1Supplement(readAsset("person_l1.txt"))`
- `app/src/test/java/io/legado/app/help/person/PersonBackfillTest.kt:52` → `val supp = PersonAssets.parseL1Supplement(readAsset("person_l1.txt"))`
- `app/src/test/java/io/legado/app/help/person/PersonBackfillBenchTest.kt:29` → `val supp = PersonAssets.parseL1Supplement(readAsset("person_l1.txt"))`
- `app/src/main/java/io/legado/app/help/person/PersonAssets.kt:218` → `l1Lines = readAsset(context, "person_l1.txt"),`

## `person_core.txt`（9 处）
- `core/src/main/java/io/legado/app/core/data/DataAssetRegistry.kt:138` → `assetName = "person_core.txt",`
- `app/src/test/java/io/legado/app/help/person/PersonPreloadTest.kt:35` → `coreLines = readAsset("person_core.txt"),`
- `app/src/test/java/io/legado/app/help/person/PersonPreloadBenchTest.kt:37` → `val coreLines = readAsset("person_core.txt")`
- `app/src/test/java/io/legado/app/help/person/PersonBackfillTest.kt:39` → `val records = PersonAssets.parseCore(readAsset("person_core.txt"), supp)`
- `app/src/test/java/io/legado/app/help/person/PersonBackfillTest.kt:53` → `val records = PersonAssets.parseCore(readAsset("person_core.txt"), supp)`
- `app/src/test/java/io/legado/app/help/person/PersonBackfillTest.kt:145` → `val records = PersonAssets.parseCore(readAsset("person_core.txt"))`
- `app/src/test/java/io/legado/app/help/person/PersonBackfillBenchTest.kt:30` → `PersonDirectory.register(PersonAssets.parseCore(readAsset("person_core.txt"), supp))`
- `app/src/main/java/io/legado/app/help/person/PersonAssets.kt:123` → `source = PersonSource.Classic(sourceText.ifBlank { "assets/person_core.txt" }),`
- `app/src/main/java/io/legado/app/help/person/PersonAssets.kt:219` → `coreLines = readAsset(context, "person_core.txt"),`

## `person_alias.txt`（5 处）
- `core/src/main/java/io/legado/app/core/data/DataAssetRegistry.kt:156` → `assetName = "person_alias.txt",`
- `app/src/test/java/io/legado/app/help/person/PersonPreloadTest.kt:36` → `aliasLines = readAsset("person_alias.txt"),`
- `app/src/test/java/io/legado/app/help/person/PersonPreloadBenchTest.kt:38` → `val aliasLines = readAsset("person_alias.txt")`
- `app/src/test/java/io/legado/app/help/person/PersonBackfillTest.kt:338` → `val entries = PersonAssets.parseAlias(readAsset("person_alias.txt"))`
- `app/src/main/java/io/legado/app/help/person/PersonAssets.kt:220` → `aliasLines = readAsset(context, "person_alias.txt"),`

## `person_dup.txt`（4 处）
- `app/src/test/java/io/legado/app/help/person/PersonBackfillTest.kt:164` → `val rows = PersonAssets.parseDup(readAsset("person_dup.txt"))`
- `app/src/test/java/io/legado/app/help/person/PersonBackfillTest.kt:174` → `val rows = PersonAssets.parseDup(readAsset("person_dup.txt"))`
- `app/src/test/java/io/legado/app/help/person/PersonBackfillBenchTest.kt:31` → `PersonDirectory.registerDuplicates(PersonAssets.parseDup(readAsset("person_dup.txt")))`
- `app/src/main/java/io/legado/app/help/person/PersonAssets.kt:239` → `val rows = parseDup(readAsset(context, "person_dup.txt"))`

## `person_terms.txt`（2 处）
- `app/src/main/java/io/legado/app/help/person/graph/PersonGraphExtractor.kt:71` → `context.assets.open("person_terms.txt").bufferedReader().use { r ->`
- `app/src/main/java/io/legado/app/help/NameResolver.kt:311` → `context.assets.open("person_terms.txt").bufferedReader().use { r ->`

## `princes.txt`（1 处）
- `app/src/main/java/io/legado/app/help/NameResolver.kt:134` → `context.applicationContext.assets.open("princes.txt").bufferedReader().useLines { lines ->`

## `char_dict.txt`（3 处）
- `core/src/main/java/io/legado/app/core/data/DataAssetRegistry.kt:184` → `assetName = "char_dict.txt",`
- `app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:1901` → `context.applicationContext.assets.open("char_dict.txt")`
- `app/src/main/java/io/legado/app/help/ChineseDict.kt:156` → `context.applicationContext.assets.open("char_dict.txt")`

## `char_shuowen.txt`（1 处）
- `app/src/main/java/io/legado/app/help/ChineseDict.kt:188` → `context.applicationContext.assets.open("char_shuowen.txt")`

## `char_usage.txt`（2 处）
- `core/src/main/java/io/legado/app/core/data/DataAssetRegistry.kt:202` → `assetName = "char_usage.txt",`
- `app/src/main/java/io/legado/app/help/ChineseDict.kt:214` → `context.applicationContext.assets.open("char_usage.txt")`

## `char_pinyin.txt`（3 处）
- `core/src/main/java/io/legado/app/core/data/DataAssetRegistry.kt:193` → `assetName = "char_pinyin.txt",`
- `app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:1867` → `context.applicationContext.assets.open("char_pinyin.txt")`
- `app/src/main/java/io/legado/app/help/ChineseDict.kt:78` → `context.applicationContext.assets.open("char_pinyin.txt")`

## `allusion.txt`（2 处）
- `core/src/main/java/io/legado/app/core/data/DataAssetRegistry.kt:212` → `assetName = "allusion.txt",`
- `app/src/main/java/io/legado/app/help/AllusionDict.kt:50` → `context.applicationContext.assets.open("allusion.txt")`

## `era.json`（1 处）
- `core/src/main/java/io/legado/app/core/data/DataAssetRegistry.kt:259` → `assetName = "era.json",`

## `place_entity.txt`（3 处）
- `core/src/main/java/io/legado/app/core/data/DataAssetRegistry.kt:74` → `assetName = "place_entity.txt",`
- `app/src/test/java/io/legado/app/help/PlaceGeoTimeDictTest.kt:201` → `val entFile = File(root, "app/src/main/assets/place_entity.txt")`
- `app/src/main/java/io/legado/app/help/PlaceTimeDict.kt:140` → `context.applicationContext.assets.open("place_entity.txt")`

## `place_name.txt`（3 处）
- `core/src/main/java/io/legado/app/core/data/DataAssetRegistry.kt:83` → `assetName = "place_name.txt",`
- `app/src/test/java/io/legado/app/help/PlaceGeoTimeDictTest.kt:202` → `val nameFile = File(root, "app/src/main/assets/place_name.txt")`
- `app/src/main/java/io/legado/app/help/PlaceTimeDict.kt:173` → `context.applicationContext.assets.open("place_name.txt")`

## `world_place.txt`（1 处）
- `app/src/main/java/io/legado/app/help/PlaceDict.kt:101` → `context.applicationContext.assets.open("world_place.txt")`

## `place_geo.json`（1 处）
- `core/src/main/java/io/legado/app/core/data/DataAssetRegistry.kt:92` → `assetName = "place_geo.json",`

## `st.txt`（3 处）
- `app/src/test/java/io/legado/app/help/person/PersonBackfillTest.kt:273` → `PersonDirectory.restoreAppearances(File(dir, "not-exist.txt"))`
- `app/src/main/java/io/legado/app/help/source/SourceHelp.kt:33` → `return@lazy String(appCtx.assets.open("18PlusList.txt").readBytes())`
- `app/src/main/java/io/legado/app/help/HanConv.kt:27` → `s2t = readMap(context, "st.txt")`

## `ts.txt`（1 处）
- `app/src/main/java/io/legado/app/help/HanConv.kt:26` → `t2s = readMap(context, "ts.txt")`

## `zh_ci.bin`（1 处）
- `app/src/main/java/io/legado/app/help/ChineseDict.kt:176` → `val t = CompactDict.open(context.applicationContext, "zh_ci.bin")`

## `en_dict.bin`（1 处）
- `app/src/main/java/io/legado/app/help/EnDict.kt:30` → `val t = CompactDict.open(context.applicationContext, "en_dict.bin")`

## `ci_pinyin.bin`（1 处）
- `app/src/main/java/io/legado/app/help/ChineseDict.kt:126` → `val opened = CompactDict.open(context.applicationContext, "ci_pinyin.bin")`

## `person.txt`（3 处）
- `core/src/main/java/io/legado/app/core/data/DataAssetRegistry.kt:147` → `assetName = "person.txt",`
- `app/src/test/java/io/legado/app/help/person/PersonBackfillBenchTest.kt:93` → `val lines = readAsset("person.txt").take(2000)`
- `app/src/main/java/io/legado/app/help/person/PersonAssets.kt:245` → `val records = parseBulk(readAsset(context, "person.txt"))`
