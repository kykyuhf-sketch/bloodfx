import json, struct, zlib, random, os
R = os.path.join(os.path.dirname(__file__), '..', 'src/main/resources/assets/breachline')
def write(path, data):
    p = os.path.join(R, path); os.makedirs(os.path.dirname(p), exist_ok=True)
    open(p, 'wb').write(data if isinstance(data, bytes) else json.dumps(data, ensure_ascii=False).encode())
def png(w, h, px):
    raw = b''.join(b'\0' + b''.join(bytes(px(x, y)) for x in range(w)) for y in range(h))
    c = lambda t, d: struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d))
    return b'\x89PNG\r\n\x1a\n' + c(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0)) + c(b'IDAT', zlib.compress(raw)) + c(b'IEND', b'')

# палітра: 16 кольорів клітинками 4x4
C = dict(dark=(35,36,40), mid=(75,77,82), wood=(115,75,42), steel=(190,195,205), glove=(28,28,30),
         pad=(160,20,30), sleeve=(60,70,50), green=(60,90,45), lens=(70,170,230), sand=(185,155,105),
         ruby=(150,20,35), azure=(30,120,190), crimson=(130,15,25), forest=(70,90,50), neon=(0,230,255))
names = list(C)
def pal(x, y):
    i = y // 4 * 4 + x // 4
    return (*C[names[i]], 255) if i < len(names) else (0, 0, 0, 0)
write('textures/item/palette.png', png(16, 16, pal))

def cube(x, y, z, w, h, d, color):
    i = names.index(color); u, v = i % 4 * 4, i // 4 * 4
    face = {"uv": [u + 1, v + 1, u + 3, v + 3], "texture": "#p"}
    return {"from": [x - w/2, y - h/2, z - d/2], "to": [x + w/2, y + h/2, z + d/2],
            "faces": {f: face for f in ("north","south","east","west","up","down")}}
def hand(x, y, z):  # рукавичка з накладками і рукав
    return [cube(x, y, z, 3, 3, 2.6, 'glove'), cube(x, y + 1.6, z - 0.4, 2.8, 0.6, 1, 'pad'),
            cube(x + 0.4, y - 0.8, z + 2.2, 2.4, 2.4, 2, 'glove'), cube(x + 1, y - 1.8, z + 6, 3, 3, 6, 'sleeve')]

G = {
 'p9':    [cube(8,6,9,1.6,4,2,'dark'), cube(8,9,7,1.8,2,8,'mid'), cube(8,10.3,3.5,.4,.6,.5,'dark')] + hand(8,6,9.5),
 'hornet':[cube(8,6,9,1.6,4,2,'dark'), cube(8,9,7,2,2.6,9,'mid'), cube(8,9,1,1,1,4,'dark'), cube(8,5.5,5,1.4,5,1.6,'dark'),
           cube(8,9,13,.8,2,4,'dark')] + hand(8,6,9.5) + hand(6.6,7,4),
 'falcon':[cube(8,6,10,1.6,4,2,'dark'), cube(8,9,8,2,3,10,'mid'), cube(8,9,-1,2.2,2.2,8,'sand'), cube(8,9.3,-7,.8,.8,6,'dark'),
           cube(8,5,6,1.4,5,2.2,'dark'), cube(8,8.2,16,1.6,3,6,'sand'), cube(8,11,7,.8,1,7,'dark')] + hand(8,6,10.5) + hand(6.6,7.5,-1),
 'ram':   [cube(8,6,10,1.8,4,2.2,'wood'), cube(8,9,8,2.2,2.8,7,'dark'), cube(8,9.8,-2,1.4,1.4,13,'mid'), cube(8,8,-1,1.2,1.2,11,'dark'),
           cube(8,8,-2,2.2,2,4,'wood'), cube(8,8,15,1.8,3,7,'wood')] + hand(8,6,10.5) + hand(6.6,6.5,-2),
 'needle':[cube(8,6,10,1.8,4,2,'dark'), cube(8,9,6,2.2,3,14,'green'), cube(8,9.3,-8,1,1,15,'dark'), cube(8,9.3,-15,1.8,1.6,2,'mid'),
           cube(8,12.6,6,1.8,1.8,9,'dark'), cube(8,12.6,1.3,2.2,2.2,.6,'lens'), cube(8,11,6,.8,1.6,3,'mid'),
           cube(8,8,16,1.8,3.6,7,'green')] + hand(8,6,10.5) + hand(6.6,7,1),
 'knife': [cube(8,6,10,1.2,2,4,'dark'), cube(8,6,7.7,1.4,3.4,.6,'mid'), cube(8,6.4,3.5,.5,2,8,'steel'), cube(8,6.8,-1.5,.5,1.2,2,'steel')] + hand(8,6,10),
 'frag':  [cube(8,8,8,5,6,5,'green'), cube(8,12,8,2,2,2,'mid'), cube(10,11,8,.8,4,1.4,'steel')],
}
DISPLAY = {
 "firstperson_righthand": {"rotation": [0,0,0], "translation": [1,2.5,0], "scale": [.8,.8,.8]},
 "thirdperson_righthand": {"rotation": [0,0,0], "translation": [0,1.5,-1], "scale": [.65,.65,.65]},
 "gui": {"rotation": [20,-90,0], "translation": [0,0,0], "scale": [.55,.55,.55]},
 "ground": {"translation": [0,2,0], "scale": [.4,.4,.4]},
}
SKINS = [None, 'sand', 'ruby', 'azure']
GLOVES = [('glove','pad'), ('crimson','dark'), ('forest','sand'), ('dark','neon')]
PAINT = {'mid', 'green', 'wood', 'steel', 'sand'}
def recolor(element, new):
    i = names.index(new); u, v = i % 4 * 4, i // 4 * 4
    face = {"uv": [u + 1, v + 1, u + 3, v + 3], "texture": "#p"}
    return {**element, "faces": {f: face for f in element['faces']}}
def color_of(element):
    u, v = element['faces']['north']['uv'][:2]
    return names[(v - 1) // 4 * 4 + (u - 1) // 4]
TEX = {"p": "breachline:item/palette", "particle": "breachline:item/palette"}
for name, elements in G.items():
    for e in elements:
        assert all(-16 <= v <= 32 for v in e['from'] + e['to']), name
    overrides = []
    for si, skin_color in enumerate(SKINS):
        for gi, (main, accent) in enumerate(GLOVES):
            if si == 0 and gi == 0: continue
            out = []
            for e in elements:
                c = color_of(e)
                # рукавички: 'glove' і 'pad' є лише на руках
                if c == 'glove': e = recolor(e, main)
                elif c == 'pad': e = recolor(e, accent)
                elif c in PAINT and skin_color: e = recolor(e, skin_color)
                out.append(e)
            n = si * 4 + gi
            write(f'models/item/{name}_{n}.json', {"textures": TEX, "elements": out, "display": DISPLAY})
            overrides.append({"predicate": {"breachline:look": n / 100}, "model": f"breachline:item/{name}_{n}"})
    for si, skin_color in enumerate(SKINS):
        out = [recolor(e, skin_color) if skin_color and color_of(e) in PAINT else e
               for e in elements if color_of(e) not in ('glove', 'pad', 'sleeve')]
        n = 16 + si
        write(f'models/item/{name}_{n}.json', {"textures": TEX, "elements": out, "display": DISPLAY})
        overrides.append({"predicate": {"breachline:look": n / 100}, "model": f"breachline:item/{name}_{n}"})
    write(f'models/item/{name}.json', {"textures": TEX, "elements": elements, "display": DISPLAY, "overrides": overrides})

# бомба
bomb = [cube(8,2,8,10,4,8,'dark'), cube(6,4.4,8,3,.8,5,'crimson'), cube(10.5,4.4,8,3,.8,3,'neon'), cube(8,4.8,5,8,.4,.6,'pad')]
write('models/block/charge.json', {"textures": TEX, "elements": bomb})
write('blockstates/charge.json', {"variants": {"": {"model": "breachline:block/charge"}}})

# власні синтезовані звуки
import math, subprocess, wave, tempfile
def sound(name, seconds, fn):
    rnd = random.Random(name); rate = 44100; low = [0.0]
    def noise(k):
        low[0] += k * (rnd.uniform(-1, 1) - low[0]); return low[0]
    data = b''.join(struct.pack('<h', int(30000 * max(-1, min(1, fn(i / rate, noise))))) for i in range(int(rate * seconds)))
    wav = os.path.join(tempfile.mkdtemp(), 'a.wav')
    with wave.open(wav, 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(rate); w.writeframes(data)
    os.makedirs(os.path.join(R, 'sounds'), exist_ok=True)
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', wav, '-c:a', 'libvorbis', os.path.join(R, 'sounds', name + '.ogg')], check=True)
def gun(k, decay, thump, gain):
    return lambda t, n: gain * math.exp(-t * decay) * (n(k) * 2.2 + 0.6 * math.sin(2 * math.pi * thump * t * math.exp(-t * 6)))
sound('shot_pistol', .3, gun(.6, 22, 160, .8))
sound('shot_rifle', .28, gun(.45, 20, 110, .9))
sound('shot_shotgun', .6, gun(.25, 9, 70, 1.2))
sound('shot_sniper', .9, gun(.35, 6, 55, 1.2))
def clicks(t, n):
    return sum(math.exp(-(t - s) * 90) * n(.8) for s in (0.05, 0.45, 0.9) if t >= s)
sound('reload', 1.1, clicks)
sound('beep', .1, lambda t, n: .5 * math.sin(2 * math.pi * 1900 * t))
sound('planted', .7, lambda t, n: .5 * math.sin(2 * math.pi * (500 if int(t * 8) % 2 else 800) * t))
sound('defused', .6, lambda t, n: .5 * math.sin(2 * math.pi * (600 + int(t * 6) * 150) * t))
write('sounds.json', {k: {"sounds": ["breachline:" + k]} for k in
      ['shot_pistol','shot_rifle','shot_shotgun','shot_sniper','reload','beep','planted','defused']})

def skin(name, uniform, accent):
    rnd = random.Random(name)
    def px(x, y):
        c = uniform
        if y < 16 and x < 32:  # голова: маска з прорізом для очей
            c = (25, 25, 28)
            if 8 <= x < 16 and 11 <= y < 13: c = (215, 170, 135)
            if (x, y) in ((10, 12), (13, 12)): c = (20, 20, 20)
        elif 20 <= x < 28 and 22 <= y < 28: c = accent
        elif y >= 28 and (x < 16 or 40 <= x < 56): c = (30, 30, 32)  # черевики та рукавички
        n = rnd.randint(-8, 8)
        return (*(max(0, min(255, v + n)) for v in c), 0 if (y < 16 and x >= 32) else 255)
    write(f'textures/entity/{name}.png', png(64, 64, px))
skin('shadow', (95, 70, 45), (210, 130, 40))
skin('guard', (40, 60, 95), (60, 140, 220))

items = dict(p9='Пістолет П-9', hornet='ПП «Шершень»', falcon='Гвинтівка «Сокіл»', ram='Дробовик «Таран»',
             needle='Снайперка «Голка»', knife='Ніж «Ікло»', frag='Осколкова граната')
lang = {f'item.breachline.{k}': v for k, v in items.items()}
lang.update({'entity.breachline.soldier': 'Боєць', 'entity.breachline.grenade': 'Граната',
             'key.breachline.reload': 'Перезарядка', 'key.breachline.shop': 'Магазин', 'block.breachline.charge': 'Заряд', 'key.categories.breachline': 'Breach Line'})
write('lang/uk_ua.json', lang); write('lang/en_us.json', lang)

# плями крові: 0-2 бризки, 3 калюжа
def splat(v):
    rnd = random.Random(v * 31 + 5)
    if v < 3:
        dots = [(8 + rnd.uniform(-1, 1), 8 + rnd.uniform(-1, 1), 3.2)] + \
               [(rnd.uniform(1, 15), rnd.uniform(1, 15), rnd.uniform(.6, 1.7)) for _ in range(11)]
    else:
        dots = [(8, 8, 6.6)] + [(8 + rnd.uniform(-4, 4), 8 + rnd.uniform(-4, 4), rnd.uniform(2, 3.8)) for _ in range(7)]
    def px(x, y):
        if any((x + .5 - a) ** 2 + (y + .5 - b) ** 2 <= r * r for a, b, r in dots):
            s = rnd.randint(-12, 12)
            return (105 + s, 0, 4, 255)
        return (0, 0, 0, 0)
    return png(16, 16, px)
variants = {}
turn = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'east': {'x': 90, 'y': 90},
        'south': {'x': 90, 'y': 180}, 'west': {'x': 90, 'y': 270}}
for v in range(4):
    write(f'textures/block/splat{v}.png', splat(v))
    write(f'models/block/splat{v}.json', {"render_type": "minecraft:cutout",
        "textures": {"s": f"breachline:block/splat{v}", "particle": f"breachline:block/splat{v}"},
        "elements": [{"from": [0, 0.1, 0], "to": [16, 0.1, 16],
                      "faces": {"up": {"uv": [0, 0, 16, 16], "texture": "#s"}}}]})
    for face, rot in turn.items():
        variants[f'facing={face},variant={v}'] = {"model": f"breachline:block/splat{v}", **rot}
write('blockstates/splat.json', {"variants": variants})

def glove(color, accent):
    def px(x, y):
        right = (40 <= x < 56 and 28 <= y < 32) or (48 <= x < 52 and 16 <= y < 20)
        left = (32 <= x < 48 and 60 <= y < 64) or (40 <= x < 44 and 48 <= y < 52)
        if not (right or left): return (0, 0, 0, 0)
        return (*C[accent if y in (28, 60) else color], 255)
    return png(64, 64, px)
for i, (main, accent) in enumerate(GLOVES):
    write(f'textures/entity/glove{i}.png', glove(main, accent))
