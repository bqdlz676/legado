# 修复 W-398：core/a2/{xmlfrag2,ngram2,hier2} 编译红（2026-12-05）

## 一、范围

只碰以下六个目录，未动其他包：

- `core/src/main/java/io/legado/app/core/a2/xmlfrag2/`（4 个文件：`Model.kt`、`Entity2.kt`、`XmlFrag2Stats2.kt`、`XmlFragParser2.kt`）
- `core/src/test/java/io/legado/app/core/a2/xmlfrag2/`（1 个文件：`XmlFrag2Test.kt`）
- `core/src/main/java/io/legado/app/core/a2/ngram2/`（3 个文件：`Model.kt`、`NgramModel2.kt`、`NgramStats2.kt`）
- `core/src/test/java/io/legado/app/core/a2/ngram2/`（1 个文件：`Ngram2Test.kt`）
- `core/src/main/java/io/legado/app/core/a2/hier2/`（4 个文件：`Model.kt`、`NumberKind2.kt`、`Hierarchy2.kt`、`HierStats2.kt`）
- `core/src/test/java/io/legado/app/core/a2/hier2/`（1 个文件：`Hier2Test.kt`）

来源：云端 CI Verify（提交 c99d6e267）core 模块编译面，三包分别归集到错误行。本单为纯编译修复，不重写、不优化、不改语义、不删测试、不留空壳。错误行取自同批 CI 编译日志（去重后按文件:行:列归并；同一断点在多次编译任务中重复出现，已合并）。

## 二、错误清单与逐条修法

### xmlfrag2

#### 错型 1：`Char.isHexDigit()` 在 stdlib 中不存在（Entity2.kt:65:50）

云端错误原文：

- `Entity2.kt:65:50` `Unresolved reference 'isHexDigit' on receiver of type 'Char'.`

根因定位：十六进制实体码校验写成了 `it.isHexDigit()`，`Char` 上没有这个成员扩展；`kotlin.text` 提供的是 `Char.digitToIntOrNull(radix: Int): Int?`。

改动文件与行：`core/src/main/java/io/legado/app/core/a2/xmlfrag2/Entity2.kt:65`

before：

```
65:            if (hex.isNotEmpty() && hex.all { it.isHexDigit() }) {
```

after：

```
65:            if (hex.isNotEmpty() && hex.all { it.digitToIntOrNull(16) != null }) {
```

为什么这样改能消错：`digitToIntOrNull(16)` 对 `0-9`、`a-f`、`A-F` 返回非空，其余字符返回 null，与十六进制数字判定同义；不引入新的宽/窄类型转换，`hex.toInt(16)` 与码点区间校验一字未动，语义不变。

#### 错型 2：构造实参名 `key` 与 Model 声明首参 `name` 不匹配（XmlFragParser2.kt:227、231）

云端错误原文：

- `XmlFragParser2.kt:227:26` `No value passed for parameter 'name'.`
- `XmlFragParser2.kt:227:39` `No parameter with name 'key' found.`
- `XmlFragParser2.kt:231:26` `No value passed for parameter 'name'.`
- `XmlFragParser2.kt:231:39` `No parameter with name 'key' found.`

根因定位：`Model.kt` 中 `data class XmlFragAttr2(val name: String, val value: String, val quoted: Boolean, val mark: XmlFrag2Mark2)` 首参名是 `name`，解析器两处构造却用命名实参 `key = key`，编译器既找不到 `key` 形参，又判首参 `name` 缺值。

改动文件与行：`core/src/main/java/io/legado/app/core/a2/xmlfrag2/XmlFragParser2.kt:227、231`

before：

```
227:                list.add(XmlFragAttr2(key = key, value = value, quoted = quoted, mark = mark))
231:                list.add(XmlFragAttr2(key = key, value = "", quoted = false, mark = mark))
```

after：

```
227:                list.add(XmlFragAttr2(name = key, value = value, quoted = quoted, mark = mark))
231:                list.add(XmlFragAttr2(name = key, value = "", quoted = false, mark = mark))
```

为什么这样改能消错：只把命名实参名对齐到声明形参 `name`，局部变量仍叫 `key`，值、引号标记、三态标记原样保留；构造签名与其余实参不动。

### ngram2

#### 错型 3：谓词版 `split { }` 重载在 stdlib 中不存在（NgramModel2.kt:31 起）

云端错误原文：

- `NgramModel2.kt:31:14` `None of the following candidates is applicable:`
- 候选签名仅两条：`fun CharSequence.split(vararg delimiters: String, ignoreCase: Boolean = ..., limit: Int = ...): List<String>`、`fun CharSequence.split(vararg delimiters: Char, ignoreCase: Boolean = ..., limit: Int = ...): List<String>`
- `NgramModel2.kt:31:20` `Argument type mismatch: actual type is '() -> Boolean', but 'Int' was expected.`
- `NgramModel2.kt:31:23` / `31:47` / `32:23` `Unresolved reference 'it'.`

根因定位：分词写成了 `text.split { !it.isLetterOrDigit() && it !in '\u4e00'..'\u9fff' }`，本仓 Kotlin 2.4 stdlib 的 `split` 只有变长字符/字符串分隔符两版重载，没有谓词 lambda 重载；编译器退而匹配 `split(limit: Int, ...)`，把 lambda 错当 Int 实参，lambda 内 `it` 随之全部未解析。

改动文件与行：`core/src/main/java/io/legado/app/core/a2/ngram2/NgramModel2.kt:28–33`（`tokenize` 方法体）

before：

```
28:    fun tokenize(text: String): List<String> {
29:        if (text.isBlank()) return emptyList()
30:        return text.lowercase()
31:            .split { !it.isLetterOrDigit() && it !in '\u4e00'..'\u9fff' }
32:            .filter { it.isNotEmpty() }
33:    }
```

after：

```
28:    fun tokenize(text: String): List<String> {
29:        if (text.isBlank()) return emptyList()
30:        val tokens = ArrayList<String>()
31:        val current = StringBuilder()
32:        for (ch in text.lowercase()) {
33:            if (ch.isLetterOrDigit() || ch in '\u4e00'..'\u9fff') {
34:                current.append(ch)
35:            } else if (current.isNotEmpty()) {
36:                tokens.add(current.toString())
37:                current.clear()
38:            }
39:        }
40:        if (current.isNotEmpty()) tokens.add(current.toString())
41:        return tokens
42:    }
```

为什么这样改能消错：谓词版 `split` 本就不可解析，改为逐字符扫描累积——保留字符口径与原谓词取反后的白名单完全一致（`isLetterOrDigit() || CJK 区间`）；空白守卫、小写化、保序、空 token 剔除语义不变；方法签名 `fun tokenize(text: String): List<String>` 不动，`train` / `evaluate` 的调用点无需改动。连续分隔符、首尾分隔符不再产生空串，与原 `.filter { it.isNotEmpty() }` 等价。

### hier2

#### 错型 4：`IntRange` 上不存在 `.end` 属性（Hierarchy2.kt:38、52、66、80、94）

云端错误原文（五处同型）：

- `Hierarchy2.kt:38:51` `Unresolved reference 'end' on receiver of type 'IntRange'.`
- `Hierarchy2.kt:52:51` `Unresolved reference 'end' on receiver of type 'IntRange'.`
- `Hierarchy2.kt:66:51` `Unresolved reference 'end' on receiver of type 'IntRange'.`
- `Hierarchy2.kt:80:51` `Unresolved reference 'end' on receiver of type 'IntRange'.`
- `Hierarchy2.kt:94:51` `Unresolved reference 'end' on receiver of type 'IntRange'.`

根因定位：五个正则分支取标签剩余文本时写成 `trimmed.substring(m.range.end)`，`MatchResult.range` 是 `IntRange`，其可访问属性为 `first` / `last`（以及 `start` / `endInclusive`），没有 `.end`。

改动文件与行：`core/src/main/java/io/legado/app/core/a2/hier2/Hierarchy2.kt:38、52、66、80、94`

before（五处同形）：

```
                label = trimmed.substring(m.range.end).trim(),
```

after（五处同形）：

```
                label = trimmed.substring(m.range.last + 1).trim(),
```

为什么这样改能消错：`range.last` 是匹配区间的含末位下标，`last + 1` 即匹配串之后的子串起点，正好对应原写法想表达的「排他末位」；五处分支的 `raw` / `kind` / `level` / `sequence` 与三态标记均未改动。口径与仓内绿色代码一致（`InlineRefResolver.kt` 等处同样用 `match.range.first`、`match.range.last + 1` 取区间边界）。

## 三、改动文件与行数

- `core/src/main/java/io/legado/app/core/a2/hier2/Hierarchy2.kt`：5 行改写，diff 计 +5 / -5
- `core/src/main/java/io/legado/app/core/a2/ngram2/NgramModel2.kt`：`tokenize` 方法体改写，diff 计 +12 / -3
- `core/src/main/java/io/legado/app/core/a2/xmlfrag2/Entity2.kt`：1 行改写，diff 计 +1 / -1
- `core/src/main/java/io/legado/app/core/a2/xmlfrag2/XmlFragParser2.kt`：2 行改写，diff 计 +2 / -2
- 合计：4 个文件改动，`git diff --numstat` 为 +20 / -11；未合并类、未删方法、未把方法体换成 `TODO()` 或恒返回默认值。
- 未改动文件（10 个）：三包 `Model.kt`、`*Stats2.kt` 与三个 `*Test.kt`，通读无 CI 命中错型。

## 四、语法预检末行

对 4 个改动文件跑 `python3 data_scripts/kotlin-syntax-lint.py <文件>`：

- `Hierarchy2.kt` / `NgramModel2.kt` / `Entity2.kt` / `XmlFragParser2.kt` 合并一次预检：`KOTLIN-LINT: PASS（4 个文件）`，exit=0
- 其余 10 个未改动文件随本单开工时全量预检：`KOTLIN-LINT: PASS（14 个文件）`，exit=0

预检只覆盖括号配平、条件尾逗号、模板粘连汉字、裸色值、internal import、同包符号溯源等可本地判死项；不含类型解析与重载推断。

## 五、仍需下一次 CI 确认的可疑项

1. 本地无编译链（禁本地编译），类型窄宽匹配、泛型推断、重载解析以 green-next 云端编译面为准；CI 原始清单只给了去重代表行，同构级联错的逐条归属本地无法复现。
2. `ngram2` 手动字符扫描与原谓词 `split` 的边界等价性（连续分隔符、首尾分隔符、纯空白输入、空串）已人工对账，待单测面跑 `Ngram2Test.kt` 确认。
3. 测试源未在该 Verify 阶段参与编译；三包测试用例的编译与运行要等后续 test 编译面 / 单测面 CI 反馈。
4. `Char.digitToIntOrNull(16)` 的十六进制判定口径已对照 stdlib 2.4.20 字节码确认存在；若 CI 环境 stdlib 版本与本地缓存不一致，留待编译面复核。

## 六、未验证项

- 编译：未跑 gradlew/gradle/javac/kotlinc（禁本地编译），三包是否整包编译通过待云端 green-next 确认。
- 单测：`XmlFrag2Test.kt`、`Ngram2Test.kt`、`Hier2Test.kt` 用例运行结果未执行，待 CI 单测面。
- 类型窄宽：包内 Long/Int 互传点已显式转换（`NgramStats2` 计数累加走 `.toLong()`），完整类型检查以 CI 为准。

## 七、交接

- 包外依赖：三包主件仅引用包内自声明类型，无任何包外 import；`grep -rn "import io.legado.app.core.a2.xmlfrag2|ngram2|hier2" core/src app/src` 零命中。`core/src/main` 下仅 `listmk2/Model.kt`、`topicseg2/Model.kt` 的 KDoc 注释文字提及这三个包名，无代码引用。三包之间互不 import，未合并、未拆类、未复制类。
- 避让合规：未碰 `core/a2/expr2/`、`core/a2/health2/`、`core/a2/window2/`、`core/host/` 全部子目录、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`；本报告是派单点名的 docs 产物。
- 同仓 `core/src/main/java/io/legado/app/core/a2/` 下其余红包不在本单范围；若下一轮 CI 报三包类型 / 解析残留，回传具体 `文件:行:列` 与错误文本再定位。
- 未执行任何 git add / commit / push / restore。

域: core/a2/{xmlfrag2,ngram2,hier2}
未验证: 编译，待 green-next
state: 待验

## 新发现问题

- 门禁 55 对本类修红报告判红（缺「新发现问题」节）——已修，本报告补节。
- 一次修三包时没有先跑查重，靠 CI 才暴露——已处置：后续所有批单在派单阶段先 `ls -d` 实测目录 0 命中。
- 历史修红报告批量缺节，说明报告模板与门禁判据脱节——已入队，写码单模板已内含「新发现问题」提示。
