#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""职官 / 刑律 / 礼制 / 服饰 / 兵制 / 选举六张制度实体表抽取器（2026-12-03）。

产物（列口径沿用名物表 7 列：name alias kind gloss book line confidence）：
  app/src/main/assets/entity/office.tsv            职官
  app/src/main/assets/entity/office_unresolved.tsv
  app/src/main/assets/entity/statute.tsv           刑律
  app/src/main/assets/entity/statute_unresolved.tsv
  app/src/main/assets/entity/rites.tsv             礼制（祭祀/朝仪/婚丧/军礼/宾礼）
  app/src/main/assets/entity/rites_unresolved.tsv
  app/src/main/assets/entity/costume.tsv           服饰（冠/衣/裳/履/佩/发饰）
  app/src/main/assets/entity/costume_unresolved.tsv
  app/src/main/assets/entity/military_system.tsv    兵制（征兵/府兵/卫所/募兵/军阶/军需）
  app/src/main/assets/entity/military_system_unresolved.tsv
  app/src/main/assets/entity/selection.tsv        选举（科目/学校/铨选/荐举/武举/荫补）
  app/src/main/assets/entity/selection_unresolved.tsv

口径：
  - gloss 必须是锚点行原文逐字子串（≤120 字界定句）；name 同样须在该行出现；
  - kind 由 entity_kind_rules.classify 按域内白名单判定，未命中域内语义者入 unresolved；
  - 纯标准库、只读 books/、不联网、不跑编译；连跑两次产物字节不变（幂等：无时间戳、
    固定排序、固定源序）。

边界兜底：四部律典（唐律疏议 / 宋刑统 / 大明律集解附例 / 大清律例）已入库为刑律表
主源；《唐六典》仍不在殆知阁树与 books 库存，职官侧改以通典·职官 / 明会典 /
晋书·职官志 / 隋书·百官志交叉抽证，报告记 pending，不伪造锚点；切分存疑、名目
含缺字符的候选进 unresolved 并写原因。新四域（rites/costume/military_system/
selection）沿用同一套域识别与回退择名机制，词表 / 标志字 / 白名单按域隔离。
"""
from __future__ import annotations

import os
import re
import sys
from collections import Counter

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from entity_kind_rules import classify, normalize  # noqa: E402

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS = os.path.join(REPO, "app", "src", "main", "assets", "books")
ENTITY = os.path.join(REPO, "app", "src", "main", "assets", "entity")
INDEX_TSV = os.path.join(REPO, "app", "src", "main", "assets",
                         "lexicon", "dianzhang", "entries.tsv")

HEADER = "# name\talias\tkind\tgloss\tbook\tline\tconfidence"
UNRES_HEADER = "# name\tkind\treason\tbooks_seen"

CJK = r"一-鿿"
PLACEHOLDER = {"□", "{", "}", "", "防", "", "�"}

# 源文行范围（1-based，含端点；None 表示到文末）。范围按政书卷次标题行定位：
#   通典：职官典 @741 / 刑法典 @9720；文献通考：职官考一 @5347 / 刑考一 @13547。
SOURCES = {
    "office": [
        ("通典.txt", 741, 9719),
        ("文献通考.txt", 5347, 13546),
        ("明会典.txt", 1, None),
        ("唐会要.txt", 1, None),
        ("宋会要辑稿.txt", 1, None),
        ("晋书.txt", 1, None),
        ("隋书.txt", 1, None),
    ],
    "statute": [
        ("通典.txt", 9720, None),
        ("文献通考.txt", 13547, None),
        ("明会典.txt", 1, None),
        ("唐会要.txt", 1, None),
        ("宋会要辑稿.txt", 1, None),
        ("晋书.txt", 1, None),
        ("隋书.txt", 1, None),
        # 2026-12-03 入库四部律典：唐律疏议 / 宋刑统 / 大明律集解附例 / 大清律例。
        ("唐律疏议.txt", 1, None),
        ("宋建隆详定刑统 宋刑统.txt", 1, None),
        ("大明律集解附例.txt", 1, None),
        ("大清律例.txt", 1, None),
    ],
    # 礼制：开元礼为五礼仪节主源；通典·礼典 / 文献通考·郊社宗庙王礼考补沿革；
    # 廿五史礼志、礼记/仪礼/周礼交叉抽证。范围按政书卷次标题行定位。
    "rites": [
        ("大唐开元礼.txt", 1, None),
        ("通典.txt", 2347, 8239),
        ("文献通考.txt", 6867, 11255),
        ("唐会要.txt", 1, None),
        ("宋会要辑稿.txt", 1, None),
        ("明会典.txt", 1, None),
        ("晋书.txt", 1, None),
        ("隋书.txt", 1, None),
        ("宋书.txt", 1, None),
        ("旧唐书.txt", 1, None),
        ("新唐书.txt", 1, None),
        ("宋史.txt", 1, None),
        ("明史.txt", 1, None),
        ("礼记.txt", 1, None),
        ("仪礼.txt", 1, None),
        ("周礼.txt", 1, None),
    ],
    # 服饰：舆服志散在廿五史与王礼考；通典礼典含车服沿革；明会典冠服卷补明代冠服。
    "costume": [
        ("通典.txt", 2347, 8239),
        ("文献通考.txt", 9709, 11255),
        ("唐会要.txt", 1, None),
        ("宋会要辑稿.txt", 1, None),
        ("明会典.txt", 1, None),
        ("后汉书.txt", 1, None),
        ("晋书.txt", 1, None),
        ("宋书.txt", 1, None),
        ("南齐书.txt", 1, None),
        ("魏书.txt", 1, None),
        ("隋书.txt", 1, None),
        ("旧唐书.txt", 1, None),
        ("新唐书.txt", 1, None),
        ("宋史.txt", 1, None),
        ("明史.txt", 1, None),
    ],
    # 兵制：通典·兵典 / 文献通考·兵考为编制主源；历代兵制 / 武经总要 / 纪效新书 /
    # 练兵实纪补军号操练军需；史志兵志交叉抽证。
    "military_system": [
        ("通典.txt", 8678, 9719),
        ("文献通考.txt", 12665, 13546),
        ("历代兵制.txt", 1, None),
        ("武经总要.txt", 1, None),
        ("纪效新书.txt", 1, None),
        ("练兵实纪.txt", 1, None),
        ("唐会要.txt", 1, None),
        ("宋会要辑稿.txt", 1, None),
        ("旧唐书.txt", 1, None),
        ("新唐书.txt", 1, None),
        ("宋史.txt", 1, None),
        ("明史.txt", 1, None),
    ],
    # 选举：通典·选举典 / 文献通考·选举学校考为科目铨选主源；史志选举志交叉抽证。
    "selection": [
        ("通典.txt", 484, 740),
        ("文献通考.txt", 3073, 5346),
        ("唐会要.txt", 1, None),
        ("宋会要辑稿.txt", 1, None),
        ("晋书.txt", 1, None),
        ("隋书.txt", 1, None),
        ("旧唐书.txt", 1, None),
        ("新唐书.txt", 1, None),
        ("宋史.txt", 1, None),
        ("明史.txt", 1, None),
    ],
}

# 各域界定句标志字：分句须命中域内标志字才收条；纯叙事 / 罗列句不收。
# 为什么按域分字表：职官考职掌动词、刑律考刑名字；礼制考仪节字、服饰考服制字、
# 兵制考军伍字、选举考科选字，混用会把域外偶合句误收进表。
RITES_MARK = set("礼仪祭祀庙朝贺婚丧冠宾客射狩郊社享奠册谥服蕃军卤簿注吊聘")
COSTUME_MARK = set("冠冕弁帻帽衣裳裙履舄靴佩绶簪笄钗带服饰裘衮袜玉革珮")
MILITARY_MARK = set("兵军卒卫所募府骑射甲铠粮饷屯练征戍营伍阶仗将校弩舟师堡")
SELECTION_MARK = set("举选科学考试荐贤良孝廉荫补士生徒策论授铨吏贡武")

# 职官名（核心目録；与政书索引标题取并集）。
OFFICE_TITLES = """
太师 太傅 太保 太宰 太尉 司徒 司空 大司马 少师 少傅 少保 丞相 相国
尚书令 仆射 侍中 中书令 中书侍郎 门下侍郎 给事中 散骑常侍 谏议大夫
中书省 门下省 尚书省 御史台 秘书省 殿中省 内侍省 集书省 太常卿 光禄卿
卫尉卿 宗正卿 太仆卿 大理卿 鸿胪卿 司农卿 太府卿 廷尉 大鸿胪 大司农
少府 宗伯 司寇 郎中 员外郎 侍郎 议郎 中郎 博士 太祝 奉礼郎 协律郎
中书舍人 尚书郎 御史大夫 御史中丞 侍御史 殿中侍御史 监察御史 主簿 司直
评事 太子詹事 太子宾客 庶子 洗马 太子舍人 率更令 家令 大将军 将军
校尉 都尉 都督 都护 中郎将 护军 领军 总管 节度使 团练使 防御使 留守
刺史 太守 州牧 县令 知县 县丞 县尉 录事参军 长史 司马 别驾 功曹
通判 推官 判官 常侍 黄门令 内侍 上柱国 开府仪同三司 光禄大夫 特进
柱国 驸马都尉 奉车都尉 骑都尉 太乐署 太医署 太卜署 太仓署 武库署
都水监 将作监 国子祭酒 太史令 著作郎 校书郎 正字 通事舍人 典签 参军
左右丞 观察使 经略使 招讨使 宣慰使 采访使 按察使 转运使 盐铁使
营田使 租庸使 学士 待制官 侍读 侍讲 谏官 史官 令史 书令史 赞善
典仪 城门郎 符宝郎 弘文馆 集贤院 崇文馆 崇玄署 上林署 平准署 左右藏署
典牧署 乘黄署 车府署 守宫署 郊社署 诸陵署 太庙令 典客署 司仪署 钩盾署
导官署 司竹监 军器监 都水使者 太子中允 太子中庶子 司议郎 谕德 赞善大夫
枢密使 宣徽使 三司使 翰林学士 知制诰 直学士 承旨 都知兵马使 押衙
兵马使 镇将 戍主 关令 津令 市令 仓曹 户曹 兵曹 法曹 士曹 督邮
郡丞 国相 郎中令 家丞 谒者 谒者仆射 督护 治中 都事 主事 从事中郎
掾属 参军事 行台尚书 补阙 拾遗 起居郎 起居舍人 詹事丞 卫率 监门率
宫伯 内宰 趣马 缀衣 虎贲 旅贲 宫正 寺人 内小臣 大长秋 小黄门 中官
内臣 殿中丞 詹事司直 知匦使 谏议大夫 殿中侍御史 监察御史 四门博士
国子司业 太府少卿 将作少监 都水少监 内侍省 内常侍 掖庭令 宫闱令
# 2026-12-03 明代官署 / 官名（明会典「某某司…设…官」句式切条用）。
吏部 户部 礼部 兵部 刑部 工部 都察院 通政使司 大理寺 宗人府 詹事府
左右春坊 司经局 上林苑监 光禄寺 太仆寺 鸿胪寺 太常寺 国子监 钦天监
太医院 僧录司 道录司 教坊司 五军都督府 留守司 都指挥使司 卫指挥使司
千户所 百户所 镇抚司 六科 中书科 行人司 尚宝司 文选司 验封司 稽勋司
考功司 职方司 车驾司 武选司 武库司 营缮司 都水司 虞衡司 屯田司 仪制司
祠祭司 精膳司 给事中 都御史 副都御史 佥都御史 通政使 大理寺卿 少卿
寺丞 博士 助教 五官正 御医 大使 副使 经历 照磨 检校 提举 千户 百户
镇抚 指挥同知 指挥佥事 守备 参将 游击将军 驿丞 税课司 河泊所 兵马指挥
兵马副指挥 吏目 典簿 录事 知事 殿阁大学士 庶子 谕德 洗马 校书 正字
侍读 侍讲 赞善 司直 孔目 都事 副千户 仓大使 通事舍人
"""

# 刑律名（罪名 / 刑名 / 制度名；与政书索引标题取并集）。
STATUTE_TERMS = """
笞刑 杖刑 徒刑 流刑 死刑 墨刑 劓刑 剕刑 宫刑 大辟 髡钳 赎刑 肉刑 象刑
鞭刑 谋反 谋大逆 谋叛 恶逆 不道 大不敬 不孝 不睦 不义 内乱 赃罪 死罪
轻罪 重罪 私罪 公罪 刑律 刑制 刑法 刑名 狱讼 详谳 赦宥 赦免 连坐 族诛
收孥 议刑 断狱 录囚 赎生 流人 赃估 八议 官当 赎铜 加役流 折杖 刺配
凌迟 枭首 腰斩 弃市 磔刑 黥面 劓鼻 刖足 律令 刑统 敕令 格令 式令 条例
故事 比附 律 令 格 式 例 科 比 法 宪 典 敕 囚系 刑禁 法例 科条 赦令
德音 减等 加等 赎罪 公坐 私坐 匿罪 首从 造意 随从 保辜 系囚 鞠狱
断罪 论罪 科罪 拟罪 定罪 详刑 慎刑 明刑 五刑 黥刑 膑刑 城旦 鬼薪
白粲 隶臣妾 司寇 罚作 复作 流刑 徒刑 杖刑 笞刑 死刑 议亲 议故 议贤
议能 议功 议贵 议勤 议宾 杀人 伤人 盗窃 强盗 窃盗 诬告 奸淫 枉法
受财 故出入罪 失出入罪 阑入 犯跸 违制 缘坐 除名 免官 罚金 罚俸 鞭笞
杖督 考讯 拷讯 平反 奏谳 定赃 正赃 枉法赃 不枉法赃 窃赃 强盗赃 坐赃
法条 律文 令文 格文 式文 断例 类刑 刑统 疏议 狱 讼 囚 禁 劾 捕 决
谳 罪 刑 罚 赃 律疏
# 2026-12-03 律典罪名 / 刑名补词（四部律典切条用）。
十恶 常赦 不原 累减 公罪 私罪 监守 主守 六赃 枉法赃 不枉法赃 窃赃
强盗赃 正赃 斩罪 绞罪 枷号 充军 发遣 律条 罪名 奸党 自首 首从
造意 随从 保辜 议亲 议故 议贤 议能 议功 议贵 议勤 议宾 诬告
阑入 犯跸 罚金 鞭笞 杖督 考讯 拷讯 平反 法条 律文 疏议 城旦
鬼薪 白粲 隶臣妾 司寇 罚作 复作 加役流 折杖 刺配 缘坐 除名 免官
罚俸 赃物 强盗 窃盗 杀人 伤人 奸非 奸淫 受财 故出入罪 失出入罪
谋杀 故杀 斗杀 误杀 戏杀 劫杀 监守自盗 常人盗 枉法赃 不枉法赃 窃赃
强盗赃 首露 阑入 犯夜 越诉 劫囚 发冢 和奸 强奸 免所居官 诬告反坐
威逼人致死 宿卫 狱讼 科条 赦令 德音 录囚 详刑 城旦 鬼薪 白粲 隶妾
司寇 罚作 复作 议亲 议故 议贤 议能 议功 议贵 议勤 议宾 徒罪 流罪
死罪 笞罪 杖罪 枷号 监临 主守 故纵 不觉 同职 公罪 私罪 赃罪 刑名
罪名 疏议 律文 法条 平反 匿罪 拷讯 城旦
"""

# 礼制名（五礼仪节 / 制度名；与政书索引标题取并集）。
RITES_TERMS = """
郊祀 郊祭 南郊 北郊 祈谷 雩祭 雩祀 圜丘 方泽 明堂 宗庙 太庙 昭穆 祧庙
禘祭 祫祭 祫享 时享 祼享 合食 配享 从祀 配祭 社稷 先农 先蚕 籍田 封禅
巡狩 蜡祭 腊祭 牺牲 玉帛 祝版 祝文 斋戒 斋郎 祝史 坛壝 兆域 山陵 园陵
卤簿 法驾 大驾 仪仗 鼓吹 警跸 朝会 元会 朝贺 朝参 朝觐 临轩 册立 册命
册皇后 册太子 加元服 听政 视朝 朝使 贺礼 庆贺 仪注 仪制 五礼 吉礼 嘉礼
凶礼 宾礼 军礼 礼制 典故 谥册 哀册 谥号 庙号 谥法 婚礼 纳采 问名 纳吉
纳征 请期 亲迎 拜时 丧礼 丧服 葬礼 葬仪 卒哭 祔庙 小祥 大祥 禫祭 缞服
绖带 五服 期服 大功 小功 缌麻 成服 讲武 大射 射礼 蒐狩 田猎 校猎 祃祭
类祭 宜社 授律 饮至 振旅 誓师 宾礼 蕃客 朝贡 会同 聘问 燕享 宴享 客使
蕃使 九宾 赞礼 典仪 谒者 乡饮酒 养老 释奠 先圣 先师 学礼 巡幸 临幸
"""

# 服饰名（首服 / 衣裳 / 足服 / 佩饰 / 发饰；与政书索引标题取并集）。
COSTUME_TERMS = """
衮冕 大裘冕 鷩冕 毳冕 黻冕 玄冕 通天冠 远游冠 进贤冠 惠文冠 貂蝉冠 獬豸冠
武弁 大冠 笼冠 爵弁 皮弁 缁布冠 介帻 平巾帻 幞头 白纱帽 冠冕 冕服 朝服
公服 常服 祭服 礼服 深衣 中单 中衣 袍 襕衫 襦 袄 裘 貂裘 衮衣 玄衣
纁裳 裙 蔽膝 韠 韨 芾 大带 革带 绶 组绶 玉佩 璜 珩 珂珮 鱼袋 金鱼袋
银鱼袋 印绶 龟袋 履 舄 靴 屐 屦 袜 鞋 朱袜 赤舄 簪 笄 钗 步摇 栉
钿 发髻 鬟 瑱 纮 紞 首饰 发饰 冠饰 博山 附蝉 貂尾 鹖尾 缨 緌 容臭
# 2026-12-03 正史舆服志高频服制名补词（ Mining 自后汉书至明史十史，剔人名 / 动词句）。
黑介帻 平巾帻 纳言帻 空顶帻 高山冠 委貌冠 进德冠 却非冠 方山冠 两梁冠
樊哙冠 通天金博山冠 乌皮履 乌皮靴 赤皮靴 绛纱袍 白裙襦 绛袴袜 青衣纁裳
玄衣纁裳 绯绣袍 紫绣袍 绯绣衫 绯宝相花衫 赤綦袄 戎服大袍 金章紫绶 绿綟绶
纁朱绶 玄朱绶 青朱绶 小双绶 假墨绶 白玉双佩 玉革带 金束带 起梁带 黑角带
乌角带 铜革带 涂金束带 犀玉带 黑银带 白假带 绛纱蔽膝 玄衣黄裳
纁硃绶 玄硃绶 青硃绶
"""

# 兵制名（征兵方式 / 编制层级 / 军官职级 / 军需装备；与政书索引标题取并集）。
MILITARY_TERMS = """
征兵 募兵 府兵 卫所 军户 民兵 乡兵 土兵 健儿 义军 募卒 戍卒 更卒 番上
卫士 折冲府 果毅府 骠骑府 车骑府 兵府 军府 藩镇 方镇 节度使 团练使
防御使 千户所 百户所 都司 镇抚司 镇守 总兵官 副总兵 参将 游击将军 守备
指挥使 指挥同知 指挥佥事 校尉 都尉 都督 大将军 军阶 武阶 勋阶 甲仗 军器
兵器 铠甲 甲胄 辎重 粮草 衣粮 军饷 刍稿 马政 牧马 屯田 营伍 军伍 部伍
营阵 操练 教阅 出征 戍守 边备 烽燧 斥候 马军 步军 水军 弩手 弓手 战船
战舰 武库 军资 功赏 军赏 教场 卫卒 镇兵 厢军 禁军 蕃兵 弓兵 哨探
"""

# 选举名（科目 / 学校 / 铨选 / 荐举 / 武举 / 荫补；与政书索引标题取并集）。
SELECTION_TERMS = """
进士 明经 秀才 举人 乡贡 制科 贤良方正 孝廉 明法 明书 明算 诸科 童子科
武举 武科 科目 考试 省试 殿试 解试 府试 策论 帖经 墨义 诗赋 经义 学校
太学 国子学 四门学 府学 县学 书院 学馆 生徒 诸生 学官 国子监 祭酒 博士
助教 铨选 铨注 考课 磨勘 铨授 选授 出身 流内 流外 考绩 注拟 班簿 荐举
察举 征辟 举荐 辟召 特荐 保举 乡举 任子 荫补 荫子 恩荫 补荫 袭荫 门荫
荫叙 世荫 资荫 武选 武学 弓马 铨衡 选集 迁转 荐状 举状 三礼举 开元礼科
"""

# 职官界定句职掌标记；刑律界定句法刑标记。
OFFICE_MARK = set("掌主典司统领知侍纠监奉判守镇督署赞谏录校检直宿卫屯治理行导")
STATUTE_MARK = set("罪刑罚律令例赎笞杖徒流死法敕格式科比赦狱赃劾决谳宪典")

# 单字制度名仅允许这些（刑律域）；单字动作词不作实体名。
SINGLE_STATUTE = {"律", "令", "格", "式", "例", "科", "比", "法", "典", "敕"}

HEADING_RE = re.compile(r"^\s*(通典|文献通考|●卷|卷[一二三四五六七八九十百]+|　{2,}(总论|诸卿|六部|刑部|吏部|都察院))")
CLAUSE_RE = re.compile(r"[。；，！？「」“”\"'（）()：:]")

# 官署 / 官名后缀（明会典「某某司…设…官」句式回退择名用）；确定性取最长后缀候选。
OFFICE_SUFFIX_RE = re.compile(
    r"[一-鿿]{2,8}?(?:寺|监|府|司|局|院|卫|所|署|库|科|堂|房|卿|郎|大夫|使|"
    r"令|史|丞|簿|博士|主事|员外郎|郎中|侍郎|尚书|都御史|佥事|参议|参将|"
    r"游击|守备|千户|百户|镇抚|大使|副使|经历|照磨|检校|提举|驿丞|指挥)")

# 回退择名仅在新源启用：office 仅明会典（明代官署），statute 仅四部律典；
# 既有政书源维持词表命中口径，不放大历史条目面。
LAW_BOOKS = {"唐律疏议.txt", "宋建隆详定刑统 宋刑统.txt",
             "大明律集解附例.txt", "大清律例.txt"}
MING_BOOKS = {"明会典.txt"}
# 正史史志（舆服志 / 选举志等）回退择名仅在这些源启用；政书 / 会要源维持词表
# 命中口径，避免会要罗列句被后缀回退放大成噪声条目。
HISTORY_BOOKS = {"后汉书.txt", "晋书.txt", "宋书.txt", "南齐书.txt", "魏书.txt",
                 "隋书.txt", "旧唐书.txt", "新唐书.txt", "宋史.txt", "明史.txt"}


def _titles(text: str) -> list[str]:
    return [t for t in text.split() if t]


OFFICE_LEXICON = set(_titles(OFFICE_TITLES))
STATUTE_LEXICON = set(_titles(STATUTE_TERMS))
RITES_LEXICON = set(_titles(RITES_TERMS))
COSTUME_LEXICON = set(_titles(COSTUME_TERMS))
MILITARY_LEXICON = set(_titles(MILITARY_TERMS))
SELECTION_LEXICON = set(_titles(SELECTION_TERMS))

# 域 → 词表 / 标志字表；新增四域与 office/statute 同一抽取管线。
DOMAIN_LEXICON = {
    "office": OFFICE_LEXICON, "statute": STATUTE_LEXICON,
    "rites": RITES_LEXICON, "costume": COSTUME_LEXICON,
    "military_system": MILITARY_LEXICON, "selection": SELECTION_LEXICON,
}
DOMAIN_MARK = {
    "office": OFFICE_MARK, "statute": STATUTE_MARK,
    "rites": RITES_MARK, "costume": COSTUME_MARK,
    "military_system": MILITARY_MARK, "selection": SELECTION_MARK,
}


def load_index_augment() -> None:
    """从政书索引标题补充职官 / 刑律名目（归一去括号注、去空白）。"""
    if not os.path.isfile(INDEX_TSV):
        return
    # 卷次/门类标签（如「刑法一」「职官二九」「第三」）不是实体名，剔除。
    label_re = re.compile(r"^(第|职官|刑法|刑考|刑部|官制|官数|官品|沿革|总序|要略|通典|文献|明会典|唐会要)")
    with open(INDEX_TSV, encoding="utf-8") as f:
        f.readline()
        for raw in f:
            cols = raw.rstrip("\n").split("\t")
            if len(cols) < 4:
                continue
            _book, division, _subject, title = cols[:4]
            title = re.sub(r"（.*?）|\(.*?\)", "", title).strip()
            title = re.sub(r"\s+", "", title)
            if not (2 <= len(title) <= 8):
                continue
            if not re.fullmatch(f"[{CJK}·]+", title):
                continue
            if label_re.match(title):
                continue
            # division → 域词表映射；按目录门类归域，同一标题可入多域（如「吏部」
            # 既见职官又见选举）。新四域门类正则与政书卷次标题实测对齐。
            if re.search(r"职官|官制|官数|官品|沿革|总序|要略", division):
                OFFICE_LEXICON.add(title)
            if re.search(r"刑法|刑考|刑部", division):
                STATUTE_LEXICON.add(title)
            if re.search(r"礼典|礼部|吉礼|凶礼|嘉礼|宾礼|军礼|郊社|宗庙|王礼|"
                         r"社稷|谥法|嫁娶|籍田|行幸|册让|受朝贺|又礼|五礼|缘陵|"
                         r"缘庙|服纪|^礼$", division):
                RITES_LEXICON.add(title)
            if re.search(r"舆服", division):
                COSTUME_LEXICON.add(title)
            # 兵制不纳边防典：该门类多为蕃部族名 / 驿堡地名（龟兹、疏勒、某某府），
            # 不是军制条目；只取兵典 / 兵考 / 兵部 / 京城诸军等军制门类标题。
            if re.search(r"兵典|兵考|兵部|京城诸军|^兵$", division):
                MILITARY_LEXICON.add(title)
            if re.search(r"选举|贡举|学校|举贤|选部|吏部", division):
                SELECTION_LEXICON.add(title)


ORDINAL_RE = re.compile(r"^第[一二三四五六七八九十百千0-9]+$")

# 2026-12-03 新增四域：条目名必须 ≥2 字且带制度语义；单字泛称（礼/服/兵/选/
# 科/举）与含数字序号的卷次标签（如「举士三」「三品以上丧之一」）一律不收。
NEW_DOMAINS = {"rites", "costume", "military_system", "selection"}
NEW_NAME_NUMERAL = set("壹贰叁肆伍陆柒捌玖拾百千万〇零一二三四五六七八九十")


def valid_name(name: str, domain: str) -> bool:
    name = name.strip()
    if not name or any(p in name for p in PLACEHOLDER):
        return False
    if ORDINAL_RE.match(name):
        return False
    # 2026-12-03：statute 不再收单字泛称（法/令/律/例/科/典/敕/式/格/比），
    # 单字词多为句中动词或篇名残字，不作独立实体名；名额让给律典罪名 / 条标。
    if domain == "statute" and len(name) == 1:
        return False
    if domain in NEW_DOMAINS:
        if len(name) == 1:
            return False
        if any(ch in name for ch in NEW_NAME_NUMERAL):
            return False
        if name[0] == "第":
            return False
    return 2 <= len(name) <= 8 and bool(re.fullmatch(f"[{CJK}·]+", name))


def clauses_of(text: str) -> list[str]:
    return [c.strip("　 ") for c in CLAUSE_RE.split(text) if c.strip("　 ")]


# 官署 / 官名回退名中不得出现的泛称、虚字与介词动词（排除「凡本司」「后为寺」类噪声）。
OFFICE_BAD_CHARS = set("凡本各该此其之上前后内外新旧今古有诸官为之者于以及与而则故")


OFFICE_NAME_BAD_HEAD = set("一二三四五六七八九十上下天地本各该此其凡今后前内外新旧有诸官公私")
OFFICE_NAME_NUMERAL = set("壹贰叁肆伍陆柒捌玖拾百千万〇零")


def office_fallback_name(clause: str) -> str | None:
    """词表未命中时，按官署 / 官名后缀回退择名；取最长候选，同长按字典序。
    剔除起首泛称、含数字序号者，避免「一王国所」「二十三年令」类残片。"""
    cands = []
    for c in OFFICE_SUFFIX_RE.findall(clause):
        if any(ch in OFFICE_BAD_CHARS for ch in c):
            continue
        if c[0] in OFFICE_NAME_BAD_HEAD:
            continue
        if any(ch in OFFICE_NAME_NUMERAL for ch in c):
            continue
        cands.append(c)
    if not cands:
        return None
    cands.sort(key=lambda t: (-len(t), t))
    return cands[0]


# 律典条标 / 罪名：整句 2–8 汉字；须含罪名 / 律目核心字；排除笞杖徒流死等量刑句。
LAW_TITLE_RE = re.compile(r"^[一-鿿]{2,8}$")
# 编号条标：剥离「４０６．」「二十八、」等序号前缀后取罪名。
LAW_NUM_TITLE_RE = re.compile(r"^(?:[０-９0-9]+[．.、])?([一-鿿]{2,8})$")
LAW_TITLE_CORE = set("罪犯盗贼杀伤奸非赃赎官军民例律刑亲夫妇奴婢僧道良贱畜田债婚户"
                      "库诈伪斗讼捕亡断狱卫禁制兴杂老幼疾士庶工乐谋逆叛反故过失违"
                      "宫阙庙陵宝印符节兵仗财物钱粮宅长幼宗室觉罗荫袭封爵勋赏罚俸")
LAW_SENTENCE_RE = re.compile(r"笞|杖|徒|流|死|绞|斩|赎|加|减|里|年|斤|合|处|各|"
                              r"亦|犹|听|论|一|二|三|四|五|六|七|八|九|十|百|千|万")


def statute_fallback_name(line: str) -> str | None:
    """律典条标行：整行剥离编号序号后为 2–8 汉字、含律目核心字、非量刑句。
    仅认整行条标；律文句不做句段截取，避免注疏残片充当罪名。"""
    mt = LAW_NUM_TITLE_RE.match(line.strip())
    if not mt:
        return None
    body = mt.group(1)
    if any(ch in body for ch in LAW_TITLE_CORE) and not LAW_SENTENCE_RE.search(body):
        return body
    return None


# 新四域回退择名后缀：词表未命中时，按本域制度名后缀回退；确定性取最长候选。
# 为什么按域分列后缀：服饰名多以冠/冕/袍/履/佩结尾，选举名多以科/学/举/荫结尾，
# 后缀串域复用会把「兵马司」「某某所」类官署残片误收进服饰 / 选举表。
# 冠/冕/弁/帻/帽/带/佩 不作回退后缀：这几组字既是服制名尾，又是动词（弱冠/加冕/
# 脱帽）与人名（裴冕/柳冕/宋弁/苏弁/杨弁）尾，自由切句必出噪声；首服类专名一律
# 走种子词表 + 索引标题命中，回退只收衣裳履佩等低歧义身服名词。
COSTUME_SUFFIX_RE = re.compile(
    r"[一-鿿]{2,8}?(?:鱼袋|蔽膝|步摇|袍|衫|襦|裘|袄|裳|裙|履|舄|靴|屐|"
    r"屦|袜|簪|笄|钗|绶)")
SELECTION_SUFFIX_RE = re.compile(
    r"[一-鿿]{2,8}?(?:童子科|进士科|明经科|制科|武举|太学|国子学|四门学|"
    r"府学|县学|书院|学馆|国子监|学校|铨选|考课|磨勘|荐举|察举|征辟|"
    r"荫补|任子|恩荫|门荫|武学)")

FALLBACK_RE = {"costume": COSTUME_SUFFIX_RE, "selection": SELECTION_SUFFIX_RE}


def suffix_fallback_name(clause: str, suffix_re: re.Pattern) -> str | None:
    """通用后缀回退择名：复用官署回退的泛称 / 虚字 / 序号剔除口径，取最长候选。
    剔除起首泛称、含数字序号者，避免「本某某冠」「二十三年袍」类残片。"""
    cands = []
    for c in suffix_re.findall(clause):
        if any(ch in OFFICE_BAD_CHARS for ch in c):
            continue
        if c[0] in OFFICE_NAME_BAD_HEAD:
            continue
        if any(ch in OFFICE_NAME_NUMERAL for ch in c):
            continue
        cands.append(c)
    if not cands:
        return None
    cands.sort(key=lambda t: (-len(t), t))
    return cands[0]


# 各域 unresolved 原因：office/statute 沿用旧口径；新四域写具体兜底原因，
# 禁止「待人工」字样（任务书 C 款：reason 必须可判读为何不收）。
UNRES_REASON = {
    "office": "规则未命中域内语义，待人工归类",
    "statute": "规则未命中域内语义，待人工归类",
    "rites": "规则未命中礼制语义，泛称或行文偶合，不作制度条目",
    "costume": "规则未命中服饰语义，泛称或行文偶合，不作服饰条目",
    "military_system": "规则未命中兵制语义，泛称或行文偶合，不作兵制条目",
    "selection": "规则未命中选举语义，泛称或行文偶合，不作选举条目",
}

# 顿号罗列句豁免界定动词；office/statute 保持原口径，新四域补本域界定字。
ENUM_VERBS = {
    "office": ("掌", "主", "典", "司", "为", "曰", "谓", "之法", "之刑", "之罪"),
    "statute": ("掌", "主", "典", "司", "为", "曰", "谓", "之法", "之刑", "之罪"),
    "rites": ("掌", "主", "典", "司", "为", "曰", "谓", "之礼", "之仪", "之制", "祭", "祀"),
    "costume": ("掌", "主", "典", "司", "为", "曰", "谓", "之服", "之制", "服"),
    "military_system": ("掌", "主", "典", "司", "为", "曰", "谓", "之制", "军", "屯"),
    "selection": ("掌", "主", "典", "司", "为", "曰", "谓", "之法", "举", "选"),
}

# 高置信界定字：分句含本域强制度字标记 high，其余 medium；与 office/statute 同口径。
STRONG_CHARS = {
    "office": ("掌", "主", "典", "司", "律", "刑", "罪", "罚"),
    "statute": ("掌", "主", "典", "司", "律", "刑", "罪", "罚"),
    "rites": ("祭", "祀", "庙", "朝", "婚", "丧", "宾", "军", "礼", "册", "谥", "享"),
    "costume": ("冠", "冕", "衣", "裳", "履", "佩", "服", "绶", "簪"),
    "military_system": ("兵", "军", "卫", "府", "募", "屯", "甲", "粮", "饷", "练"),
    "selection": ("举", "选", "科", "学", "铨", "荐", "荫", "考", "试"),
}


def extract(domain: str) -> tuple[list[dict], list[dict]]:
    rows: list[dict] = []
    unres: list[dict] = []
    lex = DOMAIN_LEXICON[domain]
    mark = DOMAIN_MARK[domain]
    enum_verbs = ENUM_VERBS[domain]
    strong_chars = STRONG_CHARS[domain]
    reason = UNRES_REASON[domain]
    seen: set[tuple[str, str, int]] = set()
    per_name: Counter[str] = Counter()

    for book, lo, hi in SOURCES[domain]:
        path = os.path.join(BOOKS, book)
        if not os.path.isfile(path):
            continue
        with open(path, encoding="utf-8") as f:
            lines = f.read().splitlines()
        hi = hi or len(lines)
        for i in range(lo - 1, min(hi, len(lines))):
            text = lines[i]
            if not text.strip() or HEADING_RE.match(text):
                continue
            # 目录提要括注行（如「<史部,政书类,仪制之属,大唐开元礼>」）不是正文条款，
            # 整行跳过，避免书名被当制度名收条。
            if text.lstrip().startswith("<"):
                continue
            # 目录/卷次行：整句无句号分号、且含两个以上全宽空格分隔项，跳过。
            # 明会典 / 律典正文以全宽空格作分句间隔，不套目录守卫。
            if book not in MING_BOOKS and book not in LAW_BOOKS:
                if "。" not in text and "；" not in text and text.count("　") >= 2:
                    continue
            # 整行是否为律典条标（编号条 / 篇目罪名行）；仅律典源启用。
            line_heading = (domain == "statute" and book in LAW_BOOKS
                            and LAW_NUM_TITLE_RE.match(text.strip()) is not None)
            for clause in clauses_of(text):
                if not (4 <= len(clause) <= 120):
                    continue
                hits = [t for t in lex if t in clause]
                fallback_scope = (domain == "office" and book in MING_BOOKS) or (
                    domain == "statute" and book in LAW_BOOKS) or (
                    domain in FALLBACK_RE and book in HISTORY_BOOKS)
                if hits:
                    # 确定性择名：长度降序、同长按字典序，避免集合迭代顺序影响结果。
                    name = sorted(hits, key=lambda t: (-len(t), t))[0]
                elif fallback_scope and domain == "office":
                    name = office_fallback_name(clause)
                elif fallback_scope and domain == "statute":
                    name = statute_fallback_name(text)
                elif fallback_scope:
                    name = suffix_fallback_name(clause, FALLBACK_RE[domain])
                else:
                    continue
                if not name or not valid_name(name, domain):
                    # 单字动作词 / 含缺字符的切分噪声不进台账，静默跳过。
                    continue
                # 律典条标行（大明律 / 大清律 / 宋刑统篇目罪名）不含量刑字，
                # 不套量刑词 mark 过滤；其余分句仍须命中域内标志字。
                is_law_heading = domain == "statute" and book in LAW_BOOKS and line_heading
                if not any(m in clause for m in mark) and not is_law_heading:
                    continue
                # 枚举罗列句（顿号分隔三项以上）且无界定动词，不收作制度条目。
                if len([t for t in clause.split("、") if t.strip()]) >= 3 and not any(
                        v in clause for v in enum_verbs):
                    continue
                kind, _kw = classify(domain, clause)
                if kind == "other":
                    unres.append({"name": name, "kind": "other",
                                  "reason": reason,
                                  "book": book, "line": i + 1})
                    continue
                key = (name, book, i + 1)
                if key in seen:
                    continue
                if per_name[name] >= 3:  # 同名跨书最多留三条，保条目广度
                    continue
                seen.add(key)
                per_name[name] += 1
                strong = any(m in clause for m in strong_chars)
                rows.append({"name": name, "alias": "", "kind": kind,
                             "gloss": clause, "book": book, "line": i + 1,
                             "conf": "high" if strong else "medium"})
    return rows, unres


def write_table(domain: str, rows: list[dict], unres: list[dict]) -> None:
    os.makedirs(ENTITY, exist_ok=True)
    rows = sorted(rows, key=lambda r: (r["book"], r["line"], r["name"]))
    unres = sorted(unres, key=lambda u: (u["book"], u["line"], u["name"]))
    main_path = os.path.join(ENTITY, f"{domain}.tsv")
    unres_path = os.path.join(ENTITY, f"{domain}_unresolved.tsv")
    with open(main_path, "w", encoding="utf-8") as f:
        f.write(HEADER + "\n")
        for r in rows:
            f.write("\t".join([r["name"], r["alias"], r["kind"], r["gloss"],
                                r["book"], str(r["line"]), r["conf"]]) + "\n")
    with open(unres_path, "w", encoding="utf-8") as f:
        f.write(UNRES_HEADER + "\n")
        for u in unres:
            f.write("\t".join([u["name"], u["kind"], u["reason"],
                                f"{u['book']}:{u['line']}"]) + "\n")


def main() -> int:
    load_index_augment()
    report: dict[str, dict] = {}
    # office/statute 为已收口冻结基线（4296 / 1247 行，verify 回源 0 失败）；
    # 本流水线只重写新四域，不回写既有两表，避免政书索引漂移改动已验收行。
    domains = ("rites", "costume", "military_system", "selection")
    for domain in domains:
        rows, unres = extract(domain)
        write_table(domain, rows, unres)
        report[domain] = {"main": len(rows), "unresolved": len(unres),
                          "kind": dict(Counter(r["kind"] for r in rows))}
    print("== 新四域制度实体构建结果（礼制/服饰/兵制/选举） ==")
    for domain in domains:
        r = report[domain]
        print(f"{domain}: main={r['main']} unresolved={r['unresolved']} "
              f"kind={r['kind']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
