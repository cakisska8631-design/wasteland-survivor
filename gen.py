"""빌드 전에 텍스처, 모델, 언어, 조합법 파일을 만든다 (파이썬 기본 기능만 사용)"""
import json, os, struct, zlib, random

R = "src/main/resources/"
A = R + "assets/kw/"
random.seed(7)

def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    mode = "wb" if isinstance(data, bytes) else "w"
    with open(path, mode, **({} if mode == "wb" else {"encoding": "utf-8"})) as f:
        f.write(data)

def js(path, obj):
    write(path, json.dumps(obj, ensure_ascii=False, indent=1))

class Img:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.p = [[(0, 0, 0, 0)] * w for _ in range(h)]
    def dot(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.p[y][x] = c if len(c) == 4 else (*c, 255)
    def rect(self, x, y, w, h, c, noise=0):
        for j in range(y, y + h):
            for i in range(x, x + w):
                n = random.randint(-noise, noise)
                self.dot(i, j, tuple(max(0, min(255, v + n)) for v in c))
    def line(self, x0, y0, x1, y1, c, thick=1):
        n = max(abs(x1 - x0), abs(y1 - y0), 1)
        for k in range(n + 1):
            x, y = round(x0 + (x1 - x0) * k / n), round(y0 + (y1 - y0) * k / n)
            for t in range(thick):
                self.dot(x + t, y, c)
    def outline(self):
        add = [(x, y) for y in range(self.h) for x in range(self.w) if not self.p[y][x][3] and any(
            0 <= x + a < self.w and 0 <= y + b < self.h and self.p[y + b][x + a][3] == 255
            for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))]
        for x, y in add:
            self.p[y][x] = (30, 22, 18, 255)
    def save(self, path):
        raw = b"".join(b"\0" + bytes(v for px in row for v in px) for row in self.p)
        def chunk(t, d):
            return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
        write(path, b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", self.w, self.h, 8, 6, 0, 0, 0))
              + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))

STEEL, DARK, BRONZE, LEATHER, RUST = (190, 198, 205), (90, 96, 104), (184, 134, 62), (112, 72, 42), (150, 88, 52)
WHITE, RED, GOLD, PAPER, GREEN = (232, 228, 214), (188, 48, 42), (232, 186, 54), (218, 198, 148), (90, 150, 70)

# ---------- 아이템 아이콘 ----------
def icon(name, draw):
    im = Img(16, 16)
    draw(im)
    im.outline()
    im.save(A + f"textures/item/{name}.png")
    js(A + f"models/item/{name}.json", {"parent": "item/generated", "textures": {"layer0": f"kw:item/{name}"}})

def bandage(i):
    i.rect(3, 4, 10, 9, WHITE, 8); i.rect(3, 7, 10, 1, (190, 180, 160)); i.rect(3, 10, 10, 1, (190, 180, 160))
    i.rect(7, 5, 2, 6, RED); i.rect(5, 7, 6, 2, RED)
def splint(i):
    i.line(3, 13, 11, 3, BRONZE, 2); i.line(6, 14, 14, 4, LEATHER, 2); i.line(5, 9, 11, 11, WHITE, 2); i.line(8, 5, 13, 7, WHITE, 2)
def repair(i):
    i.rect(2, 6, 12, 8, DARK, 10); i.rect(5, 3, 6, 1, STEEL); i.rect(5, 3, 1, 3, STEEL); i.rect(10, 3, 1, 3, STEEL)
    i.line(5, 12, 10, 8, GOLD, 2); i.rect(10, 7, 3, 3, STEEL)
def jerky(i):
    i.line(3, 11, 11, 3, (130, 56, 34), 4); i.line(5, 11, 11, 5, (176, 92, 54)); i.line(4, 9, 8, 5, (96, 40, 28))
def coin(i):
    for y in range(16):
        for x in range(16):
            d = (x - 7.5) ** 2 + (y - 7.5) ** 2
            if d < 36: i.dot(x, y, GOLD if d < 20 else (178, 132, 30))
    i.rect(7, 5, 2, 6, (120, 86, 20)); i.rect(5, 7, 6, 2, (120, 86, 20))
def bounty(i):
    i.rect(3, 2, 10, 12, PAPER, 8); i.rect(5, 4, 6, 4, DARK); i.rect(6, 5, 1, 1, WHITE); i.rect(9, 5, 1, 1, WHITE)
    i.rect(5, 10, 6, 1, LEATHER); i.rect(9, 11, 3, 3, RED)
def contract(i):
    i.rect(4, 2, 9, 12, PAPER, 6); i.rect(3, 2, 11, 2, LEATHER); i.rect(3, 13, 11, 2, LEATHER)
    for y in (5, 7, 9): i.rect(6, y, 5, 1, DARK)
    i.rect(6, 11, 2, 2, RED)
def flag(i):
    i.line(3, 1, 3, 14, BRONZE, 2); i.rect(5, 2, 9, 7, RED, 10); i.rect(12, 4, 2, 3, (0, 0, 0, 0)); i.rect(7, 4, 3, 3, GOLD)
def plan(i):
    i.rect(2, 3, 12, 10, (52, 96, 158), 6); i.line(4, 8, 8, 4, WHITE); i.line(8, 4, 11, 8, WHITE)
    i.rect(5, 8, 1, 4, WHITE); i.rect(10, 8, 1, 4, WHITE); i.rect(5, 11, 6, 1, WHITE)

for n, f in [("bandage", bandage), ("splint", splint), ("repair_kit", repair), ("jerky", jerky), ("coin", coin),
             ("bounty_ticket", bounty), ("contract", contract), ("war_flag", flag), ("base_plan", plan)]:
    icon(n, f)

for g, col, acc in [("old", RUST, LEATHER), ("steel", STEEL, DARK), ("fine", (70, 82, 110), GOLD)]:
    def arm(i, col=col, acc=acc):
        i.line(2, 3, 7, 8, col, 3); i.line(7, 8, 11, 11, col, 3); i.rect(7, 7, 3, 3, acc)
        i.line(12, 11, 14, 11, col); i.line(12, 12, 13, 14, col); i.line(10, 13, 10, 14, col)
    def leg(i, col=col, acc=acc):
        i.rect(5, 1, 5, 5, col, 8); i.rect(5, 6, 5, 2, acc); i.rect(6, 8, 3, 5, col, 8); i.rect(6, 13, 8, 2, col); i.rect(5, 2, 5, 1, acc)
    icon("arm_" + g, arm)
    icon("leg_" + g, leg)

# ---------- 입체 무기 ----------
def box(x0, y0, z0, x1, y1, z1, color):
    u, v = (color % 4) * 4, (color // 4) * 4
    return {"from": [x0, y0, z0], "to": [x1, y1, z1],
            "faces": {f: {"uv": [u, v, u + 4, v + 4], "texture": "#t"} for f in ("north", "south", "east", "west", "up", "down")}}

def weapon(name, colors, elements, top):
    im = Img(16, 16)
    for k, c in enumerate(colors):
        im.rect((k % 4) * 4, (k // 4) * 4, 4, 4, c, 9)
    im.save(A + f"textures/item/{name}.png")
    s = min(1.0, 19.0 / top)
    off = -(top / 2 - 8) * s * 0.707
    js(A + f"models/item/{name}.json", {
        "textures": {"t": f"kw:item/{name}", "particle": f"kw:item/{name}"}, "elements": elements, "gui_light": "front",
        "display": {
            "thirdperson_righthand": {"rotation": [0, -90, 10], "translation": [0, 2.7, 0.7], "scale": [0.85, 0.85, 0.85]},
            "thirdperson_lefthand": {"rotation": [0, 90, -10], "translation": [0, 2.7, 0.7], "scale": [0.85, 0.85, 0.85]},
            "firstperson_righthand": {"rotation": [0, -90, -20], "translation": [1.13, 2.2, 0.9], "scale": [0.68, 0.68, 0.68]},
            "firstperson_lefthand": {"rotation": [0, 90, 20], "translation": [1.13, 2.2, 0.9], "scale": [0.68, 0.68, 0.68]},
            "gui": {"rotation": [0, 0, -45], "translation": [round(off, 2), round(off, 2), 0], "scale": [s, s, s]},
            "ground": {"translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]},
            "fixed": {"rotation": [0, 0, -45], "translation": [round(off, 2), round(off, 2), 0], "scale": [s, s, s]}}})

def grip(): return [box(7.25, 0, 7.25, 8.75, 5, 8.75, 2), box(6.9, -1, 6.9, 9.1, 0, 9.1, 3)]

weapon("rusty_blade", [RUST, (120, 120, 118), LEATHER, DARK],
       grip() + [box(5.5, 5, 7, 10.5, 6, 9, 3), box(6.8, 6, 7.6, 9.2, 16, 8.4, 0), box(9.2, 8, 7.7, 9.8, 13, 8.3, 1), box(6.8, 16, 7.6, 8.4, 18, 8.4, 1)], 18)
weapon("long_katana", [STEEL, WHITE, (44, 40, 56), BRONZE],
       grip() + [box(6, 5, 6.5, 10, 5.8, 9.5, 3), box(7.2, 5.8, 7.6, 8.6, 17, 8.4, 0), box(7.6, 17, 7.6, 9, 24, 8.4, 0), box(8.5, 7, 7.7, 9, 17, 8.3, 1)], 24)
weapon("slab_sword", [(108, 112, 118), STEEL, LEATHER, DARK],
       [box(7, -3, 7, 9, 6, 9, 2), box(6.5, -4, 6.5, 9.5, -3, 9.5, 3), box(3, 6, 6.5, 13, 8, 9.5, 3), box(4, 8, 7.2, 12, 28, 8.8, 0),
        box(12, 8, 7.6, 12.8, 28, 8.4, 1), box(4, 28, 7.2, 9, 31, 8.8, 0), box(5, 11, 7, 7, 13, 9, 3), box(5, 22, 7, 7, 24, 9, 3)], 28)
weapon("cult_blade", [WHITE, GOLD, (60, 64, 78), RED],
       grip() + [box(4, 5, 7, 12, 6.5, 9, 1), box(7.2, 6.5, 7.5, 8.8, 20, 8.5, 0), box(7.7, 7, 7.4, 8.3, 17, 8.6, 1), box(7.4, 20, 7.6, 8.6, 22, 8.4, 0), box(7, 4.8, 6.8, 9, 6.8, 9.2, 3)], 22)
weapon("sand_saber", [(214, 196, 150), BRONZE, LEATHER, RED],
       grip() + [box(5.5, 5, 7, 10.5, 6, 9, 1), box(7, 6, 7.6, 9, 11, 8.4, 0), box(7.6, 11, 7.6, 10, 16, 8.4, 0), box(8.8, 16, 7.6, 11.4, 20, 8.4, 0), box(10.2, 20, 7.7, 12, 22, 8.3, 0), box(6.5, -2, 7.5, 7.5, 0, 8.5, 3)], 22)
weapon("guild_spike", [STEEL, (60, 110, 80), DARK, GOLD],
       grip() + [box(6, 5, 6, 10, 7, 10, 1), box(7.3, 7, 7.3, 8.7, 18, 8.7, 0), box(7.6, 18, 7.6, 8.4, 22, 8.4, 0), box(6.2, 10, 7.6, 7.3, 11, 8.4, 3), box(8.7, 14, 7.6, 9.8, 15, 8.4, 3)], 22)

# ---------- 몹 스킨 ----------
def part(im, u, v, w, h, d, c, noise=7):
    im.rect(u + d, v, w * 2, d, c, noise)
    im.rect(u, v + d, d * 2 + w * 2, h, c, noise)

# id: (피부, 옷, 바지, 모자, 장식, 문양)
MOBS = {
    "bandit": ((188, 140, 104), (122, 92, 60), (70, 60, 48), (140, 44, 36), RED, "mask"),
    "bandit_boss": ((168, 118, 88), (70, 36, 32), (40, 34, 32), (30, 26, 26), GOLD, "scar"),
    "cult_soldier": ((206, 170, 140), (214, 214, 208), (120, 122, 130), (214, 214, 208), GOLD, "cross"),
    "cult_captain": ((206, 170, 140), (44, 46, 60), (30, 32, 42), (232, 228, 214), RED, "cross"),
    "sand_soldier": ((160, 96, 70), (206, 176, 118), (150, 116, 70), None, BRONZE, "horn"),
    "sand_captain": ((142, 80, 60), (176, 70, 46), (110, 80, 50), None, GOLD, "horn"),
    "guild_guard": ((196, 150, 116), (62, 112, 82), (50, 70, 60), (90, 96, 104), STEEL, "belt"),
    "guild_captain": ((196, 150, 116), (36, 82, 60), (30, 48, 40), (184, 134, 62), GOLD, "belt"),
    "settler": ((198, 152, 118), (156, 134, 100), (96, 80, 62), None, LEATHER, "belt"),
    "mercenary": ((180, 134, 100), (60, 66, 90), (44, 44, 56), (112, 72, 42), STEEL, "scar"),
    "weapon_merchant": ((190, 144, 112), (96, 56, 40), (60, 44, 34), (90, 96, 104), STEEL, "apron"),
    "limb_merchant": ((200, 160, 130), (80, 96, 130), (50, 56, 76), (232, 186, 54), BRONZE, "goggle"),
    "food_merchant": ((206, 158, 120), (184, 110, 60), (104, 72, 44), (232, 228, 214), GREEN, "apron"),
    "caravan": ((176, 128, 96), (132, 70, 110), (80, 52, 70), (206, 176, 118), GOLD, "mask"),
}

for name, (skin, cloth, pants, hat, acc, mark) in MOBS.items():
    im = Img(64, 64)
    part(im, 0, 0, 8, 8, 8, skin, 5)
    part(im, 16, 16, 8, 12, 4, cloth)
    for u, v in ((40, 16), (32, 48)):
        part(im, u, v, 4, 12, 4, cloth); im.rect(u, v + 13, 16, 3, skin, 4)
    for u, v in ((0, 16), (16, 48)):
        part(im, u, v, 4, 12, 4, pants); im.rect(u, v + 12, 16, 4, (52, 38, 28), 5)
    for x in (9, 13):
        im.rect(x, 12, 2, 1, WHITE); im.dot(x + 1 if x == 9 else x, 12, (30, 30, 40))
    im.rect(11, 14, 2, 1, (120, 70, 60))
    im.rect(8, 8, 8, 2, (52, 36, 26), 8); im.rect(24, 8, 8, 6, (52, 36, 26), 8)
    im.rect(20, 29, 8, 2, LEATHER); im.rect(23, 29, 2, 2, acc)
    if mark == "mask": im.rect(8, 13, 8, 3, acc, 8)
    if mark == "scar": im.line(9, 10, 12, 15, (130, 50, 46))
    if mark == "cross": im.rect(23, 21, 2, 7, acc); im.rect(21, 23, 6, 2, acc)
    if mark == "horn": im.rect(8, 8, 2, 3, WHITE); im.rect(14, 8, 2, 3, WHITE); im.line(20, 20, 27, 27, acc, 2)
    if mark == "apron": im.rect(21, 23, 6, 9, (176, 150, 110), 6); im.line(21, 20, 22, 23, acc); im.line(26, 20, 25, 23, acc)
    if mark == "goggle": im.rect(8, 11, 8, 3, DARK); im.rect(9, 11, 2, 2, (120, 210, 220)); im.rect(13, 11, 2, 2, (120, 210, 220))
    if mark == "belt": im.line(20, 20, 27, 28, acc)
    if hat:  # 겉 머리층
        im.rect(40, 0, 8, 8, hat, 9); im.rect(32, 8, 32, 3, hat, 9); im.rect(56, 11, 8, 4, hat, 9)
        im.rect(40, 10, 8, 1, acc)
    im.save(A + f"textures/entity/{name}.png")
    egg = Img(16, 16)
    for y in range(16):
        ry = (y - 8.5) / 6.5
        for x in range(16):
            if ((x - 7.5) / (4.6 + ry * 0.9)) ** 2 + ry ** 2 <= 1:
                egg.dot(x, y, cloth if y > 7 else skin)
    egg.rect(5, 6, 2, 1, (30, 30, 40)); egg.rect(9, 6, 2, 1, (30, 30, 40))
    if hat: egg.rect(5, 2, 6, 3, hat)
    if mark == "mask": egg.rect(4, 8, 8, 2, acc)
    elif mark == "scar": egg.line(5, 4, 8, 9, RED)
    elif mark == "cross": egg.rect(7, 9, 2, 5, acc); egg.rect(5, 10, 6, 2, acc)
    elif mark == "horn": egg.line(2, 2, 5, 5, WHITE, 2); egg.line(13, 2, 10, 5, WHITE, 2)
    elif mark == "apron": egg.rect(6, 9, 4, 5, PAPER)
    elif mark == "goggle": egg.rect(4, 5, 3, 3, (120, 210, 220)); egg.rect(9, 5, 3, 3, (120, 210, 220))
    else: egg.rect(4, 11, 8, 1, acc)
    if "captain" in name or "boss" in name: egg.rect(5, 0, 6, 2, GOLD); egg.dot(7, 0, RED)
    egg.outline()
    egg.save(A + f"textures/item/{name}_egg.png")
    js(A + f"models/item/{name}_egg.json", {"parent": "item/generated", "textures": {"layer0": f"kw:item/{name}_egg"}})

beast = Img(64, 64)
beast.rect(0, 0, 64, 64, (138, 108, 82), 16)
for k in range(2, 42, 5): beast.line(k, 9, k + 2, 20, (86, 64, 50))
beast.rect(44, 0, 20, 14, (222, 212, 188), 10)
beast.rect(7, 30, 2, 2, (240, 180, 30)); beast.rect(11, 30, 2, 2, (240, 180, 30))
beast.rect(26, 22, 18, 7, (150, 60, 54), 8)
for x in range(31, 39, 2): beast.dot(x, 27, WHITE)
beast.save(A + "textures/entity/bone_beast.png")

def beast_egg(i):
    for y in range(16):
        for x in range(16):
            if ((x - 7.5) / 5) ** 2 + ((y - 8.5) / 6.5) ** 2 <= 1: i.dot(x, y, (138, 108, 82))
    for x in (4, 7, 10): i.line(x, 2, x, 5, WHITE, 2)
    i.rect(5, 8, 2, 2, GOLD); i.rect(9, 8, 2, 2, GOLD); i.rect(5, 12, 6, 1, WHITE)
icon("bone_beast_egg", beast_egg)

# ---------- 모드 아이콘 ----------
ic = Img(64, 64)
for y in range(64):
    ic.rect(0, y, 64, 1, (220 - y, 140 - y, 70 - y // 2) if y < 44 else (150, 112, 70), 3)
ic.rect(40, 8, 12, 12, (250, 220, 120))
ic.line(14, 54, 46, 12, (60, 56, 62), 9); ic.line(17, 52, 47, 13, STEEL, 2); ic.line(8, 40, 28, 56, BRONZE, 4); ic.line(8, 60, 15, 51, LEATHER, 5)
ic.save(A + "icon.png")

# ---------- 소리, 언어 ----------
js(A + "sounds.json", {s: {"sounds": [f"kw:{s}"]} for s in ("slash", "heal", "horn")})
NAMES = dict(rusty_blade="녹슨 칼", long_katana="장도", slab_sword="거대 철판검", cult_blade="교단 성검", sand_saber="모래 곡도",
             guild_spike="연맹 쇠침검", bandage="붕대", splint="부목", repair_kit="수리 키트", jerky="말린 고기", coin="황야 동전",
             bounty_ticket="현상금 증서", contract="동료 계약서", war_flag="점령 깃발", base_plan="거점 설계도",
             arm_old="낡은 의수", arm_steel="강철 의수", arm_fine="고급 의수", leg_old="낡은 의족", leg_steel="강철 의족", leg_fine="고급 의족")
MOB_NAMES = dict(zip(list(MOBS), ["황야 도적", "도적 두목", "교단 병사", "교단 심문관", "왕국 전사", "왕국 대장", "연맹 호위",
                                  "연맹 호위대장", "황야 주민", "떠돌이 용병", "무기 상인", "의수 상인", "식료품 상인", "떠돌이 상단"]))
MOB_NAMES["bone_beast"] = "뼈갈이 짐승"
lang = {f"item.kw.{k}": v for k, v in NAMES.items()}
for k, v in MOB_NAMES.items():
    lang[f"entity.kw.{k}"] = v
    lang[f"item.kw.{k}_egg"] = v + " 소환 알"
lang.update({"key.categories.kw": "황야의 생존자", "key.kw.body": "몸 상태 화면", "key.kw.faction": "세력 화면",
             "key.kw.command": "동료 명령 변경", "key.kw.skill": "필살 베기", "generator.kw.wasteland": "황야"})
for code in ("ko_kr", "en_us"):
    js(A + f"lang/{code}.json", lang)

# ---------- 조합법 ----------
I = lambda n: {"item": n if ":" in n else "minecraft:" + n}
def recipe(name, pattern, keys, count=1):
    js(R + f"data/kw/recipe/{name}.json", {"type": "minecraft:crafting_shaped", "pattern": pattern,
        "key": {k: I(v) for k, v in keys.items()}, "result": {"id": "kw:" + name, "count": count}})
S = "stick"
recipe("rusty_blade", ["C", "C", "S"], {"C": "copper_ingot", "S": S})
recipe("long_katana", ["  I", " I ", "L  "], {"I": "iron_ingot", "L": "leather"})
recipe("slab_sword", ["BB", "BB", " S"], {"B": "iron_block", "S": S})
recipe("cult_blade", ["I", "G", "S"], {"I": "iron_ingot", "G": "gold_ingot", "S": S})
recipe("sand_saber", ["II", "I ", "S "], {"I": "iron_ingot", "S": S})
recipe("guild_spike", ["I", "I", "E"], {"I": "iron_ingot", "E": "emerald"})
recipe("bandage", ["SPS"], {"S": "string", "P": "paper"}, 3)
recipe("splint", ["S S", "SWS", "S S"], {"S": S, "W": "string"}, 2)
recipe("repair_kit", [" I ", "IRI", " I "], {"I": "iron_nugget", "R": "redstone"}, 2)
recipe("jerky", ["BS"], {"B": "cooked_beef", "S": "sugar"}, 3)
recipe("coin", ["G"], {"G": "gold_ingot"}, 8)
recipe("bounty_ticket", ["GGG", "GPG", "GGG"], {"G": "gold_ingot", "P": "paper"})
recipe("contract", ["PPP", " G "], {"P": "paper", "G": "gold_ingot"})
recipe("war_flag", ["SWW", "SWW", "S  "], {"S": S, "W": "red_wool"})
recipe("base_plan", ["PPP", "PCP", "PPP"], {"P": "paper", "C": "crafting_table"})
for g, m in (("old", "copper_ingot"), ("steel", "iron_ingot"), ("fine", "diamond")):
    recipe("arm_" + g, ["M  ", " R ", "  M"], {"M": m, "R": "redstone"})
    recipe("leg_" + g, [" M ", " R ", " MM"], {"M": m, "R": "redstone"})
print("생성 완료")
