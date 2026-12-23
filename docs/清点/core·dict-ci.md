# core / dict/ci 类清单（机检）

类 8 个，跨文件 6 个，其中简单类名在他处另有同名 0 个。

- `CiEntry` data class，`core/dict/ci/CiEntry.kt:13`，文件 20 行 —— 词条（词  成语）只读快照。 可空口径（缺什么标什么，禁止用邻字段凑数）： - [pinyin] 词级拼音；缺词级读音为 null，本层不逐
- `CiFormat` object，`core/dict/ci/CiFormat.kt:31`，文件 105 行 —— LDIC 二进制格式常量与头校验。 格式来源（以构建脚本为准，禁止凭猜改解析器）： - 写入：`data_scriptsbuild_dict
- `PrefixHits` data class，`core/dict/ci/CiLookup.kt:9`，文件 57 行 —— 前缀查询结果：[words] 命中词快照；[degraded] 为 true 表示本次未走前缀表、 退化为全表有序扫描（前缀表缺失，或表在场
- `CiLookup` class，`core/dict/ci/CiLookup.kt:17`，文件 57 行 —— 词条查询门面：在 [CiStore] 之上暴露精确查与前缀查的只读入口。 契约：未收录词一律返 null  空表，不编造；查询返回快照副本，
- `CiPinyinIndex` class，`core/dict/ci/CiPinyinIndex.kt:10`，文件 46 行 —— 词级拼音反查索引：按读音找词条。 多音字同词多拼：词条拼音单元格可能并列多个读音（逗号  顿号  分号  空格分隔）， 列首位即主音。反查时
- `CiStats` data class，`core/dict/ci/CiStats.kt:9`，文件 34 行 —— 词库对账统计：词条数、有拼音数、有释义数、前缀表首字桶数。 口径：有拼音 = 词级拼音非空；有释义 = 释义非空（空串与空白不计）； 前缀表
- `CiStatsOps` object，`core/dict/ci/CiStats.kt:16`，文件 34 行
- `CiStore` class，`core/dict/ci/CiStore.kt:22`，文件 216 行 —— 词条查询内核的存储层：注入 `(relPath) -> ByteArray?` 供数，core 不碰文件系统、不绑平台类型。 装载三件源表：
