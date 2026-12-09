# 改造记录：内置数据与古籍读取入口收口到 DataAssets（2026-12-09）

## 范围

只改了 3 个文件，其余文件未动；未本地编译，未做任何 git 提交/checkout/restore/reset。

- `app/src/main/java/io/legado/app/help/DefaultData.kt`
- `app/src/main/java/io/legado/app/help/CompactDict.kt`
- `app/src/main/java/io/legado/app/help/HanConv.kt`

门面：`io.legado.app.help.data.DataAssets`（包优先 → 内置 assets → 缺失返 null 并记 miss，不抛）。

## 一、DefaultData.kt

### 改法

1. 全部 11 处直读收口到 DataAssets：
   - 8 个 `defaultData/*.json` 惰性属性（httpTTS / bookSources / readConfigs / txtTocRules / themeConfigs / rssSources / coverRule / dictRules / keyboardAssists）由 `appCtx.assets.open(...).readBytes()` 换成 `DataAssets.readText(path)`。
   - `importBundledBooks()` 内的 `assets.list("books")` 换成 `DataAssets.list(source)`；`assets.open("books/$n")` 换成 `DataAssets.open("$source/$n")`。
2. `importBundledBooks()` 双来源：
   - 来源一 `books_bundled/`：APK 内置精选（10 部：诗经/楚辞/论语/大学/中庸/尚书/山海经/老子道德经王弼注/古文观止/世说新语），首启即铺到私有目录并进书架。
   - 来源二 `books/`：按需安装全库数据包登记在该前缀下的成员；DataAssets.list 合并内置目录与已装包成员，包装好后新增的书能被列出并导入。
3. 铺录循环按「单本 try」隔离：某一本打开/拷贝失败只 `printOnDebug`，不中断其余；导入书架循环原本就逐本 try，保留。

### 兜底口径

- 任一 json 读不到（null）：对应列表回落 `emptyList()`；`coverRule` 回落一个 `enable=false`、URL/规则为空的禁用规则，书封链路按原有空规则分支走，不崩。
- 两处来源都没有：目录建好后列表为空，第二遍扫描私有目录同样为空，函数安静返回，不抛、不建空书。
- 私有目录里已存在且非空的文件保留原样，不重复覆盖。
- 没有 `!!`；`DataAssets.list` 永不返 null。

### 二阶推演

- `importDefaultHttpTTS / importDefaultTocRules / importDefaultRssSources / importDefaultDictRules` 在数据缺失时插入空集合，与原「缺件抛异常」相比属于降级而非砍功能；这些 json 仍随包携带，正常路径读得到，回落只在包体缺件时触发。
- `bookSources` 为空时 `importDefaultBookSourcesIfEmpty` 不插书源，首屏无书源但不崩；与本任务「首启有书可读」由 `books_bundled` 负责兜底，互不依赖。

## 二、CompactDict.kt

### 先判断实际打开的是哪个文件

调用方三处：
- `ChineseDict.kt:126` `ci_pinyin.bin`（仍在包内，未被 ignoreAssetsPattern 排除）
- `ChineseDict.kt:176` `zh_ci.bin`（已排除，走按需包）
- `EnDict.kt:30` `en_dict.bin`（已排除，走按需包）

### 改法

- 第 89 行 `context.applicationContext.assets.open(name).use { it.readBytes() }` 换成 `DataAssets.open(name)?.use { it.readBytes() } ?: return null`。
- 缓存口径不变：只缓存成功解析出的 Table；缺件返 null 不缓存，后续包装好后再次调用可重试命中。
- `open(context, name)` 公开签名保持不变，三个调用方无需改动。

### 兜底口径

- 缺件 / 非 LDIC 格式 / 表体过短：返 null，外层 `runCatching` + `getOrNull` 兜底；查词入口拿到 null 后按原有「无词表」分支处理，不崩。
- `context` 形参在本函数体内不再直接使用，仅为兼容跨文件调用方保留。

## 三、HanConv.kt

### 先判断实际打开的是哪个文件

`ts.txt`（繁→简）、`st.txt`（简→繁），均在 assets 根目录，未被 ignoreAssetsPattern 排除；但仍统一走门面，未来若被移入数据包同样可用。

### 改法

- `readMap` 内 `context.assets.open(asset).bufferedReader()` 换成 `DataAssets.open(asset) ?: return@runCatching`，拿到流再 `bufferedReader().use`。
- 私有 `readMap` 不再需要 context 形参，签名收敛为 `readMap(asset: String)`；`ensureLoaded(context)` 公开签名不变，两个 Activity 调用方无需改动。

### 兜底口径

- 词表缺失：映射表留空；`toSimp / toTrad` 见空表直接返回原文，`hasTrad` 判 false，不崩。
- `loaded` 一次性标记语义与原实现一致：首载缺件后本次进程内不重试，下次进程启动（或包装好后冷启动）重新读。

## 验收对照

- 三个文件内 `assets.open` / `assets.list` 命中数：0（grep 复核）。
- `importBundledBooks`：内置精选首启铺录进书架；已装包成员可被导入；两者皆无时安静返回。
- 无 `!!`、无 TODO/空实现、未把 json 默认数据换成硬编码；json 仍来自 DataAssets 读取。
- 未删除任何既有功能；导入、拷贝、缓存、繁简转换逻辑原样保留。

## 跨文件遗留（本次约束不许动，记录给后续派单）

以下仍是直读 `context.assets.open(...)`，其中不少文件本身已在 ignoreAssetsPattern 排除名单内，缺件时会抛 FileNotFoundException，建议后续批次同样改走 DataAssets：

- `help/source/SourceHelp.kt:33` — `18PlusList.txt`
- `help/person/graph/PersonGraphExtractor.kt:71` — `person_terms.txt`（排除）
- `help/person/PersonAssets.kt:292` — 动态 `name`
- `help/PlaceTimeDict.kt:140` `place_entity.txt`（排除）；`:173` `place_name.txt`（排除）
- `help/PlaceDict.kt:91` `place.txt`（排除）；`:101` `world_place.txt`（排除）；`:118` `world_place_en.txt`（排除）
- `help/NameResolver.kt:134` `princes.txt`（排除）；`:311` `person_terms.txt`（排除）
- `help/DirectLinkUpload.kt:75` — `defaultData/directLinkUpload.json`（包内，建议收口保持一致）
- `help/ChineseDict.kt:78` `char_pinyin.txt`；`:156` `char_dict.txt`；`:188` `char_shuowen.txt`；`:214` `char_usage.txt`；`:238` `ci_prefix.txt`
- `help/AllusionDict.kt:50` — `allusion.txt`（排除）

## 备注

- `assets/data_packs/manifest.json` 当前 `packs` 为空（尚无已发布包），DataAssets 的包优先链在包发布后自动生效，无需再改本批三个文件。
- 未跑 gradle/gradlew/javac/kotlinc；编译验证留待云端 CI。
