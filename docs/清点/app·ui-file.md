# app / ui/file 类清单（机检）

类 9 个，跨文件 7 个，其中简单类名在他处另有同名 0 个。

- `FileManageActivity` class，`ui/file/FileManageActivity.kt:22`，文件 64 行 —— 落文 · 本机文件浏览宿主（Compose 自绘壳）。 类名与 Manifest 入口不变；列表编排归 [FileManageScreen]
- `FileManageViewModel` class，`ui/file/FileManageViewModel.kt:20`，文件 107 行 —— 落文 · 本机文件浏览主控。 目录扫描  删除走 IO；状态汇总到 [uiState]。兜底：目录不存在或不可读 → 错误文案； 删除失败 
- `FileManageState` data class，`ui/file/FileManageViewModel.kt:99`，文件 107 行
- `FilePickerDialog` class，`ui/file/FilePickerDialog.kt:59`，文件 320 行 —— 落文 · 文件  目录选择弹窗（Compose 自绘壳）。 保留旧 [show] 静态口径与 [CallBack] 回调契约，宿主 [Han
- `FilePickerViewModel` class，`ui/file/FilePickerViewModel.kt:24`，文件 117 行 —— 落文 · 文件  目录选择器主控。 支持目录选择与文件选择两种模式；扩展名白名单在选择文件时校验。 兜底：根路径不可用 → 错误文案；非法文
- `FilePickerState` data class，`ui/file/FilePickerViewModel.kt:110`，文件 117 行
- `HandleFileActivity` class，`ui/file/HandleFileActivity.kt:66`，文件 340 行
- `HandleFileContract` class，`ui/file/HandleFileContract.kt:18`，文件 94 行
- `HandleFileViewModel` class，`ui/file/HandleFileViewModel.kt:27`，文件 75 行 —— 落文 · 文件分发宿主数据主控。 上传  落盘逻辑保留；错误状态改 StateFlow 外露，由 Compose 层提示并结束页面。
