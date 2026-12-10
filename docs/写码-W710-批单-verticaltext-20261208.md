# 写码 W710 批单 · verticaltext 竖排排版模型（2026-12-08）

## 一、范围
- 纯 JVM Kotlin 几何模型：3 子包 × 4 生产件 = 12 个 Kotlin 文件 + 3 个测试 + 本批单，全部新建。
- 不改任何既有文件；只做数值几何，不碰渲染 API。
- 子包 column：列几何（方案、定宽、边距、兜底）。
- 子包 glyph：字形旋转、前进量、竖排标点、悬挂判定。
- 子包 flow：装列流、列数配额、报告数据类、报告生成。

## 二、目录与产物
- 生产：core/src/main/java/io/legado/app/core/verticaltext/{column,glyph,flow}/
- 测试：core/src/test/java/io/legado/app/core/verticaltext/
- 生产件：ColumnPlan/ColumnSizer/ColumnMargin/ColumnFallback；GlyphRotate/GlyphAdvance/VerticalPunct/PunctGuard；ColumnFlow/FlowQuota/FlowReport/FlowReporter。
- 测试件：ColumnSizerTest、GlyphRotateTest、ColumnFlowTest。

## 三、硬约束
- 禁 android/androidx/java.io/java.time/kotlinx.coroutines/日志/随机/系统时钟；时间一律 nowMs:Long 入参。
- 测试只用 org.junit.Test + org.junit.Assert.*；每子包断言 ≥11 条。
- 每条规则一行注释说明为什么/适用条件；禁 gradlew/gradle/javac/kotlinc；禁任何 git 命令。
- 边界兜底：非法列方案回单列最小可读；空文本不出空列；配额超限并入剩余文本，绝不丢字。

## 四、验收口径
- 列数至少 1；列宽 = 可用宽/列数向下取整；gapRatio 夹 0f..1f；边距不改列数。
- 拉丁/数字/半角标点旋转，CJK 与全角标点不旋转；前进量 CJK 1.0em、旋转 0.5em、空白 0f。
- 标点映射有表则转竖排形，无映射原样；悬挂覆盖 。、，」）。
- 装列超列高换列、末列未满也返回；limitColumns 超限返回剩余；maxColumns<=0 不限；报告三项齐全。

## DUP（去重/依赖）
- 不依赖既有 UI/渲染层；仅 column 包被 flow 包单向引用，无环。
- 与 Legado 原排版引擎无代码复用，仅对齐其分章分页的数值职责。

## RECEIPT
- RECEIPT：12 生产件 + 3 测试 + 本批单全部新建落盘；未改既有文件。
## CI
- CI：禁本地编译，编译只走云端 CI；本单未跑 gradlew/gradle/javac/kotlinc，未执行 git 命令。
## OUT
- OUT：测试断言条数与文件行数见调度回报；未落盘项无。
