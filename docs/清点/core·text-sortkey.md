# core / text/sortkey 类清单（机检）

类 7 个，跨文件 5 个，其中简单类名在他处另有同名 1 个。

- `KeyComparator` class，`core/text/sortkey/KeyComparator.kt:12`，文件 24 行 —— 条目字符串比较器：先算 [SortKeys.key] 再按键字典序比；`null` 条目一律排最后。 〔空值口径〕`null` 不参与键比较
- `SortExplainResult` data class，`core/text/sortkey/SortExplain.kt:11`，文件 55 行 —— 单条目排序解释：模式、键、是否降级、一句话说明。 @param mode 使用的排序模式 @param key 算出的排序键原文（可回源核对
- `SortExplain` class，`core/text/sortkey/SortExplain.kt:24`，文件 55 行 —— 排序解释器：给一条目说明「用了哪种模式、键是什么、降级了没有」。 〔口径〕键与降级标记都由 [SortKeys] 同一套构造口径得出，解释层
- `SortGroup` data class，`core/text/sortkey/SortGroups.kt:9`，文件 92 行 —— 排序后的分组结果：有序组名 + 组内已排好的条目。 @param name 桶名（音序  Unicode 为 A–Z 字母；笔画为「n画」；
- `SortGroups` class，`core/text/sortkey/SortGroups.kt:22`，文件 92 行 —— 首字分组器：按首字键分桶，返回桶名有序、桶内条目已排的分组列表。 〔桶序口径〕音序  Unicode 按 A–Z 字母升序；笔画  部首按桶
- `SortKeys` class，`core/text/sortkey/SortKeys.kt:22`，文件 112 行 —— 排序键内核：拼音  笔画  部首全部由调用方注入，本件不读字典资产、不内置字表。 〔注入口径〕三个回调入参都是单字串（一次一个字，兼容代理对
- `SortMode` enum class，`core/text/sortkey/SortMode.kt:14`，文件 34 行 ⚠同名2处 —— 汉字排序模式：音序  笔画  部首  Unicode 码位。 〔缺键降级序〕某字在当前模式查不到键（缺拼音  缺笔画  缺部首）时，统一退到
