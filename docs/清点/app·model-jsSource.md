# app / model/jsSource 类清单（机检）

类 7 个，跨文件 7 个，其中简单类名在他处另有同名 0 个。

- `JsSourceBook` object，`model/jsSource/JsSourceBook.kt:25`，文件 188 行
- `JsSourceConfig` object，`model/jsSource/JsSourceConfig.kt:29`，文件 322 行
- `JsSourceDebugFormatter` internal object，`model/jsSource/JsSourceDebugFormatter.kt:9`，文件 86 行
- `JsSourceEngine` class，`model/jsSource/JsSourceEngine.kt:37`，文件 211 行 —— 纯JS单文件源执行器(spec §2)。 每次调用新建 scope(并发隔离):绑定 → 挂共享原型 → eval 主脚本 → eval 调
- `JsSourceMarshaller` object，`model/jsSource/JsSourceMarshaller.kt:18`，文件 163 行
- `JsSourceReview` internal object，`model/jsSource/JsSourceReview.kt:16`，文件 251 行
- `JsSourceUpsert` object，`model/jsSource/JsSourceUpsert.kt:16`，文件 164 行
