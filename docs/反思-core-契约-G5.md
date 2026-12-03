# 反思 · core 契约 G5（20261203 修红单）

## 1. 做了什么

在 `wip/b-fix-g5-1203`（HEAD `53bce03a`，含 G4 已修 74 条）上接 G4 交回的 105 条 `core/src/test` 编译红：32 个测试文件测试侧处置，源码生产件零改动；另核 2 条基线残留确证无需改。主报告 `docs/修红-20261203-G5.md` 含逐条结论表、根因分组与 B 类候选的规格裁定记录。预检 `kotlin-syntax-lint.py` PASS（32 文件），编译绿红待云端 verify.yml。

## 2. 踩的坑 / 教训（给下一棒避开）

- **「基类缺成员」先分清是基类抽象缺失还是测试取错了对象**：本单最多的一类假 B 类，是测试把两个不同字段混成一个——`ProjectedScreenNode.label: String` 与 `labelPlacement: ScreenLabel?` 是两回事，报错 `Unresolved slot on receiver String` 第一眼像源码没暴露槽位，实则测试读错了字段。处置前先 `grep` 源码 DTO 把同名字段 / 相邻字段列全，再决定改哪侧。
- **密封子类各自带同名字段，不代表基类要补抽象**：layer 条目列、lang/dir 事件轨迹、settings 冲突清单都是「子类各自携带、基类不抽象」。规格（写码件）描述的是「结论分支内携带轨迹 / 快照」，没有要求基类外露；这种情形测试侧转型最省，给基类加抽象成员反而扩大公开签名面。
- **导入嵌套层级是高频假红**：`Rejected`、`PARENTHESIS_POINTER`、`RejectReason` 三次都是限定路径指错（对象/嵌套接口/枚举三层）。先定位声明所在层级再改 import，不要按报错字面去源码里补同名符号。
- **`delta` 容差类型要跟采样点标量类型对齐**：采样点 x/y/pressure 是 `Float`、笔宽是 `Double`；测试夹具 `delta` 取 `1e-6`（Double）时，Float 断言必须 `delta.toFloat()`，否则 assertEquals 三个重载全部不可用，报错文案只是「None of following candidates」，不会直接告诉你是容差类型错配。
- **`List.indexOf` 没有起始下标重载**：要从游标续搜，用 `subList(cursor, size).indexOf(x)` 再回加偏移；不要在测试里给 List 塞第二参。
- **`sortedBy` 选择子必须返回 `Comparable`**：返回 `Pair` 会把类型参数 `R` 推死；双键排序用 `sortedWith(compareBy({a}, {b}))`。

## 3. 我可能判断错的地方

- **转型所落子类是按同文件既有用例与源码分支推断的**：lang `asParent`/`asUnparseable`、dir `asDetermined`/`asRejected`/`asNeutral` 对应的输入分支，我没有运行验证；若某用例实际落到另一子类，CI 会报 `ClassCastException`，届时按事件名清单（TagAccepted / DroppedSubtag / MatchedParent / Rejected 等）重新对账，不要沿用我的转型选择。
- `PressureCurveMapperTest.kt:298` 加 `!!` 仅解编译；源码 KDoc 写配置非法分支压感应为 `null`，测试断言 0.5 与 KDoc 口径有出入，运行期是否成立存疑，需 CI 报错后回看是测试期望错还是源码留痕口径变了。
- `IndexDeduperTest.kt:39-41` 的 `when` 语法错，我把逗号并列两分支拆成两条独立分支来规避；若真实根因是某子类成员未解析（而非换行逗号触发解析器抖动），CI 仍会在同文件报未解析引用，应回到 `IndexDedupState` 四分支字段逐一对账。
- `GlowSweepContract.CapabilityTier` 枚举（源码 :86）在 sample 签名改用 FrostedGlass 档位后是否已成死代码，我未去源码侧清理——本单红线限定源码最小行，死枚举留待后续契约梳理单裁决。
- 空表歧义（stats `emptyList()`）我显式给了 `ChapterCount?` 类型实参走门面二；若门面一（`List<String>`）才是该用例本意，行为口径有细微差别，待 CI 断言结果复核。

## 4. 遗留未决项

- 全部 32 文件未本地编译，「已改」均为静态可解释；类型咬合、转型收窄、when 穷尽性以云端 verify.yml 为准。
- 非本单域的 TSV 条目（campaign / chronicle / compute / font / layers / zip 等）未读未改，属其他交回线。
- 测试内仍存少量可空 `!!` 加在「测试夹具保证非空」的路径上，语义安全边界未逐条回源码空值不变量复核。

## 5. 给下任的一句话提醒

**先读源码 DTO 字段表再裁定 A/B 侧**：看到「Unresolved reference on receiver」先分清是基类缺抽象、子类缺字段，还是测试读错了相邻字段；凡报告里标「推断子类」「运行期存疑」的条目，上云前都要带着源码分支 KDoc 复核一次，行号以基线快照为准、工作树漂移后先 `sed -n` 回源再改。
