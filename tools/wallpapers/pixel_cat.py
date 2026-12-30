"""像素雨夜 / Rainy Rooftop: 384x216 pixel art, five screen pixels to one."""
import sys
from common import *

w, h, K = 384, 216, 5
TAU = 2 * np.pi
FRAMES = 12                        # the picture steps at 12 a second, as sprites do
SECONDS = 12
N = FRAMES * SECONDS
C = lambda s: np.array([int(s[i:i + 2], 16) for i in (0, 2, 4)], np.int16)
rng = np.random.default_rng(17)

canvas = np.zeros((h, w, 3), np.int16)
BANDS = ['0b0f2a', '10153a', '181b4b', '25215d', '3a286c', '572f76', '7a3a7b', '9c497c']
B4 = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16
yy, xx = np.mgrid[0:h, 0:w]
lvl = np.clip(yy / 150, 0, .999) ** 1.25 * (len(BANDS) - 1)
idx = (np.floor(lvl) + (lvl % 1 > B4[yy % 4, xx % 4])).astype(int).clip(0, len(BANDS) - 1)
canvas[:] = np.stack([C(b) for b in BANDS])[idx]
MX, MY = 246, 40
d = np.hypot(xx - MX, yy - MY)
for r0, c in ((30, '1f2158'), (24, '35316f')): canvas[(d < r0) & ((xx + yy) % 2 == 0)] = C(c)
canvas[d < 17] = C('f6e6c4'); canvas[(d < 17) & (np.hypot(xx - MX + 5, yy - MY + 4) > 17)] = C('d9bfa8')
for cx, cy, r0 in ((250, 34, 3), (241, 45, 4), (254, 47, 2)): canvas[np.hypot(xx - cx, yy - cy) < r0] = C('dcc4a6')

windows = []                       # (y, x, h, w, colour, on, off): lit from frame on to off, going round
WARM = ['ffd27a', 'ffb35c', 'ffe9b0', '8fe3ff', 'ff8fb8']


def block(x, bw, top, base, body, edge, wy, wx, lit, live):
    canvas[top:base, x:x + bw] = C(body); canvas[top:base, x] = C(edge); canvas[top, x:x + bw] = C(edge)
    for yy_ in range(top + 4, base - 2, wy):
        for xx_ in range(x + 3, x + bw - 3, wx):
            u = rng.random()
            if u < lit:
                c = WARM[min(int(rng.random() ** 2 * 5), 4)]
                if rng.random() < live: windows.append((yy_, xx_, 2, 2, c, int(rng.integers(0, N)), int(rng.integers(N // 4, N * 3 // 4))))
                else: canvas[yy_:yy_ + 2, xx_:xx_ + 2] = (C(c) * (.62 + .38 * rng.random())).astype(np.int16)
            elif u < lit + .25: canvas[yy_:yy_ + 2, xx_:xx_ + 2] = C(edge)


x = 0
while x < w:
    bw = int(rng.integers(12, 25)); top = int(rng.integers(78, 118) - 20 * (rng.random() < .22)); block(x, bw, top, h, '3b2a63', '4b3677', 5, 5, .2, .05); x += bw
x = 0
while x < w:
    bw = int(rng.integers(22, 40)); top = int(rng.integers(92, 128) - 24 * (rng.random() < .3)); block(x, bw, top, h, '221c4a', '342a66', 6, 6, .3, .16)
    if rng.random() < .55: canvas[top - 9:top, x + bw // 2] = C('342a66')
    x += bw + int(rng.integers(0, 4))
# near blocks either side, leaving the middle open
block(0, 58, 86, h, '120f2e', '262050', 8, 8, .34, .3); block(58, 34, 118, h, '15112f', '2a2356', 8, 7, .3, .3)
block(332, 52, 66, h, '120f2e', '262050', 8, 8, .34, .3)
FONT = {'M': '10001 11011 10101 10001 10001 10001 10001', 'O': '01110 10001 10001 10001 10001 10001 01110', 'T': '11111 00100 00100 00100 00100 00100 00100', 'V': '10001 10001 10001 10001 01010 01010 00100'}


def sign(img, y, x, text, c, on):
    glow = C(c) if on else (C(c) * .28).astype(np.int16)
    H_ = 9 * len(text) + 3
    img[y:y + H_, x:x + 11] = C('0a0820'); img[y:y + H_, [x, x + 10]] = glow; img[[y, y + H_ - 1], x:x + 11] = glow
    for k, ch in enumerate(text):
        for r_, row in enumerate(FONT[ch].split()):
            for c_, bit in enumerate(row):
                if bit == '1': img[y + 2 + 9 * k + r_, x + 3 + c_] = glow
    if on:
        a = img[y - 3:y + H_ + 3, x - 4:x + 15]; a[:] = np.minimum(a + (C(c) * .16).astype(np.int16), 255)


# The roof the cat sits on, above the row of apps.
RY = 143
roof = np.zeros((h, w), bool)
for i in range(112):
    roof[RY:, 214 + i] = True
canvas[roof] = C('0d0b22')
canvas[RY:RY + 2, 212:328] = C('4a3f86'); canvas[RY + 2:RY + 4, 212:328] = C('1d1840')
for yy_ in range(RY + 8, h, 7):
    canvas[yy_, 214:326] = C('17132f')
    canvas[yy_ - 6:yy_, 214 + (yy_ % 2) * 6:326:13] = C('17132f')
canvas[118:RY, 300:316] = C('17132f'); canvas[116:119, 298:318] = C('4a3f86'); canvas[118:RY, 300] = C('2f2760')
# Lit windows behind the roof, its hut and the signs stay behind them.
windows = [q for q in windows if not (q[0] >= 98 and 212 <= q[1] <= 328) and not (74 <= q[0] <= 122 and 334 <= q[1] <= 354) and not (122 <= q[0] <= 152 and 66 <= q[1] <= 86)]
canvas[100:RY, 222] = C('2f2760'); canvas[[103, 108], 216:229] = C('2f2760')

CAT = ['..#......#......', '..##....##......', '..#p#..#p#......', '..########......', '.##########.....', '.##e####e##.....', '.##########.....', '..###nn###......',
       '...######.......', '...#######......', '..#########.....', '..##########....', '..###########...', '..############..', '..############..', '..##.##.######..', '..##.##.######..', '..###.###.####..']
BLINK = {30, 31, 74, 75, 78, 79, 121, 122}


def cat(img, f):
    """Twice the size of the rest's pixels, to be seen from the sofa."""
    ox, oy = 252, RY - 2 * len(CAT)
    look = 1 if 40 <= f < 66 or 100 <= f < 118 else 0
    a = np.sin(TAU * f / N * 6)                      # the tail, over the edge of the roof
    for k in range(17):
        s_ = k / 16
        x_ = ox + 26 + 2 * int(round(6 * s_ + a * 4.2 * s_ ** 1.6)); y_ = RY - 6 + 2 * int(round(11 * s_ - 3.5 * s_ * s_))
        img[y_:y_ + 4, x_:x_ + 4] = C('d98a45' if k < 13 else 'fff1dc')
    for r_, row in enumerate(CAT):
        for c_, ch in enumerate(row):
            if ch == '.': continue
            x_ = ox + 2 * (c_ + (look if r_ < 8 else 0)); y_ = oy + 2 * r_
            col = {'#': 'f2a65a', 'p': 'ffb7b2', 'n': 'fff1dc', 'e': '1a1430'}[ch]
            if ch == 'e' and f in BLINK: col = 'c97f3e'
            if ch == '#' and (r_ in (4, 11, 13) and c_ % 3 == 0): col = 'd1803c'
            if ch == '#' and c_ >= 10: col = 'd98a45'
            img[y_:y_ + 2, x_:x_ + 2] = C(col)
            if ch == 'e' and f not in BLINK: img[y_, x_] = C('fff1dc')


DROPS = [(int(rng.integers(0, w)), int(rng.integers(0, h)), int(rng.integers(5, 9)), rng.random() < .35) for _ in range(150)]
SPLASH = [(int(rng.integers(214, 326)), int(rng.integers(0, N)), int(rng.choice([8, 9, 12, 16]))) for _ in range(26)]


def picture(f):
    img = canvas.copy()
    for y_, x_, hh, ww, c, on, length in windows:
        if (f - on) % N < length: img[y_:y_ + hh, x_:x_ + ww] = C(c)
    flick = f in (17, 18, 21, 88, 90, 91)
    sign(img, 78, 338, 'MOMO', 'ff4f8b', not flick); sign(img, 126, 70, 'TV', '39e6ff', f not in (51, 53, 54, 130))
    for x_, y_, on in ((222, 99, f % 24 < 12), (308, 114, False), (45, 84, (f + 9) % 24 < 12)):
        if on: img[y_:y_ + 2, x_:x_ + 2] = C('ff3b4e')
    # Two flying cars, crossing once a loop.
    for off, y0, way, c in ((0, 70, 1, 'ff5a6e'), (70, 88, -1, '7ce8ff')):
        t_ = ((f - off) % N) / N * (w + 80) - 40
        x_ = int(t_ if way > 0 else w - t_)
        for (dx, dy, ln, col) in ((0, 0, 9, '0c0a20'), (2, -1, 5, '2b2560'), (0 if way > 0 else 8, 0, 1, c), (9 if way > 0 else -1, 0, 1, 'fff3c4')):
            for q in range(ln):
                if 0 <= x_ + dx + q < w and y0 + dy >= 0: img[y0 + dy, x_ + dx + q] = C(col)
        for q in range(1, 9):
            xq = x_ - way * q + (0 if way > 0 else 8)
            if 0 <= xq < w: img[y0, xq] = (img[y0, xq] * (q / 9) + C(c) * (1 - q / 9) * .7).astype(np.int16)
    cat(img, f)
    # Rain: a whole number of screens per loop, so it closes.
    for x_, y_, v, near in DROPS:
        turns = v * (2 if near else 1) * 3
        yy_ = (y_ + f * turns * h // N) % h; ln = 5 if near else 3
        for q in range(ln):
            yq = yy_ - q
            xq = (x_ - (yy_ - q) // 5) % w
            if 0 <= yq < h and not (yq > RY + 1 and roof[yq, xq]): img[yq, xq] = np.minimum(img[yq, xq] + (52 if near else 26), 255)
    for x_, t0, every in SPLASH:
        k = (f - t0) % every
        if k == 0: img[RY - 1, x_] = C('9fb4ff')
        elif k == 1:
            for q in (-1, 1): img[RY - 2, x_ + q] = C('7d8fe0')
    return img.clip(0, 255).astype(np.uint8)


def scene(p):
    return picture(int(p * N + 1e-6) % N).repeat(K, 0).repeat(K, 1).tobytes()


if __name__ == '__main__':
    film(scene, SECONDS, sys.argv[1], crf=16)
