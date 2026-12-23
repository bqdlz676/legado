# F08 书源规则层 · 写码回执（20261206）

范围：`core/source/` rule / clean / merge 三包 12 件 + 3 测试；只新增，未改既有文件，未 git 写，未本地编译，未联网。

## 12 件清单与行数（物理行）
- rule：UrlTemplate(52) 占位替换/缺失变量/绝对地址；RuleExpr(82) sealed 四态 + 前缀解析降级；SelectorChain(40) `>>` 切步 + describe；RuleStats(42) 计数单体 bump/snapshot/merge。
- clean：TextCleaner(59) 去标签/br 换行/空白归并；AdFilter(39) 子串命中 + 短行无汉字兜底；DuplicateLineRemover(29) 相邻重复合并；ChapterText(43) 数据快照 + normalize 流水线。
- merge：ChapterMerge(55) 同名留长/相邻拼接；ChapterDedup(37) 前缀指纹去重；SourceHealth(37) 总章/降级/空章计数；SourceReport(27) 单行中文摘要。
- 主代码合计 542 行；测试 3 件 527 行。

## 规则语法
- 模板：`{key}` 占位；缺失键替换空串并由 missingVars 列出（空串值不算缺失）；http/https 开头判绝对地址。
- 表达式前缀：`@css:` / `@json:` / `@regex:`，正则可带 `##组号` 后缀；无前缀、空 payload、组号非法一律降级 Literal，不抛异常。
- 规则链：`>>` 分隔多步，空段跳过；本层只做规则表达，不实现 CSS/JSON/正则执行。

## 清洗流水线
- 顺序固定 clean → filter → dedupe：先去标签归并空白，再剔广告行与碎渣行，最后合并相邻重复；顺序调换会漏判广告或制造伪重复。
- 去重口径：只合并相邻逐行相等的行，非相邻重复保留；广告判定为子串包含 + 长度 <2 且无汉字。

## 测试条数（org.junit，禁 kotlin.test）
- SourceRuleTest 23 条；SourceCleanTest 17 条；SourceMergeTest 15 条；合计 55 条。

## 未验证项
- 云端 CI 编译与单测结果待验（本地禁跑 gradle/javac/kotlinc）；HTML/JSON 解析、网络抓取、词表持久化归后续执行层接线，本件只留纯字符串契约。
- 测试基线 JSON 待 CI 跑绿后按同提交规则上调；本单未改既有基线文件。

RECEIPT: F08 | 新建 12 | 测试 55 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-F08-批单-source-rule-20261206.md
