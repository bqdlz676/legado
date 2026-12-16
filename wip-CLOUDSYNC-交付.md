# CLOUDSYNC 未闭合项收口 · 交付报告（wip/CLOUDSYNC）

- 基线：`origin/wip/integ-zr` tip `042eefca037200f8e143aa6a1beb185490968979`（先 `git fetch -q origin wip/integ-zr`）
- 分支：`wip/CLOUDSYNC`
- 范围：CLOUDREAD 单未闭合两项——① 设置页「立即同步」手动触发挂点；② 同步成功状态点渲染。
- 约束执行：未本地编译（未跑 gradlew/gradle/javac/kotlinc）；单测本地未执行；编译与单测结果以云端 CI 为准（R1）。

## 一、基线摸排结论（按符号精确查，未全仓扫描）

### ① 手动触发入口

tip 上手动触发链路已在位，本次未重复造行：

- `B3SettingGroups.kt:365-371` 已挂「立即同步」取值行，`onClick = { dispatch(B3SettingAction.SyncNow) }`。
- `B3SettingAction.kt:57` 已声明 `object SyncNow : B3SettingAction`。
- `B3SettingHost.kt:144` 已分派 `B3SettingAction.SyncNow -> actions.syncNow()`。
- `B3SettingActions.kt:126-129` 已调公开入口 `CloudReadSync.trigger(SyncReason.MANUAL)`。

结论：入口挂点不缺；本次仅在守卫单测里把该链路逐段钉死（防后续重构删断），不新增第二份触发路径。

### ② 同步成功状态点

- 基线 `CloudReadSync` 只记 `AppLog`，**未向外暴露任何成功 / 失败状态字段**；`B3SettingUiState` 无同步成功态；`SettingRowCard` 无状态点槽位。
- 基线调色板（`ComponentPalette` / `CardTokens` / 皮肤 `SkinPalette`）无绿色 token；既有成功语义色为暖金 `BRAND_GOLD`（Toast「成功暖金」同口径）。按 R4 不内联 hex，状态点复用 `CardTokens.warmGold`，不新增色值。

## 二、修改文件与落点（file:line）

1. `app/src/main/java/io/legado/app/help/cloudread/CloudReadSync.kt`
   - `:31-36` 新增 `enum class CloudReadSyncStatus { IDLE, RUNNING, SUCCESS, FAILED }`。
   - `:58-61` 新增私有 `MutableStateFlow` + 公开 `val status: StateFlow<CloudReadSyncStatus>`（对齐 `PackRuntime.progress` 单向快照口径）。
   - `:67-84` `trigger` 置 RUNNING；`runCatching` 收尾按结果回填 SUCCESS / FAILED；并发重叠丢弃且在途闸仍抬起时保持 RUNNING，不误显失败。
   - `:91-117` `syncNow` 返回 `Boolean`：跑到收尾 true；被并发闸丢弃 / 未授权 / 断网跳过 false。行为语义不变，仅补返回值与状态回填。
2. `app/src/main/java/io/legado/app/ui/config/b3/B3SettingUiState.kt:69-70` — 新增 `cloudSyncSuccess: Boolean = false`（纯状态快照，默认 false 不亮点）。
3. `app/src/main/java/io/legado/app/ui/config/b3/B3SettingModels.kt:42,49` — `B3ValueRow` 新增可选 `statusDot: Boolean = false`（缺省 false，既有构造调用零影响）。
4. `app/src/main/java/io/legado/app/ui/config/b3/B3SettingGroups.kt:369` — 「立即同步」行 `statusDot = state.cloudSyncSuccess`。
5. `app/src/main/java/io/legado/app/ui/config/b3/B3SettingScreen.kt:391` — 取值行卡透传 `statusDot = row.statusDot`。
6. `app/src/main/java/io/legado/app/ui/card/SettingRowCard.kt:68,82,126-136` — 新增可选 `statusDot` 参数；true 时在当前值前渲染暖金圆点，未成功不渲染、不占常驻槽位。
7. `app/src/main/java/io/legado/app/ui/card/CardTokens.kt:108` — 新增单源尺寸常量 `statusDotSize: Dp = 8.dp`（圆点直径唯一来源，行内不写裸 dp）。
8. `app/src/main/java/io/legado/app/ui/config/b3/B3SettingHost.kt:22-23,87-89,111` — 订阅 `CloudReadSync.status`，映射 `cloudSyncSuccess = status == SUCCESS` 下发 state。
9. `app/src/test/java/io/legado/app/help/cloudread/CloudReadSyncGuardTest.kt:165-183,198-217` — 新增两条源码守卫（见下节）。

未改：`B3SettingAction.kt`、`B3SettingActions.kt`、`AppWebDav.kt`、`lib/webdav`、纯裁决 / 编解码 / 采集回写链路。

## 三、守卫单测清单（纯 JVM，本地未执行）

既有 9 例原样保留（冲突裁决 5、载荷往返 1、编排计划 2、触发点源码闸 1）。

新增 2 例（方法名不含 `. : ; / [ ] \ < >`）：

10. `manual sync row dispatches trigger in settings groups` — 源码断言：分组装配层含「立即同步」标题与 `B3SettingAction.SyncNow` 分派。
11. `success status dot flows from sync state to row card` — 源码断言：状态流 `val status: StateFlow<CloudReadSyncStatus>`、宿主 `CloudReadSync.status.collectAsState`、纯状态 `cloudSyncSuccess`、行模型 `statusDot = state.cloudSyncSuccess`、屏幕 `statusDot = row.statusDot`、行卡 `statusDot`、`CardTokens.statusDotSize` 逐段留引用。

## 四、二阶 / 三阶影响

- **协程起法与生命周期**：手动触发仍走编排层既有 `scope`（`SupervisorJob + Dispatchers.IO`），`trigger` 不阻塞调用方；宿主 `collectAsState()` 跟随组合生命周期订阅，宿主摘子树即停收集，不常驻句柄。状态流对象挂在 `CloudReadSync` 单例，跨配置变更保留上次快照，不写 SP。
- **重复点击防抖**：`running` 串行闸在途时第二轮 `syncNow` 直接返回 false；状态保持 RUNNING，不把并发重叠误判成失败，也不重复上传。
- **对既有单测影响**：`B3ValueRow.statusDot`、`cloudSyncSuccess` 均带缺省值，既有构造与纯函数用例零改动；既有 9 例守卫未删未改。
- **坚果云 / 真实服务不可测兜底**：未授权、断网、远端损坏、写库失败仍按既有口径记 `AppLog` 收口不崩；状态落 FAILED，状态点不亮。离线 / 未配置凭据时不展示假成功点。失败侧文案沿用既有 WebDAV 口径，本批不新增 toast 文案。
- **对既有 WebDAV 备份链路**：未碰 `AppWebDav` / `lib/webdav`；新载荷仍固定 `cloud-read.json`，与既有 `backup*.zip`、进度 / 书目文件分文件共存。
- **认知成本**：状态枚举与流收口在编排层同包；B3 侧只加一个状态布尔与行模型可选槽，未改行模型既有六类结构。

## 五、偏差与未闭合项

- 状态点色：规格口语称「绿点」，基线调色板无绿色 token；按 R4 复用既有成功暖金 `CardTokens.warmGold`（与 Toast 成功同色），未自创 hex。若后续设计批次落独立 success 绿 token，只换 `SettingRowCard` 取色一处。
- WebDAV「测试连接」成功态仍为文字「已连接」，其状态圆点未在本批范围（归测试连接 / 行视觉批次）；本批状态点仅挂云同步「立即同步」行。
- 未本地编译、未本地跑单测（R1）；CI 编译与单测结果未复核，以云端 CI 为准。
