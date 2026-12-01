# 锚点卡 · I 视觉色号违规存量清理（I1 / I2 / I3）

- 自身路径：docs/锚点/I视觉色号违规.md
- 关联报告：docs/修复-I视觉色号违规.md
- 仓库根：/home/user/Doubao/chats/38454122521460994/legado
- 基线 HEAD：c1eb4a91；本单未做 git add/commit/push，未跑 gradle/kotlinc/javac；观感验收待云端 CI + 真机。

## 一、判据回源（清单口径，逐字取自生成脚本）

- I1 原命令：`data_scripts/gen-issue-appendix.sh:38` — `grep -rlE '#(000000|FFFFFF|FF000000|FFFFFFFF)' "$R" --include=*.xml`
- I2 原命令：`data_scripts/gen-issue-appendix.sh:39` — `grep -rl 'linear-gradient\|<gradient' "$R" --include=*.xml`
- I3 原命令：`data_scripts/gen-issue-appendix.sh:40` — `grep -rE 'Color\.(Black|White)' "$UI" --include=*.kt`
- 清单位置：`docs/问题清单.md:247`（I1）、`:248`（I2）、`:249`（I3）。

## 二、既有色板令牌（本单只从这里取值，不新造色号）

XML 别名定义：`app/src/main/res/values/colors_ink.xml`
- `ink_bg_page` #F7F1E6（bg-page 绢帛纸白，:24）
- `ink_bg_surface` #EFE8D8（bg-surface 绢帛面，:25）
- `ink_text_primary` #1A1410（text-primary 墨，:26）
- `ink_divider` #141A1410（text-primary 8% 细分墨线，:31）
- `ink_bg_overlay` #731A1410（text-primary 45% 茶玻遮罩，:30）

Compose 令牌：
- `ChronoTokens.textPrimary` #F2EADB（黑底暖纸白，ChronoTokens.kt:25）
- `ChronoTokens.bgDeep` #12100D（深墨，ChronoTokens.kt:18）
- `LuowenSplash.glyphPaper` #F2EADB（黑底纸色，LuowenSplashTokens.kt:37）
- `CardTokens.ink` #1A1410（墨，CardTokens.kt:41）、`CardTokens.cardPaper` #F7F1E6（:38）

## 三、语义 → 令牌映射表

| 场景语义 | 旧值 | 新值令牌 | 依据 |
|---|---|---|---|
| 纸面墨线图标（描/填/tint） | #FF000000 / #000000 / #000 | `@color/ink_text_primary` | 12 色 token text-primary，纸面上的墨 |
| 深底图标/文字/镂空 | #FFFFFF / #ffffff / #FFFFFFFF / #FFF / #fff | `@color/ink_bg_page` | 12 色 token bg-page，暖调近白替代冷纯白 |
| 浅色菜单内图标/文字 | @color/white | `@color/ink_text_primary` | 浅底文字语义（view_read_menu 纸面） |
| 纯白卡片/弹窗底 | @color/white | `@color/ink_bg_surface` | 12 色 token bg-surface |
| 黑遮罩/scrim | #000000 系 | `@color/ink_bg_overlay` | 茶玻遮罩 token |
| 玻璃高光/浅边（Compsoe 深底） | Color.White | `ChronoTokens.textPrimary` | 暖纸白替代冷白 |
| 压暗黑层（Compose 深底） | Color.Black | `ChronoTokens.bgDeep` | 深墨替代纯黑 |
| 启动页云雾 | Color.White | `LuowenSplash.glyphPaper` | 黑底纸色 |
| 分享卡暗色底派生目标 | Color.Black | `CardTokens.ink` | 既有色板无更深派生令牌，墨即最深档 |

## 四、可测判据（证零）

- I1：`grep -rilE '#(000000|ffffff|ff000000|ffffffff)' app/src/main/res --include=*.xml` —— 剔除白名单后违规 0 文件。
- I2：`grep -rl 'linear-gradient\|<gradient' app/src/main/res --include=*.xml` —— 0 文件。
- I3：`grep -rE 'Color\.(Black|White)' app/src/main --include=*.kt` —— 0 处。
- 白名单 11 条（全透明 alpha=0 与 tools: 设计时属性），见报告「例外申请」节，检出脚本显式计入白名单，不偷漏。

## 五、边界与遗留

- 半透明黑/白 overlay（如 `#1F000000`、`#4DFFFFFF`）不在基线四字面量口径内，属 I4 Material 主题残留，本单不动。
- 夜间专属色板（深底亮色文字之外的夜间面/压影）随 I4 主题重做另立；本单夜间主文字暂借 bg-page 纸白。
- 本环境不能编译、不能真机看效果；通知栏剪影、旧视频/音频栈控制器、启动图标的实际观感待云端 CI + 真机核验。
