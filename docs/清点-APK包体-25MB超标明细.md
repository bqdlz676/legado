# 清点 · APK 包体 25MB 超标明细（D24 / F-05）

> 清点日期：2026-11-29；分支：`wip/q549-q553-20261129`。
> 性质：只读清点 + 方案文档。未改代码、未做任何 git 写操作；解包临时目录在本代理工作区，不在仓库内落盘。
> 规格回源：`docs/落文-规格切片/切片-21-架构层.md:25-26`（内置 ≤25MB 硬上限、按需下载豁免）；`docs/问题清单.md:158`（D24 🔴）；`docs/口径冻结-2026-11-24-15点后.md:15`（F-05）。
> 测量口径：全部数字由 `stat` / `du` / `find -printf '%s'` / `unzip -l` / `unzip -v` 实测，不估算；字节为十进制字节（B）。

---

## 一、实测口径

### 1.1 被测包与总包体积

- 被测包：`dist/973883c/unzip/app/debug/app-app-debug.apk`
  - 文件字节：**105,734,150 B**（`stat -c '%s'`）。
  - 条目数：3,101 个（`unzip -l` 汇总行）。
  - 未压缩合计：**242,862,892 B**（`unzip -l` 汇总行，与解包后 `find -printf '%s'` 求和一致）。
  - 压缩后合计：**105,045,848 B**（`unzip -v` 第 3 列 Size 求和；与 APK 文件大小的差额为 zip 中央目录与页对齐填充）。
- 旁证（不计入包体账）：`dist/973883c/legado-debug-apk.zip` 98,049,298 B，为 CI artifact 打包 zip。
- 结论先行：**该 debug 包无论按压缩后 105.7MB 还是未压缩 242.9MB 计，都远超 25MB 硬上限，不达标；不得表述为达标包。**

### 1.2 分项字节（未压缩 / 压缩后）

- dex：34 个 `classes*.dex`，**100,118,240 B / 40,744,519 B**。
- assets：383 个文件，**124,775,322 B / 49,272,549 B**。
- lib：24 个 `.so`，**10,595,928 B / 10,595,928 B**（`.so` 在 APK 内按页对齐存储、不压缩，故两列相等）。
- res：1,897 个文件，**2,792,648 B / 1,714,919 B**。
- 其他根层（tc/、dtd/、tables/、org/、META-INF/、resources.arsc、AndroidManifest.xml 等）：**4,580,754 B / 2,717,933 B**。
  - 明细：`tc/` 1,178,360 B；`META-INF/` 764,139 B；`resources.arsc` 1,576,692 B；`tables/` 377,208 B；`dtd/` 338,945 B；`org/` 295,942 B；`AndroidManifest.xml` 44,788 B；`DebugProbesKt.bin` 1,728 B；`log4j.properties` 2,344 B；`bundle.properties` 608 B。

### 1.3 assets 前 15 大文件（未压缩字节，路径相对 `assets/`）

1. `en_dict.bin` — 32,086,240 B
2. `zh_ci.bin` — 23,687,327 B
3. `allusion.txt` — 5,646,780 B
4. `ci_pinyin.bin` — 5,549,350 B
5. `books/毛诗正义.txt` — 3,889,033 B
6. `char_dict.txt` — 3,792,288 B
7. `books/托尔斯泰·战争与和平.txt` — 3,206,697 B
8. `person.txt` — 3,004,133 B
9. `books/大仲马·基督山伯爵.txt` — 2,611,914 B
10. `books/塞万提斯·堂吉诃德.txt` — 2,288,220 B
11. `books/托尔斯泰·安娜卡列尼娜.txt` — 1,966,077 B
12. `books/庄子集释.txt` — 1,722,343 B
13. `char_usage.txt` — 1,713,478 B
14. `books/左传杜林合注.txt` — 1,628,904 B
15. `map/china_height.js` — 1,398,229 B

### 1.4 lib 四个 ABI 字节（未压缩 = 压缩后）

- `arm64-v8a/` — 2,701,152 B（6 个 `.so`）
- `armeabi-v7a/` — 2,055,716 B（6 个 `.so`）
- `x86/` — 2,934,540 B（6 个 `.so`）
- `x86_64/` — 2,904,520 B（6 个 `.so`）

- 每个 ABI 内的 `.so` 清单：`libandroidx.graphics.path.so`、`libarchive-jni.so`、`libimage_processing_util_jni.so`、`librenderscript-toolkit.so`、`librtmp-jni.so`、`libsurface_util_jni.so`。
- 构建回源：`app/build.gradle:38` `armOnly` 默认 `false`；`app/build.gradle:91-95` 仅在 `-ParmOnly=true` 时才过滤到 arm 双 ABI。本包未传该属性，故打入四个 ABI；x86 / x86_64 为模拟器 ABI，合计 5,839,060 B 未压缩，真机包可裁剪。

### 1.5 关于 debug / release 的口径声明（不许拿 release 糊 assets 超限）

- 被测包是 **debug 未 R8 包**：`app/build.gradle:137` debug `minifyEnabled false`。
- 注意：`app/build.gradle:127-128` release 同样 `minifyEnabled false`、`shrinkResources false`（注释写明受 CI runner 内存约束而关闭）。即**当前配置下 release 也不会自动开 R8**。
- 即便将来恢复 R8：R8/资源压缩只裁剪代码 dex 与未引用 res，**不会自动裁剪 `assets/` 内随包数据文件**；本报告 assets 侧 124.8MB 的超限不能用「release 会变小」抵销。
- 仓库内不存在 release APK（见第五节未验证项），release 数字本次不实测、不冒充。

---

## 二、逐项分类（核心内置 / 可转按需下载 / 历史遗留可收口）

> 判定依据列给出代码回源：谁加载、在哪条链路触发。分类原则：断网首启核心阅读链路（翻页、排版、已导入书、纪年/地名/字小表）可用；大词典、内置书库、高程纹理、调试工具链走按需下载 + 预缓存 + 离线兜底，不砍功能、不删用户数据。

### 2.1 A 类 · 核心阅读必需（建议保留内置）

- `defaultData/`（10 文件，37,045 B 未压缩 / 12,764 B 压缩后）
  - 内容：`httpTTS.json`、`txtTocRule.json`、`dictRules.json`、`readConfig.json`、`keyboardAssists.json`、`bookSources.json`、`coverRule.json`、`rssSources.json`、`directLinkUpload.json`、`themeConfig.json`。
  - 依据：`app/src/main/java/io/legado/app/help/DefaultData.kt:120-143` 惰性读入阅读配置 / 目录规则 / 主题配置；首启种子数据，阅读链路基础。
- `epub/`（6 文件，47,595 B / 30,277 B）
  - 内容：`logo.png`、`fonts.css`、`main.css`、`cover.html`、`intro.html`、`chapter.html`。
  - 依据：epub 导入 / 导出模板，阅读格式支持必需。
- `bg/`（14 文件，1,028,505 B / 1,028,505 B，图片不压缩）
  - 依据：`app/src/main/java/io/legado/app/ui/book/read/config/BgAdapter.kt:30` 以 `file:///android_asset/bg/` 加载阅读背景。体量小，可整体内置；若后续收紧，优先保留 2–3 张兜底，其余随主题包按需。
- `fonts/`（12 文件，446,546 B / 370,151 B）+ `font/number.ttf`（6,000 B / 3,337 B）
  - 内容：NotoSerifSC SemiBold/Regular、NotoSansSC Light 子集、JetBrainsMono、Inter-TabularNumbers 等。
  - 依据：阅读排版字形子集，竖排/横排渲染必需；已为子集产物，不可整包删。
- `licenses/`（7 文件，47,228 B / 17,629 B）
  - 依据：htmlunit-core-js 等第三方许可 / NOTICE / 署名文本，合规义务，必须内置。
- 人物核心层小表（合计 37,682 B 未压缩）
  - `person_core.txt` 23,947 B、`person_l1.txt` 4,825 B、`person_alias.txt` 8,910 B。
  - 依据：`app/src/main/java/io/legado/app/help/person/PersonAssets.kt:218-220` 启动核心层读入；`app/src/main/java/io/legado/app/App.kt:131` `loadCore` 随启动预载。core/l1/alias 体量小，属内置核心。
- 地名 / 纪年 / 君主小表（合计 113,402 B 未压缩）
  - `place_geo.json` 23,991 B、`place_name.txt` 23,110 B、`place.txt` 6,053 B、`place_entity.txt` 17,617 B、`world_place.txt` 13,653 B、`world_place_en.txt` 1,311 B、`era.json` 22,514 B、`princes.txt` 5,153 B。
  - 依据：`PlaceDict.kt`、`PlaceGeo.kt`、`NameResolver.kt`、`DateProvider.kt` 消费；气泡地名 / 纪年 / 君主消歧小表，阅读链路惰性可用。
- 简繁转换小表（自有栈）：`ts.txt` 104,520 B、`st.txt` 36,026 B
  - 依据：`app/src/main/java/io/legado/app/help/HanConv.kt:26-27` 读入；`ReadBookActivity.kt:589`、`ContentTextView.kt:1348` 阅读页调用。
- `PublicSuffixDatabase.list` 132,737 B：URL 解析公共后缀表，网络链路基础库数据。
- 说明 / 法律 / 配置文本（合计 134,801 B 未压缩）
  - `LICENSE.md` 34,764 B、`updateLog.md` 83,221 B、`disclaimer.md` 2,312 B、`privacyPolicy.md` 412 B、`storageHelp.md` 239 B、`ui_tokens.txt` 1,523 B、`schema.txt` 4,250 B、`js_source_template.js` 4,220 B、`cronet.json` 253 B、`18PlusList.txt` 3,607 B。
- `map/` 壳渲染库（扣除高程 / 河网后 1,200,047 B 未压缩 / 压缩后计入 map 组 856,510 B 内）
  - 保留：`three.min.js` 669,884 B、`leaflet.js` 147,552 B、HTML/CSS 壳、战役 / 势力 / 点位 / 事件小 JSON（`campaigns.js`、`powers*.js`、`sites.*`、`cities.js`、各战役 `*.json` 等）。
  - 依据：`PlaceMapActivity.kt:63,162` 加载 `map/three.html`；`BattleActivity.kt:59` 加载 `map/battle.html`；地图壳渲染代码库必需。
- dex / so / res 代码与框架层：不在资源分类内；其达标值必须以 release R8 后 CI 实测为准，本次不估算（见第五节）。

### 2.2 B 类 · 可转按需下载（豁免 25MB，走既有按需链路 + 离线兜底）

> 既有契约回源：`app/src/main/java/io/legado/app/help/artifact/policy/ArtifactLoadStrategy.kt` 已定义 `CacheStatus`（HIT / MISS / OFFLINE_CACHE_MISS / TIMEOUT）与懒加载策略接口；下列资源应扩接这套既有策略，不另造下载口径。

- `books/`（45 文件，**33,282,975 B 未压缩 / 15,104,062 B 压缩后**）—— 三大头之一。
  - 依据：`app/src/main/java/io/legado/app/help/DefaultData.kt:88-118` `importBundledBooks()` 首启把 `assets/books/*.txt` 铺到私有目录并导入书架。
  - 处置：内置书目录与条目元信息保留，正文走按需下载；首进典籍 / 内置书区触发批量下载，可 Wi-Fi 预缓存；已导入本地书与已缓存书离线可读。
- `en_dict.bin`（**32,086,240 B / 10,881,693 B**）—— 三大头之一。
  - 依据：`app/src/main/java/io/legado/app/help/EnDict.kt:22,30` 阅读页预载；`ReadBookActivity.kt:586` 触发。英汉词典，长按英文词查词用。
  - 处置：词典包按需下载；未下载时查词入口走下载占位空态，不阻塞阅读。
- `zh_ci.bin`（**23,687,327 B / 9,147,863 B**）—— 三大头之一。
  - 依据：`app/src/main/java/io/legado/app/help/ChineseDict.kt:176` `CompactDict.open` 读入；中文词释义紧凑词典（26 万条级）。
  - 处置：随词典包按需；未下载时中文气泡释义走空数据回退。
- `allusion.txt`（5,646,780 B / 2,785,676 B）：典故库；`app/src/main/java/io/legado/app/help/AllusionDict.kt:40,50`、`ReadBookActivity.kt:585` 阅读页预载。按需。
- `ci_pinyin.bin`（5,549,350 B / 1,520,107 B）：词级拼音；`app/src/main/java/io/legado/app/help/ChineseDict.kt:126`。按需。
- `char_dict.txt`（3,792,288 B / 1,367,157 B）：字典字表；`app/src/main/java/io/legado/app/help/ChineseDict.kt:156`。按需。
- `person.txt`（3,004,133 B / 1,330,715 B）：CBDB 兜底全量候选池；`PersonAssets.kt:245`。`App.kt:131` 注释已注明 bulk 全量留待首查 / 后台按需。
- 字表族其余分量：`char_usage.txt` 1,713,478 B / 589,000 B、`char_pinyin.txt` 1,318,324 B / 307,020 B、`char_shuowen.txt` 1,122,066 B / 276,893 B、`ci_prefix.txt` 898,852 B / 444,573 B；`app/src/main/java/io/legado/app/help/ChineseDict.kt:78,188,214,238`。随字典包按需。
- 人物分层余量：`person_dup.txt` 509,937 B / 202,325 B（同名分组，`PersonAssets.kt:239`）、`person_terms.txt` 264,955 B / 132,484 B（`NameResolver.kt`、`PersonGraphExtractor.kt`）。按需；`person_terms.txt` 体量小，组装时可评估留核心。
- `map/` 高程 / 河网（合计 1,621,363 B 未压缩 / 480,795 B 压缩后）
  - `china_height.js` 1,398,229 B / 318,461 B、`china_height.png` 128,523 B / 128,523 B、`rivers.js` 94,611 B / 33,811 B。
  - 依据：`DemTerrainLoader.kt:21` 读 `map/china_height.png`；`CrossingRasterBridge.kt:17,22` 读 `china_height.js` 内 base64 灰度高程。规格切片-21 第 6 条把高程图 / 卫星纹理列入按需下载豁免项。
  - 处置：地形高程 / 河网按需预缓存；未下载时沙盘 / 地图走无高程兜底视图。
- `com/`（112 文件，4,634,456 B / 1,819,884 B）—— PDF 解析依赖（tom_roush pdfbox / fontbox）资源。
  - 构成：`fontbox/resources/cmap/` 各语种字符映射 3,471,153 B；`pdfbox/resources/` 1,163,303 B（含 `LiberationSans-Regular.ttf` 410,712 B 等）。
  - 处置：不整包按需（PDF 是阅读格式），按语种裁剪：保留 Latin + GB / UniGB 相关 cmap；Adobe-Japan1 / UniJIS / Adobe-Korea1 / UniKS / Adobe-CNS1 / UniCNS 等日韩港台 cmap 评估剔除或随 PDF 模块按需。裁剪后余额需改造后实测复核。
- `web/`（60 文件，1,363,116 B / 575,937 B）：帮助中心 Vue 包 + `marked.min.js` / `highlight.min.js` / `require.js` + 规则帮助 md；消费方为书源 / 替换规则 / 词典规则编辑与帮助页（`BookSourceEditActivity.kt`、`ReplaceEditActivity.kt`、`DictRuleActivity.kt` 等）。首访缓存，可移出内置。
- `relation/`（2 文件，388,434 B / 142,082 B）：`cytoscape.min.js` 373,304 B + `index.html`；`RelationActivity.kt` 人物关系图。随人物模块按需。
- `textmate/`（15 文件，377,626 B / 65,840 B）：语法高亮 tmLanguage 与配色；`CodeEditActivity.kt` / `CodeEditViewModel.kt` 规则编辑器调试工具链。可按需。
- `scripts/`（4 文件，141,488 B / 49,487 B）：`cryptojs.min.js`、`beautify.min.js` 及许可；`SharedJsScope.kt`、`CodeEditViewModel.kt` 书源 JS 调试用。可按需。

### 2.3 C 类 · 历史遗留 / 可评估收口（本次只登记，不动代码）

- 双简繁转换栈并存（重复表，待评估收口其一）
  - 栈一：quick-transfer 库，根层 `tc/` 四表合计 1,178,360 B —— `s2t.txt` 1,034,690 B、`t2s.txt` 133,113 B、`t2tw.txt` 9,736 B、`t2hk.txt` 821 B；`app/src/main/java/io/legado/app/utils/ChineseUtils.kt:10-18` 委托库内 `ChineseUtils.s2t/t2s`。
  - 栈二：自有 `HanConv.kt`（`ts.txt` / `st.txt`，见 A 类）；`App.kt` 另调 `ChineseUtils.preLoad`。
  - 二阶问题：两套转换表并行驻留，维护口径与字节都有重复；需先核实现网哪条链路用哪套，再收口其一，禁止未核就删表。
- 源码 `app/src/main/assets/astro/` 未进入本 APK（待核实是遗留 staging 还是已被 `data/pyramid/` 链路替代）
  - 源码侧文件：`stars.csv` 635,151 B、`star_names.csv` 44,155 B、`asterisms.csv` 2,778 B、`constellation_lines.csv` 2,619 B、`field_allocations.csv` 1,994 B、`asterism_members.csv` 273 B、`SOURCES.md` 2,761 B。
  - 实测：解包 `assets/` 下无 `astro/` 目录；星表接线见 `StarCatalog.kt`、`StarStoreProvider.kt`。按台账 `docs/台账-数据源许可.md` S-01 / S-03，暗星走按需金字塔、内置仅亮星层；该目录去向需与星表链路核对后再定删留。
- 依赖库自带根层资源（随依赖升级复核裁剪面）
  - `tables/` 377,208 B：`CR_*.bin` 断行 / 分词表；`app/build.gradle:172-180` 已排除 `Transcoder_*.bin` 与 proto。
  - `dtd/` 338,945 B：epub / Daisy NCX / XHTML 模块化 DTD，epub 解析依赖。
  - `org/` 295,942 B：bouncycastle / commonmark / htmlunit 的 `*.properties` 国际化文案包，非英文文案可随依赖配置裁剪。
- `META-INF/` 764,139 B：签名块与清单，打包产物，不可删。

---

## 三、25MB 达标路径（核心内置 + 大资源按需 + 离线兜底）

### 3.1 预算口径

- 规格计数口径（切片-21 第 5 条）：内置体积 = dex + so + assets + res 内置部分；按需下载资源不计入此限。
- 本账只锁 assets 侧可枚举削减；dex / so 代码层达标值以 release R8 后 CI 实测为准（当前 debug dex 压缩后 40.7MB 已单独超 25MB，代码侧必须配合 R8 / 裁剪，见 3.5 与第四节）。
- 建议 CI 门禁主口径取 release APK 下载体积（压缩后字节），未压缩分项拆解随出包报告一并出具；两口径都留痕，避免只看压缩值掩盖未压缩资产堆积。

### 3.2 移出内置的削减清单（实测字节，未压缩 / 压缩后）

- `books/` 33,282,975 / 15,104,062（45 部内置典籍正文）
- `en_dict.bin` 32,086,240 / 10,881,693（英汉词典）
- `zh_ci.bin` 23,687,327 / 9,147,863（中文词词典）
- `allusion.txt` 5,646,780 / 2,785,676（典故）
- `ci_pinyin.bin` 5,549,350 / 1,520,107（词拼音）
- `char_dict.txt` 3,792,288 / 1,367,157（字典字表）
- `person.txt` 3,004,133 / 1,330,715（CBDB 全量候选池）
- `char_usage.txt` 1,713,478 / 589,000
- `char_pinyin.txt` 1,318,324 / 307,020
- `char_shuowen.txt` 1,122,066 / 276,893
- `ci_prefix.txt` 898,852 / 444,573
- `person_dup.txt` 509,937 / 202,325
- `person_terms.txt` 264,955 / 132,484
- `map/` 高程河网 1,621,363 / 480,795（`china_height.js` + `china_height.png` + `rivers.js`）
- `web/` 1,363,116 / 575,937（帮助中心）
- `relation/` 388,434 / 142,082（人物关系图）
- `textmate/` 377,626 / 65,840（编辑器语法）
- `scripts/` 141,488 / 49,487（书源 JS 调试）
- `com/` 日韩港台 cmap 部分（整包 4,634,456 / 1,819,884，裁剪额待实测）

- 上列已枚举项合计：**116,768,732 B 未压缩 / 45,403,709 B 压缩后**（不含 `com/` 待裁剪部分）。

### 3.3 保留内置的 assets 账（实测未压缩，不含 `com/` 裁剪余额）

- 根层 24 个小文件：559,168 B（清单见 2.1：公共后缀表、简繁小表、人物核心三表、地名纪年小表、法律 / 说明文本等）。
- `bg/` 1,028,505 B
- `map/` 壳 1,200,047 B
- `fonts/` 446,546 B + `font/` 6,000 B
- `epub/` 47,595 B
- `defaultData/` 37,045 B
- `licenses/` 47,228 B
- 小计：**3,372,134 B 未压缩**；另加 `com/` 按语种裁剪后的余额（待测）。
- 其余固定内置项：`res/` 2,792,648 B 未压缩；lib 若裁到 arm 双 ABI 为 4,756,868 B 未压缩（`arm64-v8a` 2,701,152 + `armeabi-v7a` 2,055,716）。

### 3.4 三大头迁移后的首启 / 断网兜底影响

- `books/` 33.3MB（内置典籍）
  - 首启：不再铺书入私有目录；书架 / 典籍区显示条目占位 +「下载内置典籍」入口；不在首启热路径触发批量下载。
  - 断网兜底：未缓存时内置典籍不可读，但用户已导入的本地书、网络书源抓取的书、阅读进度 / 高亮 / 书签均不受影响；书库下载失败可重试、断点续传。
  - 许可：公版古籍文本，来源 / 署名沿用现有数据台账口径，下载链路落地前先登记。
- `en_dict.bin` 32.1MB（英汉词典）
  - 首启：不预载；长按英文词触发时检查缓存，未下载则占位空态 + 下载入口。
  - 断网兜底：未缓存时查词空态，阅读 / 翻页 / 高亮 / 批注链路不依赖它，不崩不白屏。
- `zh_ci.bin` 23.7MB（中文词词典）
  - 首启：不预载；中文气泡 / 词组释义首查时按需加载。
  - 断网兜底：未缓存时走 `OFFLINE_CACHE_MISS` 空数据回退；内置保留的字 / 纪年 / 地名小表仍可用。
- 统一兜底语义：对齐 `ArtifactLoadStrategy.CacheStatus` 四态；超时走缓存 / 降级兜底，不返回 null、不抛异常到 UI（`ArtifactLoadStrategy.kt` 注释契约）。

### 3.5 代码侧必须并行处理（否则资产削完仍不达标）

- 当前 debug dex 未压缩 100,118,240 B / 压缩后 40,744,519 B，仅 dex 压缩后就已超 25MB。
- `app/build.gradle:127-128` release 现也关闭 R8 与资源压缩；达标前需评估在 CI runner 可承受前提下恢复 `minifyEnabled` / `shrinkResources`，或进一步裁代码与依赖。assets 移出不能替代代码侧瘦身。
- ABI 裁剪：CI 出包传 `-ParmOnly=true`（或改默认值），去掉 x86 / x86_64 共 5,839,060 B 未压缩；模拟器调试包可单独出四 ABI 版。

---

## 四、风险与二阶影响

- 按需下载失败 / 网络不可达
  - 风险：词典、书库、高程下载中断或不可达时，对应功能不可用；若直接抛错会卡阅读链路。
  - 兜底：复用既有四态缓存契约；占位空态 + 明示离线可用范围 + 可重试；下载项需有完整性校验（哈希 / 签名），防中间人替换。
- 首次启动体验
  - 风险：大资源改按需后，首启不能再依赖包内全量数据；若预热不当会把下载堆到启动路径。
  - 兜底：首启只预热核心小表（对齐 `App.kt` 现有 chrono / bubble / core 预载口径）；大资源在用户进入对应功能时或 Wi-Fi 预缓存阶段再拉取。
- 搜索 / 词典 / 内置书缺失
  - 风险：本地搜索热门词联想对应 `books/` 典籍（`SearchHotResolver.kt:44`）；书未下载时联想应降级为空建议，不报错。
  - 兜底：搜索本地书元数据不依赖大词典；词典 / 典故 / 人物全量库未下载时，气泡与详情走空数据回退。
- 许可与签名
  - 风险：按需下载资源与内置资源受同一许可台账约束（NC 边界、CC BY-SA 署名、公版口径，见 `docs/台账-数据源许可.md`）；下载链路新增数据源必须先登记台账再入库。
  - 兜底：应用内保留可见署名位；商业化触发换源条款同样覆盖下载包。
- CI 出包体积门禁
  - 现状：`.github/workflows/package.yml` 与 `.github/actions/build-apks/action.yml` 只有构建 / versionCode 断言 / artifact 上传，无体积拆解与 25MB 门禁。
  - 待补：出包报告必须列 dex / so / assets / res 内置字节与按需下载清单枚举；超限项逐条有路径 / 大小 / 去向；超 25MB 不放行；禁止把大资源改名留在内置 assets 规避（切片-21 §3「体积超限」条）。
- 二阶技术影响
  - 读取路径：大资源从 `AssetManager` 改为缓存目录文件读取，需统一缓存目录、版本号与失效重装策略；字典 / 书库版本更新后旧包要清旧缓存。
  - 预缓存清理：需定义缓存上限与淘汰规则，避免按需资源在用户侧无限堆积。
  - 多 ABI：裁到 arm 双 ABI 只影响模拟器；真机 arm 包不受影响，但 CI 需保留单独模拟器调试出包通道。
- 不砍功能 / 不删用户数据
  - 本方案只调整资源分发位置（内置 ↔ 按需缓存），不移除任何阅读 / 地图 / 词典功能；不触碰用户私有目录已导入书、进度、高亮、书签等数据。

---

## 五、未验证项（不冒充实测）

- 仓库内仅有 debug 包 `dist/973883c/unzip/app/debug/app-app-debug.apk`；**无 release APK**，release 包体积未实测，本文 release 相关数字均为配置回源推断，未冒充 release 实测值。
- 被测包为 debug 未 R8 包；即便恢复 R8，dex 收缩幅度需 release 构建实测，assets 大文件不被 R8 自动裁剪。
- `com/` cmap 按语种裁剪后的剩余字节、`web/` / `relation/` 等移出后内置 assets 余额，需改造完成后在 CI 实测复核；本文不估算代码层 dex 达标值。
- `app/src/main/assets/astro/` 未进本包的原因（打包排除 / 已被金字塔链路替代 / 待接入遗留）待核实。
- 本清点基于解包只读；未改代码、未执行 git 写操作。工作树中其余已修改代码与未跟踪文档均非本单产生，本单只新增本报告这一个文件。

## 守则回执

- 指纹：docs/机制-子代理必读.md=393f2d9f249f
- 逐字引用 1：「行数、计数、字节、sha 不许估」（docs/机制-子代理必读.md:21）
- 逐字引用 2：「不许编造 sha、行号、计数、测试结果」（docs/机制-子代理必读.md:35）
- 逐字引用 3：「至少列 3 个边界」（docs/机制-子代理必读.md:27）
- 回查锚点：docs/落文-规格切片/切片-21-架构层.md:25-26
- 适用条款：字节数由 stat/du/unzip 实测，不估算；release 未实测部分显式声明不冒充；只登记分类与方案，未改代码、未 git 写。
