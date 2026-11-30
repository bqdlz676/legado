# 反思 · Q-821 人物 Sheet 五段

## 1. 做了什么

基线 `wip/q549-q553-20261129`（实测 HEAD `9f82bb30`）：新增 `PersonSheetSections.kt`（403 行，五段枚举 + 分区模型 + resolver 接口 + 纯函数 `buildPersonSheetSections` + 渲染层）；`ReaderSheetOverlay.kt` 人物调用点改走纯函数装配；`ReaderDetailRequest.kt` 末尾追加 `personId / bookId / chapterId` 三个可空可选字段。lint 三文件 PASS、孤儿门禁 PASS，未 commit / push，未本地编译。

## 2. 踩的坑 / 教训

- **先扫调用方再扩字段**：任务书允许追加 request 字段，但要求先证明现有字段不够。开工先 `grep -rn "ReaderDetailRequest("` 拿到四处 main + 四处测试调用，再翻 `NameResolver.Hit` 全字段，确认无 personId、detail 是散文未编码主键，证据落回执 §2.4。反过来若先加字段再补证据，验收会判「扩接口无依据」。
- **既有模型可复用但不在本单域内**：仓里已有 `HalfSheetContent / HalfSheetSection` 五段模型与 `HalfSheetSectionList` 渲染器，但人物覆盖层原本就没接它（走 `DetailBodyLines` 占位）。本单按任务约束另建 `PersonSheetSection` 模型 + 自渲染，不动 components 域；两套模型并存是已知冗余，交后续裁决是否并轨。
- **分隔线颜色别抄旧件**：旧 `HalfSheetDivider` 用的是 `HalfSheetParams.dividerColor`（TEXT_TERTIARY 派生），不是规格点名的 `COLOR_DIVIDER`。本单直接取 `ComponentTokens.colorDivider` 令牌，避免照抄旧件把色基带偏。

## 3. 我可能判断错的地方

- **⑤ 同名剔除本人依赖 personId**：档案查不到且请求未带 personId 时，无法识别人本人，候选不剔除（宁可多列）。这是保守口径，但若规格要求「必须剔除」，此处属偏差，需验收复核。
- **时间轴跨书回退**：当前书不可定位时保留跨书出场，可能把别书章节混进「本书时间轴」；是否应此时整段省略，规格未写明，按「不凭空丢记录」取舍。
- **首句截断标点集**：只列了 `。！？!?；;`，未收 `…`、换行与西文句号；古籍长句边界可能截得不准。
- 编译面全靠 lint 静态预检，internal 可见性、`RowScope.weight` 导入、委托签名是否终判正确，只有云端 CI 能证实。

## 4. 遗留未决项

- `personId / bookId / chapterId` 暂无 main 调用填值（`ContentTextView` 不在本单域），回退口径待接线单收口。
- 纯函数无 JVM 单测；桩 resolver 路径已留，五类边界（空表 / 坏数据 / 单条出场 / 同名仅本人 / 全空兜底）待测试单补。
- 两套人物分区模型（`HalfSheetContent` 与本单 `PersonSheetSection`）是否并轨，待裁。

## 5. 给下任的一句话提醒

接手前必须回仓库复核：① `coAppearedPersonIds / appearancesOf / candidatesOf` 的签名与归一口径是否仍与本回执引用一致（出场表经 Q-781/Q-813/Q-815 多轮改造）；② `ComponentPalette.COLOR_DIVIDER` 令牌是否仍是分隔线指定色；③ 本反思的「可能判断错」三条不要照抄成结论，以验收复核与 CI 真值为准。
