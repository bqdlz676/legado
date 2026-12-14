# PixelVerify 入库 golden 基线目录

本目录是 Paparazzi verify 模式读取的 golden 帧目录（`paparazzi.snapshot.dir/images/`）。
只登记书架域 + 阅读域各 2 帧，共 4 张；其它既有截图帧不在本门管辖范围。

## 基线帧清单（唯一事实源：`screenshot/pixel-baseline.json`）

| 域 | 测试类 | 方法 | golden 文件名 |
| --- | --- | --- | --- |
| 书架 | BookshelfSnapshotTest | bookshelfContent | `io.legado.app.ci.screenshot_BookshelfSnapshotTest_bookshelfContent.png` |
| 书架 | BookshelfSnapshotTest | bookshelfEmpty | `io.legado.app.ci.screenshot_BookshelfSnapshotTest_bookshelfEmpty.png` |
| 阅读 | ReaderSnapshotPartA | readerBodyPage | `io.legado.app.ci.screenshot_ReaderSnapshotPartA_readerBodyPage.png` |
| 阅读 | ReaderSnapshotPartA | readerCatalog | `io.legado.app.ci.screenshot_ReaderSnapshotPartA_readerCatalog.png` |

文件名口径：Paparazzi `Snapshot.toFileName` = `<packageName>_<ClassName>_<methodName>.png`，
包名内点号保留（与 `screenshot/build/outputs/screenshots/` 实际落盘名一致）。

## 阈值（理由见 `screenshot/pixel-baseline.json` thresholdRationale）

- 单通道容差：R/G/B/A 绝对差 ≤ 8/255 视为相等；
- 变化像素占比上限：1.0%；超出 FAIL；
- 区域定位：4×6 网格，单元变化占比 > 0.5% 点名热区。

## Bootstrap（首批 golden 入库步骤）

本地禁编译禁渲染，首批 PNG 由 CI PixelVerify 车道产出后入库：

1. 在 PixelVerify 车道跑 record（workflow `pixel-verify.yml` 的 Record 步骤），4 帧落到本目录；
2. 核对帧内容与尺寸（NEXUS_5，1080×1920），把 4 张 PNG 提交回本目录；
3. 回填 `screenshot/pixel-baseline.json` 内各帧的 width / height / sha256 / bytes；
4. 后续 verify 车道即对照本目录 golden 比对；画面经评审确认要更新时，重新 record 并提交替换。

## 注意

- 不要把其它域（壳 / 卡片 / 组件 / 地图等）的帧提交到本目录；
- record 车道（`screenshot.yml`）每次会清空并重建 `snapshots/`，入库 golden 以 Git 提交为准；
- golden 缺失时 verify 与外置门 fail-closed，不允许拿本轮渲染帧自比自过。
