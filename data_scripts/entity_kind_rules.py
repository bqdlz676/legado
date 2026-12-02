#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""名物归类规则共享模块（2026-12-02 纠错单）。

被 verify-entity-*.py 与 reclassify-entities-20261202.py 共用：
规则表、域内白名单、繁简归一、形声偏旁剥离、分类器、单字互训判定。
纯标准库、无网络依赖。
"""
import re

# 规则表：kind -> 关键词（顺序即优先级，先命中先归属）
RULES = [
    ("fishing", ["网", "罟", "笱", "罾", "钓"]),
    ("textile", ["绢", "绨", "帛", "布", "缯", "练"]),
    ("food-material", ["血", "膏", "脂", "髓"]),
    ("ritual-vessel", ["器", "缶", "瓿", "豆", "簋", "鼎", "尊", "爵", "壶", "瓠"]),
    ("weapon", ["刀", "剑", "矛", "戈", "戟", "弓", "矢", "弩"]),
    ("chariot", ["车", "舆", "辕", "辐", "辖"]),
    ("instrument", ["琴", "瑟", "笙", "磬", "钟", "鼓"]),
    ("dish", ["食", "饭", "羹", "殽", "脍", "醢", "胾"]),
    ("wine", ["酒", "醴", "酏", "浆"]),
    ("grain", ["禾", "黍", "稷", "稻", "麦", "菽", "麻"]),
    ("palace", ["殿", "堂", "室", "宫", "阙", "观", "阁", "亭", "台", "榭", "庑", "序"]),
    ("gate", ["门", "闾", "阈", "柣"]),
    ("fortification", ["城", "郭", "垒", "障"]),
    ("bridge", ["桥", "梁", "津"]),
    ("district", ["市", "坊", "里"]),
    ("star", ["星", "辰", "宿", "曜"]),
    ("office", ["官", "曹", "寺", "监"]),
    # 职官表（office）：六类职官；顺序即优先级，先命中先归属。
    # 为什么单列：职官是制度实体，不是名物；其关键词只在 office 域内生效，
    # 不回流到 implement 等既有表（classify 按 DOMAIN 白名单过滤）。
    ("eunuch", ["宦", "阉", "内侍", "中官", "内臣", "太监", "中常侍",
                "貂珰", "大长秋", "小黄门"]),
    ("military", ["将军", "校尉", "都尉", "都督", "都护", "中郎将", "护军",
                  "领军", "卫", "兵", "率", "候", "镇将", "总管", "节度使",
                  "团练", "防御使"]),
    ("local", ["刺史", "太守", "知州", "知县", "县令", "县丞", "县尉", "州牧",
               "别驾", "长史", "司马", "录事参军", "通判", "推官", "判官",
               "督邮", "郡丞"]),
    ("honor", ["爵", "侯", "公", "勋", "特进", "光禄大夫", "散官", "开国",
               "柱国", "仪同", "驸马", "奉车都尉", "骑都尉"]),
    ("central", ["中书省", "门下省", "尚书省", "御史台", "秘书省", "殿中省",
                 "詹事府", "省", "台", "阁", "寺", "监", "府", "学士", "史官"]),
    ("civil", ["丞相", "仆射", "尚书", "卿", "大夫", "郎中", "员外郎", "舍人",
               "丞", "史", "郎", "令", "博士", "主簿", "司直", "评事",
               "拾遗", "补阙", "谏议"]),
    # 刑律表（statute）：律条 / 法令 / 成例 / 刑罚四类。
    ("punishment", ["笞", "杖", "徒", "流", "死", "刑", "罚", "赎", "髡", "黥",
                    "劓", "刖", "戮", "磔", "枭首", "腰斩", "弃市", "族", "赃",
                    "髡钳", "肉刑", "大辟", "刺配", "凌迟"]),
    ("statute", ["律", "法", "宪", "典", "刑律", "刑名"]),
    ("ordinance", ["令", "格", "式", "敕", "科", "制", "诏"]),
    ("precedent", ["例", "故事", "比", "比附", "断例"]),
]

ALL_KINDS = {k for k, _ in RULES}

# 各表域内白名单：域外关键词视为行文偶合 / 形声偏旁，不据此改类
DOMAIN = {
    "implement": {"fishing", "textile", "food-material", "ritual-vessel",
                  "weapon", "chariot", "instrument", "office"},
    "food": {"textile", "food-material", "dish", "wine", "grain"},
    "architecture": {"palace", "gate", "fortification", "bridge", "district"},
    "astro_object": {"star"},
    # 职官 / 刑律两张制度实体表的域内白名单（2026-12-03 新增）。
    "office": {"civil", "military", "eunuch", "local", "central", "honor"},
    "statute": {"statute", "ordinance", "precedent", "punishment"},
}

TRAD2SIM = {
    "網": "网", "絹": "绢", "緹": "绨", "繒": "缯", "練": "练", "壺": "壶",
    "劍": "剑", "車": "车", "輿": "舆", "轅": "辕", "輻": "辐", "轄": "辖",
    "鐘": "钟", "飯": "饭", "膾": "脍", "漿": "浆", "麥": "麦", "宮": "宫",
    "闕": "阙", "觀": "观", "閣": "阁", "臺": "台", "廡": "庑", "閭": "闾",
    "閾": "阈", "壘": "垒", "橋": "桥", "監": "监", "門": "门", "樓": "楼",
    "釣": "钓", "裏": "里",
    "書": "书", "門": "门", "國": "国", "職": "职", "軍": "军",
    "衛": "卫", "將": "将", "騎": "骑", "縣": "县", "長": "长",
    "獄": "狱", "贓": "赃", "罰": "罚", "贖": "赎", "斬": "斩",
    "絞": "绞", "詔": "诏", "條": "条", "斷": "断", "讞": "谳",
    "監": "监", "僕": "仆", "卿": "卿",
}

PHONETIC_RE = re.compile(r"从[^。；，、]*?(?:省)?聲")
PUNCT_RE = re.compile(r"[，。、：；“”\"'《》·□\[\]{}()（）〈〉]")


def normalize(text):
    return "".join(TRAD2SIM.get(ch, ch) for ch in text)


def semantic_gloss(gloss):
    """剥离形声偏旁段与标点，得到可用于语义匹配的训释正文。"""
    return normalize(PHONETIC_RE.sub("", gloss))


def classify(table, gloss):
    """返回 (kind, keyword)；未命中域内任何规则 -> ('other', None)。"""
    g = semantic_gloss(gloss)
    domain = DOMAIN[table]
    for kind, kws in RULES:
        if kind not in domain:
            continue
        for kw in kws:
            if kw in g:
                return kind, kw
    return "other", None


def is_interlinear(name, gloss):
    """单字名 + gloss 仅「某也」式短互训（<=4 字，以也结尾或同名）。"""
    if len(name) != 1:
        return False
    g = PUNCT_RE.sub("", normalize(gloss))
    if len(g) > 4:
        return False
    return g.endswith("也") or g == normalize(name)
