# core / provider 类清单（机检）

类 4 个，跨文件 2 个，其中简单类名在他处另有同名 1 个。

- `EntityProvider` interface，`core/provider/EntityProvider.kt:10`，文件 22 行 ⚠同名2处 —— Provider 类接口（输入→输出，可多实现、可留空）。 归属理由：名物人物查询在开源场景下可能被整体替换，也可能整体留空—— 接口返回可
- `EntityContent` data class，`core/provider/EntityProvider.kt:16`，文件 22 行 —— 名物条目 DTO：纯数据，不携带任何平台类型。 *
- `NoopEntityProvider` class，`core/provider/EntityProvider.kt:19`，文件 22 行 —— Noop 实现：永远返回 null，供装配缺失时占位（规范 §4.2 缺失降级）。 *
- `ProviderRegistry` class，`core/provider/ProviderRegistry.kt:24`，文件 208 行 —— 能力注册表：按接口类型登记实现、按类型取用、缺省兜底，未知能力返回明确失败。 为什么需要它：core 各器官之间不直接 new 彼此的实现，
