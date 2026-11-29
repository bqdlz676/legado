# 路线：D26 · 推演 BGM（战时配乐 / BgmController / 三态开关 / ducking）（总控出，派单输入附件）

> 为什么这份由总控写：写码代理不能给自己定路线（否则"路线错了没人挡"＝自评代验收的变体）。
> 本页只定**路线与判据**，不定函数级签名；实施者按此实现，路线分歧回传总控，不得自行改路线。
> 本单边界：只新建本路线文档；**不写代码、不改任何 `app/src/**` 代码 / 脚本 / 既有文档、禁 git 写、禁编译**。
> 仓库：`/home/user/Doubao/chats/38454122521460994/legado`；分支 `wip/q549-q553-20261129`。

守则回执：
- 指纹：docs/机制-总控必读.md=c35a6ce1bb99；docs/机制-子代理必读.md=ab354b280391；docs/机制-验收代理必读.md=51472ea750a4；docs/机制-文档子代理必读.md=6dd8114a6a74
- 逐字引用 1：「`grep -rn` 扫 `data_scripts/` 与 `docs/`，找出同类脚本、同类台账、同类文档。」（docs/机制-文档子代理必读.md:8）
- 逐字引用 2：「**守则回执**（见 `docs/机制-守则回执规范.md`）：报告头必须带当前必读文件的 sha256 指纹与三条逐字引用，`check-onboarding.py` 会机检，缺则整单不通过。」（docs/机制-文档子代理必读.md:38）
- 逐字引用 3：「禁 git 写操作；禁编译；机制/文档类代理允许复用（≤3 次，且须上次已收口）。」（docs/机制-文档子代理必读.md:39）
- 适用条款：机制-文档子代理必读 §1（开工先证不是重复造，grep 同类既有件并在第〇节列清）、§2 三件套之溯源（每条判据回指 `文件:行`）、§6（禁 git 写、禁编译、只新建本件）；总控必读 §13-3（CI 红期间停发新功能单，本路线仅作派单输入，不触发在飞写码）；红线：本单零代码写入、零编译、零既有文档改动。

机器头四行：
- 被改文件数：1（仅新建本路线文档 `docs/路线-D26-推演BGM.md`；既有代码 / 脚本 / 文档零改动）。
- 判据 n/m：路线对应切片-22 验收判据 7 条（docs/落文-规格切片/切片-22-推演BGM.md:76 至 docs/落文-规格切片/切片-22-推演BGM.md:82），本单逐条映射到第六节；本单为设计文档，不跑代码门禁。
- 真跑门禁结论：未编译；仅只读跑现状取证 grep / find / ls 与锚点只读核对；其余代码门禁由后续写码 / 验收单执行，本单未跑。
- 未验证项数：见第八节（11 项规格 / 现状未闭环，禁自拟）。

---

## 〇、既有件排查（先证不是重复造，机制 §1）

按 docs/机制-文档子代理必读.md:8，开工先 `grep -rn` 扫 `data_scripts/` 与 `docs/`，结论：**推演 BGM 的控制器、池实例、三态开关、五段资产在仓内均无现役落点，本路线只定"从零怎么收口"，不造第二套音频机制。**

既有件清单（仓内相对全路径锚点）：

- 规格与口径登记：
  - `docs/规格登记册.md:91`：N-015 行，缺陷号 D26，状态 `[已立项]`，DoD＝五阶段可触发 / ducking 时间窗 ≤500ms / 用户音乐不打断 / 资产 <60s 可溯源 / 通道隔离 / 三态持久化 / 资产缺失降级不崩。
  - `docs/口径冻结-2026-11-24-15点后.md:63`（F-26 五段阶段配乐）、`docs/口径冻结-2026-11-24-15点后.md:64`（F-27 不打断原则）、`docs/口径冻结-2026-11-24-15点后.md:65`（F-28 用户音乐优先）、`docs/口径冻结-2026-11-24-15点后.md:66`（F-29 音源合规）、`docs/口径冻结-2026-11-24-15点后.md:67`（F-30 通道隔离）、`docs/口径冻结-2026-11-24-15点后.md:68`（F-31 接线链路）、`docs/口径冻结-2026-11-24-15点后.md:69`（F-32 开关位置三态）、`docs/口径冻结-2026-11-24-15点后.md:70`（F-33 落地归属，不并入 D23/D24）、`docs/口径冻结-2026-11-24-15点后.md:82`（F-41 与 D27 共用资产管线与 CC0 来源表，开关与调用面不同，不合单）。
  - `docs/落文-规格切片/切片-22-推演BGM.md:9` 起为规格原文（阶段表 docs/落文-规格切片/切片-22-推演BGM.md:17 至 docs/落文-规格切片/切片-22-推演BGM.md:21、ducking docs/落文-规格切片/切片-22-推演BGM.md:27、用户音乐优先 docs/落文-规格切片/切片-22-推演BGM.md:29、资产 docs/落文-规格切片/切片-22-推演BGM.md:35、docs/落文-规格切片/切片-22-推演BGM.md:39 至 docs/落文-规格切片/切片-22-推演BGM.md:43、docs/落文-规格切片/切片-22-推演BGM.md:45、通道 docs/落文-规格切片/切片-22-推演BGM.md:53、链路 docs/落文-规格切片/切片-22-推演BGM.md:56 至 docs/落文-规格切片/切片-22-推演BGM.md:63、三态 docs/落文-规格切片/切片-22-推演BGM.md:70、验收判据 docs/落文-规格切片/切片-22-推演BGM.md:76 至 docs/落文-规格切片/切片-22-推演BGM.md:82），本路线引文逐字回指该件。
  - `docs/锚点/D26-BGM.md`：W-030 写码单前置锚点卡，参数表 / 判据 / 兜底边界已成文，本路线逐项回指，不重列口径。
  - `docs/台账-19立项现状-2026-11-28.md:152`：N-015 台账行；`docs/台账-19立项现状-2026-11-28.md:154` 登记册状态与 DoD；`docs/台账-19立项现状-2026-11-28.md:155` 代码侧证据；`docs/台账-19立项现状-2026-11-28.md:156` 无 D26 验收单；`docs/台账-19立项现状-2026-11-28.md:157` 未闭环缺口清单。
  - `docs/问题清单.md:160`：D26 行，状态 🔴 未派；阻塞注记＝缺 BGM 资产授权，待一次性立项（资产清单 + 许可登记同 Tycho-2 台账纪律），不计入 D 区完成度分母。
  - `docs/落文-模块契约索引.md:221`：D26 模块行（`audio/`，`BgmController` + SoundPool 池，新建；链路 `SimEngine.tick → AnimationController.animate → BgmController.checkPhase`；ducking ≤0.3、时间窗 ≤500ms、恢复 ≤800ms；用户音乐优先；五段 <60s 来源可溯；沙盘页右上角三态持久化；缺资产静默降级）；`docs/落文-模块契约索引.md:222` D27 模块行（共用资产管线与来源表，实例与调用面分离）；`docs/落文-模块契约索引.md:33` v2.18 变更条（音效走 `InkSoundPool.play(name)`，BGM 走 `BgmController`）；`docs/落文-模块契约索引.md:32` v2.19 变更条（BGM 三态用 `ic_map_bgm_*`，音效三态用 `ic_audio_*`，禁共用图标）；`docs/落文-模块契约索引.md:34` v2.17 变更条（D26 五项契约摘要）。
  - `docs/写码卡.md:67`：W-030「D26 推演 BGM」，文件域 `audio/bgm/**`，锚点卡 `docs/锚点/D26-BGM.md`，验收单 V-030；`docs/写码卡.md:68` W-031 为 D27 音效卡（前置依赖 W-030）。
- 同体例路线件（版式参照，内容与 D26 无关）：
  - `docs/路线-D27-全App音效.md:27`（D27 模块行回指）、`docs/路线-D27-全App音效.md:38`（D26 现状零命中记录）、`docs/路线-D27-全App音效.md:45`（音效模块域归属）、`docs/路线-D27-全App音效.md:128`（FreePats 共用来源口径）、`docs/路线-D27-全App音效.md:137`（资产落档与禁无源资产）。
  - `docs/路线-D17-地图壳.md`（单壳收口 / 跨域参照 / 二阶三阶推演 / 未验证清单的节骨架参照）。
  - `docs/验收-路线-D27-2026-11-29.md:7`：D27 路线验收总结论 PASS（5/5 主判据），D26 与 D27 共用管线的一侧已闭环，BGM 侧未闭环。
- 现役代码现状（grep / find 实证，均为只读核查，详见第一节）：仓内无 `BgmController` / `class Bgm` / `object Bgm`，无 `audio/bgm/` 目录，无任何 BGM 配乐资产；现役音频能力仅有音频焦点 / 静音占位（`app/src/main/java/io/legado/app/help/MediaHelp.kt:13` 起）、朗读 / 听书服务与视频封装族，均不承担推演配乐。

为什么不该新建平行机制：D26 的状态位、调用入口、资产表在 D26 单模块内收口；与 D27 共用资产管线与来源表，但实例、调用面、开关各自独立（`docs/口径冻结-2026-11-24-15点后.md:82`、`docs/落文-模块契约索引.md:33`），不允许各存一份开关值、不允许复用对方播放通道（事故三 / 事故五口径：禁自造双轨）。

## 一、现状取证（实跑命令与实测结果，带全路径锚点）

> 本节所有数字均为沙箱实测，不估算；命令与结果在交付汇报中逐条附回。

### 1.1 音频相关代码与目录（grep / find 实测）

- 命令：`grep -rn "SoundPool\|AudioManager\|MediaPlayer" app/src/main/java --include=*.kt | head -30`。
- 结果：命中集中在四处，**无任何生产 SoundPool 实例、无 BGM 播放实现**：
  - `app/src/main/java/io/legado/app/help/MediaHelp.kt:4` / `app/src/main/java/io/legado/app/help/MediaHelp.kt:5`：import `AudioManager` / `MediaPlayer`；`app/src/main/java/io/legado/app/help/MediaHelp.kt:37` `buildAudioFocusRequestCompat`（焦点请求构建，USAGE_MEDIA / CONTENT_TYPE_MUSIC）；`app/src/main/java/io/legado/app/help/MediaHelp.kt:54` `requestFocus`（焦点申请）；`app/src/main/java/io/legado/app/help/MediaHelp.kt:62` `playSilentSound`；`app/src/main/java/io/legado/app/help/MediaHelp.kt:65` `MediaPlayer.create(mContext, R.raw.silent_sound)` 起完即 release，`app/src/main/java/io/legado/app/help/MediaHelp.kt:66` 完成回调 release，`app/src/main/java/io/legado/app/help/MediaHelp.kt:67` start——仅为取音频焦点的静音占位。
  - `app/src/main/java/io/legado/app/help/gsyVideo/Exo2MediaPlayer.kt:24` / `app/src/main/java/io/legado/app/help/gsyVideo/Exo2MediaPlayer.kt:27` / `app/src/main/java/io/legado/app/help/gsyVideo/Exo2MediaPlayer.kt:86` / `app/src/main/java/io/legado/app/help/gsyVideo/Exo2MediaPlayer.kt:87` 与 `app/src/main/java/io/legado/app/help/gsyVideo/ExoPlayerManager.kt:5` / `app/src/main/java/io/legado/app/help/gsyVideo/ExoPlayerManager.kt:33` / `app/src/main/java/io/legado/app/help/gsyVideo/ExoPlayerManager.kt:44` / `app/src/main/java/io/legado/app/help/gsyVideo/ExoPlayerManager.kt:45`：GSY 视频封装族（Exo2 / IMediaPlayer），承担视频 / 弹幕播放，不承担 UI 配乐，D26 不复用其通道。
  - `app/src/main/java/io/legado/app/model/VideoPlay.kt:323` / `app/src/main/java/io/legado/app/model/VideoPlay.kt:385` / `app/src/main/java/io/legado/app/model/VideoPlay.kt:391` / `app/src/main/java/io/legado/app/model/VideoPlay.kt:401` / `app/src/main/java/io/legado/app/model/VideoPlay.kt:402`：视频播放模型回调，与配乐无关。
  - `app/src/main/java/io/legado/app/service/AudioPlayService.kt:11` import `AudioManager`；`app/src/main/java/io/legado/app/service/AudioPlayService.kt:73` 实现 `AudioManager.OnAudioFocusChangeListener`；`app/src/main/java/io/legado/app/service/AudioPlayService.kt:825` 耳机拔出广播；`app/src/main/java/io/legado/app/service/AudioPlayService.kt:89` 静态 `var isPlaying = false`；`app/src/main/java/io/legado/app/service/AudioPlayService.kt:538` `AudioPlayService.isPlaying = isPlaying` 回写——现役听书 / 朗读音频服务，携带 MediaSessionCompat 与 ExoPlayer 播放态。
- 命令：`grep -rn "SoundPool" app/src/main/java --include=*.kt | wc -l` → 实测 **2 条**，且均非实例：`app/src/main/java/io/legado/app/ui/config/b3/B3SettingGroups.kt:148` 与 `app/src/main/java/io/legado/app/ui/config/b3/B3SettingModels.kt:139` 的检索关键词串 `keywords = listOf("sound", "音效", "声音", "InkSoundPool")`，无 `SoundPool.Builder`、无池对象。
- 命令：`find app/src/main -type d -name "audio*"` → 实测两个目录：
  - `app/src/main/java/io/legado/app/help/audio/`：现役 `AudioCacheManager.kt`（15603 字节）、`AudioCachePolicy.kt`（5378 字节），朗读文件缓存族，与配乐播放无关。
  - `app/src/main/java/io/legado/app/ui/book/audio/`：现役 `AudioPlayActivity.kt`（23968 字节，听书播放页）、`AudioPlayBookResolver.kt`、`AudioPlayViewModel.kt`、`SliderPopup.kt` 与 `config/` 子目录，听书 UI 族。
- 命令：`find app/src/main -type d -path "*audio/bgm*"` → **零命中**；`find app/src/main -iname "*bgm*"` → 零命中（仅 `app/src/main/assets/map/campaigns/cn/xiao.json` 文件名含 xiao，是地图战役 JSON 数据，非音频资产）。
- 资产计数实测：`find app/src/main -type f \( -iname "*.mp3" -o -iname "*.ogg" -o -iname "*.wav" -o -iname "*.midi" -o -iname "*.mid" -o -iname "*.flac" \) | wc -l` → **1**；唯一文件 `app/src/main/res/raw/silent_sound.mp3`（`du -sb`＝2160 字节），为焦点占位静音音，**不是 CC0 配乐资产**；`app/src/main/assets/` 下音频文件 **0**。
- 命令：`grep -rln "BgmController\|class Bgm\|object Bgm" app/src/main/java --include=*.kt` → **零命中**（退出码 1），与 `docs/台账-19立项现状-2026-11-28.md:155` 记录一致。
- 偏好键现状：`app/src/main/java/io/legado/app/constant/PreferKey.kt:225` 既有音频相关键为 `audioPlayWakeLock`（听书唤醒锁），同文件其余音频键 `app/src/main/java/io/legado/app/constant/PreferKey.kt:258` / `app/src/main/java/io/legado/app/constant/PreferKey.kt:259` / `app/src/main/java/io/legado/app/constant/PreferKey.kt:260` 为跳过片头片尾与缓存目录；**无 BGM 模式 / 音效模式偏好键**。
- 图标现状：`app/src/main/res/drawable/` 下音频相关矢量图仅 `ic_audio_effects.xml`、`ic_audio_off.xml`、`ic_audio_on.xml`、`ic_music.xml`；**无 `ic_map_bgm_*` 族**（契约口径见 `docs/落文-模块契约索引.md:32`）。

### 1.2 「沙盘页喇叭三态」宿主定位（指不准即登记未验证）

- 规格口径：`docs/口径冻结-2026-11-24-15点后.md:69`（F-32）：沙盘页**右上角喇叭小图标**，三态 🔊 开（默认）/ 🔈 低音量 / 🔇 关，点一下切态，不放设置页里藏；`docs/落文-规格切片/切片-22-推演BGM.md:70` 同口径。
- 候选壳实测：
  - `app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:3`：文件头冻结注记——「F-73 冻结：本模块无具体规格，暂停扩写与新派单；须先出 ≥2 份候选规格→独立选型→再重做（审计 表四#6，U10 沙盘，待 D17 壳吸收后定去留）」；`app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:47` `SandboxScreenHost` 为对外组合函数；`app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:81` 至 `app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:90` 顶栏仅 `BasicText` 标题「春秋沙盘」对齐 TopStart；`app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:96` 剧场模式判定 `if (!interaction.theaterMode)`。全文件 grep `Icon / speaker / 喇叭 / bgm / volume` **无喇叭控件命中**。
  - `app/src/main/java/io/legado/app/ui/map/crossing/shell/CrossingShell.kt:76`：`CrossingCampaignShell` 组合函数；`app/src/main/java/io/legado/app/ui/map/crossing/shell/CrossingShell.kt:181` 顶栏 Row 仅标题与年代文字；全文件 grep `Icon / 喇叭 / speaker` **无喇叭控件命中**。
  - 接线闭环实测：`grep -rln "SandboxScreenHost" app/src/main/java --include=*.kt` 仅命中 `app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt` 自身；`grep -rln "ui.map.crossing" app/src/main/java --include=*.kt` 全部命中 crossing 模块内部文件；`grep -rln "ui.map.sandbox" app/src/main/java --include=*.kt` 命中 sandbox 内部与 replay 回放族。**两个推演壳在 main / Activity 级均无外部生产调用方**。
- 定位结论：**现役代码中未定位到规格所称「沙盘页」的生产可达宿主，亦无任何喇叭三态控件**；候选宿主为 `app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt`（U10 沙盘，F-73 冻结待 D17 壳吸收）与 `app/src/main/java/io/legado/app/ui/map/crossing/shell/CrossingShell.kt`（四渡赤水推演壳），真实挂载点待 D17 地图壳收口后核定，本路线不编路径、不代裁（见第八节未验证项 1）。

### 1.3 规格链路中间件现状

- F-31 链路（`docs/口径冻结-2026-11-24-15点后.md:68`）：`SimEngine.tick() → turnResult → AnimationController.animate() → BgmController.checkPhase(turnResult)`。
- 实测：`app/src/main/java/io/legado/app/help/sim/SimEngine.kt:323` `fun tick(): TurnResult` 在位；`app/src/main/java/io/legado/app/help/sim/SimEngine.kt:164` `data class TurnResult`；`app/src/main/java/io/legado/app/help/sim/SimEngine.kt:412` `runAll()`；`app/src/main/java/io/legado/app/help/sim/SimEngine.kt:423` `currentTurn()`；`app/src/main/java/io/legado/app/help/sim/SimEngine.kt:424` `history()`——引擎侧出口存在。
- 命令：`grep -rln "AnimationController" app/src/main/java --include=*.kt` → **零命中**；`BgmController` 零命中（1.1 节）。即链路三段中仅引擎首段在位，中间动画环节与末段 BGM 控制器均未落地。

### 1.4 现有资产来源表（CC0 来源登记）核查

- 命令：`grep -rln "VSCO\|FreePats\|MuseScore" docs/`；`grep -rn "来源表" docs/`。
- 结论：**仓内不存在独立的 CC0 音频来源登记表**。"来源表"仅作为待建要求散见：`docs/落文-规格切片/切片-22-推演BGM.md:79`（文件名 / 来源表落档，禁无源资产）、`docs/锚点/D26-BGM.md:32`（资产总量契约）、`docs/口径冻结-2026-11-24-15点后.md:82`（F-41 与 D27 共用 CC0 来源表）、`docs/落文-模块契约索引.md:222`（D27 行共用来源表）。
- 仓内既有资产台账为 `docs/落文-地理数据资产.md:1`（地理 / 地形 / 城池 / 史迹数据资产，长期资产），**与音频无关，不能充当音频 CC0 来源表**。
- 现有音频资产登记条数实测：**0 条**（唯一音频文件 `app/src/main/res/raw/silent_sound.mp3` 为系统焦点占位，非配乐 / 采样资产，不计入 CC0 登记）。

## 二、目标态（D26 落地后的唯一目标形态）

**单控制器收口的推演配乐通道：五阶段自动切轨 + 三态开关 + ducking 调度 + 用户音乐优先判定；与 D27 音效通道实例分离、与 ExoPlayer 音乐通道隔离；资产未到位前以静音占位 + 清单模板降级运行，不假装有声。**

1. 模块域：按 `docs/写码卡.md:67` W-030 文件域 `audio/bgm/**` 新建 D26 模块，承载 `BgmController`、BGM 播放池、三态状态位、ducking 调度、优先级判定与资产清单 / 占位兜底（落包路径与契约索引 `docs/落文-模块契约索引.md:221` `audio/`、D27 路线 `docs/路线-D27-全App音效.md:45` `help/audio/` 三处口径差异见第八节未验证项 9，写码单首访核定）。
2. 五阶段六路径：部署（回合 0 布阵）/ 行军（箭头移动中）/ 交战（遭遇触发）/ 战后胜 / 战后败 / 剧场收尾，各触发对应轨，无"同一首循环到底"（`docs/落文-规格切片/切片-22-推演BGM.md:76`；阶段表 docs/落文-规格切片/切片-22-推演BGM.md:17 至 docs/落文-规格切片/切片-22-推演BGM.md:21）。
3. ducking：音效帧 BGM 自动降到 30%（≤0.3），降压时间窗 ≤500ms，音效结束恢复 ≤800ms（`docs/落文-规格切片/切片-22-推演BGM.md:77`；参数表 `docs/锚点/D26-BGM.md:26`）。
4. 用户音乐优先：优先级＝用户音乐 > 推演 BGM > 无音乐；用户音乐在播时不打断、不启动 BGM，用户音乐停止后 BGM 可接管（`docs/落文-规格切片/切片-22-推演BGM.md:29` / `docs/落文-规格切片/切片-22-推演BGM.md:78`）。
5. 通道隔离：BGM 走 SoundPool 或 AAudio 直出，不进 ExoPlayer 队列，不复用 MediaSession / Player（`docs/落文-规格切片/切片-22-推演BGM.md:53` / `docs/落文-规格切片/切片-22-推演BGM.md:80`）。
6. 三态开关：沙盘页右上角喇叭，🔊 BGM 开（默认）/ 🔈 BGM 低音量 / 🔇 BGM 关，点一下切态，状态持久化（重启保留），三态均有 contentDescription（`docs/落文-规格切片/切片-22-推演BGM.md:70` / `docs/落文-规格切片/切片-22-推演BGM.md:81`；`docs/口径冻结-2026-11-24-15点后.md:69`）。
7. 资产合规：五段片段总时长 <60s，自编 MIDI + 公版 / CC0 采样合成（VSCO Community 管弦、FreePats 中国民乐、MuseScore 公版 MIDI 导出），不用完整古人录音；每段来源可溯、落档来源表（`docs/落文-规格切片/切片-22-推演BGM.md:35` / `docs/落文-规格切片/切片-22-推演BGM.md:45` / `docs/落文-规格切片/切片-22-推演BGM.md:47` / `docs/落文-规格切片/切片-22-推演BGM.md:79`）。
8. 兜底：资产缺失 / 解码失败 → 静默降级为「无 BGM 但有音效」，喇叭图标给弱提示，不崩不白屏（`docs/落文-规格切片/切片-22-推演BGM.md:82`；`docs/锚点/D26-BGM.md` 第四节兜底边界）。
9. 与 D27 的边界：共用音频资产管线与 CC0 来源表；开关与调用面不同，不合单（`docs/口径冻结-2026-11-24-15点后.md:82`）；BGM 走 `BgmController`，音效走 `InkSoundPool`，实例与调用面分离（`docs/落文-模块契约索引.md:33`）。

## 三、契约与数据模型（设计口径，不定函数级签名）

### 3.1 阶段枚举与六路径映射

- 阶段语义锁死（命名实现层自定，本路线不改语义）：
  - 部署 DEPLOY：回合 0 双方布阵；低沉鼓点 + 极淡号角长音；太鼓 · 古筝单音；开场 15s（`docs/落文-规格切片/切片-22-推演BGM.md:17`）。
  - 行军 MARCH：箭头移动中；逐渐加快的弦乐 + 马蹄节奏；琵琶轮指 · 二胡急促短弓；随回合持续（`docs/落文-规格切片/切片-22-推演BGM.md:18`）。
  - 交战 CLASH：遭遇触发；鼓面重击 + 弦乐骤停 0.5s → 急板重新进入；大鼓 · 镲 · 琵琶扫弦；交战场面 3-5s（`docs/落文-规格切片/切片-22-推演BGM.md:19`）。
  - 战后胜 POST_WIN：低音鼓渐慢渐弱 + 一声悠远箫音；箫 · 大提琴拨弦；收尾 8s（`docs/落文-规格切片/切片-22-推演BGM.md:20` 胜方分句）。
  - 战后败 POST_LOSE：弦乐骤停 → 寂静 2s → 单音琵琶低沉吟；琵琶 · 大提琴拨弦；收尾 8s（`docs/落文-规格切片/切片-22-推演BGM.md:20` 败方分句）。
  - 剧场收尾 FINALE：最后一回合结束、镜头拉远定格；鼓声彻底静，一声极长箫音渐弱到无；定格画面出现时音乐全静；箫 · 空；收束 6s（`docs/落文-规格切片/切片-22-推演BGM.md:21`）。
- 切轨判据由 `checkPhase(turnResult)` 比对当前阶段与上一阶段，阶段变化才切轨；回合内重复 tick 不反复重起同一段（避免同一轨被反复打断）。
- 战后胜 / 败是两条独立路径，不可合并为一条"战后轨"（判据 docs/落文-规格切片/切片-22-推演BGM.md:76 要求六条路径分别可达）。

### 3.2 三态状态位与持久化

- 三态语义（`docs/落文-规格切片/切片-22-推演BGM.md:70`）：
  - 🔊 ON：BGM 开（默认，首次安装无偏好文件时取 ON）。
  - 🔈 LOW：BGM 低音量（具体百分比原文未给，列第八节未验证项 5，禁自拟硬编码值）。
  - 🔇 OFF：BGM 关，不启新轨、已播轨停止。
- 持久化沿既有范式：新增 `PreferKey` 常量（`app/src/main/java/io/legado/app/constant/PreferKey.kt`），`AppConfig` 暴露只读属性 + setter，底层 SharedPreferences；参照 `app/src/main/java/io/legado/app/help/config/AppConfig.kt:53`（`getPrefInt(PreferKey.editTheme, 0)`）与 `app/src/main/java/io/legado/app/help/config/AppConfig.kt:57`（`clickActionTL` 范式）。三态存 `Int`，枚举映射在 BGM 控制器层收口。
- 键位独立：D26 BGM 三态与 D27 全局三态（`docs/落文-模块契约索引.md:33`）各用独立偏好键，不共用一个偏好；两处状态位的语义联动（如 D27 `MUTED` 时 BGM 不启）在控制器层收口，不互写对方存储。
- 进程重建：冷启动从偏好读回；偏好缺失回退 ON；配置变更（Activity 重建 / 主题切换）不重置状态位；重启保留（判据 docs/落文-规格切片/切片-22-推演BGM.md:81）。

### 3.3 资产键表与片段用途

- 五段片段（`docs/落文-规格切片/切片-22-推演BGM.md:39` 至 `docs/落文-规格切片/切片-22-推演BGM.md:43`）：
  - 鼓点低音节：部署 / 行军基底；自编 MIDI → 太鼓音色采样合成。
  - 琵琶扫弦急奏：交战爆发；自编 MIDI → 琵琶采样合成。
  - 箫声悠远：战后 / 收尾；自编 MIDI → 箫采样合成。
  - 二胡急促短弓：行军加速；自编 MIDI → 二胡采样合成。
  - 大提琴拨弦：败方收束；自编 MIDI → 弦乐采样合成。
- 采样音源全公版 / CC0：VSCO Community 管弦乐采样、FreePats 中国民乐采样、MuseScore 公版 MIDI 导出（`docs/落文-规格切片/切片-22-推演BGM.md:45`）；不用完整古人录音（`docs/落文-规格切片/切片-22-推演BGM.md:47`）。
- 资产键名实现层自定，但须在资产清单模板中逐条登记：片段键 / 用途阶段 / 来源采样 / 授权类型 / 时长 / 入库文件名 / 来源表条目号；禁无源资产（`docs/落文-规格切片/切片-22-推演BGM.md:79`）。

### 3.4 接线链路与触发出口

- 链路照 F-31（`docs/口径冻结-2026-11-24-15点后.md:68`）：`SimEngine.tick() → turnResult → AnimationController.animate() → BgmController.checkPhase(turnResult)`。
- 现役落点：`app/src/main/java/io/legado/app/help/sim/SimEngine.kt:323` `tick(): TurnResult` 为链路首段；中间 `AnimationController` 环节零命中（见 1.3），本路线只定 BGM 控制器在链路末段的订阅位，中间环节归属（新建 / 并入既有动画层）列第八节未验证项 2，不代裁。
- 链路出口动作（`docs/落文-规格切片/切片-22-推演BGM.md:61` 至 `docs/落文-规格切片/切片-22-推演BGM.md:63`）：
  - 遭遇触发 → `play(CLASH_SFX, priority=HIGH)` + 鼓点音量降到 0.3。
  - 一方溃退 → `crossfade(DRUM, 0, 800ms)` + `play(SOLO_XIAO)`。
  - 剧场结束 → `stopAll()` + `play(ENDING_XIAO)`。
- 命名 `CLASH_SFX` / `DRUM` / `SOLO_XIAO` / `ENDING_XIAO` 为规格链路代号，实现层映射到 3.3 资产键表；代号本身不直接当文件名。

### 3.5 优先级与音频焦点

- 优先级链：用户音乐 > 推演 BGM > 无音乐（`docs/落文-规格切片/切片-22-推演BGM.md:29`）。启播前先过优先级判定：用户音乐在播 → BGM 不启动、已在播的 BGM 让位；用户音乐停止后 BGM 可按当前阶段接管（判据 docs/落文-规格切片/切片-22-推演BGM.md:78，须给判定函数与用例）。
- 现役可参照的在播态：`app/src/main/java/io/legado/app/service/AudioPlayService.kt:89` 静态 `isPlaying`，`app/src/main/java/io/legado/app/service/AudioPlayService.kt:538` 随播放态回写；该服务是否即规格所称"落文音乐播放器"见第八节未验证项 3。外部系统音乐（其他 App）在播的判定手段现役代码无实现，路线只定"判定函数可注入、可替换观测源"，不锁死实现。
- 焦点纪律：BGM 不在用户音乐 / 朗读进行中申请独占音频焦点；失焦或系统静音兜底见第七节反例 4 与第八节未验证项 7。

### 3.6 通道隔离契约

- BGM 模块内 `grep -rn "MediaSession\|ExoPlayer\|Player"` 零复用命中（判据 docs/落文-规格切片/切片-22-推演BGM.md:80；`docs/锚点/D26-BGM.md:29`）；不复用 `app/src/main/java/io/legado/app/help/exoplayer/ExoPlayerHelper.kt:39` `object ExoPlayerHelper` 的播放器 / 缓存 / 媒体源链路。
- 选型二选一：SoundPool 或 AAudio（`docs/落文-规格切片/切片-22-推演BGM.md:53`）；规格给 SoundPool 的理由＝可同时播多片段 + 实时调音量（交战爆音立刻压鼓点），ExoPlayer 单轨不适合实时响应（`docs/口径冻结-2026-11-24-15点后.md:67`）。选型落死列第八节未验证项 4。
- 与 D27 池计数隔离：D27 `InkSoundPool` 持独立池（`docs/路线-D27-全App音效.md:59` 口径）；D26 BGM 池独立成例，全仓 `SoundPool.Builder` 计数白名单两处，须注释区分用途。

## 四、资产缺口与占位边界（单列硬约束：不许假装资产已有）

### 4.1 缺口实测

- 五段 BGM 资产当前 **0 条**入库（1.1 节资产计数实测）；无 `audio/bgm/` 目录；无 CC0 音频来源登记表（1.4 节）。
- 问题清单已登记阻塞：`docs/问题清单.md:160`——缺 BGM 资产授权，待一次性立项（资产清单 + 许可登记同 Tycho-2 台账纪律），不计入 D 区完成度分母；D27 音效池为代码类、零素材，不受此阻塞。
- 规格音源前提（`docs/口径冻结-2026-11-24-15点后.md:66`）：5 段自编 MIDI + 公版 / CC0 采样合成，总时长 <60s，不用完整古人录音；自编 MIDI 的音符 / 速度 / 调式原文未给（第八节未验证项 6）。

### 4.2 占位兜底方案

1. 静音占位：在 `audio/bgm/` 资产域内为五段键位各挂一条静音占位（极短静音帧或内存静音段），控制器查不到真实资产时走占位分支，不触发解码异常；占位文件不进 CC0 来源表的"成品资产"计数。
2. 资产清单模板：先于资产入库落一份五段清单（片段键 / 用途阶段 / 目标乐器 / 来源采样计划 / 授权类型 / 目标时长 / 入库文件名 / 来源表条目号 / 状态位＝占位 / 待入库）；模板体例对齐 `docs/落文-地理数据资产.md:1` 的长期资产台账纪律（只追加、不改名既有键），但表本体为音频域新建，不写进地理资产表。
3. 来源表登记位：与 D27 共用的 CC0 来源表当前未建（1.4 节）；本路线登记"待建表位"：每条真实资产入库前必须先在来源表登记来源 / 授权 / 文件名，再入 raw 资产目录；占位条目明确标"占位、非成品、不计授权"。
4. 降级链路：资产缺失 / 解码失败 → 静默降级为"无 BGM 但有音效"，喇叭图标给弱提示，不崩不白屏（`docs/落文-规格切片/切片-22-推演BGM.md:82`）；`play` / 切轨对缺失资产 no-op 不抛异常，记一条 warning。
5. 图标占位：`ic_map_bgm_*` 三态图标当前缺位（1.1 节）；占位期三态图标可临时复用既有 `ic_audio_*` 之外的中性占位，并在清单中登记待 D22 / D26 图标补位；最终 BGM 图标族按 `docs/落文-模块契约索引.md:32` 用 `ic_map_bgm_*`，禁与音效 `ic_audio_*` 共用。

### 4.3 占位状态下 DoD 可验 / 不可验清单

- 占位下**可静态或桩验**的 DoD 项：
  - 三态状态位读写与持久化、重启保留（判据 docs/落文-规格切片/切片-22-推演BGM.md:81，可用偏好桩验）。
  - 通道隔离：BGM 模块 grep 无 MediaSession / ExoPlayer / Player 复用（判据 docs/落文-规格切片/切片-22-推演BGM.md:80，静态可判）。
  - 链路骨架：`checkPhase(turnResult)` 六路径调度分支存在且可被测试桩驱动（判据 docs/落文-规格切片/切片-22-推演BGM.md:76 的"路径可达"骨架部分；听感部分不可验）。
  - 优先级判定函数与用例存在：用户音乐在播 → 不启动；停止后可接管（判据 docs/落文-规格切片/切片-22-推演BGM.md:78，桩观测源可验逻辑）。
  - 资产缺失降级：缺资产 / 解码失败不崩、不白屏、弱提示（判据 docs/落文-规格切片/切片-22-推演BGM.md:82，占位下即可验）。
  - 资产清单模板与来源表登记位落档（判据 docs/落文-规格切片/切片-22-推演BGM.md:79 的流程部分；真实授权链不可验）。
- 占位下**不可验**、须真实资产入库后复验的 DoD 项：
  - 五段真实曲目六路径触发的实际听感与"非一首循环到底"（判据 docs/落文-规格切片/切片-22-推演BGM.md:76 的音频部分）。
  - 五段资产总时长 <60s 的实测（判据 docs/落文-规格切片/切片-22-推演BGM.md:79，须真实文件时长求和）。
  - ducking 真实音量曲线：音效帧 ≤0.3、降压时间窗 ≤500ms、恢复 ≤800ms（判据 docs/落文-规格切片/切片-22-推演BGM.md:77，须真实发声帧与音量采样）。
  - 每段来源可溯的授权链完整性（判据 docs/落文-规格切片/切片-22-推演BGM.md:79，须真实采样来源 / 授权文本归档）。
  - 交战骤停 0.5s、败方寂静 2s、收尾箫音渐弱到无等时序细节（docs/落文-规格切片/切片-22-推演BGM.md:19 / docs/落文-规格切片/切片-22-推演BGM.md:20 / docs/落文-规格切片/切片-22-推演BGM.md:21，须真实音频帧核对）。
- 边界纪律：占位期上述不可验项在验收单中标"不可验（缺资产）"，不得以桩静音帧冒充实测通过；资产授权立项前不计入 D 区完成度分母（`docs/问题清单.md:160`）。

## 五、分步实施（先骨架后资产、先调用面后开关、最后隔离兜底）

> 各批写码单另派，本路线不定函数级签名；批序对齐 D27 路线分批口径（`docs/路线-D27-全App音效.md:140` 起），缺口项不砍功能凑绿。

### 批 0 · 控制器骨架与状态位（不挂真实资产）

- 内容：`BgmController` 单例壳（池占位 / 空资产表 / `checkPhase` 空实现 / 三态闸门）；阶段枚举与三态枚举；`PreferKey` 键位 + `AppConfig` 状态位与 setter；可注入测试桩（观测源 / 池 / 资产加载均可替换）。
- 判据预告：OFF 态 `checkPhase` 不触达底层池；无偏好读回默认 ON；新文件规模受控（债务棘轮口径）；无绕开控制器的分散播放调用。

### 批 1 · 资产管线与占位接入

- 内容：五段资产键表与清单模板；静音占位接入与逐条 `runCatching` 降级；来源表登记位（与 D27 共用表位）；缺失资产静默 no-op + warning 链路。
- 判据预告：五键占位逐个可达；缺资产路径不崩；清单模板含来源 / 授权 / 时长 / 文件名字段；占位条目不计 CC0 成品计数。

### 批 2 · 链路接线与六路径切轨

- 内容：`checkPhase(turnResult)` 消费 `SimEngine.tick()` 出口（`app/src/main/java/io/legado/app/help/sim/SimEngine.kt:323`）；部署 / 行军 / 交战 / 战后胜 / 战后败 / 收尾六路径分支；遭遇 / 溃退 / 剧场结束三出口动作接线（docs/落文-规格切片/切片-22-推演BGM.md:61 至 docs/落文-规格切片/切片-22-推演BGM.md:63）；中间 `AnimationController` 环节缺位的对接位按未验证项 2 处理。
- 判据预告：六路径桩驱动分别命中对应轨；阶段未变不重起同轨；战后胜 / 败不分流合并；无"同一首循环到底"分支。

### 批 3 · 三态开关落地

- 内容：沙盘页右上角喇叭按钮（宿主落点待第八节未验证项 1 核定）；三态循环切换；当前态展示与弱提示；contentDescription 三态齐全；持久化读写与重启保留；与 D27 全局三态的语义联动在控制器层收口。
- 判据预告：点一下切一态；状态持久化、重启保留；三态 contentDescription 在位；开关关时零发声；不新增设置页入口（F-32 `docs/口径冻结-2026-11-24-15点后.md:69`）。

### 批 4 · ducking / 优先级 / 通道隔离复核

- 内容：ducking 调度（音效帧降到 0.3、≤500ms 降压窗、≤800ms 恢复）；用户音乐在播判定函数与接管用例；通道隔离 grep 白名单复核；与 D27 音效通道联调（实例 / 调用面 / 图标族分离）；真实资产入库后回填时长 / 音量 / 授权实测；来源表归档。
- 判据预告：判据 docs/落文-规格切片/切片-22-推演BGM.md:76 至 docs/落文-规格切片/切片-22-推演BGM.md:82 七条全绿或如实标"不可验（缺资产）"；隔离 grep 零复用；与朗读 / 用户音乐并行不被扰；缺口回 F-73 流水线，不砍功能凑绿。

## 六、判据与验收口径（切片 7 条逐条映射）

- 判据 1（六路径可达，`docs/落文-规格切片/切片-22-推演BGM.md:76`）：回合 0 / 行军 / 交战 / 战后胜 / 战后败 / 收尾各触发对应轨，阶段切换无"同一首循环到底"。验收口径：桩驱动六路径计数断言 + 真实资产入库后听感复核；占位期只验骨架分支。
- 判据 2（ducking 可测，`docs/落文-规格切片/切片-22-推演BGM.md:77`）：音效帧 BGM 音量 ≤0.3；降压时间窗 ≤500ms，恢复 ≤800ms。验收口径：音量采样时间线断言；占位期不可验，真实资产帧入库后复测。
- 判据 3（用户音乐优先，`docs/落文-规格切片/切片-22-推演BGM.md:78`）：用户音乐在播时不启动 BGM（判定函数 + 用例存在）；用户音乐停止后 BGM 可接管。验收口径：观测源桩双用例（在播 / 停止）。
- 判据 4（资产时长与溯源，`docs/落文-规格切片/切片-22-推演BGM.md:79`）：五段总时长 <60s，每段来源可溯（文件名 / 来源表落档，禁无源资产）。验收口径：清单 + 来源表条目号 + 真实文件时长求和；占位期只验模板与登记位。
- 判据 5（通道隔离，`docs/落文-规格切片/切片-22-推演BGM.md:80`）：BGM 不进 ExoPlayer 队列；grep 证明无复用 MediaSession / Player。验收口径：模块目录 grep 白名单静态断言。
- 判据 6（三态开关，`docs/落文-规格切片/切片-22-推演BGM.md:81`）：三态开关在沙盘页右上角，点一下切，状态持久化（重启保留）；三态都有 contentDescription。验收口径：状态位读写断言 + 重启读回断言 + contentDescription 存在性断言；宿主组件落点随未验证项 1 核定。
- 判据 7（空态兜底，`docs/落文-规格切片/切片-22-推演BGM.md:82`）：资产缺失 / 解码失败 → 静默降级"无 BGM 但有音效"，喇叭图标弱提示，不崩不白屏。验收口径：缺资产 / 解码失败两条路径桩测。
- 验收单映射：W-030 对应验收单 V-030（`docs/写码卡.md:67`）；判据条数口径差异（切片 7 条 / 锚点卡 4 条 / 写码卡列 4 / 任务书述 9）见第八节未验证项 8 与第九节新发现问题 8，验收前须对齐。
- DoD 对照（`docs/台账-19立项现状-2026-11-28.md:154`）：五阶段可触发 / ducking 时间窗 ≤500ms / 用户音乐不打断 / 资产 <60s 可溯源 / 通道隔离 / 三态持久化 / 资产缺失降级不崩，逐条对应上述七判据。

## 七、风险与反例（二阶 / 三阶推演，必须推演不许略）

### 7.1 宿主未收口导致开关无处可挂（二阶，最强反例）

- 反例：D26 三态按钮按候选 `app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:47` 挂入 U10 沙盘壳，但该壳文件头 F-73 冻结（`app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:3`）且无生产调用方；D17 壳收口后壳体重组，按钮随废壳一起丢掉。
- 迂回：`BgmController` 与状态位不绑定具体宿主组件；开关按钮为可挂载的独立视图单元，宿主落点待 D17 地图壳收口核定后接入；控制器先以接口订阅阶段与状态，宿主替换不动播放逻辑。
- 三阶：若推演剧场最终并入 `PlaceMapActivity` 单壳（`docs/路线-D17-地图壳.md:23` 口径），BGM 生命周期须随壳 onResume / onPause 成对启停，不做跨页面常驻。

### 7.2 通道串用违反隔离契约（二阶）

- 反例：实现方复用 `app/src/main/java/io/legado/app/help/exoplayer/ExoPlayerHelper.kt:39` 的 ExoPlayer 链路播 BGM，图省事接现成媒体源 / 缓存。
- 迂回：判据 docs/落文-规格切片/切片-22-推演BGM.md:80 grep 白名单 + 评审双闸；BGM 只走 SoundPool / AAudio 直出；不复用 MediaSession、不挂 Player 队列；与 D27 `InkSoundPool` 池相互独立（`docs/落文-模块契约索引.md:33`）。
- 二阶连带：ExoPlayer 单轨不支持交战爆音实时压鼓点（`docs/口径冻结-2026-11-24-15点后.md:67`），串通道会直接破坏 ducking 实时性。

### 7.3 双轨状态漂移（二阶）

- 反例：BGM 三态与 D27 全局三态各存一份开关值，出现"底栏全响但沙盘 BGM 关"或反向漂移，两处视图互推事件总线。
- 迂回：两条独立偏好键，单写入口在配置层；联动语义（D27 全静时 BGM 不启）由控制器读双方状态收口，不各自缓存、不事件总线互推；参照 D27 双镜像同步口径（`docs/路线-D27-全App音效.md:109`）。

### 7.4 焦点抢占挤掉用户音乐 / 朗读（二阶）

- 反例：BGM 启播即申请 `AUDIOFOCUS_GAIN` 长独占焦点，把在播的用户音乐或朗读压停，违反 F-28 不打断原则。
- 迂回：启播前先过优先级判定（3.5 节）；焦点申请档位 / 退让策略随焦点变更复核；失焦时不发起可听播放；现役 `app/src/main/java/io/legado/app/help/MediaHelp.kt:37` / `app/src/main/java/io/legado/app/help/MediaHelp.kt:54` 焦点构建与申请为参照件，不扩作 BGM 长焦点通道。
- 三阶：若后续接入外部音乐 App 在播检测（MediaSession 监听 / 焦点变更回调），须重评估勿扰与耳机拔出（对照 `app/src/main/java/io/legado/app/service/AudioPlayService.kt:825` 广播口径）策略。

### 7.5 无源资产裸奔入库（二阶）

- 反例：五段采样未登记来源 / 授权即入 raw 目录，后期版权追溯无档；或引入完整古人录音片段。
- 迂回：来源表登记位先于资产入库（4.2 节）；每条资产落档文件名 / 来源 / 授权；完整古人录音禁入（`docs/落文-规格切片/切片-22-推演BGM.md:47`）；共用 D27 同一来源表（`docs/口径冻结-2026-11-24-15点后.md:82`）。

### 7.6 内存与长音模型（二阶 → 三阶）

- 反例：五段片段若按完整曲目长度入库，SoundPool 常驻解码 PCM 内存超预算；或低内存机型预加载拖慢首帧。
- 迂回：总时长 <60s 硬闸（`docs/落文-规格切片/切片-22-推演BGM.md:35`）；预加载集中在早期空闲段，触发期零解码；缺资产走占位不堆内存；若后续扩 >1s 氛围长段，SoundPool 模型需重估 AAudio / 分段方案（对照 D27 路线 `docs/路线-D27-全App音效.md:241` 三阶口径）。
- 三阶：BGM 片段增长后，流配额与音量层须与 D27 音效池分账，不共用流上限。

### 7.7 与 D27 ducking 方向混淆（二阶）

- 反例：D27 音效帧主动压 BGM 音量，或 D26 控制器自己播交战音效，两层职责倒置。
- 迂回：ducking 由 `BgmController` 执行（音效帧 BGM 降到 30%、恢复 ≤800ms）；交战"砰"等瞬时音效归 D27 `InkSoundPool.play(name)`；D27 路线 `docs/路线-D27-全App音效.md:218` 已互证"D27 不主动压 BGM 音量"。

### 7.8 维护成本（二阶）

- 收口一处：新阶段 / 新片段只需在资产键表登记 + 池内加载；换音色只换资产文件，不动调用面；测试桩可注入，单测不依赖真实音频硬件行为。
- 代价：来源表与 D27 共用，条目演进须向后兼容，禁止两侧各自往表里塞私有字段；控制器接口改动须跨沙盘 / 推演壳 / D27 联调回归。

## 八、未验证项（本单文档件未能闭环，如实登记，不自拟值）

1. **沙盘页喇叭宿主未定位**：现役代码无生产可达的"沙盘页"宿主，亦无喇叭控件；候选 `app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:47`（F-73 冻结）与 `app/src/main/java/io/legado/app/ui/map/crossing/shell/CrossingShell.kt:76` 均无外部调用方；真实挂载点待 D17 地图壳收口后核定。
2. **链路中间件缺位**：`AnimationController.animate()` 在 `app/src/main/java` 下 grep 零命中；F-31 链路中间环节是新建类还是并入既有动画层，规格未给，待写码单 / 裁决层确认。
3. **"落文音乐播放器"观测源未确认**：现役 `app/src/main/java/io/legado/app/service/AudioPlayService.kt:89` `isPlaying` 为听书 / 朗读服务态，规格 F-28 所称"落文播放器放古琴曲"是否对应此服务未证实；外部系统音乐在播判定手段现役无实现，观测源接口可注入但选型未定。
4. **SoundPool vs AAudio 选型未拍**：`docs/落文-规格切片/切片-22-推演BGM.md:53` 给二选一；本路线倾向 SoundPool（多片段并发 + 实时调音量，`docs/口径冻结-2026-11-24-15点后.md:67` 理由），最终选型待写码单核定，不在本单落死。
5. **🔈 低音量态具体百分比未给**：原文只写"低音量"，数值列 F-73，禁自拟。
6. **各片段 MIDI 音符 / 速度 / 调式未给**：五段编曲参数原文未给，列 F-73，禁编曲名与参数。
7. **音量流与系统静音行为未给**：跟随 STREAM_MUSIC 还是 STREAM_RINGER、系统静音 / 勿扰模式下 BGM 行为，切片-22 全文未提；推导兜底＝失焦 / 系统静音时不发起可听播放，正式口径待规格（同 `docs/锚点/D26-BGM.md` 第四节）。
8. **判据条数口径未对齐**：切片 7 条（docs/落文-规格切片/切片-22-推演BGM.md:76 至 docs/落文-规格切片/切片-22-推演BGM.md:82）、锚点卡 4 条（`docs/锚点/D26-BGM.md` 第三节）、写码卡 W-030 列 4（`docs/写码卡.md:67`）、任务书述 9 条；验收判据总数待裁决层对齐。
9. **模块落包路径三处不一**：写码卡 `audio/bgm/**`（`docs/写码卡.md:67`）、契约索引 `audio/`（`docs/落文-模块契约索引.md:221`）、D27 路线 `help/audio/`（`docs/路线-D27-全App音效.md:45`）；D26 包内路径待写码单首访核定。
10. **来源表本体未建**：共用 CC0 来源表在仓内无实体文件（1.4 节）；表结构 / 条目字段 / 与 Tycho-2 台账纪律的对齐方式待资产立项时定。
11. **门禁与实跑结论未出**：本单为文档件，未跑编译 / CI / 单测 / 专项 bench；`data_scripts/check-report-anchors.py` 在仓内不存在（实测 MISSING），对应自检跳过；onboarding / 锚点门禁结论归后续写码 / 验收单实跑回填。

## 九、新发现问题（写本路线时发现的规格 / 代码缺口，逐条带锚点）

1. **登记册锚点漂移**：`docs/台账-19立项现状-2026-11-28.md:154` 记 N-015 条目为 `docs/规格登记册.md:88`；实测 N-015（D26）行在 `docs/规格登记册.md:91`，`docs/规格登记册.md:88` 实为 N-012 现状缺陷修复行。台账锚点需回修。
2. **锚点卡契约索引锚点漂移**：`docs/锚点/D26-BGM.md:18` 引 `docs/落文-模块契约索引.md:210`；实测 D26 模块行在 `docs/落文-模块契约索引.md:221`，`docs/落文-模块契约索引.md:210` 为 U12 四渡赤水引擎行。锚点卡行号需回修。
3. **CC0 音频来源表未建**：`docs/口径冻结-2026-11-24-15点后.md:82`、`docs/落文-模块契约索引.md:222`、`docs/落文-规格切片/切片-22-推演BGM.md:79` 均称"共用来源表 / 来源表落档"，但仓内无该登记表；现有音频资产登记 0 条。表位须在资产立项时先建，否则判据 docs/落文-规格切片/切片-22-推演BGM.md:79 无落地承载。
4. **BGM 三态图标缺位**：`docs/落文-模块契约索引.md:32` 定 BGM 三态用 `ic_map_bgm_*`、音效用 `ic_audio_*`；实测 `app/src/main/res/drawable/` 仅 `ic_audio_effects.xml` / `ic_audio_off.xml` / `ic_audio_on.xml` / `ic_music.xml`，无 `ic_map_bgm_*` 族；图标补位需挂 D22 / D26 交接。
5. **链路中间件零命中**：F-31 链路 `docs/口径冻结-2026-11-24-15点后.md:68` 中的 `AnimationController.animate()` 在 `app/src/main/java` 下 grep 零命中；链路断一环，接线方案待补。
6. **推演宿主生产不可达**：`app/src/main/java/io/legado/app/ui/map/sandbox/` 与 `app/src/main/java/io/legado/app/ui/map/crossing/` 两族壳均无 main / Activity 级外部调用方（1.2 节实测）；BGM 触发点当前无现役生产宿主可挂，随 D17 壳收口才能闭环。
7. **写码卡 W-030 处于草案未接线态**：`docs/写码卡.md:3` 表首注记"草案层·未接线……禁作派单依据"，W-030 / V-030 尚未进队列 / 台账 / 门禁三件套；本路线引用其文件域与卡号仅作槽位登记，不构成派单依据。
8. **判据条数三处口径不一**：切片 7 条（`docs/落文-规格切片/切片-22-推演BGM.md:76` 至 `docs/落文-规格切片/切片-22-推演BGM.md:82`）、锚点卡 4 条（`docs/锚点/D26-BGM.md` 第三节）、写码卡 W-030 判据列 4（`docs/写码卡.md:67`）、任务书述 9 条；验收前须裁决统一。
9. **模块落包路径三处不一**：见第八节未验证项 9；`audio/bgm/**`（`docs/写码卡.md:67`）、`audio/`（`docs/落文-模块契约索引.md:221`）、`help/audio/`（`docs/路线-D27-全App音效.md:45`）需归一。
10. **设置页检索词残留与 D26 边界**：`app/src/main/java/io/legado/app/ui/config/b3/B3SettingGroups.kt:148` 与 `app/src/main/java/io/legado/app/ui/config/b3/B3SettingModels.kt:139` 关键词串含 `InkSoundPool` 检索词，系 D27 设置页占位残留；D26 三态按 F-32（`docs/口径冻结-2026-11-24-15点后.md:69`）不放设置页，接线时勿把 BGM 开关挂进该设置分组。

## 十、锚点清单（全路径 + 行号 + 落点说明）

- 规格 / 口径 / 台账类：
  - `docs/规格登记册.md:91`：N-015 / D26 登记行，`[已立项]`，DoD 摘要。
  - `docs/规格登记册.md:88`：N-012 行（台账误挂 D26 的实际落点，见第九节问题 1）。
  - `docs/口径冻结-2026-11-24-15点后.md:63`：F-26 五段阶段配乐。
  - `docs/口径冻结-2026-11-24-15点后.md:64`：F-27 不打断原则（降到 30% 硬要求）。
  - `docs/口径冻结-2026-11-24-15点后.md:65`：F-28 用户音乐优先。
  - `docs/口径冻结-2026-11-24-15点后.md:66`：F-29 音源合规（<60s，不用完整古人录音）。
  - `docs/口径冻结-2026-11-24-15点后.md:67`：F-30 通道隔离（SoundPool / AAudio，不混 ExoPlayer）。
  - `docs/口径冻结-2026-11-24-15点后.md:68`：F-31 接线链路与三出口动作。
  - `docs/口径冻结-2026-11-24-15点后.md:69`：F-32 沙盘页右上角三态，不放设置页。
  - `docs/口径冻结-2026-11-24-15点后.md:70`：F-33 D26 归属，不并入 D23/D24。
  - `docs/口径冻结-2026-11-24-15点后.md:82`：F-41 与 D27 共用管线与来源表，不合单。
  - `docs/台账-19立项现状-2026-11-28.md:152`：N-015 台账标题行。
  - `docs/台账-19立项现状-2026-11-28.md:154`：登记册状态与 DoD 七条。
  - `docs/台账-19立项现状-2026-11-28.md:155`：代码侧证据（BgmController 零命中 / 无资产目录 / 关键词串）。
  - `docs/台账-19立项现状-2026-11-28.md:156`：无 D26 验收单。
  - `docs/台账-19立项现状-2026-11-28.md:157`：未闭环缺口清单。
  - `docs/问题清单.md:160`：D26 行，🔴 未派，资产授权阻塞注记。
  - `docs/写码卡.md:3`：写码卡草案未接线总注记。
  - `docs/写码卡.md:67`：W-030 槽位，文件域 `audio/bgm/**`，锚点卡 / V-030。
  - `docs/写码卡.md:68`：W-031 D27 音效卡，前置依赖 W-030。
  - `docs/落文-模块契约索引.md:32`：v2.19 图标交叉口径（`ic_map_bgm_*` / `ic_audio_*` 禁共用）。
  - `docs/落文-模块契约索引.md:33`：v2.18 实例与调用面分离（BGM 走 BgmController，音效走 InkSoundPool）。
  - `docs/落文-模块契约索引.md:34`：v2.17 D26 五项契约摘要。
  - `docs/落文-模块契约索引.md:221`：D26 模块行（链路 / ducking / 优先级 / 通道 / 资产 / 三态 / 兜底）。
  - `docs/落文-模块契约索引.md:222`：D27 模块行（共用管线与来源表）。
  - `docs/路线-D27-全App音效.md:27`：D27 模块行回指。
  - `docs/路线-D27-全App音效.md:38`：D26 现状零命中记录。
  - `docs/路线-D27-全App音效.md:45`：音效模块域归属 `help/audio/`。
  - `docs/路线-D27-全App音效.md:59`：SoundPool.Builder 计数受控口径。
  - `docs/路线-D27-全App音效.md:109`：双镜像单源状态位同步口径。
  - `docs/路线-D27-全App音效.md:128`：FreePats 共用来源口径。
  - `docs/路线-D27-全App音效.md:137`：资产落档与禁无源资产。
  - `docs/路线-D27-全App音效.md:218`：ducking 由 BgmController 执行、D27 不压 BGM。
  - `docs/路线-D27-全App音效.md:241`：长音通道三阶重估口径。
  - `docs/验收-路线-D27-2026-11-29.md:7`：D27 验收 PASS 结论。
  - `docs/落文-地理数据资产.md:1`：既有地理资产台账（非音频，不可充当音频来源表）。
- 代码类：
  - `app/src/main/java/io/legado/app/help/MediaHelp.kt:13`：`object MediaHelp` 起点。
  - `app/src/main/java/io/legado/app/help/MediaHelp.kt:37`：`buildAudioFocusRequestCompat`。
  - `app/src/main/java/io/legado/app/help/MediaHelp.kt:54`：`requestFocus`。
  - `app/src/main/java/io/legado/app/help/MediaHelp.kt:62`：`playSilentSound`。
  - `app/src/main/java/io/legado/app/help/MediaHelp.kt:65`：静音占位 MediaPlayer.create。
  - `app/src/main/java/io/legado/app/help/sim/SimEngine.kt:164`：`data class TurnResult`。
  - `app/src/main/java/io/legado/app/help/sim/SimEngine.kt:323`：`fun tick(): TurnResult`。
  - `app/src/main/java/io/legado/app/help/sim/SimEngine.kt:412`：`runAll()`。
  - `app/src/main/java/io/legado/app/help/sim/SimEngine.kt:423`：`currentTurn()`。
  - `app/src/main/java/io/legado/app/help/sim/SimEngine.kt:424`：`history()`。
  - `app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:3`：U10 沙盘 F-73 冻结注记。
  - `app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:47`：`SandboxScreenHost` 组合函数。
  - `app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:81`：顶栏标题分支。
  - `app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:96`：剧场模式判定。
  - `app/src/main/java/io/legado/app/ui/map/crossing/shell/CrossingShell.kt:76`：`CrossingCampaignShell` 组合函数。
  - `app/src/main/java/io/legado/app/help/config/AppConfig.kt:53`：`getPrefInt` 偏好范式样例。
  - `app/src/main/java/io/legado/app/help/config/AppConfig.kt:57`：点击动作偏好范式样例。
  - `app/src/main/java/io/legado/app/utils/ToastUtils.kt:26`：`toastOnUi` 工具（D27 toast 复用参照；D26 三态提示是否用 toast 未在规格指定，见未验证项）。
  - `app/src/main/java/io/legado/app/constant/PreferKey.kt:225`：既有听书唤醒锁键位（无 BGM 模式键）。
  - `app/src/main/java/io/legado/app/service/AudioPlayService.kt:89`：静态 `isPlaying` 在播态。
  - `app/src/main/java/io/legado/app/service/AudioPlayService.kt:538`：播放态回写 `isPlaying`。
  - `app/src/main/java/io/legado/app/service/AudioPlayService.kt:825`：耳机拔出广播口径参照。
  - `app/src/main/java/io/legado/app/help/exoplayer/ExoPlayerHelper.kt:39`：`object ExoPlayerHelper`（隔离禁复用件）。
  - `app/src/main/java/io/legado/app/ui/config/b3/B3SettingGroups.kt:148`：D27 设置页占位检索关键词串。
  - `app/src/main/java/io/legado/app/ui/config/b3/B3SettingModels.kt:139`：同上关键词串模型侧。

## 十一、本单自检留痕

- 红线核对：未改任何既有代码 / 脚本 / 文档；未执行 git 写操作；未编译；仅新建 `docs/路线-D26-推演BGM.md`。
- 引文核对：本单引文均标仓内全路径 + 行号；规格引文逐字取自 `docs/落文-规格切片/切片-22-推演BGM.md` 与 `docs/口径冻结-2026-11-24-15点后.md`，现状引文逐字取自现役代码 grep / find 实测结果。
- 锚点核对：代码 / 台账锚点逐条 `sed -n` 核过落点；切片 / 锚点 / 原文目录按 g62 / g74 既有惯例不参与报告锚点判定，仍按全路径书写。
- 未覆盖项：本单为路线设计，函数签名 / 类名 / 选型细节留写码单；七条验收判据的机检实现（脚本 / 断言）由后续验收单落地，本单不代造门禁；资产授权立项前，占位下不可验项如实登记，不以桩冒充实测。
