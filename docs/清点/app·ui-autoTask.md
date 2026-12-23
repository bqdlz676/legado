# app / ui/autoTask 类清单（机检）

类 12 个，跨文件 9 个，其中简单类名在他处另有同名 0 个。

- `AutoTaskActivity` class，`ui/autoTask/AutoTaskActivity.kt:25`，文件 134 行 —— 落文 · 自动任务管理宿主（Compose 自绘壳）。 类名与 Manifest 入口不变；列表编排归 [AutoTaskScreen]，数
- `AutoTaskDebugActivity` class，`ui/autoTask/AutoTaskDebugActivity.kt:43`，文件 157 行 —— 落文 · 自动任务调试宿主（Compose 自绘壳）。 保留旧 [intent] 入口口径；调试执行仍走 [AutoTaskRunner] 
- `AutoTaskEditActivity` class，`ui/autoTask/AutoTaskEditActivity.kt:24`，文件 150 行 —— 落文 · 自动任务编辑宿主（Compose 自绘壳）。 保留旧 [intent] 入口口径；表单编排归 [AutoTaskEditScree
- `AutoTaskField` enum class，`ui/autoTask/AutoTaskEditScreen.kt:36`，文件 189 行 —— 全屏代码编辑目标字段。 *
- `AutoTaskEditState` data class，`ui/autoTask/AutoTaskEditViewModel.kt:27`，文件 116 行 —— 落文 · 自动任务编辑页状态模型。 草稿在 VM 内持有；保存前校验名称  Cron  脚本三项（旧口径）。 校验失败给文案兜底，不落库；未
- `AutoTaskEditViewModel` class，`ui/autoTask/AutoTaskEditViewModel.kt:36`，文件 116 行
- `AutoTaskListViewModel` class，`ui/autoTask/AutoTaskListViewModel.kt:25`，文件 168 行 —— 落文 · 自动任务列表主控。 订阅 Room Flow；启停  批量定时  删除  排序  清日志委托 [AutoTask] 模型层。 兜底
- `AutoTaskUi` data class，`ui/autoTask/AutoTaskModels.kt:23`，文件 105 行 —— 落文 · 自动任务列表 UI 模型（实体展示镜像，纯数据）。
- `AutoTaskListState` data class，`ui/autoTask/AutoTaskModels.kt:90`，文件 105 行
- `ImportAutoTaskDialog` class，`ui/autoTask/ImportAutoTaskDialog.kt:57`，文件 257 行 —— 落文 · 自动任务导入弹窗（Compose 自绘壳）。 保留旧构造口径 [ImportAutoTaskDialog] (source, fi
- `ImportAutoTaskState` data class，`ui/autoTask/ImportAutoTaskViewModel.kt:37`，文件 201 行 —— 落文 · 自动任务导入弹窗状态模型。 解析  校验  本地比对逻辑保留（URL  URI  JSON 对象  JSON 数组四入口）， 状态
- `ImportAutoTaskViewModel` class，`ui/autoTask/ImportAutoTaskViewModel.kt:48`，文件 201 行
