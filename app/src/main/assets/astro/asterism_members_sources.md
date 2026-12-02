# 星官成员出处表 `asterism_members_sources.md`

> 配套 `asterism_members.csv`，逐条登记每个星官成员星的古籍出处、现代身份锚点与
> 置信度。规格锚点：`docs/落文-规格切片/切片-26-星空天象层.md:209-232`（第九节）。

## 出处与置信度口径

1. 星官名目与成员位次取自公版古籍：《史记·天官书》卷二十七、《晋书·天文志》、
   《步天歌》；星官级出处回链 `asterisms.csv` 的 `source` 列（切片-26:222、224）。
2. 古籍只记宿名与位次，落到具体内置恒星用「拜耳字母 + 88 星座缩写」或佛氏编号双锚定，
   与 BSC5/HYG v44 裁剪表（mag ≤ 6.5）交叉核对；锚点身份见每条「锚点」列。
3. `confidence=high`：距星或亮星，双锚定无歧义，且与 `star_names.csv` 已登记中文名互证；
   `confidence=medium`：依现代星官复原研究定位的暗星/佛氏编号星，位次待校（切片-26:222）。
4. 许可边界：只处理已内置的 6.5 等 HYG/BSC5 裁剪表；不引入 mag > 6.5 恒星，不引入
   Tycho-2 派生数据（切片-26:213-215、219）。

## 三垣

### 紫微垣（`ziwei`）

- 古籍出处：《晋书·天文志》；《步天歌》紫微垣

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 北斗一（天枢） | 53905 | Alp UMa | high | 拜耳/佛氏锚定 Alp UMa（BSC5/HYG v44 交叉核对）；北斗距星；star_names.csv 互证「天枢」 |
| 北斗二（天璇） | 53754 | Bet UMa | high | 拜耳/佛氏锚定 Bet UMa（BSC5/HYG v44 交叉核对）；star_names.csv 互证「天璇」 |
| 北斗三（天玑） | 57828 | Gam UMa | high | 拜耳/佛氏锚定 Gam UMa（BSC5/HYG v44 交叉核对）；star_names.csv 互证「天玑」 |
| 北斗四（天权） | 59592 | Del UMa | high | 拜耳/佛氏锚定 Del UMa（BSC5/HYG v44 交叉核对）；star_names.csv 互证「天权」 |
| 北斗五（玉衡） | 62757 | Eps UMa | high | 拜耳/佛氏锚定 Eps UMa（BSC5/HYG v44 交叉核对）；star_names.csv 互证「玉衡」 |
| 北斗六（开阳） | 65173 | Zet UMa | high | 拜耳/佛氏锚定 Zet UMa（BSC5/HYG v44 交叉核对）；star_names.csv 互证「开阳」 |
| 北斗七（摇光） | 67088 | Eta UMa | high | 拜耳/佛氏锚定 Eta UMa（BSC5/HYG v44 交叉核对）；star_names.csv 互证「摇光」 |
| 辅（开阳伴） | 65272 | 80 UMa | medium | 拜耳/佛氏锚定 80 UMa（BSC5/HYG v44 交叉核对）；80 UMa；star_names.csv 互证「辅」 |
| 右枢 | 68537 | Alp Dra | high | 拜耳/佛氏锚定 Alp Dra（BSC5/HYG v44 交叉核对）；紫微右垣之首；star_names.csv 互证「右枢」 |

### 太微垣（`taiwei`）

- 古籍出处：《晋书·天文志》；《步天歌》太微垣

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 五帝座一 | 57459 | Bet Leo | high | 拜耳/佛氏锚定 Bet Leo（BSC5/HYG v44 交叉核对）；star_names.csv 互证「五帝座一」 |
| 东上相 | 61748 | Gam Vir | high | 拜耳/佛氏锚定 Gam Vir（BSC5/HYG v44 交叉核对）；太微左垣；star_names.csv 互证「东上相」 |
| 东次相 | 57584 | Bet Vir | medium | 拜耳/佛氏锚定 Bet Vir（BSC5/HYG v44 交叉核对）；β Vir；现代复原定位，位次待校 |
| 西次相 | 54718 | The Leo | medium | 拜耳/佛氏锚定 The Leo（BSC5/HYG v44 交叉核对）；θ Leo；现代复原定位，位次待校 |
| 西上相 | 54712 | Del Leo | medium | 拜耳/佛氏锚定 Del Leo（BSC5/HYG v44 交叉核对）；δ Leo；现代复原定位，位次待校 |
| 东次将 | 62890 | Del Vir | medium | 拜耳/佛氏锚定 Del Vir（BSC5/HYG v44 交叉核对）；δ Vir；现代复原定位，位次待校 |
| 西次将 | 63405 | Eps Vir | medium | 拜耳/佛氏锚定 Eps Vir（BSC5/HYG v44 交叉核对）；ε Vir；现代复原定位，位次待校 |
| 常陈一 | 62925 | Alp-2 CVn | high | 拜耳/佛氏锚定 Alp-2 CVn（BSC5/HYG v44 交叉核对）；star_names.csv 互证「常陈一」 |

### 天市垣（`tianshi`）

- 古籍出处：《晋书·天文志》；《步天歌》天市垣

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 帝座 | 84086 | Alp-1 Her | high | 拜耳/佛氏锚定 Alp-1 Her（BSC5/HYG v44 交叉核对）；天市垣帝座；star_names.csv 互证「帝座」 |
| 侯 | 85769 | Alp Oph | high | 拜耳/佛氏锚定 Alp Oph（BSC5/HYG v44 交叉核对）；天市垣候星；star_names.csv 互证「侯」 |
| 贯索四 | 76035 | Alp CrB | high | 拜耳/佛氏锚定 Alp CrB（BSC5/HYG v44 交叉核对）；天市垣贯索；star_names.csv 互证「贯索四」 |
| 宋 | 83755 | Eta Oph | medium | 拜耳/佛氏锚定 Eta Oph（BSC5/HYG v44 交叉核对）；η Oph（天市左垣）；现代复原定位，位次待校 |
| 魏 | 84121 | Del Her | medium | 拜耳/佛氏锚定 Del Her（BSC5/HYG v44 交叉核对）；δ Her（天市右垣）；现代复原定位，位次待校 |
| 赵 | 80571 | Bet Her | medium | 拜耳/佛氏锚定 Bet Her（BSC5/HYG v44 交叉核对）；β Her（天市右垣）；现代复原定位，位次待校 |

## 东方苍龙七宿

### 角宿（`jiao`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》角宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 角宿一 | 65269 | Alp Vir | high | 拜耳/佛氏锚定 Alp Vir（BSC5/HYG v44 交叉核对）；距星；star_names.csv 互证「角宿一」 |
| 角宿二 | 66040 | Zet Vir | high | 拜耳/佛氏锚定 Zet Vir（BSC5/HYG v44 交叉核对）；拜耳锚定 ζ Vir |

### 亢宿（`kang`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》亢宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 亢宿一 | 69205 | Kap Vir | medium | 拜耳/佛氏锚定 Kap Vir（BSC5/HYG v44 交叉核对）；κ Vir；现代复原定位，位次待校 |
| 亢宿二 | 69479 | Iot Vir | medium | 拜耳/佛氏锚定 Iot Vir（BSC5/HYG v44 交叉核对）；ι Vir；现代复原定位，位次待校 |
| 亢宿三 | 70532 | Phi Vir | medium | 拜耳/佛氏锚定 Phi Vir（BSC5/HYG v44 交叉核对）；φ Vir；现代复原定位，位次待校 |
| 亢宿四 | 69751 | Lam Vir | medium | 拜耳/佛氏锚定 Lam Vir（BSC5/HYG v44 交叉核对）；λ Vir；现代复原定位，位次待校 |

### 氐宿（`di`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》氐宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 氐宿一 | 72396 | Alp-2 Lib | high | 拜耳/佛氏锚定 Alp-2 Lib（BSC5/HYG v44 交叉核对）；α² Lib；距星 |
| 氐宿二 | 74164 | Iot-1 Lib | medium | 拜耳/佛氏锚定 Iot-1 Lib（BSC5/HYG v44 交叉核对）；ι¹ Lib；现代复原定位，位次待校 |
| 氐宿三 | 76100 | Gam Lib | medium | 拜耳/佛氏锚定 Gam Lib（BSC5/HYG v44 交叉核对）；γ Lib；现代复原定位，位次待校 |
| 氐宿四 | 74556 | Bet Lib | medium | 拜耳/佛氏锚定 Bet Lib（BSC5/HYG v44 交叉核对）；β Lib；现代复原定位，位次待校 |

### 房宿（`fang`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》房宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 房宿一 | 78029 | Pi Sco | high | 拜耳/佛氏锚定 Pi Sco（BSC5/HYG v44 交叉核对）；距星；star_names.csv 互证「房宿一」 |
| 房宿二 | 77868 | Rho Sco | high | 拜耳/佛氏锚定 Rho Sco（BSC5/HYG v44 交叉核对）；ρ Sco；star_names.csv 互证「房宿二」 |
| 房宿三 | 78165 | Del Sco | high | 拜耳/佛氏锚定 Del Sco（BSC5/HYG v44 交叉核对）；δ Sco；star_names.csv 互证「房宿三」 |
| 房宿四 | 78580 | Bet-1 Sco | high | 拜耳/佛氏锚定 Bet-1 Sco（BSC5/HYG v44 交叉核对）；β¹ Sco；star_names.csv 互证「房宿四」 |

未解成员（未认领 starId，不静默跳过）：

| 位次名 | 锚点 | 原因 | confidence |
| --- | --- | --- | --- |
| 钩钤一 | Sco（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |
| 钩钤二 | Sco（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |

### 心宿（`xin`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》心宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 心宿一 | 79870 | Sig Sco | high | 拜耳/佛氏锚定 Sig Sco（BSC5/HYG v44 交叉核对）；与 star_names.csv 中文名「房宿五」互证；σ Sco；距星 |
| 心宿二 | 80519 | Alp Sco | high | 拜耳/佛氏锚定 Alp Sco（BSC5/HYG v44 交叉核对）；α Sco 大火；star_names.csv 互证「心宿二」 |
| 心宿三 | 81020 | Tau Sco | medium | 拜耳/佛氏锚定 Tau Sco（BSC5/HYG v44 交叉核对）；τ Sco；现代复原定位，位次待校 |

### 尾宿（`wei`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》尾宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 尾宿一 | 82263 | Mu-1 Sco | medium | 拜耳/佛氏锚定 Mu-1 Sco（BSC5/HYG v44 交叉核对）；μ¹ Sco；现代复原定位，位次待校 |
| 尾宿二 | 82144 | Eps Sco | medium | 拜耳/佛氏锚定 Eps Sco（BSC5/HYG v44 交叉核对）；ε Sco；现代复原定位，位次待校 |
| 尾宿三 | 82477 | Zet-2 Sco | medium | 拜耳/佛氏锚定 Zet-2 Sco（BSC5/HYG v44 交叉核对）；ζ² Sco；现代复原定位，位次待校 |
| 尾宿四 | 83885 | Eta Sco | medium | 拜耳/佛氏锚定 Eta Sco（BSC5/HYG v44 交叉核对）；η Sco；现代复原定位，位次待校 |
| 尾宿五 | 85965 | The Sco | high | 拜耳/佛氏锚定 The Sco（BSC5/HYG v44 交叉核对）；θ Sco；star_names.csv 互证「尾宿五」 |
| 尾宿六 | 86804 | Iot-1 Sco | medium | 拜耳/佛氏锚定 Iot-1 Sco（BSC5/HYG v44 交叉核对）；ι¹ Sco；现代复原定位，位次待校 |
| 尾宿七 | 86403 | Kap Sco | medium | 拜耳/佛氏锚定 Kap Sco（BSC5/HYG v44 交叉核对）；κ Sco；现代复原定位，位次待校 |
| 尾宿八 | 85665 | Lam Sco | high | 拜耳/佛氏锚定 Lam Sco（BSC5/HYG v44 交叉核对）；λ Sco；star_names.csv 互证「尾宿八」 |
| 尾宿九 | 85436 | Ups Sco | high | 拜耳/佛氏锚定 Ups Sco（BSC5/HYG v44 交叉核对）；υ Sco；star_names.csv 互证「尾宿九」 |

### 箕宿（`ji`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》箕宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 箕宿一 | 88361 | Gam-2 Sgr | medium | 拜耳/佛氏锚定 Gam-2 Sgr（BSC5/HYG v44 交叉核对）；与 star_names.csv 中文名「斗宿一」互证；γ² Sgr；现代复原定位，位次待校 |
| 箕宿二 | 89653 | Del Sgr | medium | 拜耳/佛氏锚定 Del Sgr（BSC5/HYG v44 交叉核对）；与 star_names.csv 中文名「斗宿三」互证；δ Sgr；现代复原定位，位次待校 |
| 箕宿三 | 89906 | Eps Sgr | medium | 拜耳/佛氏锚定 Eps Sgr（BSC5/HYG v44 交叉核对）；与 star_names.csv 中文名「斗宿六」互证；ε Sgr；现代复原定位，位次待校 |
| 箕宿四 | 89364 | Eta Sgr | medium | 拜耳/佛氏锚定 Eta Sgr（BSC5/HYG v44 交叉核对）；η Sgr；现代复原定位，位次待校 |

## 北方玄武七宿

### 斗宿（`dou`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》斗宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 斗宿一 | 91754 | Phi Sgr | medium | 拜耳/佛氏锚定 Phi Sgr（BSC5/HYG v44 交叉核对）；φ Sgr；南斗距星；现代复原定位，位次待校 |
| 斗宿二 | 90217 | Lam Sgr | medium | 拜耳/佛氏锚定 Lam Sgr（BSC5/HYG v44 交叉核对）；与 star_names.csv 中文名「斗宿二」互证；λ Sgr；现代复原定位，位次待校 |
| 斗宿三 | 89064 | Mu Sgr | medium | 拜耳/佛氏锚定 Mu Sgr（BSC5/HYG v44 交叉核对）；μ Sgr；现代复原定位，位次待校 |
| 斗宿四 | 92564 | Sig Sgr | medium | 拜耳/佛氏锚定 Sig Sgr（BSC5/HYG v44 交叉核对）；与 star_names.csv 中文名「斗宿四」互证；σ Sgr；现代复原定位，位次待校 |
| 斗宿五 | 93569 | Tau Sgr | medium | 拜耳/佛氏锚定 Tau Sgr（BSC5/HYG v44 交叉核对）；τ Sgr；现代复原定位，位次待校 |
| 斗宿六 | 93213 | Zet Sgr | medium | 拜耳/佛氏锚定 Zet Sgr（BSC5/HYG v44 交叉核对）；与 star_names.csv 中文名「斗宿七」互证；ζ Sgr；现代复原定位，位次待校 |

### 牛宿（`niu`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》牛宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 牛宿一 | 100020 | Bet Cap | medium | 拜耳/佛氏锚定 Bet Cap（BSC5/HYG v44 交叉核对）；β Cap；距星；现代复原定位，位次待校 |
| 牛宿二 | 99743 | Alp-2 Cap | medium | 拜耳/佛氏锚定 Alp-2 Cap（BSC5/HYG v44 交叉核对）；α² Cap；现代复原定位，位次待校 |
| 牛宿三 | 99254 | Xi-2 Cap | medium | 拜耳/佛氏锚定 Xi-2 Cap（BSC5/HYG v44 交叉核对）；ξ² Cap；现代复原定位，位次待校 |
| 牛宿四 | 100555 | Pi Cap | medium | 拜耳/佛氏锚定 Pi Cap（BSC5/HYG v44 交叉核对）；π Cap；现代复原定位，位次待校 |
| 牛宿五 | 100797 | Omi Cap | medium | 拜耳/佛氏锚定 Omi Cap（BSC5/HYG v44 交叉核对）；ο Cap；现代复原定位，位次待校 |
| 牛宿六 | 100701 | Rho Cap | medium | 拜耳/佛氏锚定 Rho Cap（BSC5/HYG v44 交叉核对）；ρ Cap；现代复原定位，位次待校 |

### 女宿（`nv`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》女宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 女宿一 | 102287 | Eps Aqr | medium | 拜耳/佛氏锚定 Eps Aqr（BSC5/HYG v44 交叉核对）；ε Aqr；距星；现代复原定位，位次待校 |
| 女宿二 | 102714 | Mu Aqr | medium | 拜耳/佛氏锚定 Mu Aqr（BSC5/HYG v44 交叉核对）；μ Aqr；现代复原定位，位次待校 |
| 女宿三 | 102614 | 4 Aqr | medium | 拜耳/佛氏锚定 4 Aqr（BSC5/HYG v44 交叉核对）；4 Aqr（佛氏编号锚定），位次待校 |
| 女宿四 | 102293 | 3 Aqr | medium | 拜耳/佛氏锚定 3 Aqr（BSC5/HYG v44 交叉核对）；3 Aqr（佛氏编号锚定），位次待校 |

### 虚宿（`xu`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》虚宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 虚宿一 | 105936 | Bet Aqr | high | 拜耳/佛氏锚定 Bet Aqr（BSC5/HYG v44 交叉核对）；β Aqr；距星 |
| 虚宿二 | 104649 | Alp Equ | medium | 拜耳/佛氏锚定 Alp Equ（BSC5/HYG v44 交叉核对）；α Equ（小马座）；现代复原定位，位次待校 |

### 危宿（`wei2`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》危宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 危宿一 | 108728 | Alp Aqr | medium | 拜耳/佛氏锚定 Alp Aqr（BSC5/HYG v44 交叉核对）；α Aqr；现代复原定位，位次待校 |
| 危宿二 | 109081 | The Peg | medium | 拜耳/佛氏锚定 The Peg（BSC5/HYG v44 交叉核对）；θ Peg；现代复原定位，位次待校 |
| 危宿三 | 106972 | Eps Peg | high | 拜耳/佛氏锚定 Eps Peg（BSC5/HYG v44 交叉核对）；ε Peg；star_names.csv 互证「危宿三」 |

### 室宿（`shi`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》室宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 室宿一 | 113603 | Alp Peg | high | 拜耳/佛氏锚定 Alp Peg（BSC5/HYG v44 交叉核对）；α Peg；star_names.csv 互证「室宿一」 |
| 室宿二 | 113521 | Bet Peg | high | 拜耳/佛氏锚定 Bet Peg（BSC5/HYG v44 交叉核对）；β Peg；star_names.csv 互证「室宿二」 |

### 壁宿（`bi`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》壁宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 壁宿一 | 1065 | Gam Peg | high | 拜耳/佛氏锚定 Gam Peg（BSC5/HYG v44 交叉核对）；γ Peg；star_names.csv 互证「壁宿一」 |
| 壁宿二 | 676 | Alp And | high | 拜耳/佛氏锚定 Alp And（BSC5/HYG v44 交叉核对）；α And；star_names.csv 互证「壁宿二」 |

## 西方白虎七宿

### 奎宿（`kui`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》奎宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 奎宿一 | 4453 | Eta And | medium | 拜耳/佛氏锚定 Eta And（BSC5/HYG v44 交叉核对）；η And；现代复原定位，位次待校 |
| 奎宿二 | 3685 | Zet And | medium | 拜耳/佛氏锚定 Zet And（BSC5/HYG v44 交叉核对）；ζ And；现代复原定位，位次待校 |
| 奎宿三 | 3875 | 65 Psc | medium | 拜耳/佛氏锚定 65 Psc（BSC5/HYG v44 交叉核对）；65 Psc（佛氏编号锚定），位次待校 |
| 奎宿四 | 3025 | Eps And | medium | 拜耳/佛氏锚定 Eps And（BSC5/HYG v44 交叉核对）；ε And；现代复原定位，位次待校 |
| 奎宿五 | 3086 | Del And | medium | 拜耳/佛氏锚定 Del And（BSC5/HYG v44 交叉核对）；δ And；现代复原定位，位次待校 |
| 奎宿六 | 2906 | Pi And | medium | 拜耳/佛氏锚定 Pi And（BSC5/HYG v44 交叉核对）；π And；现代复原定位，位次待校 |
| 奎宿七 | 3871 | Nu And | medium | 拜耳/佛氏锚定 Nu And（BSC5/HYG v44 交叉核对）；ν And；现代复原定位，位次待校 |
| 奎宿八 | 4426 | Mu And | medium | 拜耳/佛氏锚定 Mu And（BSC5/HYG v44 交叉核对）；μ And；现代复原定位，位次待校 |
| 奎宿九 | 5436 | Bet And | high | 拜耳/佛氏锚定 Bet And（BSC5/HYG v44 交叉核对）；β And；star_names.csv 互证「奎宿九」 |
| 奎宿十 | 5165 | 76 Psc | medium | 拜耳/佛氏锚定 76 Psc（BSC5/HYG v44 交叉核对）；76 Psc（佛氏编号锚定），位次待校 |
| 奎宿十一 | 5574 | Tau Psc | medium | 拜耳/佛氏锚定 Tau Psc（BSC5/HYG v44 交叉核对）；τ Psc；现代复原定位，位次待校 |
| 奎宿十二 | 6301 | 91 Psc | medium | 拜耳/佛氏锚定 91 Psc（BSC5/HYG v44 交叉核对）；91 Psc（佛氏编号锚定），位次待校 |
| 奎宿十三 | 6179 | Ups Psc | medium | 拜耳/佛氏锚定 Ups Psc（BSC5/HYG v44 交叉核对）；υ Psc；现代复原定位，位次待校 |
| 奎宿十四 | 5730 | Phi Psc | medium | 拜耳/佛氏锚定 Phi Psc（BSC5/HYG v44 交叉核对）；φ Psc；现代复原定位，位次待校 |
| 奎宿十五 | 5559 | Chi Psc | medium | 拜耳/佛氏锚定 Chi Psc（BSC5/HYG v44 交叉核对）；χ Psc；现代复原定位，位次待校 |

未解成员（未认领 starId，不静默跳过）：

| 位次名 | 锚点 | 原因 | confidence |
| --- | --- | --- | --- |
| 奎宿十六 | Psi-1 Psc | 锚点歧义：2 颗同锚（id=5121,5122），不硬认领 | medium |

### 娄宿（`lou`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》娄宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 娄宿一 | 8884 | Bet Ari | high | 拜耳/佛氏锚定 Bet Ari（BSC5/HYG v44 交叉核对）；β Ari；star_names.csv 互证「娄宿一」 |
| 娄宿二 | 8813 | Gam-2 Ari | high | 拜耳/佛氏锚定 Gam-2 Ari（BSC5/HYG v44 交叉核对）；γ² Ari；star_names.csv 互证「娄宿二」 |
| 娄宿三 | 9861 | Alp Ari | high | 拜耳/佛氏锚定 Alp Ari（BSC5/HYG v44 交叉核对）；α Ari；star_names.csv 互证「娄宿三」 |

### 胃宿（`wei3`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》胃宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 胃宿一 | 12686 | 35 Ari | medium | 拜耳/佛氏锚定 35 Ari（BSC5/HYG v44 交叉核对）；35 Ari（佛氏编号锚定），位次待校 |
| 胃宿二 | 13028 | 39 Ari | medium | 拜耳/佛氏锚定 39 Ari（BSC5/HYG v44 交叉核对）；39 Ari（佛氏编号锚定），位次待校 |
| 胃宿三 | 13176 | 41 Ari | medium | 拜耳/佛氏锚定 41 Ari（BSC5/HYG v44 交叉核对）；41 Ari（佛氏编号锚定），位次待校 |

### 昴宿（`mao`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》昴宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 昴宿一 | 17457 | 17 Tau | medium | 拜耳/佛氏锚定 17 Tau（BSC5/HYG v44 交叉核对）；17 Tau（昴星团，佛氏编号锚定），位次待校 |
| 昴宿二 | 17489 | 19 Tau | medium | 拜耳/佛氏锚定 19 Tau（BSC5/HYG v44 交叉核对）；19 Tau（佛氏编号锚定），位次待校 |
| 昴宿三 | 17532 | 20 Tau | medium | 拜耳/佛氏锚定 20 Tau（BSC5/HYG v44 交叉核对）；20 Tau（佛氏编号锚定），位次待校 |
| 昴宿四 | 17566 | 23 Tau | medium | 拜耳/佛氏锚定 23 Tau（BSC5/HYG v44 交叉核对）；23 Tau（佛氏编号锚定），位次待校 |
| 昴宿五 | 17805 | 27 Tau | medium | 拜耳/佛氏锚定 27 Tau（BSC5/HYG v44 交叉核对）；27 Tau（佛氏编号锚定），位次待校 |
| 昴宿六 | 17661 | Eta Tau | high | 拜耳/佛氏锚定 Eta Tau（BSC5/HYG v44 交叉核对）；η Tau；star_names.csv 互证「昴宿六」 |
| 昴宿七 | 17809 | 28 Tau | medium | 拜耳/佛氏锚定 28 Tau（BSC5/HYG v44 交叉核对）；28 Tau（佛氏编号锚定），位次待校 |

### 毕宿（`bi2`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》毕宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 毕宿一 | 20837 | Eps Tau | medium | 拜耳/佛氏锚定 Eps Tau（BSC5/HYG v44 交叉核对）；ε Tau；现代复原定位，位次待校 |
| 毕宿二 | 20597 | Del-3 Tau | medium | 拜耳/佛氏锚定 Del-3 Tau（BSC5/HYG v44 交叉核对）；δ³ Tau；现代复原定位，位次待校 |
| 毕宿三 | 20405 | Del-1 Tau | medium | 拜耳/佛氏锚定 Del-1 Tau（BSC5/HYG v44 交叉核对）；δ¹ Tau；现代复原定位，位次待校 |
| 毕宿四 | 20155 | Gam Tau | medium | 拜耳/佛氏锚定 Gam Tau（BSC5/HYG v44 交叉核对）；γ Tau；现代复原定位，位次待校 |
| 毕宿五 | 21368 | Alp Tau | high | 拜耳/佛氏锚定 Alp Tau（BSC5/HYG v44 交叉核对）；α Taurus 毕宿五；star_names.csv 互证 |
| 毕宿六 | 20842 | The-2 Tau | medium | 拜耳/佛氏锚定 The-2 Tau（BSC5/HYG v44 交叉核对）；θ² Tau；现代复原定位，位次待校 |
| 毕宿七 | 20661 | 71 Tau | medium | 拜耳/佛氏锚定 71 Tau（BSC5/HYG v44 交叉核对）；71 Tau（佛氏编号锚定），位次待校 |
| 毕宿八 | 18677 | Lam Tau | medium | 拜耳/佛氏锚定 Lam Tau（BSC5/HYG v44 交叉核对）；λ Tau；现代复原定位，位次待校 |

### 觜宿（`zi`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》觜宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 觜宿一 | 26142 | Lam Ori | high | 拜耳/佛氏锚定 Lam Ori（BSC5/HYG v44 交叉核对）；λ Ori；star_names.csv 互证「觜宿一」 |
| 觜宿二 | 26111 | Phi-1 Ori | medium | 拜耳/佛氏锚定 Phi-1 Ori（BSC5/HYG v44 交叉核对）；φ¹ Ori；现代复原定位，位次待校 |
| 觜宿三 | 26301 | Phi-2 Ori | medium | 拜耳/佛氏锚定 Phi-2 Ori（BSC5/HYG v44 交叉核对）；φ² Ori；现代复原定位，位次待校 |

### 参宿（`shen`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》参宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 参宿一 | 26662 | Zet Ori | high | 拜耳/佛氏锚定 Zet Ori（BSC5/HYG v44 交叉核对）；ζ Ori 腰带；star_names.csv 互证「参宿一」 |
| 参宿二 | 26246 | Eps Ori | high | 拜耳/佛氏锚定 Eps Ori（BSC5/HYG v44 交叉核对）；ε Ori 腰带；star_names.csv 互证「参宿二」 |
| 参宿三 | 25865 | Del Ori | high | 拜耳/佛氏锚定 Del Ori（BSC5/HYG v44 交叉核对）；δ Ori 腰带；star_names.csv 互证「参宿三」 |
| 参宿四 | 27919 | Alp Ori | high | 拜耳/佛氏锚定 Alp Ori（BSC5/HYG v44 交叉核对）；α Ori；star_names.csv 互证「参宿四」 |
| 参宿五 | 25273 | Gam Ori | high | 拜耳/佛氏锚定 Gam Ori（BSC5/HYG v44 交叉核对）；γ Ori；star_names.csv 互证「参宿五」 |
| 参宿六 | 27298 | Kap Ori | high | 拜耳/佛氏锚定 Kap Ori（BSC5/HYG v44 交叉核对）；κ Ori；star_names.csv 互证「参宿六」 |
| 参宿七 | 24378 | Bet Ori | high | 拜耳/佛氏锚定 Bet Ori（BSC5/HYG v44 交叉核对）；β Ori；star_names.csv 互证「参宿七」 |

## 南方朱雀七宿

### 井宿（`jing`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》井宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 井宿一 | 30270 | Mu Gem | high | 拜耳/佛氏锚定 Mu Gem（BSC5/HYG v44 交叉核对）；μ Gem；star_names.csv 互证「井宿一」 |
| 井宿二 | 30810 | Nu Gem | medium | 拜耳/佛氏锚定 Nu Gem（BSC5/HYG v44 交叉核对）；ν Gem；现代复原定位，位次待校 |
| 井宿三 | 31601 | Gam Gem | medium | 拜耳/佛氏锚定 Gam Gem（BSC5/HYG v44 交叉核对）；与 star_names.csv 中文名「井宿七」互证；γ Gem；现代复原定位，位次待校 |
| 井宿四 | 32276 | Xi Gem | medium | 拜耳/佛氏锚定 Xi Gem（BSC5/HYG v44 交叉核对）；ξ Gem；现代复原定位，位次待校 |
| 井宿五 | 32161 | Eps Gem | medium | 拜耳/佛氏锚定 Eps Gem（BSC5/HYG v44 交叉核对）；与 star_names.csv 中文名「井宿三」互证；ε Gem；现代复原定位，位次待校 |
| 井宿六 | 32834 | 36 Gem | medium | 拜耳/佛氏锚定 36 Gem（BSC5/HYG v44 交叉核对）；36 Gem（佛氏编号锚定），位次待校 |
| 井宿七 | 34000 | Zet Gem | medium | 拜耳/佛氏锚定 Zet Gem（BSC5/HYG v44 交叉核对）；ζ Gem；现代复原定位，位次待校 |
| 井宿八 | 35253 | Lam Gem | medium | 拜耳/佛氏锚定 Lam Gem（BSC5/HYG v44 交叉核对）；λ Gem；现代复原定位，位次待校 |

### 鬼宿（`gui`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》鬼宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 鬼宿一 | 41704 | The Cnc | medium | 拜耳/佛氏锚定 The Cnc（BSC5/HYG v44 交叉核对）；θ Cnc；现代复原定位，位次待校 |
| 鬼宿二 | 41790 | Eta Cnc | medium | 拜耳/佛氏锚定 Eta Cnc（BSC5/HYG v44 交叉核对）；η Cnc；现代复原定位，位次待校 |
| 鬼宿三 | 42687 | Gam Cnc | medium | 拜耳/佛氏锚定 Gam Cnc（BSC5/HYG v44 交叉核对）；γ Cnc；现代复原定位，位次待校 |
| 鬼宿四 | 42792 | Del Cnc | medium | 拜耳/佛氏锚定 Del Cnc（BSC5/HYG v44 交叉核对）；δ Cnc；现代复原定位，位次待校 |

### 柳宿（`liu`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》柳宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 柳宿一 | 42195 | Del Hya | medium | 拜耳/佛氏锚定 Del Hya（BSC5/HYG v44 交叉核对）；δ Hya；现代复原定位，位次待校 |
| 柳宿二 | 42283 | Sig Hya | medium | 拜耳/佛氏锚定 Sig Hya（BSC5/HYG v44 交叉核对）；σ Hya；现代复原定位，位次待校 |
| 柳宿三 | 42680 | Eta Hya | medium | 拜耳/佛氏锚定 Eta Hya（BSC5/HYG v44 交叉核对）；η Hya；现代复原定位，位次待校 |
| 柳宿四 | 43113 | Rho Hya | medium | 拜耳/佛氏锚定 Rho Hya（BSC5/HYG v44 交叉核对）；ρ Hya；现代复原定位，位次待校 |
| 柳宿五 | 42990 | Eps Hya | medium | 拜耳/佛氏锚定 Eps Hya（BSC5/HYG v44 交叉核对）；ε Hya；现代复原定位，位次待校 |
| 柳宿六 | 43689 | Zet Hya | medium | 拜耳/佛氏锚定 Zet Hya（BSC5/HYG v44 交叉核对）；ζ Hya；现代复原定位，位次待校 |
| 柳宿七 | 44531 | Ome Hya | medium | 拜耳/佛氏锚定 Ome Hya（BSC5/HYG v44 交叉核对）；ω Hya；现代复原定位，位次待校 |
| 柳宿八 | 45204 | The Hya | medium | 拜耳/佛氏锚定 The Hya（BSC5/HYG v44 交叉核对）；θ Hya；现代复原定位，位次待校 |

### 星宿（`xing`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》星宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 星宿一 | 46259 | Alp Hya | high | 拜耳/佛氏锚定 Alp Hya（BSC5/HYG v44 交叉核对）；α Hya；star_names.csv 互证「星宿一」 |
| 星宿二 | 46376 | Tau-1 Hya | medium | 拜耳/佛氏锚定 Tau-1 Hya（BSC5/HYG v44 交叉核对）；τ¹ Hya；现代复原定位，位次待校 |
| 星宿三 | 46643 | Tau-2 Hya | medium | 拜耳/佛氏锚定 Tau-2 Hya（BSC5/HYG v44 交叉核对）；τ² Hya；现代复原定位，位次待校 |
| 星宿四 | 47297 | Iot Hya | medium | 拜耳/佛氏锚定 Iot Hya（BSC5/HYG v44 交叉核对）；ι Hya；现代复原定位，位次待校 |
| 星宿五 | 45679 | 27 Hya | medium | 拜耳/佛氏锚定 27 Hya（BSC5/HYG v44 交叉核对）；27 Hya（佛氏编号锚定），位次待校 |
| 星宿六 | 45620 | 26 Hya | medium | 拜耳/佛氏锚定 26 Hya（BSC5/HYG v44 交叉核对）；26 Hya（佛氏编号锚定），位次待校 |

未解成员（未认领 starId，不静默跳过）：

| 位次名 | 锚点 | 原因 | confidence |
| --- | --- | --- | --- |
| 星宿七 | 25 Hya | 锚点在 6.5 等内置表中未收录（mag>6.5 或缺录） | medium |

### 张宿（`zhang`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》张宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 张宿一 | 48219 | Ups-1 Hya | medium | 拜耳/佛氏锚定 Ups-1 Hya（BSC5/HYG v44 交叉核对）；υ¹ Hya；现代复原定位，位次待校 |
| 张宿二 | 49700 | Lam Hya | medium | 拜耳/佛氏锚定 Lam Hya（BSC5/HYG v44 交叉核对）；λ Hya；现代复原定位，位次待校 |
| 张宿三 | 50924 | Mu Hya | medium | 拜耳/佛氏锚定 Mu Hya（BSC5/HYG v44 交叉核对）；μ Hya；现代复原定位，位次待校 |

未解成员（未认领 starId，不静默跳过）：

| 位次名 | 锚点 | 原因 | confidence |
| --- | --- | --- | --- |
| 张宿四 | Hya（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |
| 张宿五 | Hya（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |
| 张宿六 | Hya（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |

### 翼宿（`yi`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》翼宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 翼宿一 | 53584 | Alp Crt | medium | 拜耳/佛氏锚定 Alp Crt（BSC5/HYG v44 交叉核对）；α Crt；现代复原定位，位次待校 |
| 翼宿二 | 55539 | Gam Crt | medium | 拜耳/佛氏锚定 Gam Crt（BSC5/HYG v44 交叉核对）；γ Crt；现代复原定位，位次待校 |
| 翼宿三 | 57111 | Zet Crt | medium | 拜耳/佛氏锚定 Zet Crt（BSC5/HYG v44 交叉核对）；ζ Crt；现代复原定位，位次待校 |
| 翼宿四 | 55433 | Lam Crt | medium | 拜耳/佛氏锚定 Lam Crt（BSC5/HYG v44 交叉核对）；λ Crt；现代复原定位，位次待校 |
| 翼宿五 | 52789 | Nu Hya | medium | 拜耳/佛氏锚定 Nu Hya（BSC5/HYG v44 交叉核对）；ν Hya；现代复原定位，位次待校 |
| 翼宿六 | 58014 | Eta Crt | medium | 拜耳/佛氏锚定 Eta Crt（BSC5/HYG v44 交叉核对）；η Crt；现代复原定位，位次待校 |

未解成员（未认领 starId，不静默跳过）：

| 位次名 | 锚点 | 原因 | confidence |
| --- | --- | --- | --- |
| 翼宿七 | Crt（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |
| 翼宿八 | Crt（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |
| 翼宿九 | Hya（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |
| 翼宿十 | Hya（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |
| 翼宿十一 | Crt（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |
| 翼宿十二 | Crt（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |
| 翼宿十三 | Hya（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |
| 翼宿十四 | Hya（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |
| 翼宿十五 | Crt（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |
| 翼宿十六 | Crt（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |
| 翼宿十七 | Hya（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |
| 翼宿十八 | Hya（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |
| 翼宿十九 | Crt（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |
| 翼宿二十 | Hya（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |
| 翼宿廿一 | Hya（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |
| 翼宿廿二 | Hya（无锚点） | 传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订 | medium |

### 轸宿（`zhen`）

- 古籍出处：《史记·天官书》卷二十七；《步天歌》轸宿

| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |
| --- | --- | --- | --- | --- |
| 轸宿一 | 59621 | Gam Crv | high | 拜耳/佛氏锚定 Gam Crv（BSC5/HYG v44 交叉核对）；γ Crv；star_names.csv 互证「轸宿一」 |
| 轸宿二 | 59134 | Eps Crv | medium | 拜耳/佛氏锚定 Eps Crv（BSC5/HYG v44 交叉核对）；ε Crv；现代复原定位，位次待校 |
| 轸宿三 | 60776 | Del Crv | high | 拜耳/佛氏锚定 Del Crv（BSC5/HYG v44 交叉核对）；δ Crv；star_names.csv 互证「轸宿三」 |
| 轸宿四 | 61166 | Bet Crv | high | 拜耳/佛氏锚定 Bet Crv（BSC5/HYG v44 交叉核对）；β Crv；star_names.csv 互证「轸宿四」 |
| 轸宿五 | 59020 | Alp Crv | medium | 拜耳/佛氏锚定 Alp Crv（BSC5/HYG v44 交叉核对）；α Crv（左辖/右辖）；star_names.csv 互证「轸宿五」 |

