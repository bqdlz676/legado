# 写码 W703 批单：fontfallback 字体回退链（2026-12-08）

## 一、范围
- 纯 JVM Kotlin 纯数值模型：回退链排序/裁剪/兜底、字形覆盖探测/评分/路由、宽度估算/护栏/报告。
- 全部新建，不改任何既有文件；不读磁盘、不加载真实字体、不接系统时钟/日志/随机/协程。

## 二、生产件（12）
- chain：FontCandidate / FontChainBuilder / FontChainTrim / FontChainFallback
- coverage：GlyphSet / CoverageProbe / CoverageScore / CoverageRouter
- measure：GlyphWidth / WidthEstimator / WidthGuard / MeasureReport

## 三、测试（3）
- FontChainBuilderTest：字重差排序、同差 priority、name 兜底全序、limit 不裁、空链兜底
- CoverageProbeTest：缺字形去重升序、代理对合并、空文本 1f、零覆盖排末尾保留
- WidthEstimatorTest：未知码点默认比例、不丢字符、fallback 计数、clamp 零宽原样返回

## 四、边界约定
- max<=0 / maxWidth<=0 视为不限制；空链回 system-default；空文本覆盖率 1f；未知码点回落默认 0.5f。
- 时间一律 nowMs:Long 入参（本批无时间相关逻辑）；测试仅用 org.junit.Test 与 org.junit.Assert.*。

## DUP
- 与既有 core 包无同名类；新增类全部置于 fontfallback 子包隔离，不产生重复定义。

## RECEIPT
- RECEIPT：落盘后由验收层逐字对照本批单与源文件，三道断言齐备方可通过。
## CI
- CI：禁本地编译，编译只走云端 CI；本批不含 gradlew/gradle/javac/kotlinc/git 调用。
## OUT
- OUT：无磁盘产物读取；输出仅为上述 12 个 Kotlin 源文件、3 个测试与本批单。
