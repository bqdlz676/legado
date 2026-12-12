# 垓下高程图来源与置信度（不是测绘，是推演示意）

## 一、产物

1. 文件：`app/src/main/assets/map/campaigns/gaixia.png`
2. 规格：512×512，8bit 灰度单通道，PNG，31,178 字节（追加来源 tEXt 块后；IDAT 像素字节与优化前逐字节一致）。
3. 像素分布自检（脚本 `data_scripts/derive_heightmap.py` 输出）：min 18 / max 106 / mean 55.39 —— 非常数，可被 `HeightMapDecoder` 当真高程用。
4. 来源元数据：PNG `tEXt` 块，关键词 `ElevationSource`，取值 `SCHEMATIC`（详见第五节）。

## 二、为什么没有从 `china_height.png` 派生

1. 源图 `app/src/main/assets/map/china_height.png` 是 1024×1024 覆盖全球（约 0.3516°/像素，赤道处 ≈39km/像素）。
2. 垓下战役 `terrainFocus` 为 `center [117.2, 33.5]`、`radius 80` km —— 在源图上只有约 4~5 个像素宽。
3. 把 4~5 个像素放大到 512×512 只会得到一块被插值糊平的色块：既不含地形信息，又会让下游误认为「这是实测高程」。
4. 按项目规则「缺的要么派生真实高程要么内联栅格并注明来源与置信度，不许假称实测」，这里选**显式示意图**，并把局限写在本文件里。

## 三、生成口径（可复现）

1. 基准平原 46（0..255 归一化，只喂坡度算法，不代表海拔米数）。
2. 东北—西南向岗地带：到 `(u−v)=0.06` 直线的高斯包络，峰值 +54 —— 对应史料「淮北平原低洼、岗地零散」的地貌骨架。
3. 浍河低槽：沿 `(u+v)=1.18` 的负向带，深度 −22 —— 对应浍河—浍沟一线低槽。
4. 两层确定性值噪声（尺度 9 与 23，幅度 ±16 / ±7）叠出岗间微起伏；噪声由整数哈希生成，**无 Random**，同一脚本重复执行必得同一张图。
5. 脚本：`data_scripts/derive_heightmap.py`（只读源、只写这一张 PNG，无其它副作用）。

## 四、置信度与局限

1. 来源：合成示意（非 DEM、非实测、非源图派生），元数据标记为 `SCHEMATIC`。
2. 置信度：**低**。只保证「存在岗地—平原—河槽三类地貌对比」这一结构性事实，不保证任何一点的真实海拔。
3. 已知局限：古战场地形两千年间经黄河泛滥与农耕改造已大幅改变；本图不可用于任何地理或史实论断，只用于推演时的坡度/通视/行军代价计算。
4. 下游行为：`gaixia.json` 已声明 `"heightMap": "gaixia.png"`，本图存在后，`AndroidAssetRasterDecoder` 的 AssetManager 三级候选可命中，`degraded` 应为 false；若命中失败，仍走合成栅格兜底，不崩不白屏。
5. 标注口径：来源是独立于 `degraded` 的另一个维度，示意高程**照常参与计算**，不因为不是 DEM 就禁用；`SCHEMATIC` 只在 UI / 台账明示低置信度。

## 五、PNG 来源元数据（高程来源维度）

1. 写入位置：PNG 规范的 `tEXt` 文本块（解码器同样兼容 `iTXt`），不改动任何像素字节。
2. 键值：关键词 `ElevationSource`；取值为本工程高程来源枚举名（大小写不敏感）：
   - `DEM`：实测 / 测绘数字高程模型，像素代表真实海拔映射；
   - `DERIVED`：由真实 DEM 裁剪 / 重采样 / 插值派生，精度受派生损失影响；
   - `SCHEMATIC`：史料地貌示意图，只保证结构对比，不保证任一点真实海拔（本图）；
   - `SYNTHETIC`：纯算法噪声 / 占位合成，用于无图兜底；
   - `UNKNOWN`：无元数据或取值无法识别——不猜成示意，也不冒充 DEM。
3. 枚举定义与读取入口：`app/src/main/java/io/legado/app/ui/map/crossing/terrain/ElevationSource.kt`；字节解析在 `HeightMapDecoder.decodeBytes` 的 `tEXt` / `iTXt` 分支。
4. 兼容口径：既有真高程图 `app/src/main/assets/map/china_height.png` 不带元数据，解码后来源记为 `UNKNOWN`，且不触发警告刷屏；合法 PNG 的 `degraded` 仍为 false，来源维度不合并进降级布尔。
5. 可复现：标签由 `data_scripts/derive_heightmap.py` 在生成 PNG 时一并写入（`PngInfo.add_text("ElevationSource", "SCHEMATIC")`），重跑脚本仍带标记，不靠手工补写。
