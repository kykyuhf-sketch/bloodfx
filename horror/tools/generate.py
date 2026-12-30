"""Builds the monsters: Java model code, textures, sounds and a preview picture.

Model space is Minecraft's: y points down, the ground is y=24, the front is -z.
"""
import json, math, os, subprocess, wave
import numpy as np
from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/nightfall')
JAVA = os.path.join(ROOT, 'src/main/java/com/nightfall')
TEX = 256
rng = np.random.default_rng(13)


def part(name, parent, pivot, boxes, rot=(0, 0, 0)):
    return dict(name=name, parent=parent, pivot=pivot, boxes=boxes, rot=rot)


def box(x, y, z, w, h, d, mat):
    return dict(o=(x, y, z), s=(w, h, d), mat=mat)


def stalker():
    """Very tall, starved, with a deer skull and antlers."""
    p = [part('body', 'root', (0, -2, 0), [
        box(-2, -18, -1, 4, 20, 3, 'skin'),
        box(-6, -18, -3, 12, 3, 6, 'skin'),
        box(-5, -14, -3, 4, 1, 5, 'bone'), box(1, -14, -3, 4, 1, 5, 'bone'),
        box(-5, -11, -3, 4, 1, 5, 'bone'), box(1, -11, -3, 4, 1, 5, 'bone'),
        box(-4, -8, -3, 3, 1, 4, 'bone'), box(1, -8, -3, 3, 1, 4, 'bone'),
        box(-2, -15, -2, 4, 5, 1, 'flesh'),
        box(-3, 0, -2, 6, 4, 4, 'skin')], rot=(0.18, 0, 0))]
    p.append(part('head', 'body', (0, -18, -1), [
        box(-4, -8, -4, 8, 7, 7, 'skull'),
        box(-2, -5, -10, 4, 4, 6, 'skull'),
        box(-4, -9, -5, 3, 1, 2, 'bone'), box(1, -9, -5, 3, 1, 2, 'bone'),
        box(-2, -1, -10, 1, 2, 1, 'tooth'), box(1, -1, -10, 1, 2, 1, 'tooth'),
        box(-2, -1, -7, 1, 1, 1, 'tooth'), box(1, -1, -7, 1, 1, 1, 'tooth')], rot=(-0.18, 0, 0)))
    p.append(part('jaw', 'head', (0, -1, -3), [
        box(-2, 0, -7, 4, 2, 7, 'jaw'),
        box(-2, -1, -7, 1, 1, 1, 'tooth'), box(1, -1, -7, 1, 1, 1, 'tooth'), box(-1, -1, -5, 1, 1, 1, 'tooth'),
        box(-2, -1, -3, 1, 1, 1, 'tooth'), box(1, -1, -3, 1, 1, 1, 'tooth'),
        box(-1, 2, -5, 2, 1, 4, 'flesh')], rot=(0.3, 0, 0)))
    for i in range(6):
        p.append(part(f'spine{i}', 'body', (0, -17 + i * 3, 2), [box(-1, 0, 0, 2, 2, 2, 'bone'), box(-0.5, 0, 2, 1, 1, 2, 'antler')],
                      rot=(-0.35, 0, 0)))
    for side, sx in (('r', -1), ('l', 1)):
        for n, (dx, tilt) in enumerate(((5, 0.3), (7, 0.7))):
            p.append(part(f'spike_{side}{n}', 'body', (sx * dx, -18, 0), [box(-0.5, -5 + n, -0.5, 1, 5 - n, 1, 'bone')],
                          rot=(-0.2, 0, sx * tilt)))
    for i, (x, ln) in enumerate(((-2, 6), (1, 9))):
        p.append(part(f'entrail{i}', 'body', (x, -7, -2), [box(-0.5, 0, -0.5, 1, ln, 1, 'gut'), box(-1, ln - 1, -1, 2, 2, 1, 'gut')],
                      rot=(-0.15, 0, x * 0.05)))
    for side, sx in (('r', -1), ('l', 1)):
        a = 'antler_' + side
        p.append(part(a, 'head', (sx * 3, -7, 0), [box(-1, -10, -1, 2, 10, 2, 'antler')], rot=(-0.25, 0, sx * 0.55)))
        p.append(part(a + '1', a, (0, -9, 0), [box(-0.5, -8, -0.5, 1, 8, 1, 'antler')], rot=(0.5, 0, sx * 0.6)))
        p.append(part(a + '2', a, (0, -5, 0), [box(-0.5, -7, -0.5, 1, 7, 1, 'antler')], rot=(-0.3, 0, -sx * 0.7)))
        p.append(part('arm_' + side, 'body', (sx * 7, -16, 0), [
            box(-1, -1, -1, 2, 17, 2, 'skin')], rot=(-0.25, 0, -sx * 0.1)))
        p.append(part('fore_' + side, 'arm_' + side, (0, 16, 0), [
            box(-1, 0, -1, 2, 16, 2, 'skin')], rot=(-0.35, 0, 0)))
        for n, dx in enumerate((-1.5, 0, 1.5)):
            p.append(part(f'claw_{side}{n}', 'fore_' + side, (dx, 16, 0), [
                box(-0.5, 0, -0.5, 1, 6, 1, 'skin')], rot=(-0.2, 0, -dx * 0.14)))
            p.append(part(f'tip_{side}{n}', f'claw_{side}{n}', (0, 6, 0), [
                box(-0.5, 0, -0.5, 1, 5, 1, 'claw')], rot=(-0.55, 0, 0)))
        p.append(part('leg_' + side, 'root', (sx * 2.5, 1, 0), [box(-1.5, 0, -1.5, 3, 12, 3, 'skin')], rot=(-0.2, 0, 0)))
        p.append(part('shin_' + side, 'leg_' + side, (0, 11, 0), [
            box(-1, 0, -1, 2, 12, 2, 'skin'), box(-1.5, 11, -4, 3, 1, 5, 'claw')], rot=(0.3, 0, 0)))
    return p


def crawler():
    """A human body bent the wrong way, running on six limbs with an upside-down head."""
    p = [part('body', 'root', (0, 14, 0), [
        box(-4, -3, -7, 8, 6, 9, 'skin'), box(-3, -2, 2, 6, 5, 8, 'skin'),
        box(-1, -4, -6, 2, 1, 2, 'bone'), box(-1, -4, -2, 2, 1, 2, 'bone'),
        box(-1, -4, 2, 2, 2, 2, 'bone'), box(-1, -4, 6, 2, 2, 2, 'bone'),
        box(-3, 3, -5, 6, 1, 7, 'flesh')])]
    p.append(part('head', 'body', (0, -1, -7), [
        box(-4, -4, -7, 8, 7, 7, 'face_down'),
        box(-3, -5, -7, 1, 1, 1, 'tooth'), box(-1, -5, -7, 1, 2, 1, 'tooth'), box(2, -5, -7, 1, 1, 1, 'tooth'),
        box(-5, -2, -5, 1, 2, 2, 'bone'), box(4, -2, -5, 1, 2, 2, 'bone')], rot=(0, 0, 0.2)))
    p.append(part('jaw', 'head', (0, -4, -1), [
        box(-3, -2, -5, 6, 2, 5, 'jaw'),
        box(-3, 0, -5, 1, 1, 1, 'tooth'), box(-1, 0, -5, 1, 2, 1, 'tooth'), box(1, 0, -5, 1, 1, 1, 'tooth'),
        box(2, 0, -3, 1, 1, 1, 'tooth'), box(-3, 0, -3, 1, 1, 1, 'tooth'),
        box(-1, -3, -4, 2, 1, 6, 'flesh')], rot=(-0.3, 0, 0)))
    for i in range(7):
        p.append(part(f'spike{i}', 'body', (0, -3, -5 + i * 2.2), [box(-0.5, -3 - i % 2, -0.5, 1, 3 + i % 2, 1, 'bone')], rot=(-0.5, 0, 0)))
    for side, sx in (('r', -1), ('l', 1)):
        for n, (z, yaw) in enumerate(((-5, 0.55), (0, 0.0), (7, -0.6))):
            u = f'limb_{side}{n}'
            p.append(part(u, 'body', (sx * 4, 0, z), [box(-1, -1, -1, 2, 11, 2, 'skin')], rot=(0, sx * yaw, -sx * 2.15)))
            p.append(part(u + 'b', u, (0, 10, 0), [
                box(-1, -0.5, -1, 2, 15, 2, 'skin'), box(-1.5, 14, -1.5, 3, 2, 3, 'claw')], rot=(0, 0, sx * 1.95)))
    return p


def wraith():
    """A hooded mourner floating above the ground."""
    p = [part('body', 'root', (0, 2, 0), [
        box(-5, -8, -3, 10, 11, 6, 'cloth'),
        box(-4, 3, -3, 8, 6, 5, 'cloth'),
        box(-1, -6, -4, 2, 6, 1, 'flesh')], rot=(0.1, 0, 0))]
    for i, (x, z, ln) in enumerate(((-3, -2, 11), (0, -2, 14), (3, -2, 9), (-2, 1, 13), (2, 1, 12))):
        p.append(part(f'rag{i}', 'body', (x, 8, z), [box(-1.5, 0, -0.5, 3, ln, 1, 'rag')]))
    p.append(part('head', 'body', (0, -8, 0), [
        box(-3, -7, -3, 6, 7, 5, 'face'),
        box(-4, -9, -3, 8, 2, 7, 'cloth'),
        box(-4, -7, -2, 1, 8, 6, 'cloth'), box(3, -7, -2, 1, 8, 6, 'cloth'),
        box(-3, -7, 2, 6, 10, 2, 'cloth'),
        box(-3, -6, -4, 1, 9, 1, 'hair'), box(2, -6, -4, 1, 12, 1, 'hair')], rot=(0.15, 0, 0.12)))
    p.append(part('jaw', 'head', (0, -1, 0), [
        box(-2, 0, -4, 4, 2, 4, 'pale'), box(-2, -1, -4, 1, 1, 1, 'tooth'), box(1, -1, -4, 1, 1, 1, 'tooth')], rot=(0.35, 0, 0)))
    for i in range(7):
        p.append(part(f'crown{i}', 'head', (-3 + i, -9, -1), [box(-0.5, -3 - (i % 3), -0.5, 1, 3 + (i % 3), 1, 'antler')],
                      rot=(-0.2, 0, (i - 3) * 0.14)))
    for i, y in enumerate((-5, -3, -1)):
        p.append(part(f'rib{i}', 'body', (0, y, -4), [box(-4, 0, 0, 3, 1, 1, 'bone'), box(1, 0, 0, 3, 1, 1, 'bone')]))
    for i, (x, z, ln) in enumerate(((-4, 0, 17), (4, 0, 15), (0, 2, 19))):
        p.append(part(f'veil{i}', 'body', (x, -6, z + 2), [box(-2, 0, 0, 4, ln, 1, 'rag')], rot=(0.15, 0, -x * 0.02)))
    for side, sx in (('r', -1), ('l', 1)):
        p.append(part('arm_' + side, 'body', (sx * 6, -6, 0), [box(-1.5, -1, -1.5, 3, 11, 3, 'cloth')], rot=(-1.0, 0, -sx * 0.15)))
        p.append(part('fore_' + side, 'arm_' + side, (0, 10, 0), [box(-1, 0, -1, 2, 9, 2, 'pale')], rot=(-0.3, 0, 0)))
        for n, dx in enumerate((-1, 1)):
            p.append(part(f'claw_{side}{n}', 'fore_' + side, (dx * 0.8, 9, 0), [
                box(-0.5, 0, -0.5, 1, 6, 1, 'pale')], rot=(-0.4, 0, -dx * 0.25)))
    return p


def hybrid():
    """The stalker's frame and antlers, the mourner's face and rags, the crawler's extra limbs."""
    p = [q for q in stalker() if q['parent'] != 'head' and q['name'] not in ('head', 'jaw') and not q['name'].startswith('antler')]
    p.append(part('head', 'body', (0, -18, -1), [
        box(-3, -8, -4, 6, 8, 6, 'face'),
        box(-4, -10, -4, 8, 2, 8, 'skull'),
        box(-3, -2, -5, 1, 2, 1, 'tooth'), box(-1, -2, -5, 1, 1, 1, 'tooth'), box(2, -2, -5, 1, 2, 1, 'tooth'),
        box(-4, -8, -1, 1, 12, 3, 'hair'), box(3, -8, -1, 1, 12, 3, 'hair')], rot=(-0.18, 0, 0)))
    p.append(part('jaw', 'head', (0, -1, 0), [
        box(-3, 0, -6, 6, 3, 6, 'jaw'),
        box(-3, -2, -6, 1, 2, 1, 'tooth'), box(-1, -1, -6, 1, 1, 1, 'tooth'), box(2, -2, -6, 1, 2, 1, 'tooth'),
        box(-3, -1, -3, 1, 1, 1, 'tooth'), box(2, -1, -3, 1, 1, 1, 'tooth'),
        box(-1, 3, -5, 2, 2, 4, 'flesh')], rot=(0.45, 0, 0)))
    for q in stalker():
        if q['name'].startswith('antler'):
            p.append(q)
    for q in crawler():
        if q['name'].startswith(('limb_r0', 'limb_l0', 'limb_r2', 'limb_l2')):
            high = q['name'][6] == '0'
            if q['parent'] == 'body':
                x = -4 if q['name'][5] == 'r' else 4
                q = dict(q, pivot=(x, -15 if high else -7, 2), rot=(q['rot'][0], q['rot'][1], q['rot'][2] * (1.25 if high else 1.0)))
            p.append(q)
    for i, x in enumerate((-4, 0, 4)):
        p.append(part(f'rag{i}', 'body', (x, -15, 3), [box(-1.5, 0, 0, 3, 18 + 3 * (i % 2), 1, 'rag')], rot=(0.25, 0, 0)))
    return p


def scare_head(skin, eye, antlers=False, hood=False, upside=False, extra_eyes=False):
    """A detailed head that is only used for the 3D jump scare. The middle of the face is (0, 0, 0)."""
    def b(x, y, z, w, h, d, mat):
        return box(x, -y - h if upside else y, z, w, h, d, mat)

    front = [b(-11, -13, -5, 22, 14, 10, skin),                       # skull
             b(-11, 1, -5, 3, 8, 10, skin), b(8, 1, -5, 3, 8, 10, skin),  # cheeks
             b(-8, 1, 0, 16, 10, 4, 'void'),                          # throat
             b(-2, -4, -6, 1, 3, 1, 'void'), b(1, -4, -6, 1, 3, 1, 'void'),
             b(-12, -12, -7, 10, 2, 3, skin), b(2, -12, -7, 10, 2, 3, skin)]  # brows
    places = [(-9, -10), (3, -10)] + ([(-2, -13)] if extra_eyes else [])
    for n, (x, y) in enumerate(places):
        size = 6 if n < 2 else 4
        front += [b(x, y, -6, size, size, 1, 'socket'),
                  b(x - 1, y, -7, 1, size, 2, skin), b(x + size, y, -7, 1, size, 2, skin),
                  b(x, y + size, -7, size, 1, 2, skin),
                  b(x + size // 2 - 1, y + size // 2 - 1, -7, 3 if n < 2 else 2, 3 if n < 2 else 2, 1, eye),
                  b(x + size // 2, y + size // 2 - 1, -8, 1, 2, 1, 'pupil')]
    for i, length in enumerate((5, 3, 4, 2, 3, 3, 2, 4, 3, 5)):      # upper teeth
        front.append(b(-10 + i * 2, 1, -5 - (i % 2) * 0.5, 1, length, 1, 'tooth'))
    for i in range(6):                                               # bleeding from the eyes
        front.append(b((-7, 6, -6, 5, -8, 7)[i], -4, -5.3, 1, (6, 8, 3, 5, 4, 3)[i], 0.5, 'flesh'))
    if hood:
        front += [b(-14, -16, -4, 28, 3, 11, 'cloth'), b(-15, -14, -3, 4, 30, 8, 'cloth'), b(11, -14, -3, 4, 30, 8, 'cloth'),
                  b(-10, -13, -6, 1, 22, 1, 'hair'), b(-12, -13, -6, 1, 29, 1, 'hair'), b(9, -13, -6, 1, 26, 1, 'hair'),
                  b(11, -13, -6, 1, 18, 1, 'hair'), b(-1, -13, -6, 1, 7, 1, 'hair')]
    parts = [part('head', 'root', (0, 0, 0), front)]
    jaw = [b(-8, 6, -10, 16, 4, 11, skin), b(-7, 5, -9, 14, 1, 9, 'void'),
           b(-3, 4, -11, 6, 1, 9, 'tongue'), b(-2, 4, -12, 4, 3, 1, 'tongue')]
    for i, length in enumerate((5, 2, 3, 2, 2, 3, 2, 5)):            # lower teeth
        jaw.append(b(-8 + i * 2 + (i > 3), 6 - length, -10 - (i % 2) * 0.5, 1, length, 1, 'tooth'))
    parts.append(part('jaw', 'head', (0, -2 if upside else 2, 0), [
        dict(c, o=(c['o'][0], c['o'][1] - (-2 if upside else 2), c['o'][2])) for c in jaw]))
    if antlers:
        for side, sx in (('r', -1), ('l', 1)):
            a = 'antler_' + side
            parts.append(part(a, 'head', (sx * 8, -12, 0), [box(-1.5, -12, -1.5, 3, 12, 3, 'antler')], rot=(-0.2, 0, sx * 0.75)))
            parts.append(part(a + '1', a, (0, -11, 0), [box(-1, -10, -1, 2, 10, 2, 'antler')], rot=(0.4, 0, sx * 0.6)))
            parts.append(part(a + '2', a, (0, -6, 0), [box(-1, -9, -1, 2, 9, 2, 'antler')], rot=(-0.3, 0, -sx * 0.8)))
    return parts


SCARES = {'stalker': dict(skin='bone', eye='eye_red', antlers=True),
          'wraith': dict(skin='pale', eye='eye_ice', hood=True),
          'crawler': dict(skin='skin', eye='eye_gold', upside=True),
          'hybrid': dict(skin='pale', eye='eye_red', antlers=True, hood=True, extra_eyes=True)}

MONSTERS = {'stalker': stalker, 'crawler': crawler, 'wraith': wraith, 'hybrid': hybrid}
SIZES = {}

COLORS = {'skin': (116, 108, 100), 'bone': (196, 186, 160), 'skull': (208, 198, 172), 'jaw': (176, 162, 138),
          'antler': (92, 74, 56), 'claw': (38, 30, 28), 'flesh': (104, 20, 22), 'cloth': (34, 30, 36),
          'rag': (28, 25, 30), 'hair': (12, 10, 12), 'pale': (172, 176, 170), 'face': (180, 182, 176),
          'face_down': (138, 124, 114), 'tooth': (224, 216, 186), 'gut': (178, 88, 98), 'void': (14, 2, 4), 'socket': (30, 18, 18), 'tongue': (130, 30, 44),
          'eye_red': (255, 46, 24), 'eye_ice': (176, 228, 255), 'eye_gold': (255, 196, 36), 'pupil': (10, 0, 0)}


def faces(u, v, w, h, d):
    w, h, d = (max(1, int(math.ceil(a))) for a in (w, h, d))
    return {'top': (u + d, v, w, d), 'bottom': (u + d + w, v, w, d), 'west': (u, v + d, d, h),
            'front': (u + d, v + d, w, h), 'east': (u + d + w, v + d, d, h), 'back': (u + 2 * d + w, v + d, w, h)}


def pack(parts, size):
    """Shelf-packs every box's unwrapped faces into the texture."""
    boxes = [b for p in parts for b in p['boxes']]
    x = y = row = 0
    for b in sorted(boxes, key=lambda b: -(math.ceil(b['s'][1]) + math.ceil(b['s'][2]))):
        w, h, d = (max(1, int(math.ceil(a))) for a in b['s'])
        bw, bh = 2 * (w + d), h + d
        if x + bw > size:
            x, y, row = 0, y + row, 0
        assert y + bh <= size, 'texture is full'
        b['uv'] = (x, y)
        x, row = x + bw, max(row, bh)


def paint(parts, size):
    img = np.zeros((size, size, 4), np.uint8)
    eyes = np.zeros((size, size, 4), np.uint8)

    def dot(x, y, c, target=None):
        t = img if target is None else target
        t[y, x] = (*c, 255)

    for p in parts:
        for b in p['boxes']:
            mat = b['mat']
            for face, (fx, fy, fw, fh) in faces(*b['uv'], *b['s']).items():
                shade = {'top': 1.12, 'bottom': 0.62, 'front': 1.0, 'back': 0.85}.get(face, 0.9)
                for j in range(fh):
                    for i in range(fw):
                        k = shade * rng.uniform(0.82, 1.12)
                        if fw > 2 and (i == 0 or i == fw - 1):
                            k *= 0.8
                        if mat in ('cloth', 'rag'):
                            k *= 0.85 + 0.3 * (i % 3 == 1)
                        c = np.array(COLORS[mat], float) * k
                        if mat == 'skin' and rng.random() < 0.045:
                            c = np.array((92, 28, 30), float) * k
                        if mat == 'rag' and j > fh - 4 and rng.random() < 0.45:
                            continue
                        if mat.startswith('eye_'):
                            c = np.array(COLORS[mat], float) * rng.uniform(0.9, 1.05)
                            dot(fx + i, fy + j, tuple(np.clip(c, 0, 255).astype(int)), eyes)
                        dot(fx + i, fy + j, tuple(np.clip(c, 0, 255).astype(int)))
                if mat == 'skin' and fw > 1 and fh > 5 and rng.random() < 0.25:
                    x = fx + int(rng.integers(0, fw))
                    for j in range(int(rng.integers(0, fh // 2)), fh):
                        dot(x, fy + j, (84, 62, 66))
                        x = int(np.clip(x + rng.integers(-1, 2), fx, fx + fw - 1))
                if mat in ('skull', 'bone') and fw > 3:
                    x, y = fx + rng.integers(1, fw - 1), fy
                    for _ in range(fh):
                        dot(x, y, (96, 84, 66))
                        x, y = int(np.clip(x + rng.integers(-1, 2), fx, fx + fw - 1)), min(y + 1, fy + fh - 1)
                if mat == 'skull' and face == 'front' and fw == 8:
                    for ex in (0, 6):
                        for j in range(2, 5):
                            for i in range(2):
                                dot(fx + ex + i, fy + j, (10, 6, 6))
                        dot(fx + ex + (1 if ex == 0 else 0), fy + 3, (255, 40, 20), eyes)
                if mat == 'jaw' and face == 'front':
                    for i in range(fw):
                        dot(fx + i, fy, (232, 226, 204) if i % 2 == 0 else (40, 6, 6))
                if mat == 'face' and face == 'front':
                    for ex in (1, 4):
                        for i in range(1):
                            dot(fx + ex, fy + 2, (6, 4, 6)); dot(fx + ex, fy + 3, (6, 4, 6))
                            dot(fx + ex, fy + 2, (170, 225, 255), eyes)
                            for j in range(4, fh):
                                if rng.random() < 0.7:
                                    dot(fx + ex, fy + j, (40, 10, 14))
                    for j in range(4, 7):
                        for i in range(2, 4):
                            dot(fx + i, fy + j, (16, 2, 4))
                if mat == 'face_down' and face == 'front':
                    # mouth on top, eyes below: the head is upside down
                    for i in range(1, fw - 1):
                        for j in (1, 2):
                            dot(fx + i, fy + j, (24, 2, 4))
                        if i % 2:
                            dot(fx + i, fy + 1, (228, 220, 196))
                        else:
                            dot(fx + i, fy + 2, (228, 220, 196))
                    for ex in (1, 5):
                        for i in range(2):
                            dot(fx + ex + i, fy + 5, (255, 200, 40))
                            dot(fx + ex + i, fy + 5, (255, 200, 40), eyes)
    return Image.fromarray(img), Image.fromarray(eyes)


def java(models):
    def f(v):
        return f'{v:.3f}F'

    out = ['// Generated by tools/generate.py', 'package com.nightfall;', '',
           'import net.minecraft.client.model.geom.PartPose;',
           'import net.minecraft.client.model.geom.builders.CubeListBuilder;',
           'import net.minecraft.client.model.geom.builders.LayerDefinition;',
           'import net.minecraft.client.model.geom.builders.MeshDefinition;',
           'import net.minecraft.client.model.geom.builders.PartDefinition;', '',
           'final class Meshes {']
    for name, parts in models.items():
        out += [f'    static LayerDefinition {name}() {{', '        MeshDefinition mesh = new MeshDefinition();',
                '        PartDefinition root = mesh.getRoot();']
        for p in parts:
            cubes = ''.join(
                f".texOffs({b['uv'][0]}, {b['uv'][1]}).addBox({', '.join(f(v) for v in (*b['o'], *b['s']))})"
                for b in p['boxes'])
            pose = ', '.join(f(v) for v in (*p['pivot'], *p['rot']))
            out.append(f"        PartDefinition {p['name']} = {p['parent']}.addOrReplaceChild(\"{p['name']}\", "
                       f"CubeListBuilder.create(){cubes}, PartPose.offsetAndRotation({pose}));")
        side = SIZES.get(name, TEX)
        out += [f'        return LayerDefinition.create(mesh, {side}, {side});', '    }', '']
    out[-1] = '}'
    open(os.path.join(JAVA, 'Meshes.java'), 'w').write('\n'.join(out) + '\n')


def rot(rx, ry, rz):
    cx, sx, cy, sy, cz, sz = math.cos(rx), math.sin(rx), math.cos(ry), math.sin(ry), math.cos(rz), math.sin(rz)
    X = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    Y = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    Z = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return Z @ Y @ X


def preview(parts, tex, eyes, size=(520, 640), scale=9.0, yaw=0.6):
    """Tiny software renderer, so the models can be checked without the game."""
    W, H = size
    canvas = np.zeros((H, W, 3), float)
    canvas[:] = (22, 22, 30)
    depth = np.full((H, W), 1e9)
    view = rot(-0.12, 0, 0) @ rot(0, yaw, 0)
    T, E = np.array(tex), np.array(eyes)
    world = {'root': (np.eye(3), np.zeros(3))}
    for p in parts:
        R, t = world[p['parent']]
        world[p['name']] = (R @ rot(*p['rot']), t + R @ np.array(p['pivot'], float))
    for p in parts:
        R, t = world[p['name']]
        for b in p['boxes']:
            x, y, z = b['o']
            w, h, d = b['s']
            quads = {'front': ((x, y, z), (w, 0, 0), (0, h, 0)), 'back': ((x + w, y, z + d), (-w, 0, 0), (0, h, 0)),
                     'west': ((x, y, z + d), (0, 0, -d), (0, h, 0)), 'east': ((x + w, y, z), (0, 0, d), (0, h, 0)),
                     'top': ((x, y, z + d), (w, 0, 0), (0, 0, -d)), 'bottom': ((x, y + h, z + d), (w, 0, 0), (0, 0, -d))}
            for face, (fx, fy, fw, fh) in faces(*b['uv'], *b['s']).items():
                o, a, c = (np.array(v, float) for v in quads[face])
                for j in range(fh * 4):
                    for i in range(fw * 4):
                        tx, ty = fx + i // 4, fy + j // 4
                        if T[ty, tx, 3] == 0:
                            continue
                        q = view @ (R @ (o + a * (i + .5) / (fw * 4) + c * (j + .5) / (fh * 4)) + t)
                        px, py = int(W / 2 + q[0] * scale), int(H - 40 + (q[1] - 24) * scale)
                        if not (1 <= px < W - 2 and 1 <= py < H - 2):
                            continue
                        glow = E[ty, tx, 3] > 0
                        color = E[ty, tx, :3] if glow else T[ty, tx, :3]
                        for ox in (0, 1, 2):
                            for oy in (0, 1, 2):
                                if q[2] < depth[py + oy, px + ox]:
                                    depth[py + oy, px + ox] = q[2]
                                    canvas[py + oy, px + ox] = color
    return Image.fromarray(np.clip(canvas, 0, 255).astype(np.uint8))


RATE = 44100


def noise(n, smooth):
    a = rng.standard_normal(n + smooth)
    return np.convolve(a, np.ones(smooth) / smooth, 'valid')[:n] * math.sqrt(smooth)


def tone(freq, n):
    return np.sin(2 * np.pi * np.cumsum(np.broadcast_to(freq, n)) / RATE)


def sounds():
    def t(sec):
        return np.linspace(0, sec, int(RATE * sec), endpoint=False)

    out = {}
    x = t(1.8)  # wet clicking
    s = np.zeros_like(x)
    at = 0.05
    while at < 1.6:
        i = int(at * RATE)
        n = int(0.03 * RATE)
        s[i:i + n] += noise(n, 4) * np.exp(-np.linspace(0, 8, n))
        at += rng.uniform(0.04, 0.16)
    out['stalker_ambient'] = s + 0.25 * tone(48 + 6 * np.sin(7 * x), len(x)) * np.sin(np.pi * x / 1.8)
    x = t(1.2)  # chittering shriek
    f = 900 + 700 * np.sin(23 * x) - 300 * x
    out['crawler_ambient'] = (np.sign(tone(f, len(x))) * 0.35 + noise(len(x), 3) * 0.3) * (np.sin(31 * x) > 0) * np.exp(-1.5 * x)
    x = t(2.6)  # breathy wail
    f = 420 + 120 * np.sin(2.2 * x) + 8 * np.sin(37 * x)
    out['wraith_ambient'] = (tone(f, len(x)) * 0.5 + tone(f * 1.51, len(x)) * 0.3 + noise(len(x), 8) * 0.35) * np.sin(np.pi * x / 2.6) ** 2
    x = t(0.9)
    out['hurt'] = (tone(260 - 180 * x, len(x)) + noise(len(x), 6)) * np.exp(-4 * x)
    x = t(2.0)
    out['death'] = (tone(220 * np.exp(-1.2 * x), len(x)) + 0.6 * noise(len(x), 12)) * np.exp(-1.6 * x)
    x = t(0.9)
    s = np.zeros_like(x)
    for start, amp in ((0.02, 1.0), (0.27, 0.7)):
        i = int(start * RATE)
        y = t(0.25)
        s[i:i + len(y)] += amp * tone(62 - 90 * y, len(y)) * np.exp(-18 * y)
    out['heartbeat'] = s
    x = t(1.1)
    f = 1100 + 500 * np.sin(41 * x) - 350 * x
    out['scream'] = np.tanh(2.5 * (tone(f, len(x)) + tone(f * 1.37, len(x)) + 0.8 * noise(len(x), 2))) * np.minimum(1, 60 * x) * np.exp(-1.6 * x)
    x = t(0.55)  # wet chewing
    s = noise(len(x), 14) * (np.sin(2 * np.pi * 7 * x) > 0.1) + 0.5 * tone(90 - 40 * x, len(x)) * np.sin(2 * np.pi * 7 * x)
    out['chew'] = s * np.sin(np.pi * x / 0.55)
    x = t(2.4)
    out['roar'] = np.tanh(2 * (tone(70 + 25 * np.sin(5 * x), len(x)) + tone(103, len(x)) + noise(len(x), 20))) * np.sin(np.pi * x / 2.4)
    os.makedirs(os.path.join(ASSETS, 'sounds'), exist_ok=True)
    for name, s in out.items():
        s = (s / np.abs(s).max() * 0.9 * 32767).astype(np.int16)
        tmp = f'/tmp/{name}.wav'
        with wave.open(tmp, 'wb') as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE); w.writeframes(s.tobytes())
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', tmp, '-c:a', 'libvorbis',
                        os.path.join(ASSETS, 'sounds', name + '.ogg')], check=True)
    return list(out)


def write_json(path, data):
    path = os.path.join(ROOT, 'src/main/resources', path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=1)


def blob(a, cx, cy, r):
    yy, xx = np.mgrid[0:a.shape[0], 0:a.shape[1]] + 0.5
    a[:] = np.maximum(a, np.clip(r - np.hypot(xx - cx, yy - cy) + 0.5, 0, 1))


def gore_art():
    """Blood decals, and the pixel sprites of the death scene."""
    def decal(a, name):
        img = np.full((64, 64, 4), 255, np.uint8)
        img[..., 3] = np.clip(a * (0.8 + 0.2 * rng.random((64, 64))) * 255, 0, 255)
        Image.fromarray(img).save(os.path.join(ASSETS, f'textures/gore/{name}.png'))

    os.makedirs(os.path.join(ASSETS, 'textures/gore'), exist_ok=True)
    for i in range(3):
        a = np.zeros((64, 64)); blob(a, 32, 32, 10)
        for _ in range(16):
            t = rng.uniform(0, 6.28); blob(a, 32 + 9 * np.cos(t), 32 + 9 * np.sin(t), rng.uniform(2, 6))
        for _ in range(14):
            t = rng.uniform(0, 6.28); length = rng.uniform(16, 29)
            for s in np.linspace(9, length, 10):
                blob(a, 32 + s * np.cos(t), 32 + s * np.sin(t), max(0.6, 2.6 * (1 - s / length)))
            blob(a, 32 + length * np.cos(t), 32 + length * np.sin(t), rng.uniform(0.8, 2.4))
        decal(a, f'splat{i}')
    a = np.zeros((64, 64)); blob(a, 32, 32, 22)
    for _ in range(34):
        t = rng.uniform(0, 6.28); blob(a, 32 + 19 * np.cos(t), 32 + 19 * np.sin(t), rng.uniform(4, 10))
    decal(a, 'pool')

    def sprite(name, w, h, draw):
        img = Image.new('RGBA', (w, h), (0, 0, 0, 0))
        draw(ImageDraw.Draw(img))
        a = np.array(img, float)
        a[..., :3] *= rng.uniform(0.8, 1.15, (h, w, 1))
        Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).save(os.path.join(ASSETS, f'textures/gore/{name}.png'))

    def body(d):
        d.ellipse([4, 26, 124, 62], fill=(72, 4, 8, 235))
        d.rectangle([30, 18, 90, 46], fill=(40, 90, 110, 255))    # shirt
        d.rectangle([90, 20, 122, 31], fill=(48, 40, 96, 255))    # legs
        d.rectangle([90, 34, 118, 45], fill=(48, 40, 96, 255))
        d.rectangle([28, 8, 62, 16], fill=(168, 120, 92, 255))    # arm
        d.rectangle([14, 24, 30, 40], fill=(110, 12, 16, 255))    # neck stump
        d.rectangle([20, 29, 25, 35], fill=(224, 214, 190, 255))
        d.polygon([(42, 24), (54, 20), (70, 24), (78, 34), (66, 43), (50, 41), (40, 34)], fill=(96, 4, 10, 255))
        for x in (48, 55, 62, 69):
            d.line([(x, 23), (x + 3, 29)], fill=(224, 214, 190, 255), width=2)
        d.line([(46, 36), (54, 32), (58, 40), (66, 34), (72, 40), (80, 36), (86, 48), (98, 52)],
               fill=(212, 116, 126, 255), width=4)

    sprite('body', 128, 64, body)
    sprite('heart', 16, 16, lambda d: (d.ellipse([1, 3, 9, 11], fill=(150, 14, 24)), d.ellipse([7, 3, 15, 11], fill=(150, 14, 24)),
                                       d.polygon([(1, 8), (15, 8), (8, 15)], fill=(130, 8, 18)), d.line([(8, 0), (8, 5)], fill=(190, 80, 80), width=2)))
    sprite('liver', 16, 16, lambda d: d.polygon([(1, 4), (13, 2), (15, 8), (8, 13), (2, 11)], fill=(100, 40, 32)))
    sprite('gut', 16, 16, lambda d: d.line([(2, 3), (12, 4), (4, 8), (13, 11), (7, 14)], fill=(212, 116, 126), width=4))


def face_art(name):
    """64x64 close-up used for the jump scare."""
    img = Image.new('RGB', (64, 64), (4, 2, 4))
    d = ImageDraw.Draw(img)
    if name == 'hybrid':
        img = face_art('wraith').convert('RGB')
        d = ImageDraw.Draw(img)
        for side in (-1, 1):
            d.line([(32 + side * 8, 12), (32 + side * 26, 0)], fill=(110, 90, 66), width=5)
            d.line([(32 + side * 18, 6), (32 + side * 31, 14)], fill=(110, 90, 66), width=3)
            d.ellipse([32 + side * 22 - 4, 40, 32 + side * 22 + 4, 48], fill=(12, 4, 0))
            d.rectangle([32 + side * 22 - 1, 43, 32 + side * 22 + 1, 45], fill=(255, 200, 40))
        d.ellipse([18, 36, 46, 64], fill=(30, 2, 4))
        for x in range(20, 43, 4):
            d.polygon([(x, 39), (x + 3, 39), (x + 1, 49)], fill=(226, 218, 190))
            d.polygon([(x, 62), (x + 3, 62), (x + 1, 53)], fill=(226, 218, 190))
        for x in (20, 36):
            d.rectangle([x + 3, 24, x + 5, 26], fill=(255, 40, 20))
        return img.convert('RGBA')

    def teeth(x0, x1, y, length):
        for x in range(x0, x1, 4):
            d.polygon([(x, y), (x + 3, y), (x + 1, y + length + int(rng.integers(-2, 3)))], fill=(226, 218, 190))

    if name == 'stalker':
        for side in (-1, 1):
            d.line([(32 + side * 9, 16), (32 + side * 24, 2)], fill=(92, 74, 56), width=4)
            d.line([(32 + side * 17, 9), (32 + side * 30, 12)], fill=(92, 74, 56), width=3)
        d.polygon([(12, 12), (52, 12), (50, 34), (40, 44), (38, 62), (26, 62), (24, 44), (14, 34)], fill=(208, 198, 172))
        for x in (16, 36):
            d.ellipse([x, 18, x + 12, 32], fill=(8, 2, 2))
            d.rectangle([x + 4, 23, x + 7, 26], fill=(255, 40, 20))
        d.polygon([(29, 36), (35, 36), (32, 44)], fill=(20, 8, 8))
        d.rectangle([25, 49, 39, 58], fill=(50, 4, 6))
        teeth(25, 39, 49, 5)
        d.line([(32, 12), (29, 18), (33, 24)], fill=(96, 84, 66))
    elif name == 'crawler':
        d.ellipse([8, 4, 56, 62], fill=(138, 124, 114))
        d.ellipse([14, 8, 50, 30], fill=(30, 2, 4))
        teeth(17, 48, 10, 8)
        for x in range(18, 46, 4):
            d.polygon([(x, 29), (x + 3, 29), (x + 1, 22)], fill=(226, 218, 190))
        for x in (14, 39):
            d.ellipse([x, 37, x + 11, 49], fill=(12, 4, 0))
            d.ellipse([x + 3, 40, x + 7, 45], fill=(255, 200, 40))
        d.line([(12, 34), (26, 56), (20, 60)], fill=(92, 28, 30), width=2)
    else:
        d.ellipse([4, 0, 60, 70], fill=(34, 30, 36))
        d.ellipse([15, 8, 49, 64], fill=(180, 182, 176))
        for x in (20, 36):
            d.ellipse([x, 20, x + 9, 31], fill=(6, 4, 6))
            d.rectangle([x + 3, 24, x + 5, 26], fill=(170, 225, 255))
            d.line([(x + 4, 30), (x + 3, 46), (x + 5, 56)], fill=(60, 10, 16), width=2)
        d.ellipse([25, 38, 39, 60], fill=(16, 2, 4))
        for x in (12, 16, 47, 52):
            d.line([(x + 2, 4), (x, 64)], fill=(12, 10, 12), width=3)
    a = np.array(img, float) * rng.uniform(0.82, 1.14, (64, 64, 1))
    return Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).convert('RGBA')


def faces_art():
    os.makedirs(os.path.join(ASSETS, 'textures/gui'), exist_ok=True)
    sheet = Image.new('RGB', (384 * 4, 384))
    for i, name in enumerate(('crawler', 'wraith', 'stalker', 'hybrid')):
        art = face_art(name)
        art.save(os.path.join(ASSETS, f'textures/gui/face_{name}.png'))
        sheet.paste(art.resize((384, 384), Image.NEAREST), (384 * i, 0))
    sheet.save('/tmp/faces.png')


def main():
    os.makedirs(os.path.join(ASSETS, 'textures/entity'), exist_ok=True)
    os.makedirs(JAVA, exist_ok=True)
    models, shots = {}, []
    for name, build in MONSTERS.items():
        parts = build()
        pack(parts, SIZES.get(name, TEX))
        tex, eyes = paint(parts, SIZES.get(name, TEX))
        tex.save(os.path.join(ASSETS, f'textures/entity/{name}.png'))
        eyes.save(os.path.join(ASSETS, f'textures/entity/{name}_eyes.png'))
        models[name] = parts
        shots.append(preview(parts, tex, eyes))
    for name, options in SCARES.items():
        parts = scare_head(**options)
        pack(parts, TEX)
        tex, eyes = paint(parts, TEX)
        tex.save(os.path.join(ASSETS, f'textures/entity/scare_{name}.png'))
        eyes.save(os.path.join(ASSETS, f'textures/entity/scare_{name}_eyes.png'))
        models['scare_' + name] = parts
    java(models)
    sheet = Image.new('RGB', (520 * len(shots), 640))
    for i, s in enumerate(shots):
        sheet.paste(s, (520 * i, 0))
    sheet.save('/tmp/monsters.png')

    faces_art()
    gore_art()
    Image.new('RGBA', (8, 8), (255, 255, 255, 255)).save(os.path.join(ASSETS, 'textures/white.png'))
    names = sounds()
    write_json('assets/nightfall/sounds.json', {n: {'sounds': [f'nightfall:{n}']} for n in names})
    titles = {'stalker': ('Stalker', 'Сталкер'), 'crawler': ('Crawler', 'Повзун'), 'wraith': ('Mourner', 'Плакальниця'),
              'hybrid': ('Hybrid', 'Гібрид')}
    for lang, i, egg in (('en_us', 0, 'Spawn Egg: '), ('uk_ua', 1, 'Яйце виклику: ')):
        data = {}
        for key, t in titles.items():
            data[f'entity.nightfall.{key}'] = t[i]
            data[f'item.nightfall.{key}_spawn_egg'] = egg + t[i]
        data['key.nightfall.menu'] = ('Nightfall menu', 'Меню Nightfall')[i]
        data['key.categories.nightfall'] = 'Nightfall'
        write_json(f'assets/nightfall/lang/{lang}.json', data)
    for key in titles:
        write_json(f'assets/nightfall/models/item/{key}_spawn_egg.json', {'parent': 'minecraft:item/template_spawn_egg'})
    for key, weight in (('stalker', 20), ('crawler', 40), ('wraith', 25)):
        write_json(f'data/nightfall/forge/biome_modifier/{key}.json', {
            'type': 'forge:add_spawns', 'biomes': '#minecraft:is_overworld',
            'spawners': {'type': f'nightfall:{key}', 'weight': weight, 'minCount': 1, 'maxCount': 1}})
    write_json('pack.mcmeta', {'pack': {'pack_format': 15, 'description': 'Nightfall Horror'}})


if __name__ == '__main__':
    main()
