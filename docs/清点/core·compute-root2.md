# core / compute/root2 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BisectResult` data class，`core/compute/root2/Bisect.kt:11`，文件 74 行 —— 二分求根结果；root 为 null 表示区间未形成异号括号（noBracket），调用方不得拆空。 @param root 根的近似值；无
- `Bisect` object，`core/compute/root2/Bisect.kt:24`，文件 74 行 —— 二分法求根器：利用中点逐次缩半区间。 口径与兜底： - f(a)、f(b) 同号（乘积 > 0）判 noBracket，返回 null 不抛
- `NewtonResult` data class，`core/compute/root2/Newton.kt:12`，文件 93 行 —— 牛顿迭代结果。 @param root 根的近似值；stall 退化后仍无括号可取时为 null @param stalled 是否触发导数
- `Newton` object，`core/compute/root2/Newton.kt:27`，文件 93 行 —— 牛顿迭代求根器：x_{n+1} = x_n - f(x_n)f'(x_n)。 口径与兜底： - |f'(x)| 小于 [DERIV_EPS]
- `RootStats` data class，`core/compute/root2/RootStats.kt:12`，文件 63 行 —— 求根画像只读快照。 @param rootAttemptCount 求根尝试总次数（含无括号与 stall） @param noBracke
- `RootStatsRecorder` class，`core/compute/root2/RootStats.kt:31`，文件 63 行 —— 求根计数累加器：三路事件分别上报，快照冻结一帧。 为什么分三个 record 入口：有根、无括号、stall 来自不同判定分支， 到达时机不
