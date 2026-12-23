# 写码 W676 · 批单三包：token / derive / mode（主题映射纯计算件）

- 单号 W676（core 纯计算 Kotlin JVM）；落地 2026-12-07；仓库根 `/home/user/Doubao/chats/38454122521460994/legado`
- 缺口出处：`docs/清点-功能面总账-20261207复算.md`（设置面 48/2748、无障碍面 4/576）
- 范围：仅新建 `core/.../core/thememaplite/{token,derive,mode}/` 及对应 test；只新增不改既有；未碰 app/ui2/skin/model、assets、data_scripts、dist、scratch、sources_chunks

## §1 件头结论

- 3 子包 × 4 件 = 12 生产件 + 3 测试件，共 15 个 `.kt`。
- 断言（剔除 import 行、按实际调用点计）：token 43、derive 33、mode 35，三包均 ≥11。
- 纯 JVM：禁 android/androidx/java.io/java.time/kotlinx.coroutines/日志/随机/系统钟；时间一律 `nowMs: Long` 入参；色值一律 Int 0xAARRGGBB 纯计算。
- 测试只用 `org.junit.Test` + `org.junit.Assert.*`；纯函数 + 不可变回执，无可变全局、无 IO、无线程；判废 0。

## §2 DUP 隔离（同概念件按 FQN 隔离，不撞名不互引）

- 令牌：`thememaplite.token.SemanticToken` ≠ `core.skindeepen.ramp.RampToken`；`TokenArgbTable`/`TokenFallback` ≠ `core.skin.palette.PaletteSlot`/`PaletteFallback`（既有 Long 七槽常量表，本件 Int ARGB + 父链回退）。
- 派生：`thememaplite.derive.RampBuilder` ≠ `core.skindeepen.ramp.RampDeriver`/`RampSpec`；`ContrastPull` ≠ `core.skin.color.ColorContrast`、`core.skindeepen.audit.ContrastGuard`；HSL/线性化本包自带，不互引。
- 模式：`thememaplite.mode.ThemeMode` ≠ `core.theme.ThemeTierScheduleContract.ThemeTier`、`core.theme.ThemeTokenDeriveContract.TokenMode`；`ModeResolver` ≠ `core.theme.ThemeTierScheduler`。
- `app/ui2/skin/model`（SkinPalette/SkinMaterial/SkinMotion）只做概念对照，源码零读取零改动；main 内 `io.legado` 包间 import 命中 0。

## §3 三包契约

- token：`SemanticToken` 九角色枚举（BACKGROUND/SURFACE/SURFACE_HIGHER/TEXT_PRIMARY/TEXT_SECONDARY/STROKE/ACCENT/LINK/WARN），`parent` 挂父级，`fallbackChain()` 就近在前，`fromKey` 别名解析未知返 null；`TokenArgbTable` 只读 Int ARGB 表（高位掩码）；`ResolvedToken(token,argb,source,hops,fellBack,fromDefault)`；`TokenFallback` 沿父链取首个有值祖先；`TokenResolver` 链空落字面默认，`TokenTrace` 汇总直命中/回退/默认计数。
- derive：`StepDirection.{LIGHTEN,DARKEN}` + `LightStep(level,direction,lightness,argb)`；`RampBuilder.ramp` 沿 HSL 明度轴单向成表，阶数 ≤0 / 步长非正非有限落空表，明度钳 [0,1]，alpha 保留；`ContrastPull` WCAG 自实现线性化，对比 [1,21]，含等号达标，不足沿明度轴远离底色拉修，`PullResult(argb,corrected,exhausted,stepsUsed,contrast)`；`DeriveResolver.derive` sealed `Derived(steps,corrected)`/`Invalid(reason)`，阈值越界 [1,21]、步进上限 ≤0 收口。
- mode：`ThemeMode.{DAY,NIGHT,EYE_CARE}`，`DEFAULT=DAY`，`fromKey` 别名；`ModeOverrideTable` 模式→令牌键→Int ARGB 只读表；`ModeParse.{Ok,Missing,Rejected}` 三态（null/空白缺失回落，非空未知拒绝留痕）；`ModeResolver.resolve(modeKey,table,nowMs)` sealed `Resolved/FallbackDefault/Rejected`，时刻戳透传不取系统钟。

## §4 测试与自检

- token 测试：九枚枚举、父子链次序、别名/空白/未知解析、直命中零跳、一级/两级父级回退、链空落默认、高位掩码、留痕计数、批量次序、空表全默认。
- derive 测试：成表阶数、抬浅/压深单调、明度钳顶、非法阶数/步长空表、alpha 保留、确定性、黑白高对比、同色 1:1、不足拉深、达标不改写、用尽留痕、门面派生/阈值越界/非正阶数步长降级。
- mode 测试：日/夜/护眼别名、null/空白缺失、非法键拒绝留痕、覆盖与时刻戳透传、缺键 null、模式隔离、空覆盖表、高位掩码。
- 自检：禁项 import 扫描 CLEAN（仅 `kotlin.math.*`）；测试 import 仅 `org.junit.*`；15 件花括号/括号平衡；未跑 git 写操作、未本地编译、未全仓根 grep。

---

RECEIPT: W676 | 新建 15（main 12 / test 3）| 断言 token 43 · derive 33 · mode 35 | 判废 0 | 对照组 13
CI: 待云端 CI 验编译 + 单测（禁本地编译，未实跑）
OUT: 15 文件路径见回执；未 git 提交；遗留待验：CI 编译与 JVM 单测实跑结果
