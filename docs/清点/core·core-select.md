# core / core/select 类清单（机检）

类 3 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `WordBoundaryPicker` object，`core/select/WordBoundaryPicker.kt:22`，文件 352 行 —— 〔为什么需要本文件〕阅读页长按选词的词界判定内核：给定一段正文与长按落点下标， 算出应选中的词区间；再支持向左  向右逐词扩选与整句扩选。本
- `ExpandDirection` enum class，`core/select/WordBoundaryPicker.kt:297`，文件 352 行 —— 扩选方向：逐词向左  逐词向右  整句。枚举收口方向集合，新增方向只改本表与映射表。
- `WordPickResult` sealed class，`core/select/WordBoundaryPicker.kt:304`，文件 352 行 —— 选词  扩选封闭结果：可选中、无正文、越界钳位、无可选词、方向非法 五态互斥，禁 `null`。 视觉样式不在本件：高亮墨色、选区手柄、气泡
