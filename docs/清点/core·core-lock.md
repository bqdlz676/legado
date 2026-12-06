# core / core/lock 类清单（机检）

类 4 个，跨文件 2 个，其中简单类名在他处另有同名 0 个。

- `LockTimeoutArbiterContract` interface，`core/lock/LockTimeoutArbiter.kt:23`，文件 454 行 —— 隐私锁「超时重锁与手势豁免裁决」纯 JVM 内核件（功能侧冻结项）。 〔本件定位〕给定锁状态、上次解锁进入前台时刻、后台停留时长、宽限秒数、
- `LockTimeoutArbiter` object，`core/lock/LockTimeoutArbiter.kt:446`，文件 454 行 —— 隐私锁超时裁决门面（归功能侧）：规则收口在 [LockTimeoutArbiterContract.Contract]， 本对象只做门面转发
- `ScreenTimeoutPolicyContract` interface，`core/lock/ScreenTimeoutPolicy.kt:32`，文件 289 行 —— 阅读锁屏超时调度（纯 JVM 内核，功能侧冻结项）。 〔本件定位〕给定「距上次触摸时长、是否朗读中、是否翻页动画中、用户是否开启朗读不锁屏」
- `ScreenTimeoutPolicy` object，`core/lock/ScreenTimeoutPolicy.kt:259`，文件 289 行 —— 锁屏超时判定门面（归功能侧）：规则收口在 [ScreenTimeoutPolicyContract.Contract]， 本对象只做门面转发
