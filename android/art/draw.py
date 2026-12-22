"""Draws DebtFlow's porcelain and food once, as Android vectors and as an SVG preview.

  python3 -I draw.py ../app/src/main/res/drawable      writes the vectors
  python3 -I draw.py --svg FOLDER                      writes one SVG per picture
"""
import math, os, random, re, sys

BLUE, WHITE = '#21418F', '#FFFFFF'
TAU = math.tau


class Art:
    """A picture on a square of side 2*half, origin in the middle. Every transform is applied to the numbers right away."""

    def __init__(self, name, half, dp):
        self.name, self.half, self.dp, self.items = name, half, dp, []

    def add(self, segs, fill=None, stroke=None, width=0.0, alpha=1.0):
        self.items.append((segs, fill, stroke, width, alpha))


# ---------- geometry: a path is a list of ('M'|'L'|'C'|'Z', points) ----------

def place(segs, x=0, y=0, rot=0, k=1.0, ky=None):
    c, s, ky = math.cos(math.radians(rot)), math.sin(math.radians(rot)), k if ky is None else ky
    return [(o, [(x + px * k * c - py * ky * s, y + px * k * s + py * ky * c) for px, py in pts]) for o, pts in segs]


def ellipse(x, y, rx, ry=None, rot=0):
    ry, q = rx if ry is None else ry, 0.5523
    e = [('M', [(1, 0)]), ('C', [(1, q), (q, 1), (0, 1)]), ('C', [(-q, 1), (-1, q), (-1, 0)]), ('C', [(-1, -q), (-q, -1), (0, -1)]),
         ('C', [(q, -1), (1, -q), (1, 0)]), ('Z', [])]
    return place(place(e, k=rx, ky=ry), x, y, rot)


def smooth(pts, closed=False):
    """Catmull-Rom curve through the points."""
    n, out = len(pts), [('M', [pts[0]])]
    at = (lambda i: pts[i % n]) if closed else (lambda i: pts[max(0, min(n - 1, i))])
    for i in range(n if closed else n - 1):
        a, b, c, d = at(i - 1), at(i), at(i + 1), at(i + 2)
        out.append(('C', [(b[0] + (c[0] - a[0]) / 6, b[1] + (c[1] - a[1]) / 6), (c[0] - (d[0] - b[0]) / 6, c[1] - (d[1] - b[1]) / 6), c]))
    return out + ([('Z', [])] if closed else [])


def rounded(pts, r=0.3):
    """Polygon with soft corners."""
    n, out = len(pts), []
    for i in range(n):
        a, b, c = pts[i - 1], pts[i], pts[(i + 1) % n]
        s = (b[0] + (a[0] - b[0]) * r, b[1] + (a[1] - b[1]) * r)
        e = (b[0] + (c[0] - b[0]) * r, b[1] + (c[1] - b[1]) * r)
        out.append(('L' if out else 'M', [s]))
        out.append(('C', [((s[0] + 2 * b[0]) / 3, (s[1] + 2 * b[1]) / 3), ((e[0] + 2 * b[0]) / 3, (e[1] + 2 * b[1]) / 3), e]))
    return out + [('Z', [])]


def brush(pts, w):
    """A brush stroke: thin where the brush lands and lifts, full in the middle. [w] is the widest half-width, or a function of 0..1."""
    dense = []
    for i in range(len(pts) - 1):
        a, b, c, d = pts[max(0, i - 1)], pts[i], pts[i + 1], pts[min(len(pts) - 1, i + 2)]
        for j in range(5):
            t = j / 5
            dense.append(tuple(0.5 * (2 * b[k] + (c[k] - a[k]) * t + (2 * a[k] - 5 * b[k] + 4 * c[k] - d[k]) * t * t + (3 * b[k] - a[k] - 3 * c[k] + d[k]) * t ** 3) for k in (0, 1)))
    dense.append(pts[-1])
    f = w if callable(w) else (lambda t: w * (0.18 + 0.82 * math.sin(math.pi * min(1, t * 0.9 + 0.08)) ** 0.8))
    left, right, n = [], [], len(dense)
    for i, (x, y) in enumerate(dense):
        (x0, y0), (x1, y1) = dense[max(0, i - 1)], dense[min(n - 1, i + 1)]
        l = math.hypot(x1 - x0, y1 - y0) or 1
        nx, ny, r = -(y1 - y0) / l, (x1 - x0) / l, f(i / (n - 1))
        left.append((x + nx * r, y + ny * r)); right.append((x - nx * r, y - ny * r))
    return smooth(left + right[::-1], closed=True)


def petal(length, width, tip=0.12):
    """Pointed petal from the origin upwards."""
    w = width / 2
    return [('M', [(0, 0)]), ('C', [(w * 1.1, -length * 0.22), (w * 1.15, -length * 0.66), (w * tip, -length * 0.96)]), ('L', [(0, -length)]), ('L', [(-w * tip, -length * 0.96)]),
            ('C', [(-w * 1.15, -length * 0.66), (-w * 1.1, -length * 0.22), (0, 0)]), ('Z', [])]


def polar(r, deg): return r * math.cos(math.radians(deg)), r * math.sin(math.radians(deg))


# ---------- glaze painting ----------

def lotus(a, r, o=1.0):
    """The flower on the bottom of every bowl, seen from above."""
    for ring, (n, base, tip, w, off) in enumerate([(9, 0.34, 1.0, 0.50, 20), (9, 0.2, 0.76, 0.42, 0), (6, 0.1, 0.5, 0.36, 10)]):
        for i in range(n):
            deg = off + i * 360 / n
            x, y = polar(r * base, deg - 90)
            leaf = place(petal(r * (tip - base), r * w), x, y, deg)
            a.add(leaf, WHITE)
            a.add(leaf, BLUE, alpha=(0.20, 0.10, 0.04)[ring] * o)
            a.add(place(petal(r * (tip - base) * 0.62, r * w * 0.42), x, y, deg), BLUE, alpha=(0.16, 0.26, 0.30)[ring] * o)
            a.add(leaf, stroke=BLUE, width=r * 0.026, alpha=(0.6, 0.85, 0.95)[ring] * o)
    a.add(ellipse(0, 0, r * 0.15), WHITE); a.add(ellipse(0, 0, r * 0.15), BLUE, alpha=0.18 * o); a.add(ellipse(0, 0, r * 0.15), stroke=BLUE, width=r * 0.028, alpha=o)
    for i in range(7):
        x, y = polar(r * 0.085 if i else 0, i * 60)
        a.add(ellipse(x, y, r * 0.02), BLUE, alpha=o)


def leaf_blade(a, x, y, rot, l, o=1.0):
    """One brush-pressed leaf: a wash, a darker spine side, a vein."""
    shape = [('M', [(-l, 0)]), ('C', [(-l * 0.4, -l * 0.62), (l * 0.45, -l * 0.5), (l, 0)]), ('C', [(l * 0.45, l * 0.42), (-l * 0.4, l * 0.5), (-l, 0)]), ('Z', [])]
    lower = [('M', [(-l, 0)]), ('C', [(-l * 0.3, l * 0.08), (l * 0.4, l * 0.06), (l, 0)]), ('C', [(l * 0.45, l * 0.42), (-l * 0.4, l * 0.5), (-l, 0)]), ('Z', [])]
    a.add(place(shape, x, y, rot), BLUE, alpha=0.5 * o); a.add(place(lower, x, y, rot), BLUE, alpha=0.55 * o)


def bowl():
    a = Art('bowl', 100, 96)
    a.add(ellipse(0, 0, 94), ('radial', -22, -34, 150, [(0, '#FFFFFF'), (0.62, '#FBFCFD'), (1, '#D3DCE6')]))
    a.add(ellipse(0, 0, 92.6), stroke=BLUE, width=3)
    for i in range(18):  # leaf border on the lip
        leaf_blade(a, *polar(85.2, i * 20), i * 20 + 90 + (9 if i % 2 else -9), 6.6, 1.0)
        a.add(ellipse(*polar(85.2, i * 20 + 10), 1.7), BLUE, alpha=0.85)
    a.add(ellipse(0, 0, 77.5), ('radial', 14, 26, 96, [(0, '#FFFFFF'), (0.6, '#F1F5F9'), (1, '#C6D2DF')]))
    a.add(ellipse(0, 0, 77.5), stroke=BLUE, width=2, alpha=0.8)
    lotus(a, 60)
    for d0, d1, w in ((196, 246, 2.6), (252, 262, 2.2)):  # light on the lip
        a.add(brush([polar(89, d0 + (d1 - d0) * t / 6) for t in range(7)], w), WHITE, alpha=0.95)
    return a


# ---------- food: drawn for a pool of radius 100 ----------

def pool(a, light, mid, dark):
    a.add(ellipse(0, 0, 100), ('radial', -20, -34, 150, [(0, light), (0.5, mid), (1, dark)]))


def finish(a, rim):
    """Shade under the near lip, a lit edge where the broth meets the glaze."""
    a.add([('M', [(-100, 0)]), ('C', [(-100, -55.2), (-55.2, -100), (0, -100)]), ('C', [(55.2, -100), (100, -55.2), (100, 0)]), ('C', [(88, -50), (48, -84), (0, -84)]), ('C', [(-48, -84), (-88, -50), (-100, 0)]), ('Z', [])], '#1A0F06', alpha=0.20)
    a.add(ellipse(0, 0, 98.4), stroke=rim, width=3.2, alpha=0.55)
    a.add(brush([polar(88, d) for d in (58, 70, 82, 94, 106)], 2.6), WHITE, alpha=0.5)
    a.add(brush([polar(88, d) for d in (112, 116, 120)], 2.2), WHITE, alpha=0.4)


def shadow(a, segs, dx=1.5, dy=5, o=0.26): a.add(place(segs, dx, dy), '#1A0F06', alpha=o)


def chunk(a, x, y, rot, w, h, top, side, light, seed=1, n=5):
    """A cut piece standing out of the broth: side, top, lit edge."""
    rnd = random.Random(seed)
    pts = [(math.cos(i * TAU / n + 0.5) * w / 2 * rnd.uniform(0.86, 1.12), math.sin(i * TAU / n + 0.5) * h / 2 * rnd.uniform(0.86, 1.12)) for i in range(n)]
    flat = place(rounded(pts), x, y, rot)
    shadow(a, flat, 2, 8); a.add(place(flat, 0, 4.5), side); a.add(flat, top)
    a.add(place(rounded([(px * 0.62 - w * 0.05, py * 0.56 - h * 0.08) for px, py in pts], 0.4), x, y, rot), light, alpha=0.55)


def herb(a, x, y, rot, l, dark, light):
    shape = [('M', [(-l, 0)]), ('C', [(-l * 0.45, -l * 0.66), (l * 0.4, -l * 0.56), (l, 0)]), ('C', [(l * 0.4, l * 0.56), (-l * 0.45, l * 0.66), (-l, 0)]), ('Z', [])]
    half = [('M', [(-l, 0)]), ('C', [(-l * 0.3, -l * 0.04), (l * 0.4, -l * 0.04), (l, 0)]), ('C', [(l * 0.4, l * 0.56), (-l * 0.45, l * 0.66), (-l, 0)]), ('Z', [])]
    s = place(shape, x, y, rot)
    shadow(a, s, 1, 4, 0.22); a.add(s, light); a.add(place(half, x, y, rot), dark, alpha=0.75)
    a.add(place(brush([(-l * 1.25, l * 0.04), (-l * 0.3, 0), (l * 0.8, 0)], l * 0.05), x, y, rot), '#E4EBC4', alpha=0.85)
    for t in (-0.35, 0.05, 0.42):
        for s_ in (-1, 1):
            a.add(place(brush([(l * t, 0), (l * (t + 0.16), s_ * l * 0.17), (l * (t + 0.25), s_ * l * 0.3)], l * 0.022), x, y, rot), '#E4EBC4', alpha=0.6)


def scallion(a, x, y, r, rot=0):
    a.add(ellipse(x + 0.6, y + 2, r, r * 0.86, rot), stroke='#1A0F06', width=r * 0.5, alpha=0.18)
    a.add(ellipse(x, y, r, r * 0.86, rot), stroke='#5E8A35', width=r * 0.62); a.add(ellipse(x, y, r * 0.86, r * 0.72, rot), stroke='#CFE09A', width=r * 0.3)


def chilli(a, x, y, r, rot=0):
    a.add(ellipse(x + 0.6, y + 2, r, r * 0.8, rot), '#1A0F06', alpha=0.2)
    a.add(ellipse(x, y, r, r * 0.8, rot), '#B72A1B'); a.add(ellipse(x, y, r * 0.62, r * 0.46, rot), '#F0A27E'); a.add(ellipse(x - r * 0.12, y, r * 0.16), '#FBE7B8')


def oil(a, spots, color):
    for x, y, r in spots:
        a.add(ellipse(x, y, r, r * 0.78, 20), color, alpha=0.4); a.add(ellipse(x, y, r, r * 0.78, 20), stroke='#FFFFFF', width=1, alpha=0.28)


def curry():
    a = Art('dish_curry', 100, 80); pool(a, '#EDBB5C', '#D9992F', '#B4721A')
    oil(a, [(-62, 20, 9), (-50, 38, 5), (66, -14, 8), (18, -66, 7), (58, 46, 6), (-14, 74, 7), (4, 6, 8)], '#F6D07A')
    a.add(brush([(-74, -8), (-46, -30), (-8, -20), (22, -38), (62, -44)], 6), '#FFF3D6', alpha=0.75)
    a.add(brush([(-60, 56), (-22, 38), (10, 52), (44, 34)], 5), '#FFF3D6', alpha=0.65)
    potato, carrot = ('#EFD193', '#BF8F45', '#FBEBC4'), ('#D26A2C', '#92400F', '#EF9A5B')
    chunk(a, -40, -44, 12, 46, 36, *potato, seed=2); chunk(a, 34, -58, -20, 34, 30, *carrot, seed=5, n=4)
    chunk(a, 56, 4, 25, 44, 36, *potato, seed=7); chunk(a, -58, 8, -15, 36, 32, *carrot, seed=9, n=4)
    chunk(a, -22, 46, 8, 48, 36, *potato, seed=11, n=6); chunk(a, 30, 56, 40, 36, 30, *carrot, seed=3, n=4)
    chunk(a, 6, 2, -10, 44, 36, '#C98B4E', '#8A5524', '#E5B57E', seed=4, n=6)
    herb(a, 20, -20, -28, 19, '#3F6627', '#7FA04E'); herb(a, 2, -30, 200, 16, '#3F6627', '#7FA04E')
    chilli(a, -12, 20, 6.5, 15); chilli(a, 58, 38, 5.5, -30); chilli(a, -70, -22, 5, 40)
    finish(a, '#F7D58A'); return a


def tomato(a, x, y, rot, l):
    skin = [('M', [(-l, 0)]), ('C', [(-l * 0.9, -l * 0.95), (l * 0.9, -l * 0.95), (l, 0)]), ('C', [(l * 0.5, l * 0.3), (-l * 0.5, l * 0.3), (-l, 0)]), ('Z', [])]
    s = place(skin, x, y, rot)
    shadow(a, s, 2, 6); a.add(s, '#A62B18'); a.add(place(skin, *(x, y), rot, 0.86), '#DB5A38')
    for d in (-0.42, 0.42):
        a.add(place(ellipse(l * d, -l * 0.22, l * 0.25, l * 0.19, 12 * d), x, y, rot), '#F09A6C')
        for k in (-0.08, 0.09): a.add(place(ellipse(l * (d + k), -l * (0.2 + k), l * 0.05, l * 0.075), x, y, rot), '#FFE6A8')


def tofu(a, x, y, rot, w):
    top = [(-w / 2, -w * 0.42), (w / 2, -w * 0.46), (w * 0.52, w * 0.4), (-w * 0.48, w * 0.44)]
    s = place(rounded(top, 0.16), x, y, rot)
    shadow(a, s, 2, 10, 0.3); a.add(place(s, 0, 7), '#D3B58B'); a.add(s, '#F8EDD8')
    a.add(place(rounded([(px * 0.7 - 1, py * 0.66 - 2) for px, py in top], 0.2), x, y, rot), '#FFFDF6', alpha=0.8)


def sour():
    a = Art('dish_sour', 100, 80); pool(a, '#DD7A4A', '#C2552B', '#8F3515')
    oil(a, [(-70, 8, 7), (-52, 58, 8), (8, 80, 6), (72, 28, 7), (44, -72, 6), (-20, -78, 5), (4, 30, 6)], '#EE9A62')
    tomato(a, -48, -34, -24, 28); tofu(a, 14, -46, 14, 38); tomato(a, 62, -10, 74, 26)
    tofu(a, -42, 32, -18, 40); tofu(a, 40, 46, 30, 36); tomato(a, 2, 66, 190, 24); tomato(a, 8, 8, 160, 25)
    herb(a, -8, -14, -60, 15, '#3F6627', '#86A855'); herb(a, 62, 24, 20, 13, '#3F6627', '#86A855')
    for x, y, r in ((-20, -60, 6), (-76, -8, 5.5), (-16, 14, 6.5), (34, 12, 5.5), (48, -46, 5), (18, 32, 5), (-14, 48, 5), (76, 44, 5), (-60, 62, 5)): scallion(a, x, y, r, x)
    finish(a, '#F2A877'); return a


def shrimp(a, x, y, rot, k):
    body = [(-20, 10), (-17, -8), (-4, -19), (12, -15), (20, 0), (15, 14)]
    s = place(brush(body, lambda t: 8.6 - 5.6 * t), x, y, rot, k)
    shadow(a, s, 2, 6); a.add(s, '#E58A5E')
    a.add(place(brush([(px * 0.94, py * 0.94 - 1.5) for px, py in body], lambda t: 4.6 - 3.2 * t), x, y, rot, k), '#F9C9A6', alpha=0.85)
    for px, py, d in ((-18.6, 0, 80), (-12, -13, 45), (2, -18.6, 5), (14.5, -10, -48)): a.add(place(brush([polar(7.4, d + 90), (0, 0), polar(7.4, d - 90)], 0.9), *place([('M', [(px, py)])], x, y, rot, k)[0][1][0], rot, k), '#B9502A', alpha=0.8)
    for d in (30, 62): a.add(place(brush([(15, 14), (15 + 5 * math.cos(math.radians(d + 60)), 14 + 9)], 2.6), x, y, rot + (d - 46) * 0.4, k), '#C75F35')


def greens():
    a = Art('dish_greens', 100, 80); pool(a, '#D3D79B', '#AFB96B', '#7D8A40')
    oil(a, [(-72, 20, 6), (70, 30, 7), (20, 78, 6), (-30, -76, 6), (60, -52, 5)], '#E4E7B4')
    for x, y, r, l, d, g in ((-52, -34, 28, 34, '#3E6426', '#86A552'), (34, -54, -20, 36, '#476E2B', '#94B25E'), (62, 12, 74, 32, '#3E6426', '#7D9D4B'), (-54, 36, -44, 34, '#476E2B', '#94B25E'),
                          (16, 60, 14, 37, '#3E6426', '#86A552'), (-10, -8, 150, 34, '#52792F', '#A3BE6C')): herb(a, x, y, r, l, d, g)
    for p in ([(-20, -58), (-6, -40), (-2, -20)], [(46, 34), (30, 28), (18, 14)], [(-78, 2), (-60, 6), (-40, 0)]):
        a.add(place(brush(p, 4.2), 1, 4), '#1A0F06', alpha=0.2); a.add(brush(p, 4.2), '#C9D89A'); a.add(brush([(x - 0.8, y - 1) for x, y in p], 1.5), '#F0F5D4')
    shrimp(a, 26, 4, 20, 1.0); shrimp(a, -22, 34, 200, 0.92); shrimp(a, -20, -40, 110, 0.84)
    finish(a, '#E9EDBE'); return a


def egg(a, x, y, rot, l):
    s = ellipse(x, y, l, l * 0.8, rot)
    shadow(a, s, 2, 8, 0.32); a.add(s, '#C99A63'); a.add(ellipse(x - 0.5, y - 1.6, l * 0.93, l * 0.73, rot), '#FBF1DE')
    yolk = place([('M', [(l * 0.1, 0)])], x, y, rot)[0][1][0]
    a.add(ellipse(*yolk, l * 0.47, l * 0.44, rot), '#C97F16'); a.add(ellipse(yolk[0], yolk[1] - 1, l * 0.43, l * 0.39, rot), ('radial', yolk[0] - l * 0.12, yolk[1] - l * 0.16, l * 0.62, [(0, '#FBCB62'), (1, '#E0982A')]))
    a.add(ellipse(yolk[0] - l * 0.15, yolk[1] - l * 0.17, l * 0.1, l * 0.06, rot - 20), WHITE, alpha=0.7)


def pork(a, x, y, rot, w, h):
    """Braised belly: skin, fat, lean, in bands."""
    box = lambda t, b, k=1: [(-w / 2 * k, h * t), (w / 2 * k, h * t), (w / 2 * k, h * b), (-w / 2 * k, h * b)]
    s = place(rounded(box(-0.5, 0.5), 0.14), x, y, rot)
    shadow(a, s, 2, 9, 0.34); a.add(place(s, 0, 6), '#4A230F'); a.add(s, '#8E4A25')
    a.add(place(rounded(box(-0.5, -0.32), 0.2), x, y, rot), '#6B2F12'); a.add(place(rounded(box(-0.30, -0.12, 0.97), 0.2), x, y, rot), '#EBCB9C')
    a.add(place(rounded(box(0.12, 0.24, 0.97), 0.2), x, y, rot), '#DDB27C')
    a.add(place(brush([(-w * 0.36, -h * 0.42), (0, -h * 0.44), (w * 0.3, -h * 0.41)], 1.5), x, y, rot), WHITE, alpha=0.55)


def braise():
    a = Art('dish_braise', 100, 80); pool(a, '#B37543', '#8A4F27', '#55290F')
    oil(a, [(-76, 4, 6), (-38, 66, 7), (10, 82, 5), (76, 22, 6), (4, -80, 6), (66, -44, 5), (2, 10, 6)], '#CE935A')
    pork(a, 34, -44, 16, 46, 38); egg(a, -38, -38, 24, 31); pork(a, -52, 22, -14, 42, 36)
    egg(a, 48, 24, -30, 31); pork(a, -4, 52, 8, 46, 36); pork(a, 2, 0, -24, 32, 28)
    scallion(a, 8, -26, 5.5); scallion(a, -20, 24, 5.5); scallion(a, 74, -8, 5); chilli(a, -4, -62, 6, 20); chilli(a, 36, 64, 6, -20); chilli(a, -74, -18, 5, 60)
    rnd = random.Random(8)
    for _ in range(26):
        x, y = polar(88 * math.sqrt(rnd.random()), rnd.random() * 360); a.add(ellipse(x, y, rnd.uniform(0.9, 1.7)), '#23100A', alpha=0.75)
    finish(a, '#D9A06A'); return a


def beef(a, x, y, rot, l, seed):
    rnd = random.Random(seed)
    s = place(smooth([(math.cos(i * TAU / 8) * l * rnd.uniform(0.82, 1.12), math.sin(i * TAU / 8) * l * 0.62 * rnd.uniform(0.8, 1.15)) for i in range(8)], True), x, y, rot)
    shadow(a, s, 2, 6, 0.24); a.add(s, '#A8644C'); cx, cy = x, y
    a.add([(o, [(cx + (px - cx) * 0.84, cy + (py - cy) * 0.8 - 1) for px, py in pts]) for o, pts in s], '#C98A6E')
    for k in (-0.24, 0.06, 0.32): a.add(place(brush([(-l * 0.6, l * k), (-l * 0.1, l * (k - 0.09)), (l * 0.58, l * (k + 0.03))], 1.1), x, y, rot), '#F1CDB6', alpha=0.85)


def noodles():
    a = Art('dish_noodles', 100, 80); pool(a, '#EED9A8', '#D9BC7E', '#A98549')
    oil(a, [(-78, 14, 6), (74, 34, 7), (-40, 74, 6), (64, -56, 6), (-60, -56, 5)], '#F8E9C0')
    for j in range(13):  # a combed bundle folded across the bowl
        t = (j - 6) * 6.4
        p = [(-80 + abs(t) * 0.35, t * 0.8 + 16), (-40, t - 4), (0, t * 0.82 + 10), (42, t + 2), (80 - abs(t) * 0.35, t * 0.75 - 12)]
        a.add([(o, [(x, y + 2.2) for x, y in pts]) for o, pts in brush(p, lambda _: 2.9)], '#B08A4E', alpha=0.5)
        a.add(brush(p, lambda _: 2.8), '#FFF8E6' if j % 2 else '#F8EBCB')
    beef(a, -34, -38, -16, 31, 3); beef(a, 24, -50, 14, 30, 6); beef(a, 2, -22, 30, 27, 9)
    herb(a, 52, 38, 30, 17, '#3F6627', '#86A855'); herb(a, 36, 52, 80, 15, '#3F6627', '#7FA04E'); herb(a, 62, 56, -10, 13, '#3F6627', '#86A855')
    for x, y, r in ((-56, 40, 6), (-36, 54, 5.5), (-66, 10, 5), (-10, 66, 5.5), (12, 26, 5), (58, -14, 5.5), (-14, 22, 4.6), (30, 2, 5)): scallion(a, x, y, r, y)
    chilli(a, -42, 24, 6.5, 30); chilli(a, 10, 60, 5.5, -10); chilli(a, 44, 10, 5.5, 50)
    finish(a, '#FBF0CF'); return a


def beans():
    a = Art('dish_beans', 100, 80); pool(a, '#8C5A5E', '#643A42', '#3A1D26')
    rnd = random.Random(21); spots = []
    while len(spots) < 25:
        x, y = polar(80 * math.sqrt(rnd.random()), rnd.random() * 360)
        if all(math.hypot(x - u, y - v) > 21 for u, v in spots) or rnd.random() < 0.0004: spots.append((x, y))
        if rnd.random() < 0.0006 and len(spots) > 19: break
    for x, y in sorted(spots, key=lambda p: p[1]):
        r, l = rnd.uniform(0, 180), rnd.uniform(11.5, 14)
        shadow(a, ellipse(x, y, l, l * 0.7, r), 1, 4, 0.35); a.add(ellipse(x, y, l, l * 0.7, r), '#4B2029'); a.add(ellipse(x - 0.8, y - 1.6, l * 0.84, l * 0.54, r), '#7D3F49')
        a.add(ellipse(x - 2.6, y - 3.6, l * 0.28, l * 0.13, r), WHITE, alpha=0.6)
    a.add(brush([(-58, 18), (-50, -26), (-8, -50), (36, -34), (44, 6), (14, 30), (-14, 14), (-6, -8), (12, -6)], 7.5), '#FFF6E8', alpha=0.94)
    a.add(brush([(-44, 12), (-38, -20), (-6, -38), (26, -26), (32, 2), (12, 18)], 2), '#E3CDBB', alpha=0.7)
    for x, y, r in ((30, 40, 30), (44, 46, -20), (36, 52, 80), (-36, 48, 10), (-26, 54, 60)): a.add(ellipse(x, y + 1.6, 5.4, 2.2, r), '#1A0F06', alpha=0.25); a.add(ellipse(x, y, 5.4, 2.2, r), '#F3D9A2')
    finish(a, '#B98A8C'); return a


# ---------- tray: radius 100 ----------

def plate(a):
    a.add(ellipse(0, 0, 100), ('radial', -26, -40, 170, [(0, '#FFFFFF'), (0.6, '#FBFCFC'), (1, '#DDE5EA')]))


def rims(a, rim):
    a.add(ellipse(0, 0, 99.4), stroke=BLUE, width=1.1); a.add(ellipse(0, 0, 97.2), stroke=rim, width=0.75)
    a.add(ellipse(0, 0, 84.6), stroke=BLUE, width=0.6, alpha=0.9); a.add(ellipse(0, 0, 83.2), stroke=BLUE, width=0.25, alpha=0.7)


def vine(a, r=91):
    n = 22
    wave = lambda d: r + 2.7 * math.sin(math.radians(d * n))
    for i in range(n):  # one stroke per bend, so the line swells like a brush line
        d0 = i * 360 / n
        a.add(brush([polar(wave(d0 + t * 360 / n / 8), d0 + t * 360 / n / 8) for t in range(9)], lambda t: 0.26 + 0.24 * math.sin(math.pi * t)), BLUE, alpha=0.9)
        for k, out in ((0.27, -1), (0.77, 1)):
            d = d0 + k * 360 / n
            leaf_blade(a, *polar(r + out * 1.9, d - 1.4), d + 90 + out * 26, 3.3); leaf_blade(a, *polar(r + out * 2.6, d + 2.0), d + 90 - out * 34, 2.3, 0.85)
            a.add(ellipse(*polar(r - out * 3.5, d + 0.4), 0.62), BLUE, alpha=0.9)


def waves(a, r=85.4):
    n = 40
    for row in (1, 0):
        for i in range(n):
            d = (i + row * 0.5) * 360 / n
            x, y = polar(r + row * 3.9, d)
            for k, (h, w, o) in enumerate(((7.0, 6.7, 0.95), (4.7, 4.6, 0.75), (2.5, 2.6, 0.6))):
                arch = [('M', [(-w, 0)]), ('C', [(-w, -h * 0.75), (-w * 0.55, -h), (0, -h)]), ('C', [(w * 0.55, -h), (w, -h * 0.75), (w, 0)])]
                s = place(arch, x, y, d + 90)
                if k == 0: a.add(s + [('Z', [])], '#FCFDFD'); a.add(s + [('Z', [])], BLUE, alpha=0.13 if row else 0.05)
                a.add(s, stroke=BLUE, width=0.62 if k == 0 else 0.42, alpha=o)


def fret(a, r=91):
    n, u = 36, 1.6
    w = TAU * r / n  # one key, joined to the next along the foot line
    key = [(-w / 2, 2.4 * u), (-w / 2 + 1.2 * u, 2.4 * u), (-w / 2 + 1.2 * u, -2.2 * u), (w / 2 - 1.4 * u, -2.2 * u), (w / 2 - 1.4 * u, 0.7 * u), (-w / 2 + 3.2 * u, 0.7 * u), (-w / 2 + 3.2 * u, -0.6 * u)]
    for i in range(n):
        d = i * 360 / n
        pts = [polar(r - y, d + math.degrees(x / r)) for x, y in key]
        a.add([('M', [pts[0]])] + [('L', [p]) for p in pts[1:]], stroke=BLUE, width=0.85, alpha=0.9)
        a.add([('M', [polar(r - 2.4 * u, d + math.degrees((-w / 2 + 1.2 * u) / r))]), ('L', [polar(r - 2.4 * u, d + math.degrees(w / 2 / r))])], stroke=BLUE, width=0.85, alpha=0.9)


def lotus_band(a, r=85.6):
    n = 32
    for i in range(n):
        x, y = polar(r, (i + 0.5) * 360 / n); s = place(petal(7.6, 11), x, y, (i + 0.5) * 360 / n + 90)
        a.add(s, BLUE, alpha=0.34); a.add(s, stroke=BLUE, width=0.4, alpha=0.7)
    for i in range(n):
        d = i * 360 / n; x, y = polar(r, d); s = place(petal(9.8, 14), x, y, d + 90)
        a.add(s, '#FCFDFD'); a.add(s, stroke=BLUE, width=0.6, alpha=0.95); a.add(place(petal(6, 6.4), x, y, d + 90), BLUE, alpha=0.5)


def spray(a):
    """Painted in the middle of the tray: an open lotus, a bud, a leaf, still water."""
    def stem(p, w=0.75): a.add(brush(p, w), BLUE, alpha=0.8)
    stem([(-1, 4), (-3, 12), (1, 21)]); stem([(13, -7), (12, 4), (5, 13), (2, 21)], 0.6); stem([(-17, 4), (-12, 12), (-2, 21)], 0.6)
    # leaf seen from the side
    lf = [('M', [(-29, 3)]), ('C', [(-27, -5), (-19, -6.5), (-14, -4)]), ('C', [(-9, -4), (-6, 0), (-6.5, 4)]), ('C', [(-12, 7.5), (-22, 8), (-29, 3)]), ('Z', [])]
    a.add(lf, BLUE, alpha=0.42)
    for x, y in ((-28, 3), (-24, -3), (-18, -5), (-12, -3.4), (-7.5, 1.5), (-10, 5), (-22, 6)): a.add(brush([(-16.5, 2.4), ((x - 16.5) / 2, (y + 2.0) / 2), (x, y)], 0.34), BLUE, alpha=0.85)
    # open flower
    for rot, l, w, o in ((-78, 15, 6.4, 0.2), (78, 15, 6.4, 0.2), (-54, 17, 7.6, 0.14), (54, 17, 7.6, 0.14), (-28, 19, 8.6, 0.08), (28, 19, 8.6, 0.08), (0, 20, 9.4, 0.03)):
        s = place(petal(l, w), 0, 5, rot)
        a.add(s, WHITE); a.add(s, BLUE, alpha=o); a.add(place(petal(l * 0.98, w * 0.5), 0, 5, rot), BLUE, alpha=0.12); a.add(s, stroke=BLUE, width=0.5, alpha=0.95)
        for k in (-0.2, 0, 0.2): a.add(place(brush([(w * k * 0.9, -l * 0.9 + abs(k) * 6), (w * k * 1.2, -l * 0.72), (w * k * 0.7, -l * 0.5)], 0.2), 0, 5, rot), BLUE, alpha=0.8)
    # bud
    for rot, w in ((-16, 4), (16, 4), (0, 5)):
        s = place(petal(10.5, w), 13, -6, rot + 6); a.add(s, WHITE); a.add(s, BLUE, alpha=0.24); a.add(s, stroke=BLUE, width=0.45, alpha=0.95)
    for p in ([(-20, 21), (-8, 19.6), (4, 21), (17, 20)], [(-11, 24.4), (0, 23.2), (10, 24.4)], [(12, 23.6), (18, 23), (24, 23.8)]): a.add(brush(p, 0.42), BLUE, alpha=0.75)


def tray(i, border, rim):
    """Only the painting: it turns with the tray while the light on the plate below stays where it is."""
    a = Art('tray_%d' % i, 100, 380); rims(a, rim); border(a); return a


def plate_art():
    a = Art('plate', 100, 380); plate(a); return a


def spray_art():
    a = Art('tray_lotus', 32, 122); spray(a); return a


# ---------- things for the other tabs ----------

def coin(a, x, y, r, rot=0, tone=0):
    lit, body, dark = (('#F0D28C', '#D2A049', '#8A5F1D'), ('#E3BD72', '#BF8B38', '#7A5218'))[tone]
    a.add(ellipse(x + 1.5, y + r * 0.2, r), '#1B2A4A', alpha=0.22); a.add(ellipse(x, y + r * 0.08, r), dark)
    a.add(ellipse(x, y, r), ('radial', x - r * 0.4, y - r * 0.5, r * 1.9, [(0, lit), (0.6, body), (1, dark)]))
    a.add(ellipse(x, y, r * 0.86), stroke=dark, width=r * 0.06, alpha=0.7); a.add(ellipse(x, y - r * 0.025, r * 0.86), stroke='#FBE9BE', width=r * 0.03, alpha=0.8)
    h = r * 0.27
    sq = place(rounded([(-h, -h), (h, -h), (h, h), (-h, h)], 0.1), x, y, rot)
    a.add(place(rounded([(-h * 1.35, -h * 1.35), (h * 1.35, -h * 1.35), (h * 1.35, h * 1.35), (-h * 1.35, h * 1.35)], 0.12), x, y, rot), stroke=dark, width=r * 0.05, alpha=0.75)
    a.add(sq, '#4A3210')
    for k in range(4):  # one mark on each side of the hole, like the four characters
        px, py = polar(r * 0.6, rot + k * 90)
        for m in (-0.09, 0.09): a.add(place(brush([(-r * 0.12, r * m), (0, r * m * 1.3), (r * 0.12, r * m)], r * 0.035), px, py, rot + k * 90 + 90), dark, alpha=0.85)


def coin_art():
    a = Art('coin', 110, 64); coin(a, 0, 0, 96); return a


def saucer(a, r):
    a.add(ellipse(0, 0, r), ('radial', -r * 0.25, -r * 0.4, r * 1.7, [(0, '#FFFFFF'), (0.6, '#FAFBFC'), (1, '#D3DCE6')]))
    a.add(ellipse(0, 0, r * 0.985), stroke=BLUE, width=r * 0.028)
    for i in range(24): leaf_blade(a, *polar(r * 0.885, i * 15), i * 15 + 90 + (12 if i % 2 else -12), r * 0.062)
    a.add(ellipse(0, 0, r * 0.78), ('radial', r * 0.15, r * 0.25, r, [(0, '#FFFFFF'), (0.65, '#F3F6F9'), (1, '#CFD9E3')])); a.add(ellipse(0, 0, r * 0.78), stroke=BLUE, width=r * 0.014, alpha=0.8)


def art_coins():
    a = Art('art_coins', 100, 112); saucer(a, 94)
    for x, y, r, t in ((-30, -18, 12, 1), (26, -26, -20, 0), (-8, 28, 40, 1), (34, 20, 8, 0), (0, -2, -8, 0)): coin(a, x, y, 27, r, t)
    return a


def money_art():
    a = Art('money', 100, 96); saucer(a, 94); coin(a, 4, 6, 50, 12, 1); coin(a, -5, -5, 50, -10, 0); return a


def art_teapot():
    a = Art('art_teapot', 100, 112)
    glaze = lambda x, y, r: ('radial', x - r * 0.35, y - r * 0.45, r * 1.8, [(0, '#FFFFFF'), (0.6, '#F7F9FB'), (1, '#C4D0DC')])
    # cup, spout, handle, body, lid: from above
    a.add(ellipse(62, 60, 32), '#1B2A4A', alpha=0.14); a.add(ellipse(60, 54, 31), glaze(60, 54, 31)); a.add(ellipse(60, 54, 30.4), stroke=BLUE, width=1.8)
    a.add(ellipse(60, 54, 24), ('radial', 54, 46, 40, [(0, '#C9A24B'), (1, '#8E6420')])); a.add(brush([(60 + x, 54 + y) for x, y in (polar(19, d) for d in (200, 220, 240, 260))], 1.6), WHITE, alpha=0.6)
    sp = rounded([(-50, -34), (-88, -44), (-94, -32), (-58, -8)], 0.3); a.add(place(sp, 1, 6), '#1B2A4A', alpha=0.14); a.add(sp, glaze(-74, -30, 30)); a.add(sp, stroke=BLUE, width=1.8)
    a.add(ellipse(-89.5, -37.5, 3, 6, 18), '#5F6F86')
    a.add(brush([(24, -44), (58, -56), (74, -34), (60, -14), (34, -12)], lambda t: 6), '#1B2A4A', alpha=0.14)
    a.add(brush([(22, -50), (56, -62), (73, -40), (58, -20), (32, -18)], lambda t: 6), BLUE); a.add(brush([(24, -51), (55, -61), (69, -42)], 1.6), WHITE, alpha=0.5)
    a.add(ellipse(-13, -12, 56), '#1B2A4A', alpha=0.16); a.add(ellipse(-14, -20, 55), glaze(-14, -20, 55)); a.add(ellipse(-14, -20, 54.2), stroke=BLUE, width=1.8)
    for i in range(16):
        d = i * 22.5; x, y = polar(33, d); s = place(petal(17, 13), x - 14, y - 20, d + 90)
        a.add(s, BLUE, alpha=0.16); a.add(s, stroke=BLUE, width=1.1, alpha=0.9); a.add(place(petal(10, 5), x - 14, y - 20, d + 90), BLUE, alpha=0.5)
    a.add(ellipse(-14, -17, 31), '#1B2A4A', alpha=0.16); a.add(ellipse(-14, -20, 30), glaze(-14, -20, 30)); a.add(ellipse(-14, -20, 29.4), stroke=BLUE, width=1.5)
    for i in range(12): leaf_blade(a, *(p + o for p, o in zip(polar(21.5, i * 30), (-14, -20))), i * 30 + 90, 4.4)
    a.add(ellipse(-14, -17, 9.5), '#1B2A4A', alpha=0.2); a.add(ellipse(-14, -21, 9), BLUE); a.add(ellipse(-17, -24.5, 3, 2, -30), WHITE, alpha=0.75)
    return a


def art_photo():
    """Empty photo tab: a snapshot of the shared table."""
    a = Art('art_photo', 100, 132)
    def frame(rot, dx, dy, inside, tone):
        s = place(rounded([(-66, -56), (66, -56), (66, 56), (-66, 56)], 0.06), dx, dy, rot)
        a.add(place(s, 2, 7), '#1B2A4A', alpha=0.14); a.add(s, WHITE); a.add(s, stroke='#C9D3DF', width=1.2)
        a.add(place(rounded([(-57, -47), (57, -47), (57, 34), (-57, 34)], 0.05), dx, dy, rot), tone); inside(lambda seg: place(seg, dx, dy, rot))
    frame(-9, -14, -10, lambda t: None, '#D9E2EE')
    def group(t):
        for x, y, k, c in ((-32, 0, 0.92, '#7E93BE'), (32, 0, 0.92, '#7E93BE'), (0, -7, 1.05, BLUE)):
            a.add(t([('M', [(x - 21 * k, 34)]), ('C', [(x - 21 * k, 16 * k), (x - 12 * k, 11 * k), (x, 11 * k)]), ('C', [(x + 12 * k, 11 * k), (x + 21 * k, 16 * k), (x + 21 * k, 34)]), ('Z', [])]), c)
            a.add(t(ellipse(x, y - 6, 12.5 * k)), '#F3DCC3'); hair = [('M', [(x - 13 * k, y - 5)]), ('C', [(x - 14 * k, y - 24 * k), (x + 14 * k, y - 24 * k), (x + 13 * k, y - 5)]), ('C', [(x + 7 * k, y - 13), (x - 5 * k, y - 9), (x - 13 * k, y - 5)]), ('Z', [])]
            a.add(t(hair), '#2B2A35')
        for x, y in ((-32, -6), (0, -13), (32, -6)):  # found faces
            for sx in (-1, 1):
                for sy in (-1, 1): a.add(t([('M', [(x + sx * 19, y + sy * 12)]), ('L', [(x + sx * 19, y + sy * 19)]), ('L', [(x + sx * 12, y + sy * 19)])]), stroke='#D79A2E', width=2.4)
    frame(5, 12, 12, group, '#E9EEF5')
    return a


# ---------- launcher ----------

def icon(mono=False):
    a = Art('ic_launcher_monochrome' if mono else 'ic_launcher_foreground', 54, 108)
    if mono:
        a.add(ellipse(0, 0, 27), stroke='#000000', width=2.6)
        for i in range(8): a.add(place(petal(13.4, 8.4), *polar(6.4, i * 45), i * 45 + 90), stroke='#000000', width=1.7)
        a.add(ellipse(0, 0, 4), '#000000'); return a
    b = bowl(); k = 0.335
    a.add(ellipse(0, 4.5, 30.5), '#0B1A45', alpha=0.35)
    for segs, fill, stroke, width, alpha in b.items:
        if isinstance(fill, tuple): fill = ('radial', fill[1] * k, fill[2] * k, fill[3] * k, fill[4])
        a.add(place(segs, k=k), fill, stroke, width * k, alpha)
    return a


# ---------- writers ----------

def data(segs, h):
    f = lambda v: ('%.2f' % (v + h)).rstrip('0').rstrip('.')
    return ''.join(o + ' '.join(f(x) + ',' + f(y) for x, y in pts) for o, pts in segs)


def vector(a):
    h, s = a.half, a.half * 2
    out = ['<!-- Drawn by android/art/draw.py. Change it there. -->', '<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"',
           f'    android:width="{a.dp}dp" android:height="{a.dp}dp" android:viewportWidth="{s}" android:viewportHeight="{s}">']
    for segs, fill, stroke, width, alpha in a.items:
        attrs, kid = '', ''
        if isinstance(fill, tuple):
            _, x, y, r, stops = fill
            kid = f'<aapt:attr name="android:fillColor"><gradient android:type="radial" android:centerX="{x + h:.2f}" android:centerY="{y + h:.2f}" android:gradientRadius="{r:.2f}">' + \
                ''.join(f'<item android:offset="{o}" android:color="{c}"/>' for o, c in stops) + '</gradient></aapt:attr>'
        elif fill: attrs += f' android:fillColor="{fill}"' + (f' android:fillAlpha="{alpha:.2f}"' if alpha < 1 else '')
        if stroke: attrs += f' android:strokeColor="{stroke}" android:strokeWidth="{width:.2f}" android:strokeLineCap="round" android:strokeLineJoin="round"' + (f' android:strokeAlpha="{alpha:.2f}"' if alpha < 1 else '')
        out.append(f'    <path{attrs} android:pathData="{data(segs, h)}"' + (f'>{kid}</path>' if kid else '/>'))
    return '\n'.join(out + ['</vector>', ''])


def svg(a):
    h, defs, body = a.half, [], []
    for i, (segs, fill, stroke, width, alpha) in enumerate(a.items):
        paint = 'none'
        if isinstance(fill, tuple):
            _, x, y, r, stops = fill; paint = f'url(#{a.name}{i})'
            defs.append(f'<radialGradient id="{a.name}{i}" gradientUnits="userSpaceOnUse" cx="{x + h}" cy="{y + h}" r="{r}">' + ''.join(f'<stop offset="{o}" stop-color="{c}"/>' for o, c in stops) + '</radialGradient>')
        elif fill: paint = fill
        body.append(f'<path d="{data(segs, h)}" fill="{paint}" stroke="{stroke or "none"}" stroke-width="{width}" stroke-linecap="round" stroke-linejoin="round" opacity="{alpha}"/>')
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {2 * h} {2 * h}"><defs>{"".join(defs)}</defs>{"".join(body)}</svg>'


ALL = [bowl, curry, sour, greens, braise, noodles, beans, lambda: tray(1, vine, '#A63D26'), lambda: tray(2, waves, '#3F7F6E'), lambda: tray(3, fret, '#B9842B'), lambda: tray(4, lotus_band, '#7B4A6E'),
       plate_art, spray_art, coin_art, money_art, art_coins, art_teapot, art_photo, icon, lambda: icon(True)]

if __name__ == '__main__':
    as_svg = sys.argv[1] == '--svg'
    folder = sys.argv[-1]
    os.makedirs(folder, exist_ok=True)
    for make in ALL:
        a = make()
        with open(os.path.join(folder, a.name + ('.svg' if as_svg else '.xml')), 'w') as f: f.write(svg(a) if as_svg else vector(a))
