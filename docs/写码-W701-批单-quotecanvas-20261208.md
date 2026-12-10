# W701 引文画布排版 批单（2026-12-08）

## 一、范围与产物
- 全新子包 `core/.../quotecanvas/`，3 子包 × 4 生产件 = 12 个 Kotlin 文件；不改任何既有文件。
- canvas：QuoteCanvas / CanvasStyle / CanvasPlanner / CanvasFitter。
- type：TypeSpec / TypeFit / TypeClamp / TypeFallback。
- palette：Palette / PaletteDerive / ContrastGuard / PalettePreset。
- 测试 3 件：CanvasPlannerTest、TypeFitTest、ContrastGuardTest；断言调用 24 / 25 / 29，均 ≥11。

## 二、硬约束自检
- 纯 JVM Kotlin；未 import android/androidx/java.io/java.time/kotlinx.coroutines。
- 无日志、无随机数、无系统时钟；本模块无时间语义，故无 nowMs 入参需求。
- 颜色全部 Int ARGB 纯数值计算（位运算 + WCAG 亮度公式），不碰系统颜色 API。
- 测试仅 org.junit.Test + org.junit.Assert.*；未跑 gradlew/gradle/javac/kotlinc；未执行任何 git 命令。
- 每条规则/函数均带一行注释说明为什么与适用条件。

## 三、接口与边界
- CanvasStyle.toAspect：SQUARE 1.0 / PORTRAIT 0.8 / TALL 0.5625。
- CanvasPlanner.plan：字数分三档抬高度，padding=宽度×6% 四舍五入；空字数按最低档兜底。
- TypeFit.fit：二分搜索字号使行数 3..8；不收敛时夹紧区间兜底；行高恒=字号×1.5。
- TypeClamp.apply：只夹字号与行高，不动 charsPerLine；TypeFallback.default：恒返回有效规格。
- PaletteDerive.derive：seed 位移异或混合色相，同 seed 同结果；深底浅字/浅底深字两档。
- ContrastGuard.ensure：未达标沿明度轴向黑/白回调，端点收敛退出；四预设 PAPER/INK/GOLD/NIGHT。

## 四、验收对照
- 三档比例、字数增多走高档、padding 取整、grow 不减：CanvasPlannerTest 覆盖。
- 字号落夹紧区间、行数 3..8、行高×1.5、兜底有效：TypeFitTest 覆盖。
- 同 seed 同结果、对比度达标、端点收敛、四预设值：ContrastGuardTest 覆盖。

## DUP
- 无重复改造：quotecanvas 为新建包，未复用或改动 Legado 既有排版层文件；无旧格式兼容层。

## RECEIPT
- RECEIPT：12 生产件 + 3 测试件全部落盘，路径见回报清单；本地未编译（禁本地编译）。
## CI
- CI：待云端 CI 编译与单测回归；本单不提供 CI 结果，红则回仓修红。
## OUT
- OUT：产物仅上述 Kotlin 文件与本批单；无 APK、无资源文件、无系统侧改动。
