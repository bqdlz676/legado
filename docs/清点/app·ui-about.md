# app / ui/about 类清单（机检）

类 7 个，跨文件 6 个，其中简单类名在他处另有同名 0 个。

- `AboutInkActivity` class，`ui/about/AboutInkActivity.kt:50`，文件 130 行 —— 落文 · 品牌关于页（新写 Compose 宿主，类名保留供 My 页 startActivity）。 竖排「落文」两字居中，下接一道朱砂短
- `AppLogDialog` class，`ui/about/AppLogDialog.kt:51`，文件 151 行 —— 应用日志弹窗（新写 Compose 宿主，类名保留供跨域 `showDialogFragment<AppLogDialog>()` 调用）。
- `CrashLogsDialog` class，`ui/about/CrashLogsDialog.kt:56`，文件 152 行 —— 崩溃日志弹窗（新写 Compose 宿主，类名保留供跨域调用）。 文件扫描  清空  读取逻辑保留在 [CrashViewModel]；旧内
- `ReadRecordActivity` class，`ui/about/ReadRecordActivity.kt:83`，文件 386 行 —— 阅读记录页（新写 Compose 宿主，类名保留供 My 页 startActivity）。 数据仍走 readRecordDao  boo
- `ReadRecordEditDialog` class，`ui/about/ReadRecordEditDialog.kt:43`，文件 182 行 —— 阅读记录元信息编辑弹窗（新写 Compose 宿主，类名保留供长按行调用）。 重命名  改作者走 [ReadRecordEditModel]
- `ReadRecordEditModel` class，`ui/about/ReadRecordEditDialog.kt:158`，文件 182 行
- `UpdateDialog` class，`ui/about/UpdateDialog.kt:47`，文件 188 行 —— 更新提示弹窗（新写 Compose 宿主，保留无参构造与 [AppUpdate.UpdateInfo] 构造、arguments 键不变）。
