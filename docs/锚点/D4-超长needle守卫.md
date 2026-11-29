# D4 超长 needle 高亮守卫（U8-5）

> 前置设计费卡（2026-11-29 收口补建）：写码报告 `docs/修复-D4-超长needle守卫.md` 交付时未落卡，按 ⑲/㊽ 补齐；卡内引文逐字取自锚点与实现。

## 逐字依据

- `docs/锚点/U8-搜索浮层.md:38`：「超长 needle：高亮守卫先截断再渲染，不越界、不拖垮列表。」
- `docs/问题清单.md:133`：「D4 | 搜索：超长 needle 高亮守卫未落地 | U8-5 | 🔴」。

## 参数表

- 常量：`app/src/main/java/io/legado/app/ui/main/search/SearchHighlight.kt:26` `const val MAX_HIGHLIGHT_NEEDLE_LENGTH: Int = 64`。
- 截断点：`SearchHighlight.kt:45` `val needle = trimmed.take(MAX_HIGHLIGHT_NEEDLE_LENGTH)`，截断前缀参与 lowercase/匹配。

## 可测判据

1. 10k 字符 needle 不抛异常、不整段退避，前缀命中仍上色（截断到 64 后匹配）。
2. 截断后为空（或仍长于正文 / 无命中）回退单个普通 segment，不留空段。
3. 空串、正文更短与超长三条边界均不崩溃、不越界。
