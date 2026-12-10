# 修红报告 P：core 三处 `charCount` 未解析编译错（2026-12-08）

## 一、CI 原文

- run：48039601283，纯 JVM job：147388569697
- 三条同型错（Unresolved reference 'charCount' on receiver of type 'String'）：

1. `core/src/main/java/io/legado/app/core/fontfallback/coverage/CoverageProbe.kt:19:23` — Unresolved reference 'charCount' on receiver of type 'String'
2. `core/src/main/java/io/legado/app/core/fontfallback/coverage/CoverageScore.kt:17:23` — 同上
3. `core/src/main/java/io/legado/app/core/fontfallback/measure/WidthEstimator.kt:34:23` — 同上

## 二、查证过程（精确目录，未做整仓扫描）

### 2.1 三处上下文与调用形态

逐文件读改前原文（各含前后 15 行内上下文），三处调用形态完全一致：

- 循环结构：`while (i < text.length)`，先 `val cp = text.codePointAt(i)` 取当前码点，再用返回值推进下标 `i`。
- 调用写法：`i += text.charCount(cp)`。
- 形参 `cp: Int` 是当前码点（Int），不是整串；返回值语义 = “该码点占多少个 UTF-16 char”（BMP 为 1，补充平面代理对为 2），用于下标步进。
- 这三处都不是“统计整串字符数”的场景。

### 2.2 精确目录 grep 结果

查询目录与模式：

- 目录 `core/src/main/java/io/legado/app/core/fontfallback/`：模式 `charCount|codePointCount|charCountFor|countChars`。
- 目录 `core/src/main/java/io/legado/app/utils/`：模式 `fun (String|CharSequence).charCount|charCount =(|codePointCount`。
- 目录 `core/src/main/java/io/legado/app/core/`：模式 `charCount|codePointCount`。

结论：

- `app/utils/` 目录在 core 包下不存在（`core/src/main/java/io/legado/app/` 下仅有 `core/`）。
- core 内不存在任何 `fun String.charCount` 或 `fun CharSequence.charCount` 扩展声明（正则 `fun\s+(String|CharSequence)\.charCount` 零命中）。
- 全 core 与“按码点步进下标”等价的既有惯例是 JDK 静态方法 `Character.charCount(cp)`，同型调用已存在于：
  - `core/textmetrics/fit/PageTrimmer.kt:33` — `i += Character.charCount(cp)`
  - `core/text/layout/seal/SealLayout.kt:114` — `i += Character.charCount(codePoint)`
  - `core/text/layout/glyph/FallbackChain.kt:69、71、134` — `Character.charCount(...)`
  - `core/text/layout/glyph/CharScan.kt:80` — `index += Character.charCount(codePoint)`
  - `core/text/layout/colophon/SignatureBlock.kt:199` — `i += Character.charCount(codePoint)`
- 另有一处私有本地助手 `core/kinsoku/apply/HangingPunct.kt:29`：`private fun charCount(cp: Int): Int = if (cp >= 0x10000) 2 else 1`，私有、不可被这三处复用，语义与 `Character.charCount` 等价。

### 2.3 口径判定（先反证，再定论）

候选口径逐一排除：

- `text.length`：整串长度，不是“当前码点占几个 char”；用它推进下标会在补充平面字符处一次跳过头，排除。
- `codePointCount(0, text.length)`：整串码点总数，返回标量计数，与“按码点步进”的逐点语义不符；且调用形参是 `cp`，无参的码点计数扩展签名对不上，排除。
- 任务书兜底建议的 `internal fun String.charCount(): Int = codePointCount(0, length)`：无参形态，无法匹配 `text.charCount(cp)` 的实参签名；其语义是整串码点数，也不是步进宽度，排除。
- `Character.charCount(cp)`：JDK 标准语义，`cp >= 0x10000` 返回 2，否则返回 1；与三处步进意图、注释原意（“区分 BMP 与补充平面”）以及 core 既有惯例完全一致，选定。

## 三、选定口径与理由

- 口径：三处统一改用 `Character.charCount(cp)`，即“当前码点的 UTF-16 单元宽度”。
- 理由：
  1. 语义精确匹配：代理对整体跨过，不拆成半个代理，与原注释“代理对整体合并为一个补充平面码点，禁止按 char 拆出半个代理”一致。
  2. 与 core 内 5 处以上同型步进循环惯例一致，不引入新的私有包装层。
  3. `Character` 属 `java.lang`，Kotlin 隐式导入，无需补 import；不新增扩展函数文件，不产生重复声明。
  4. 三处口径完全一致，不存在一处 `length` 一处码点的分叉。

## 四、改动前后原文对照（含行号）

### 4.1 CoverageProbe.kt

路径：`core/src/main/java/io/legado/app/core/fontfallback/coverage/CoverageProbe.kt`

改前：

```kotlin
13	        while (i < text.length) {
14	            // codePointAt 自动把高/低代理合并为补充码点；步进用 charCount 区分 BMP 与补充平面。
15	            val cp = text.codePointAt(i)
16	            if (cp !in font.coverage) {
17	                uncovered.add(cp)
18	            }
19	            i += text.charCount(cp)
20	        }
```

改后：

```kotlin
13	        while (i < text.length) {
14	            // codePointAt 自动把高/低代理合并为补充码点；步进用 Character.charCount 区分 BMP 与补充平面。
15	            val cp = text.codePointAt(i)
16	            if (cp !in font.coverage) {
17	                uncovered.add(cp)
18	            }
19	            i += Character.charCount(cp)
20	        }
```

说明：第 14 行注释同步把 `charCount` 改为 `Character.charCount`，避免注释指向已不存在的引用；公式语义未变。

### 4.2 CoverageScore.kt

路径：`core/src/main/java/io/legado/app/core/fontfallback/coverage/CoverageScore.kt`

改前：

```kotlin
14	        while (i < text.length) {
15	            val cp = text.codePointAt(i)
16	            if (cp in font.coverage) covered++
17	            i += text.charCount(cp)
18	        }
```

改后：

```kotlin
14	        while (i < text.length) {
15	            val cp = text.codePointAt(i)
16	            if (cp in font.coverage) covered++
17	            i += Character.charCount(cp)
18	        }
```

### 4.3 WidthEstimator.kt

路径：`core/src/main/java/io/legado/app/core/fontfallback/measure/WidthEstimator.kt`

改前：

```kotlin
23	        while (i < text.length) {
24	            val cp = text.codePointAt(i)
25	            glyphCount++
26	            val known = glyphs[cp]
27	            if (known != null) {
28	                width += known.emRatio
29	            } else {
30	                // 未知码点不丢弃：按默认比例计入宽度，并在 fallbackCount 中记账。
31	                width += defaultEmRatio
32	                fallbackCount++
33	            }
34	            i += text.charCount(cp)
35	        }
```

改后：

```kotlin
23	        while (i < text.length) {
24	            val cp = text.codePointAt(i)
25	            glyphCount++
26	            val known = glyphs[cp]
27	            if (known != null) {
28	                width += known.emRatio
29	            } else {
30	                // 未知码点不丢弃：按默认比例计入宽度，并在 fallbackCount 中记账。
31	                width += defaultEmRatio
32	                fallbackCount++
33	            }
34	            i += Character.charCount(cp)
35	        }
```

### 4.4 新增扩展函数

无。本次未新增扩展函数文件；未改动包名、文件路径、测试与其它模块。

## 五、grep 复核输出

### 5.1 三处文件残留 `text.charCount` 检查

目录：`core/src/main/java/io/legado/app/core/fontfallback/`，模式：`charCount|Character\.charCount`

```
WidthEstimator.kt:34:            i += Character.charCount(cp)
CoverageScore.kt:17:            i += Character.charCount(cp)
CoverageProbe.kt:14:            // codePointAt 自动把高/低代理合并为补充码点；步进用 Character.charCount 区分 BMP 与补充平面。
CoverageProbe.kt:19:            i += Character.charCount(cp)
```

复核结论：三处调用均已为 `Character.charCount(cp)`，无 `text.charCount(...)` 残留。

### 5.2 扩展声明唯一性检查

目录：`core/src/main/java/io/legado/app/core/`，模式：`fun\s+(String|CharSequence)\.charCount|fun\s+.*\.charCount\s*\(`

```
No matches found
```

复核结论：core 内不存在 `charCount` 扩展声明，也不存在本次需要去重的新增声明。

## 六、边界与二阶影响自查

- 补充平面字符（如 emoji、罕用汉字）：`Character.charCount` 返回 2，下标按代理对整体跨过，不会把半个代理当独立码点计入覆盖率/宽度。
- 组合字符（附加符号序列）：本三处按码点遍历，组合标记作为独立码点参与覆盖判断；这与改前遍历意图一致，未改变计数口径。
- 空文本：`CoverageProbe` 入口 `text.isEmpty()` 直接返回；`CoverageScore` 在 `total == 0` 时回 1f；`WidthEstimator` 循环不进入，均不受步进改动影响。
- 未改公式语义、类名、包名、文件路径；未触碰测试；未执行 git、gradle/gradle/javac/kotlinc 等本地编译命令。
