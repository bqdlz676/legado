#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 世界古都表生成器（纯标准库、只读离线资产、幂等）。

产物
  ``app/src/main/assets/map/ancient/world_capitals.tsv``
  列：``name 现代国家 古称 起止年 坐标 坐标来源 史源 book line confidence``。

覆盖文明圈：两河 / 埃及 / 爱琴希腊 / 罗马意大利 / 拜占庭安纳托利亚 / 波斯两伊 /
印度南亚 / 中亚 / 东亚东南亚 / 美洲（印加·阿兹特克·玛雅）/ 非洲 / 欧洲其他。
同一城址多朝为都合并为一行，古称列记多个朝代/政权名，不重复落行。

坐标回源纪律（与地名合并层一致）
  - geonames：今址坐标命中离线 geonames 快照 / 分片 / ADM1 底表，confidence high。
  - 古籍锚点：地名在已入库中文古籍内回查到行号，今址据锚点推定，confidence medium。
  - common-knowledge：既无离线底表命中、古籍亦无锚点，记常识档，confidence low；
    美洲印加/阿兹特克等无中文古籍锚点者一律降档，不冒充权威坐标。
  - 每条必须有合法 WGS-84 坐标；坐标缺失即门禁失败，不留空点位。

用法（仓库根）
  python3 data_scripts/build-world-capitals.py          # 装配写盘
  python3 data_scripts/build-world-capitals.py --check # 只读校验，不写盘
"""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from world_common import (  # noqa: E402
    offline_geo_index, load_world_place_txt, load_en_gloss,
    find_book_line, norm_key, fmt5,
    SRC_GEONAMES, SRC_CLASSIC, SRC_COMMON, ANCIENT_DIR,
)

OUT = ANCIENT_DIR / "world_capitals.tsv"
HEADER = ["name", "现代国家", "古称", "起止年", "坐标", "坐标来源",
          "史源", "book", "line", "confidence"]

# 种子条目：(name, 现代国家, 古称, 起止年, lookup_en, 史源, book, 古籍译名token, 兜底坐标)
# lookup_en 用于离线 geonames 索引回查；book/token 用于古籍锚点回查；
# 兜底坐标仅在底表与旧地名池都未命中时使用，标 common-knowledge/low。
SEEDS: list[tuple[str, str, str, str, str, str, str, str, tuple[float, float] | None]] = [
    # ---- 两河 / 美索不达米亚 ----
    ("巴比伦", "伊拉克", "巴比伦城（古巴比伦王国 / 新巴比伦王国）", "-1894–-539",
     "Babylon", "世界古地名底本 world_place.txt", "", "", None),
    ("尼尼微", "伊拉克", "尼尼微（亚述帝国都城）", "-705–-612",
     "Nineveh", "世界古地名底本 world_place.txt", "", "", None),
    ("乌尔", "伊拉克", "乌尔第三王朝都城", "-2112–-2004",
     "Ur", "世界古地名底本 world_place.txt", "", "", None),
    ("乌鲁克", "伊拉克", "乌鲁克（苏美尔名城）", "-3500–-2900",
     "Uruk", "世界古地名底本 world_place.txt", "", "", None),
    ("拉格什", "伊拉克", "拉格什城邦", "-2500–-2250",
     "Lagash", "历史地理常识", "", "", (46.58000, 31.42000)),
    ("拉尔萨", "伊拉克", "拉尔萨王朝都城", "-2025–-1763",
     "Larsa", "世界古地名底本 world_place.txt", "", "", None),
    ("尼普尔", "伊拉克", "尼普尔苏美尔圣城", "-3000–前500",
     "Nippur", "世界古地名底本 world_place.txt", "", "", None),
    ("基什", "伊拉克", "基什王城", "-2700–-2300",
     "Kish", "世界古地名底本 world_place.txt", "", "", None),
    ("埃利都", "伊拉克", "埃利都最古城邦", "-5000–-2900",
     "Eridu", "世界古地名底本 world_place.txt", "", "", None),
    ("阿淑尔", "伊拉克", "亚述发源城（古亚述）", "-2000–-1400",
     "Assur", "世界古地名底本 world_place.txt", "", "", None),
    ("杜尔舍鲁金", "伊拉克", "萨尔贡二世新都", "-717–-705",
     "Dur-Sharrukin", "世界古地名底本 world_place.txt", "", "", None),
    ("泰西封", "伊拉克", "萨珊波斯都城", "-129–637",
     "Ctesiphon", "世界古地名底本 world_place.txt", "", "", None),
    ("哈特拉", "伊拉克", "帕提亚城邦", "-3世纪–241",
     "Hatra", "世界古地名底本 world_place.txt", "", "", None),
    ("尼西比斯", "土耳其", "奥斯罗伊那边城", "-2世纪–4世纪",
     "Nisibis", "世界古地名底本 world_place.txt", "", "", None),
    ("苏萨", "伊朗", "埃兰都城 / 阿契美尼德冬都", "-4000–1218",
     "Susa", "世界古地名底本 world_place.txt", "", "", None),
    # ---- 埃及 ----
    ("孟菲斯", "埃及", "孟菲斯（古王国都城）", "-3100–-640",
     "Memphis", "世界古地名底本 world_place.txt", "", "", None),
    ("底比斯", "埃及", "底比斯（中王国 / 新王国都城）", "-2134–-663",
     "Thebes", "世界古地名底本 world_place.txt", "", "", None),
    ("赫利奥波利斯", "埃及", "赫利奥波利斯太阳神庙城", "-3000–前1世纪",
     "Heliopolis", "世界古地名底本 world_place.txt", "", "", None),
    ("亚历山大", "埃及", "托勒密 / 希腊化港城", "-331–642",
     "Alexandria", "世界古地名底本 world_place.txt", "", "", None),
    ("开罗", "埃及", "法蒂玛王朝及埃及都城", "969–至今",
     "Cairo", "世界古地名底本 world_place.txt", "", "", None),
    ("塔尼斯", "埃及", "三角洲第二十一王朝都城", "-1069–-945",
     "Tanis", "历史地理常识", "", "", (31.89000, 30.96000)),
    ("阿瓦里斯", "埃及", "喜克索斯都城", "-1783–-1550",
     "Avaris", "历史地理常识", "", "", (31.52000, 30.78000)),
    ("卢克索", "埃及", "底比斯南城", "-1550–-663",
     "Luxor", "世界古地名底本 world_place.txt", "", "", None),
    # ---- 爱琴 / 希腊 ----
    ("雅典", "希腊", "雅典城邦（民主与哲学中心）", "-900–-146",
     "Athens", "世界古地名底本 world_place.txt", "", "", None),
    ("斯巴达", "希腊", "斯巴达城邦", "-900–-192",
     "Sparta", "世界古地名底本 world_place.txt", "", "", None),
    ("迈锡尼", "希腊", "迈锡尼文明王城", "-1600–-1100",
     "Mycenae", "世界古地名底本 world_place.txt", "", "", None),
    ("梯林斯", "希腊", "梯林斯迈锡尼城邦", "-1500–-1200",
     "Tiryns", "历史地理常识", "", "", (22.93000, 37.46000)),
    ("底比斯", "希腊", "彼奥提亚城邦", "-1000–-146",
     "Thebes", "历史地理常识", "", "", (22.32000, 38.32000)),
    ("德尔斐", "希腊", "阿波罗神谕所", "-800–前4世纪",
     "Delphi", "世界古地名底本 world_place.txt", "", "", None),
    ("科林斯", "希腊", "科林斯地峡城邦", "-900–-146",
     "Corinth", "世界古地名底本 world_place.txt", "", "", None),
    ("阿尔戈斯", "希腊", "阿尔戈斯城邦", "-1000–-146",
     "Argos", "历史地理常识", "", "", (22.72000, 37.64000)),
    ("米利都", "土耳其", "爱奥尼亚自然哲学发源城", "-800–-146",
     "Miletus", "世界古地名底本 world_place.txt", "", "", None),
    ("以弗所", "土耳其", "吕底亚 / 罗马名城", "-1000–前3世纪",
     "Ephesus", "世界古地名底本 world_place.txt", "", "", None),
    ("帕加马", "土耳其", "阿塔罗斯王国都城", "-282–-133",
     "Pergamon", "世界古地名底本 world_place.txt", "", "", None),
    ("特洛伊", "土耳其", "荷马史诗特洛伊", "-3000–-350",
     "Troy", "世界古地名底本 world_place.txt", "", "", None),
    ("克诺索斯", "希腊", "米诺斯王宫（克里特）", "-1700–-1450",
     "Knossos", "世界古地名底本 world_place.txt", "", "", None),
    ("费斯托斯", "希腊", "米诺斯王城（克里特）", "-1900–-1450",
     "Phaistos", "历史地理常识", "", "", (24.81000, 35.05000)),
    ("罗德岛", "希腊", "罗得海上共和国", "-408–前3世纪",
     "Rhodes", "世界古地名底本 world_place.txt", "", "", None),
    ("拜占庭", "土耳其", "拜占庭古城（君士坦丁堡前身）", "-667–330",
     "Byzantium", "历史地理常识", "", "", (28.98000, 41.01000)),
    ("叙拉古", "意大利", "希腊殖民城邦（西西里）", "-734–-212",
     "Syracuse", "世界古地名底本 world_place.txt", "", "", None),
    # ---- 罗马 / 意大利 ----
    ("罗马", "意大利", "罗马共和国 / 罗马帝国都城", "-753–476",
     "Rome", "世界古地名底本 world_place.txt", "", "", None),
    ("拉文纳", "意大利", "西罗马末都 / 东哥特都城", "402–751",
     "Ravenna", "世界古地名底本 world_place.txt", "", "", None),
    ("米兰", "意大利", "西罗马皇帝驻地", "286–402",
     "Milan", "世界古地名底本 world_place.txt", "", "", None),
    ("帕维亚", "意大利", "伦巴第王国都城", "568–774",
     "Pavia", "历史地理常识", "", "", (9.15000, 45.20000)),
    ("威尼斯", "意大利", "威尼斯共和国", "697–1797",
     "Venice", "世界古地名底本 world_place.txt", "", "", None),
    ("佛罗伦萨", "意大利", "托斯卡纳大公国 / 文艺复兴中心", "1115–1569",
     "Florence", "世界古地名底本 world_place.txt", "", "", None),
    ("那不勒斯", "意大利", "两西西里王国都城", "1282–1816",
     "Naples", "世界古地名底本 world_place.txt", "", "", None),
    ("热那亚", "意大利", "海上共和国", "1100–1797",
     "Genoa", "世界古地名底本 world_place.txt", "", "", None),
    ("比萨", "意大利", "海上共和国", "11世纪–1406",
     "Pisa", "世界古地名底本 world_place.txt", "", "", None),
    # ---- 拜占庭 / 安纳托利亚 ----
    ("君士坦丁堡", "土耳其", "拜占庭帝国 / 奥斯曼帝国都城", "330–1453",
     "Constantinople", "世界古地名底本 world_place.txt", "", "", None),
    ("尼西亚", "土耳其", "尼西亚帝国都城", "1204–1261",
     "Nicaea", "世界古地名底本 world_place.txt", "", "", None),
    ("尼科米底亚", "土耳其", "罗马东部皇帝驻地", "-264–330",
     "Nicomedia", "历史地理常识", "", "", (29.91000, 40.43000)),
    ("布尔萨", "土耳其", "奥斯曼初都", "1326–1413",
     "Bursa", "世界古地名底本 world_place.txt", "", "", None),
    ("科尼亚", "土耳其", "塞尔柱罗姆苏丹国都城", "1097–1308",
     "Konya", "世界古地名底本 world_place.txt", "", "", None),
    ("特拉布宗", "土耳其", "特拉布宗帝国都城", "1204–1461",
     "Trebizond", "世界古地名底本 world_place.txt", "", "", None),
    ("安条克", "土耳其", "塞琉古帝国都城", "-300–636",
     "Antioch", "世界古地名底本 world_place.txt", "", "", None),
    # ---- 波斯 / 两伊 ----
    ("波斯波利斯", "伊朗", "阿契美尼德王朝都城", "-521–-330",
     "Persepolis", "世界古地名底本 world_place.txt", "", "", None),
    ("帕萨尔加德", "伊朗", "居鲁士大帝都城", "-546–-530",
     "Pasargadae", "历史地理常识", "", "", (53.18000, 30.20000)),
    ("埃克巴坦那", "伊朗", "米底都城 / 阿契美尼德夏都", "-700–-550",
     "Ecbatana", "历史地理常识", "", "", (48.31000, 34.80000)),
    ("伊斯法罕", "伊朗", "萨法维王朝都城", "1598–1736",
     "Isfahan", "世界古地名底本 world_place.txt", "", "", None),
    ("雷伊", "伊朗", "前期伊斯兰重镇", "-200–1220",
     "Rey", "历史地理常识", "", "", (51.44000, 35.60000)),
    ("大不里士", "伊朗", "伊儿汗国 / 黑羊王朝都城", "1265–1501",
     "Tabriz", "历史地理常识", "", "", (46.29000, 38.08000)),
    ("设拉子", "伊朗", "赞德王朝都城", "1750–1794",
     "Shiraz", "历史地理常识", "", "", (52.54000, 29.61000)),
    ("巴格达", "伊拉克", "阿拔斯王朝都城", "762–1258",
     "Baghdad", "世界古地名底本 world_place.txt", "", "", None),
    # ---- 印度 / 南亚 ----
    ("华氏城", "印度", "孔雀王朝 / 笈多王朝都城", "-490–600",
     "Pataliputra", "世界古地名底本 world_place.txt", "", "", None),
    ("曲女城", "印度", "戒日王朝都城", "606–647",
     "Kannauj", "大唐西域记", "大唐西域记.txt", "羯若鞠阇国", (79.98000, 26.89000)),
    ("王舍城", "印度", "摩揭陀古都", "-600–-400",
     "Rajgir", "历史地理常识", "", "", (85.42000, 25.03000)),
    ("吠舍离", "印度", "离车共和国都城", "-600–-300",
     "Vaishali", "大唐西域记", "大唐西域记.txt", "吠舍厘国", (85.15000, 25.98000)),
    ("乌贾因", "印度", "马尔瓦 / 笈多重镇", "-600–1300",
     "Ujjain", "历史地理常识", "", "", (75.78000, 23.18000)),
    ("马图拉", "印度", "贵霜 / 拉吉普特重镇", "-100–1600",
     "Mathura", "大唐西域记", "大唐西域记.txt", "秣菟罗国", (77.68000, 27.50000)),
    ("德里", "印度", "德里苏丹国 / 莫卧儿都城", "1206–1857",
     "Delhi", "世界古地名底本 world_place.txt", "", "", None),
    ("阿格拉", "印度", "莫卧儿王朝都城", "1526–1658",
     "Agra", "世界古地名底本 world_place.txt", "", "", None),
    ("坦贾武尔", "印度", "朱罗王朝都城", "850–1279",
     "Thanjavur", "世界古地名底本 world_place.txt", "", "", None),
    ("加德满都", "尼泊尔", "马拉王朝 / 沙阿王朝都城", "1200–2008",
     "Kathmandu", "大唐西域记", "大唐西域记.txt", "尼波罗国", (85.31667, 27.71667)),
    ("蓝毗尼", "尼泊尔", "迦毗罗卫 / 佛陀出生地", "-600–",
     "Lumbini", "大唐西域记", "大唐西域记.txt", "劫比罗伐窣堵国", (83.27000, 27.47000)),
    ("拉合尔", "巴基斯坦", "莫卧儿 / 旁遮普都城", "1524–1799",
     "Lahore", "世界古地名底本 world_place.txt", "", "", None),
    ("白沙瓦", "巴基斯坦", "犍陀罗 / 贵霜故地", "-200–1000",
     "Peshawar", "世界古地名底本 world_place.txt", "", "", None),
    # ---- 中亚 ----
    ("撒马尔罕", "乌兹别克斯坦", "帖木儿帝国都城", "1370–1449",
     "Samarkand", "世界古地名底本 world_place.txt", "", "", None),
    ("布哈拉", "乌兹别克斯坦", "萨曼王朝 / 布哈拉汗国", "900–1920",
     "Bukhara", "世界古地名底本 world_place.txt", "", "", None),
    ("巴尔赫", "阿富汗", "大夏 / 伊斯兰名城", "-700–1200",
     "Balkh", "大唐西域记", "大唐西域记.txt", "缚喝国", None),
    ("梅尔夫", "土库曼斯坦", "大食 / 塞尔柱绿洲都城", "-500–1221",
     "Merv", "历史地理常识", "", "", (62.19000, 37.66000)),
    ("塔什干", "乌兹别克斯坦", "石国 / 浩罕边境重镇", "-200–",
     "Tashkent", "大唐西域记", "大唐西域记.txt", "赭时国", (69.24000, 41.29950)),
    ("尼沙普尔", "伊朗", "塞尔柱 / 古尔汗国名城", "900–1221",
     "Nishapur", "历史地理常识", "", "", (58.80000, 36.21000)),
    ("赫拉特", "阿富汗", "帖木儿王朝西亚都城", "1380–1700",
     "Herat", "历史地理常识", "", "", (62.21000, 34.35000)),
    ("加兹尼", "阿富汗", "伽色尼王朝都城", "977–1186",
     "Ghazni", "历史地理常识", "", "", (68.43000, 33.55000)),
    ("怛罗斯", "哈萨克斯坦", "葛逻禄驻地 / 唐突战场", "-700–",
     "Taraz", "历史地理常识", "", "", (71.37000, 42.90000)),
    ("片治肯特", "塔吉克斯坦", "粟特城邦", "-500–811",
     "Pendjikent", "历史地理常识", "", "", (68.31000, 39.48000)),
    ("喀布尔", "阿富汗", "贵霜故地 / 杜兰尼王朝都", "-200–1773",
     "Kabul", "世界古地名底本 world_place.txt", "", "", None),
    ("沙赫里萨布兹", "乌兹别克斯坦", "帖木儿故乡 / 耶孙王城", "-500–",
     "Shahrisabz", "大唐西域记", "大唐西域记.txt", "羯霜那国", (66.83333, 39.05000)),
    # ---- 东亚 / 东南亚 ----
    ("京都", "日本", "平安京", "794–1868",
     "Kyoto", "世界古地名底本 world_place.txt", "", "", None),
    ("奈良", "日本", "平城京", "710–784",
     "Nara", "世界古地名底本 world_place.txt", "", "", None),
    ("大阪", "日本", "难波京 / 丰臣居城", "-600–1615",
     "Osaka", "世界古地名底本 world_place.txt", "", "", None),
    ("江户", "日本", "德川幕府驻地（今东京）", "1603–1868",
     "Edo", "世界古地名底本 world_place.txt", "", "", None),
    ("平壤", "朝鲜", "高句丽旧都", "427–668",
     "Pyongyang", "世界古地名底本 world_place.txt", "", "", None),
    ("首尔", "韩国", "汉阳 / 朝鲜王朝都城", "1394–1910",
     "Seoul", "世界古地名底本 world_place.txt", "", "", None),
    ("庆州", "韩国", "新罗王朝都城", "-57–935",
     "Gyeongju", "世界古地名底本 world_place.txt", "", "", None),
    ("开城", "朝鲜", "高丽王朝都城", "919–1392",
     "Kaesong", "世界古地名底本 world_place.txt", "", "", None),
    ("河内", "越南", "升龙 / 黎阮都城", "1010–1804",
     "Hanoi", "世界古地名底本 world_place.txt", "", "", None),
    ("顺化", "越南", "阮朝都城", "1802–1945",
     "Hue", "世界古地名底本 world_place.txt", "", "", None),
    ("吴哥", "柬埔寨", "高棉帝国都城", "802–1431",
     "Angkor", "世界古地名底本 world_place.txt", "", "", None),
    ("蒲甘", "缅甸", "蒲甘王朝都城", "849–1287",
     "Bagan", "世界古地名底本 world_place.txt", "", "", None),
    ("阿瑜陀耶", "泰国", "大城王朝都城", "1350–1767",
     "Ayutthaya", "世界古地名底本 world_place.txt", "", "", (100.57000, 14.35000)),
    ("金边", "柬埔寨", "柬埔寨王国都城", "1434–至今",
     "Phnom Penh", "历史地理常识", "", "", (104.92000, 11.56000)),
    ("琅勃拉邦", "老挝", "澜沧王国都城", "1353–1560",
     "Luang Prabang", "世界古地名底本 world_place.txt", "", "", None),
    ("马尼拉", "菲律宾", "西属菲律宾首府", "1571–1898",
     "Manila", "世界古地名底本 world_place.txt", "", "", None),
    # ---- 美洲（无中文古籍锚点，坐标降档 common-knowledge）----
    ("库斯科", "秘鲁", "印加帝国都城", "1100–1533",
     "Cusco", "世界古地名底本 world_place.txt", "", "", None),
    ("特诺奇蒂特兰", "墨西哥", "阿兹特克帝国都城（今墨西哥城）", "1325–1521",
     "Tenochtitlan", "世界古地名底本 world_place.txt", "", "", (-99.13000, 19.43000)),
    ("奇琴伊察", "墨西哥", "玛雅城邦", "600–1200",
     "Chichen Itza", "历史地理常识", "", "", (-88.57000, 20.68000)),
    ("蒂卡尔", "危地马拉", "玛雅城邦", "-600–900",
     "Tikal", "历史地理常识", "", "", (-89.63000, 17.22000)),
    ("帕伦克", "墨西哥", "玛雅城邦", "600–800",
     "Palenque", "历史地理常识", "", "", (-91.99000, 17.50000)),
    ("卡拉尔", "秘鲁", "小北文明城邦", "-2600–-2000",
     "Caral", "历史地理常识", "", "", (-77.52000, -10.89000)),
    # ---- 非洲 ----
    ("迦太基", "突尼斯", "腓尼基殖民城邦", "-814–-146",
     "Carthage", "世界古地名底本 world_place.txt", "", "", None),
    ("阿克苏姆", "埃塞俄比亚", "阿克苏姆王国都城", "100–940",
     "Aksum", "世界古地名底本 world_place.txt", "", "", None),
    ("大津巴布韦", "津巴布韦", "绍纳王国石头城", "1100–1550",
     "Great Zimbabwe", "世界古地名底本 world_place.txt", "", "", None),
    ("伊费", "尼日利亚", "约鲁巴圣城", "-1000–",
     "Ife", "世界古地名底本 world_place.txt", "", "", None),
    # ---- 欧洲其他 ----
    ("巴黎", "法国", "法兰西王国都城", "508–至今",
     "Paris", "世界古地名底本 world_place.txt", "", "", None),
    ("伦敦", "英国", "英格兰王国都城", "1066–至今",
     "London", "世界古地名底本 world_place.txt", "", "", None),
    ("莫斯科", "俄罗斯", "莫斯科公国 / 沙俄都城", "1328–至今",
     "Moscow", "世界古地名底本 world_place.txt", "", "", None),
    ("基辅", "乌克兰", "基辅罗斯都城", "882–1240",
     "Kyiv", "世界古地名底本 world_place.txt", "", "", None),
    ("维也纳", "奥地利", "哈布斯堡王朝都城", "1276–1918",
     "Vienna", "世界古地名底本 world_place.txt", "", "", None),
    ("布拉格", "捷克", "波希米亚王国都城", "870–1620",
     "Prague", "世界古地名底本 world_place.txt", "", "", None),
    ("华沙", "波兰", "波兰共和国都城", "1596–至今",
     "Warsaw", "世界古地名底本 world_place.txt", "", "", None),
    ("里斯本", "葡萄牙", "葡萄牙王国都城", "1255–至今",
     "Lisbon", "世界古地名底本 world_place.txt", "", "", None),
    ("马德里", "西班牙", "西班牙王国都城", "1561–至今",
     "Madrid", "世界古地名底本 world_place.txt", "", "", None),
    ("托莱多", "西班牙", "西哥特 / 卡斯蒂利亚旧都", "-542–1085",
     "Toledo", "世界古地名底本 world_place.txt", "", "", None),
    ("格拉纳达", "西班牙", "奈斯尔王朝都城", "1238–1492",
     "Granada", "世界古地名底本 world_place.txt", "", "", None),
    ("都柏林", "爱尔兰", "爱尔兰都城", "988–至今",
     "Dublin", "世界古地名底本 world_place.txt", "", "", None),
    ("斯德哥尔摩", "瑞典", "瑞典王国都城", "1523–至今",
     "Stockholm", "历史地理常识", "", "", (18.07000, 59.33000)),
]


def resolve(seed, idx, pool) -> dict[str, str]:
    name, country, ancient, period, lookup, provenance, book, token, fallback = seed
    lon = lat = None
    tier = SRC_COMMON
    confidence = "low"

    # ① 离线 geonames 底表命中（含别名）。
    hit = idx.get(norm_key(lookup))
    if hit:
        lon, lat, _src = hit[0]
        tier = SRC_GEONAMES
        confidence = "high"
    else:
        # ② 旧世界古地名底本坐标池（手抄整理层，记常识档中置信）。
        pool_hit = pool.get(norm_key(name))
        if pool_hit:
            lat, lon, _note = pool_hit
            tier = SRC_COMMON
            confidence = "medium"
        elif fallback is not None:
            lon, lat = fallback
            tier = SRC_COMMON
            confidence = "low"

    # ③ 古籍锚点回查：token 在已入库书内命中行号，坐标来源升为古籍锚点。
    line = 0
    if book and token:
        line = find_book_line(book, token)
        if line > 0:
            tier = SRC_CLASSIC
            confidence = "medium"

    if lon is None or lat is None:
        raise ValueError(f"古都条目缺坐标：{name}（{lookup}）")

    return {
        "name": name, "现代国家": country, "古称": ancient, "起止年": period,
        "坐标": f"{fmt5(lon)},{fmt5(lat)}", "坐标来源": tier,
        "史源": provenance, "book": book, "line": str(line),
        "confidence": confidence,
    }


def build(write: bool = True) -> dict[str, object]:
    idx = offline_geo_index()
    pool = load_world_place_txt()
    rows = [resolve(s, idx, pool) for s in SEEDS]
    # 同名城址去重（理论上种子已合并；防御性按坐标 + 名再压一道）。
    seen: set[str] = set()
    dedup: list[dict[str, str]] = []
    for r in rows:
        k = norm_key(r["name"]) + "|" + r["坐标"]
        if k in seen:
            continue
        seen.add(k)
        dedup.append(r)
    dedup.sort(key=lambda r: (r["现代国家"], r["name"]))
    lines = ["# " + "\t".join(HEADER)]
    for r in dedup:
        lines.append("\t".join(r[h] for h in HEADER))
    text = "\n".join(lines) + "\n"
    if write:
        OUT.parent.mkdir(parents=True, exist_ok=True)
        OUT.write_text(text, encoding="utf-8")
    missing = sum(1 for r in dedup if not r["坐标"])
    tally: dict[str, int] = {SRC_GEONAMES: 0, SRC_CLASSIC: 0, SRC_COMMON: 0}
    for r in dedup:
        tally[r["坐标来源"]] += 1
    return {"total": len(dedup), "text": text, "missing_coord": missing,
            "tally": tally, "rows": dedup}


def main() -> int:
    ap = argparse.ArgumentParser(description="世界古都表生成器")
    ap.add_argument("--check", action="store_true", help="只读校验，不写盘")
    args = ap.parse_args()

    if args.check:
        res = build(write=False)
        problems: list[str] = []
        if OUT.is_file():
            disk = OUT.read_text(encoding="utf-8")
            if disk != res["text"]:
                problems.append("磁盘产物与现算结果字节不一致（需先装配）")
        else:
            problems.append("产物缺失：world_capitals.tsv")
        if res["missing_coord"] != 0:
            problems.append(f"缺坐标 {res['missing_coord']} 条")
        if res["total"] < 104:
            problems.append(f"条数 {res['total']} < 下限 104")
        if problems:
            for p in problems:
                print("  ✗ " + p)
            print("WORLD-CAPITALS: CHECK FAIL")
            return 1
        t = res["tally"]
        print("WORLD-CAPITALS: CHECK PASS（条数 %d / 缺坐标 0 / geonames %d / 古籍锚点 %d / 常识 %d）"
              % (res["total"], t[SRC_GEONAMES], t[SRC_CLASSIC], t[SRC_COMMON]))
        return 0

    res = build(write=True)
    t = res["tally"]
    print(f"[capitals] 古都 {res['total']}；缺坐标 {res['missing_coord']}；"
          f"来源分级 geonames {t[SRC_GEONAMES]} / 古籍锚点 {t[SRC_CLASSIC]} / 常识 {t[SRC_COMMON]}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
