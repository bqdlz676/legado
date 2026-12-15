# wip/RELA3D 宿主拆分红修复报告

## 一、红的原因

CI `Verify(unit tests)` 中 `GlobeHostBaselineTest > 宿主行数不超 604 基线加五净增口径 FAILED`：
`GlobeScreenHost.kt` 实测行数超过测试常量 `HOST_LIMIT = 725` 的基线口径。

基线 78895c304 实测宿主 759 行，超口径 34 行。来源对应提交 `b6984d397`（相对论卫星四段序列
演示接入地球仪壳）：该提交在宿主内新增 R2 状态/控制器装配块、顶栏「相对论」签、壳内覆盖层
共 39 行（含 4 行导入），把宿主推过 D45 拆分基线。

## 二、三条行数实测值（改前 → 改后，可复现）

改前（基线 78895c304，命令 `git show 78895c304:<路径> | wc -l`）：

```
git show 78895c304:app/src/main/java/io/legado/app/ui/map/globe/host/GlobeScreenHost.kt | wc -l  # 759
git show 78895c304:app/src/main/java/io/legado/app/ui/map/globe/host/EarthGlobePass.kt   | wc -l  # 228
git show 78895c304:app/src/main/java/io/legado/app/ui/map/globe/host/ReplayConsole.kt    | wc -l  # 297
```

改后（工作树现态，命令 `wc -l <三条路径>`）：

```
wc -l app/src/main/java/io/legado/app/ui/map/globe/host/GlobeScreenHost.kt   # 655
wc -l app/src/main/java/io/legado/app/ui/map/globe/host/EarthGlobePass.kt   # 228
wc -l app/src/main/java/io/legado/app/ui/map/globe/host/ReplayConsole.kt    # 297
```

| 文件 | 改前 | 改后 | 口径 | 结论 |
| --- | --- | --- | --- | --- |
| GlobeScreenHost.kt | 759 | 655 | ≤725（HOST_LIMIT） | 达标，净减 104 行 |
| EarthGlobePass.kt | 228 | 228 | ≤400 | 达标，未动 |
| ReplayConsole.kt | 297 | 297 | ≤400 | 达标，未动 |

## 三、修法：真实下沉（未抬基线）

未走第 3 条（未抬 `HOST_LIMIT`）。基线常量保持 725 不变，测试断言内容一条未改。

### 下沉链路 1：相对论舞台挂载 → `RelativityStageMount.kt`（103 行）

承接原宿主内 R2 三处成块渲染/装配逻辑：
1. open 状态、数据集装配（DataAssets 包优先 / 内置回落 / EMPTY 兜底）、`RelativityDemoController` 实例；
2. 顶栏「相对论」签（含 48dp 热区与读屏名）；
3. 壳内全屏覆盖层 + 返回键先收层。

宿主只留三处一行调用：`rememberRelativityStage()`、`RelativityStageTab(relativityStage)`、
`RelativityStageOverlay(relativityStage)`。新文件 KDoc 写明承接段落、下沉理由（b6984d397 接入后
宿主越线；专题舞台装配与壳层职责可干净切分）。

### 下沉链路 2：图层开关 chips → `LayerChipRow.kt`（98 行）

承接原宿主内私有 `LayerChipRow` 组件与关态 alpha 常量 `DISABLED_CHIP_ALPHA`。开关状态仍由
`GlobeHostController.layerToggles` 持有，chips 只读只翻，不复制状态。宿主装配位置留一行
`LayerChipRow(toggles = host.layerToggles, modifier = …)`。

### 下沉方向自检（壳持有跨外观关注点，内容层只渲染）

- 回调接线未再搬：`onBack()`、`retryAction`、`selectStar(null)`、`LaunchedEffect(Unit)`
  仍在宿主内可搜到（见第四节清单）。
- 三棵壳层手势（transform / drag / tap 主 Box）仍在宿主；随子件下沉的 pointerInput 只属于
  该子件自身入口签，不占用壳层手势口径。
- 随下沉一并移走的只有已不再被宿主引用的导入；未删既有功能、未删既有断言、未压空行 /
  合并语句假缩行；下沉的行数落在新文件真实代码与 KDoc 内，不藏进注释。

## 四、仍绿的断言清单（逐条核对）

`GlobeHostBaselineTest` 五条测试，源码级核对现态宿主 / renderer：

1. `宿主行数不超 604 基线加五净增口径`：宿主 655 ≤ 725 ✓
2. `下沉后的控制台与地球 pass 文件各自不超四百行`：ReplayConsole 297 ≤ 400 ✓；EarthGlobePass 228 ≤ 400 ✓
3. `宿主接线下沉聚合入口且回调闭包保留`：
   - `ReplayConsole(` 宿主命中 1 处 ✓
   - `EarthGlobePass(` 宿主命中 1 处 ✓
   - `onBack()` 宿主命中 1 处 ✓
   - `retryAction` 宿主命中 1 处 ✓
   - `selectStar(null)` 宿主命中 1 处 ✓
   - `LaunchedEffect(Unit)` 宿主命中 1 处 ✓
   - `pointerInput` 宿主命中 15 处（≥3）✓
4. `D39 反向链路接线 viewport 注入与分野聚焦桥接不丢`：
   - `skyHandler.setViewport(w, h)` 宿主命中 1 处 ✓
   - `fieldLayer.focusRegion(region, nowMs)` renderer 未动 ✓
   - `asterismLayer.select(it)` renderer 未动 ✓
5. `宿主无私有控制台与地球 pass 旧定义残留`：七个旧私有定义签名宿主内均无残留 ✓

## 五、改动文件

- `app/src/main/java/io/legado/app/ui/map/globe/host/GlobeScreenHost.kt`：759 → 655
- `app/src/main/java/io/legado/app/ui/map/globe/host/RelativityStageMount.kt`：新增，103 行
- `app/src/main/java/io/legado/app/ui/map/globe/host/LayerChipRow.kt`：新增，98 行
- 测试文件、renderer、pass、控制台均未改动。

## 六、下沉件可追溯性（真实调用 / 覆盖 / 删除即破编译）

| 下沉件 | 宿主真实调用点 | 测试覆盖路径 | 删除后果 |
| --- | --- | --- | --- |
| `RelativityStageMount.kt` | `rememberRelativityStage()` 宿主 142 行；`RelativityStageTab` 宿主 448 行；`RelativityStageOverlay` 宿主 616 行 | 控制器状态机由 `RelativityDemoControllerTest` 直驱覆盖；宿主装配与覆盖层挂载由基线机检源码扫描守接线 | 三处调用点符号未解析，宿主编译失败 |
| `LayerChipRow.kt` | `LayerChipRow(...)` 宿主 258 行 | 开关真值由 `MapLayerToggles` 持有，宿主源码扫描断言守装配位置；chips 为纯展示子件，无独立状态可测 | 调用点符号未解析，宿主编译失败 |

说明：两件均为同包 `internal` / 公开件，宿主那一行调用是唯一装配点；不存在「挪到新文件但无人调用」的空下沉。

## 七、推送与 HEAD

- 本地分支：`wip/RELA3DFIX`（从 78895c304 直出，快进基线）
- 推送前对账：`git ls-remote origin wip/RELA3D` → 远端头 `78895c304419b88af4428dd921d5f8876d0a82db`，与基线一致，无他人插入，允许快进。
- 推送命令：`git push origin HEAD:wip/RELA3D`（只推一次，不强推）
- 代码提交：`1192e1413851c83e36f91308583a66a1c55b765d`；报告随附提交在其后一笔。
- push 后 `wip/RELA3D` HEAD sha：以 `git ls-remote origin wip/RELA3D` 对账回执为准（快进推送不改写提交 SHA）。
