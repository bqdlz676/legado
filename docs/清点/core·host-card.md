# core / host/card 类清单（机检）

类 16 个，跨文件 5 个，其中简单类名在他处另有同名 0 个。

- `FillKind` enum class，`core/host/card/CardAppearanceProvider.kt:12`，文件 123 行 —— 底面外观族语义名；不绑定具体色值，具体底色由实现方按档位注入。 *
- `ShadowTier` enum class，`core/host/card/CardAppearanceProvider.kt:33`，文件 123 行 —— 阴影层级档位名；不持有 elevation dp 数值，只表达「无  低  常  抬升  下压」五档语义。 *
- `RadiusLevel` enum class，`core/host/card/CardAppearanceProvider.kt:51`，文件 123 行 —— 圆角档位名；不持有 dp 数值，只表达轮廓软硬语义。 *
- `SpacingLevel` enum class，`core/host/card/CardAppearanceProvider.kt:66`，文件 123 行 —— 间距档位名；不持有 dp 数值，只表达疏密语义。 *
- `GrainSlot` data class，`core/host/card/CardAppearanceProvider.kt:82`，文件 123 行 —— 颗粒材质槽位。 @param enabled 是否叠加材质颗粒；false 时强度区间无意义 @param intensityRange 颗
- `CardAppearanceProvider` interface，`core/host/card/CardAppearanceProvider.kt:94`，文件 123 行 —— 外观槽位注入接口：外部使用者实现本接口，把自选的配色  阴影  圆角  间距  颗粒 组合接到卡片内核；core 只按 [CardHostC
- `NoopCardAppearanceProvider` class，`core/host/card/CardAppearanceProvider.kt:116`，文件 123 行 —— Noop 占位实现：装配缺失时返回最低档中性槽位，供视觉侧按「未配置」兜底，不崩。 本类不给任何具体色值  数值，仅让接口在缺省装配下有确定
- `CardHostContract` interface，`core/host/card/CardHostContract.kt:18`，文件 187 行 —— D29 卡片功能单元 · 交互契约（功能侧冻结项，视觉接缝）。 〔边界口径〕与 [io.legado.app.core.host.Readi
- `CardExportName` object，`core/host/card/CardHostContract.kt:172`，文件 187 行 —— 分享卡导出文件名纯函数（镜像旧 `ShareCard.shareCardFileName`，`ShareCard.kt:228-234`）。
- `CardHostReducer` object，`core/host/card/CardHostReducer.kt:15`，文件 119 行 —— 卡片交互状态迁移器（纯函数，归功能侧）：当前快照 + 动作 → 下一个快照 + 返回键吞并标记。 为什么归 core：迁移规则是零 andr
- `CardListItem` data class，`core/host/card/CardListReducer.kt:28`，文件 170 行 —— 列表项：稳定去重键 + 不可变内容快照。 @param key 去重稳定标识（bookUrl  条目 id 等）；空白键视为非法项，插入被拒
- `CardListOutcome` enum class，`core/host/card/CardListReducer.kt:34`，文件 170 行 —— 列表变更结果类别（供宿主埋点  断言回读，不携带视觉量）。 *
- `CardListAction` sealed interface，`core/host/card/CardListReducer.kt:55`，文件 170 行 —— 列表动作封闭集合；reducer 只认本集合。 *
- `CardListResult` data class，`core/host/card/CardListReducer.kt:80`，文件 170 行 —— 列表变更结果。 @param items 变更后的新列表（输入列表不被就地改写） @param outcome 变更类别 @param co
- `CardListReducer` object，`core/host/card/CardListReducer.kt:97`，文件 170 行 —— 卡片列表 reducer（纯函数政策对象）。 政策要点： - **不可变**：返回新列表，原列表与原 [CardListItem] 字段均不
- `CardModelNormalizeContract` object，`core/host/card/CardModelNormalizeContract.kt:23`，文件 417 行 —— 卡片模型归一纯函数契约（core 纯 JVM 内核 · 异构来源卡片 → 统一可展示模型）。 〔为什么需要本文件〕宿主层收到的卡片来自多条通
