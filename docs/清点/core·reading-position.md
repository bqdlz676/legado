# core / reading/position 类清单（机检）

类 5 个，跨文件 5 个，其中简单类名在他处另有同名 0 个。

- `PositionBounds` class，`core/reading/position/PositionBounds.kt:14`，文件 105 行 —— 正文拓扑边界：每章段数 [chapters] + 段长查询注入器 [paragraphLengthOf]；位置钳制与 推进  回退的合法性判
- `PositionKey` object，`core/reading/position/PositionKey.kt:9`，文件 43 行 —— 位置稳定序列化：一行 `book|ch|pg|off`，供持久化  跨进程传输；解析容错但不猜脏值。 〔容错口径〕段缺失补 0（老存档只存了
- `PositionMath` object，`core/reading/position/PositionMath.kt:10`，文件 109 行 —— 位置推进  回退纯算法：跨段、跨章自动进位；到书首  书末给封闭标志而不是抛异常。 〔口径〕偏移半开 `[0, 段长]`：段末边界 = 段长
- `PositionRestore` object，`core/reading/position/PositionRestore.kt:14`，文件 105 行 —— 换排版后位置恢复：旧排版段长与新排版段长两套拓扑之间，按「全局字符位」把旧锚换算到新拓扑。 〔为什么按全局字符位换算〕字号  行距  分页变
- `ReadPosition` data class，`core/reading/position/ReadPosition.kt:18`，文件 32 行 —— 阅读位置四元组：书 → 章 → 段 → 段内字符偏移；不可变纯数据，比较  推进  钳制只读本类字段。 〔字段口径〕 - [bookId] 
