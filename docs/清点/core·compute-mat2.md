# core / compute/mat2 类清单（机检）

类 5 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `Dot` object，`core/compute/mat2/Dot.kt:8`，文件 39 行 —— 向量基础运算：点积、范数、归一化。本件只依赖 kotlin.math，不引用其他 compute 包类型。
- `MatStats` data class，`core/compute/mat2/MatStats.kt:10`，文件 46 行 —— 矩阵求解画像只读快照。 @param decompositionCount 上报求解分解次数 @param singularCount 奇异
- `MatStatsRecorder` class，`core/compute/mat2/MatStats.kt:27`，文件 46 行 —— 矩阵求解计数累加器：逐次求解上报奇异标记与条件数粗值。 条件数只取粗值（对角元量级比），不做完整 LU 估计； 本层定位是画像计数，精细数值
- `TrilResult` data class，`core/compute/mat2/Tril.kt:11`，文件 55 行 —— 下三角前代求解结果。 @param solution 前代求解所得向量；矩阵为空时为空数组 @param singular 是否出现对角元近
- `Tril` object，`core/compute/mat2/Tril.kt:24`，文件 55 行 —— 下三角线性方程组前代求解器：Ly = b，按行从上到下消去已求分量。 口径与兜底： - 对角元绝对值小于 [DIAG_EPS] 判奇异：该行
