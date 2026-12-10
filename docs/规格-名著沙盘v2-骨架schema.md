# 名著沙盘 v2 · 骨架 JSON Schema（N-003）

> 适用：`app/src/main/assets/sandbox/{honglou,sanguo,xiyou,shuihu}.json`
> 为什么要先定 schema：四部数据由四个人分别填，字段不先定死，读取器（N-010）就得为每部写一套兜底，改一处要改四处。
> 口径来源：`docs/验收-选型-四大名著沙盘.md` §九.8（数据现状与 type 缺口）、§九.10（空态出骨架）。

## 一、顶层结构

```json
{
  "schemaVersion": 1,
  "bookKey": "honglou",
  "bookTitle": "红楼梦",
  "identity": { "synthetic": true, "note": "虚构场景，坐标为局部平面，不对应真实经纬度" },
  "places": [],
  "persons": [],
  "events": []
}
```

| 字段 | 类型 | 必填 | 缺失时行为 | 为什么需要 |
|---|---|---|---|---|
| `schemaVersion` | Int | 是 | 读取器拒绝解析，返回 `null` 并回落静态表 | 四部同时演进，版本不对必须早失败 |
| `bookKey` | String | 是 | 取文件名去扩展名 | 与专项键识别（L1–L4）对齐的唯一键 |
| `bookTitle` | String | 否 | 回落 `bookKey` | 界面标题；缺失不影响解析 |
| `identity.synthetic` | Boolean | 是 | 视为 `true` | 决定是否显示「示意」标注；漏写按虚构处理更安全 |
| `identity.note` | String | 否 | 空串 | 免责与口径说明，显示在关于面板 |

## 二、地点 `places[]`

```json
{
  "id": "hl_daguanyuan_yihongyuan",
  "name": "怡红院",
  "type": "garden",
  "x": 42.0,
  "y": 18.5,
  "elevation": 6.0,
  "parentId": "hl_daguanyuan",
  "patchRef": "daguanyuan.patch",
  "sourceChapter": 17,
  "sourceQuote": null,
  "tags": ["居所", "主体建筑"]
}
```

| 字段 | 类型 | 必填 | 缺失时行为 | 为什么需要 |
|---|---|---|---|---|
| `id` | String | 是 | 该条整条丢弃并记日志 | 事件引用与选中态都靠它 |
| `name` | String | 是 | 丢弃 | 标签渲染与搜索的最小单位 |
| `type` | String | 是 | 落 `other` 并在界面标「未分类」 | 落既有 architecture 八类（temple/daoist/tower/palace/pavilion/bridge/tomb/academy）或 §九.8 建议新类；不新造第 19 类别 |
| `x` `y` | Double | 是 | 丢弃 | 局部平面坐标，单位=世界单位，原点由 `identity` 约定 |
| `elevation` | Double | 否 | 返回 `null`，渲染时取地形采样 | 允许「抬高但不抬地基」的建筑；与 `TerrainElevation` 采样叠加 |
| `parentId` | String | 否 | 视为顶层 | 支持园中园（大观园→怡红院），层级 ≤3 层 |
| `patchRef` | String | 否 | 用全书默认 patch | 局部地形偏离底座（C:261 思路），指向 `assets/sandbox/patches/` 下文件 |
| `sourceChapter` | Int | 否 | 写 `null`，**不省略字段** | 0/24、0/44 待回源现状：空值本身就是数据，省略会让「未回源」和「忘了填」无法区分 |
| `sourceQuote` | String | 否 | 写 `null` | 正文层展示依据；许可三态下 UNREGISTERED 时不显示 |
| `tags` | String[] | 否 | `[]` | 分组与图例，不参与逻辑；17 条 type 缺口的语义（关隘/战场/市井/水府）全由 tag 承载，见 `docs/规格-名著沙盘v2-type缺口.md` §二 |
| `geometry` | Object | 否 | `null`，按 type 画默认形（`water` 画圆点+波纹） | 水体/林地的**形状**：`{"kind":"polygon"\|"polyline","pts":[[x,y],...]}`。为什么不用 tag 存坐标：tag 是字符串数组，塞数字会变成不可校验的字符串数学（N-021 §四 定） |

## 三、人物 `persons[]`

```json
{
  "id": "hl_baoyu",
  "name": "贾宝玉",
  "aliases": ["宝玉", "怡红公子", "绛洞花主"],
  "role": "protagonist",
  "homePlaceId": "hl_daguanyuan_yihongyuan",
  "disambiguationKey": null,
  "sourceChapter": 3,
  "sourceQuote": null
}
```

| 字段 | 类型 | 必填 | 缺失时行为 | 为什么需要 |
|---|---|---|---|---|
| `id` | String | 是 | 丢弃 | 事件引用锚点 |
| `name` | String | 是 | 丢弃 | 显示名 |
| `aliases` | String[] | 否 | `[]` | 识别与搜索；「宝玉」「怡红公子」都要能命中 |
| `role` | String | 否 | `other` | 三档：`protagonist` / `supporting` / `other`，决定标签密度 |
| `homePlaceId` | String | 否 | `null`，不画归属线 | 人物—地点连线；指向不存在的地点时降级为不画线并记日志 |
| `disambiguationKey` | String | 否 | `null` | 同名消歧只走 `ContextAnchor`（§九.4）；此字段仅作提示，不作解析入口 |
| `sourceChapter` `sourceQuote` | Int / String | 否 | `null` | 同地点规则 |

## 四、事件 `events[]`

```json
{
  "id": "hl_ev_17",
  "name": "元妃省亲",
  "year": null,
  "yearNote": "书中第十七至十八回，无明确纪年",
  "placeIds": ["hl_daguanyuan"],
  "personIds": ["hl_yuanchun", "hl_baoyu"],
  "order": 17,
  "sourceChapter": 17,
  "sourceQuote": null
}
```

| 字段 | 类型 | 必填 | 缺失时行为 | 为什么需要 |
|---|---|---|---|---|
| `id` | String | 是 | 丢弃 | 时间轴与回放引用 |
| `name` | String | 是 | 丢弃 | 显示名 |
| `year` | Int | 否 | `null` | 名著多无绝对纪年，缺失是常态 |
| `yearNote` | String | 否 | `null` | 无年份时给「第几回」「某年号某年」的说明，替代空白 |
| `placeIds` `personIds` | String[] | 否 | `[]`，事件仍显示但无锚点 | 空数组合法（书中只提事件未提地点） |
| `order` | Int | 是 | 按文件内顺序 | 无年份时用回目序排时间轴 |
| `sourceChapter` `sourceQuote` | Int / String | 否 | `null` | 同地点规则 |

## 五、校验规则（读取器 N-010 必须实现）

1. 顶层四键缺失 → 返回 `null`，调用方回落 `SeedSandbox` 静态样板，并在界面标「示意」。
2. 单条记录缺必填字段 → 丢弃该条并计入 `dropped` 计数，不中断整个文件。
3. 引用完整性：`placeIds`/`personIds`/`homePlaceId` 指向不存在的 id → 保留引用但渲染时跳过，`danglingRefs` 计数 +1。
4. `type` 不在白名单 → 落 `other`，不抛异常。
5. 四份文件合计解析结果为空 → 视为「无数据」，走空态（骨架 + 示意标注）。
6. 所有 `null` 字段必须**显式存在**，读取器不接受「字段缺失」与「值为 null」混用（便于统计回填率）。

## 六、各部下限（N-004…N-007 的验收线）

| 部 | bookKey | 地点 | 人物 | 事件 |
|---|---|---|---|---|
| 红楼 | `honglou` | ≥8 | ≥6 | ≥4 |
| 三国 | `sanguo` | ≥8 | ≥6 | ≥4 |
| 西游 | `xiyou` | ≥8 | ≥6 | ≥4 |
| 水浒 | `shuihu` | ≥8 | ≥6 | ≥4 |

## 新发现问题

1. **〔已入队〕** 既有 `SandboxScene` 的模型（`CityNode`/`RiverLine`/`PowerSector`）字段与新 schema 不一一对应，`RiverLine` 在水浒里需要（梁山泊），schema 暂未定水系字段——N-004…N-007 落数据时若出现水域，先写进 `places[].type=water`，v2 规格里补水系几何字段，不临时改 schema。
2. **〔待裁〕** `disambiguationKey` 与 `ContextAnchor` 的边界：前者是数据提示，后者是唯一解析入口。若后续有人拿它当第二消歧入口用，等于违反 §九.4；需在规格主文档里写一条禁令。
