# app / a/event 类清单（机检）

类 5 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `EventStats` data class，`a/event/EventStats.kt:10`，文件 56 行 —— 事件画像只读快照。 @param total 累计收到事件总数 @param unconsumed 未消费（仍在队）事件数，不会出现负值 @
- `EventStatsRecorder` class，`a/event/EventStats.kt:27`，文件 56 行 —— 事件计数累加器：上报事件与是否入队，快照冻结一帧。 为什么入队与消费分两个入口：控制事件即刻消费、输入事件先入队， 到达时机不同；合在一个入
- `EventQueue` data class，`a/event/Reducer.kt:8`，文件 35 行 —— 待处理事件队列（不可变帧）。 @param pending 尚未消费的事件，按到达顺序排列
- `Reducer` object，`a/event/Reducer.kt:25`，文件 35 行 —— 事件归约器：纯函数 reduce(state, event) -> state。 归约口径： - [UiEvent.Input] 入队尾； 
- `UiEvent` sealed class，`a/event/UiEvent.kt:9`，文件 26 行 —— 界面事件契约：刷新  重试  关闭  文本输入  加载。 纯数据契约，不含平台类型，可被纯 JVM 归约与单测； 与 state、forma
