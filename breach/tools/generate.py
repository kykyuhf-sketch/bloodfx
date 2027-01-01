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
         pad=(160,20,30), sleeve=(60,70,50), green=(60,90,45), lens=(70,170,230), sand=(185,155,105))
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
for name, elements in G.items():
    for e in elements:
        assert all(-16 <= v <= 32 for v in e['from'] + e['to']), name
    write(f'models/item/{name}.json', {"textures": {"p": "breachline:item/palette", "particle": "breachline:item/palette"},
                                       "elements": elements, "display": DISPLAY})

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
             'key.breachline.reload': 'Перезарядка', 'key.categories.breachline': 'Breach Line'})
write('lang/uk_ua.json', lang); write('lang/en_us.json', lang)
