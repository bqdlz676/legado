# core / core/theme 类清单（机检）

类 8 个，跨文件 4 个，其中简单类名在他处另有同名 0 个。

- `ContrastAuditContract` interface，`core/theme/ContrastAudit.kt:26`，文件 465 行 —— 配色对比度与可读性审计契约（功能侧冻结项，纯 JVM 只出比值  等级  建议，不做绘制）。 本件只「审计与给建议」：给定底色与一组角色配色
- `ContrastAuditor` object，`core/theme/ContrastAudit.kt:453`，文件 465 行 —— 对比度审计纯函数门面（归功能侧）：规则全部收口在 [ContrastAuditContract.Contract]， 本对象只做转发，供壳层
- `InkPaletteContract` interface，`core/theme/InkPaletteContract.kt:32`，文件 543 行 —— 墨色主题系统与配色派生契约（功能侧冻结项，规则收口在 core，纯 JVM 只出颜色数值与层级，不做绘制）。 本契约只做「配色派生表求解」：
- `InkPaletteResolver` object，`core/theme/InkPaletteContract.kt:532`，文件 543 行 —— 墨色配色派生纯函数门面（归功能侧）：规则全部收口在 [InkPaletteContract.Contract]， 本对象只做转发，供壳层按同
- `ThemeTierScheduleContract` interface，`core/theme/ThemeTierSchedule.kt:22`，文件 313 行 —— 主题档位调度契约（功能侧冻结项，纯 JVM 策略层，只「定档位 + 定烛光  暗角开关」，不做绘制）。 本件只做「档位调度」：由四套主题档位
- `ThemeTierScheduler` object，`core/theme/ThemeTierSchedule.kt:298`，文件 313 行 —— 主题档位调度纯函数门面（归功能侧）：规则全部收口在 [ThemeTierScheduleContract.Contract]， 本对象只做转
- `ThemeTokenDeriveContract` interface，`core/theme/ThemeTokenDerive.kt:26`，文件 468 行 —— 主题令牌单源派生与对比度自修正契约（功能侧冻结项，纯 JVM 只出 ARGB 数值与对比度，不做绘制）。 〔分工·冻结〕本件只做「一枚种子色
- `ThemeTokenDeriver` object，`core/theme/ThemeTokenDerive.kt:455`，文件 468 行 —— 主题令牌派生纯函数门面：规则收口在 [ThemeTokenDeriveContract.Contract]，本对象只转发；返回类型用全限定名
