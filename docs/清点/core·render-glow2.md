# core / render/glow2 类清单（机检）

类 5 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `GlowStats2` data class，`core/render/glow2/GlowStats.kt:13`，文件 53 行 —— 辉光卷积链路画像只读快照：卷积次数、半径截顶计数、退化计数、平均能量保比。 口径：计数在卷积链路里持续累加，快照冻结一帧，对账基于同一帧数字
- `GlowStats2Recorder` class，`core/render/glow2/GlowStats.kt:30`，文件 53 行 —— 可变累加器：卷积事件就地上报，[snapshot] 冻结一帧。 本层只计数与求均值，核生成归 [Kernel2]、卷积归 [Spread2]
- `Kernel2` data class，`core/render/glow2/Kernel.kt:13`，文件 49 行 —— 一维高斯核结果。 @param radius 生效半径（已钳到 [0, 64]） @param weights 归一化权重，下标 0..2r
- `Spread2Result` data class，`core/render/glow2/Spread.kt:9`，文件 58 行 —— 卷积结果：展开后的一维亮度 + 能量保比（输出能量  输入能量）。 @param values 卷积后亮度数组，长度与源数组一致 @para
- `Spread2` class，`core/render/glow2/Spread.kt:23`，文件 58 行 —— 核应用器：把一维高斯核滑到亮度数组上。 口径：边缘越界时钳位取最近样本（不做镜像、不补零），让辉光在页边 自然衰减而不是被裁出硬边。兜底理由
