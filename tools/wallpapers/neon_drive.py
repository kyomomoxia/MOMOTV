"""霓虹公路 / Neon Drive. The car is MOMOTV's own drawing: no maker's shape or badge."""
import sys
from PIL import Image, ImageDraw
from common import *

Y, X = np.mgrid[0:H, 0:W].astype(np.float32)
HZ, VX = 430, 1190
TAU = 2 * np.pi
rng = np.random.default_rng(3)
t = smooth(0, HZ, Y)[..., None]
sky = mix(mix(rgb('0a0624'), rgb('3a0f5e'), smooth(.15, .8, t)), rgb('d8327f'), smooth(.72, 1.05, t) * .75)
st = np.zeros((H, W), np.float32); ph = rng.random((H, W)).astype(np.float32) * TAU
for _ in range(700):
    x, y = rng.integers(0, W - 1), int(rng.random() ** 1.6 * 330)
    b = rng.random() ** 3; st[y, x] = .3 + .7 * b
    if b > .6: st[y:y + 2, x:x + 2] = .8
SX, SY, SR = VX, 292, 190
D = np.hypot(X - SX, Y - SY)
disc = smooth(SR + 1, SR - 1, D)
for k in range(7):                                   # the sun's bars
    c = SY + 26 + k * 25; disc = disc * (1 - smooth(3 + k * 1.7, 2 + k * 1.7, abs(Y - c)))
suncol = mix(rgb('ffe26a'), rgb('ff2f87'), smooth(SY - SR, SY + SR * .75, Y)[..., None])
base = mix(sky, suncol, disc[..., None]) + (np.exp(-np.clip(D - SR, 0, None) / 130) * .3 * (D > SR - 2))[..., None] * rgb('ff3f92')


def hills():
    im = Image.new('RGB', (W, H)); al = Image.new('L', (W, H)); d = ImageDraw.Draw(im); a = ImageDraw.Draw(al)
    r = np.random.default_rng(12)
    for depth, (h0, body, line) in enumerate(((128, (22, 9, 56), (96, 44, 168)), (78, (13, 5, 38), (28, 178, 214)))):
        xs = np.arange(-80, W + 160, 74 - 16 * depth)
        away = np.clip(abs(xs - VX) / 620, .1, 1) ** 1.25
        ys = HZ - h0 * away * (.45 + .75 * r.random(len(xs))) * (1 + .5 * (np.arange(len(xs)) % 2))
        pts = list(zip(xs.tolist(), ys.tolist()))
        d.polygon([(xs[0], HZ + 2)] + pts + [(xs[-1], HZ + 2)], fill=body); a.polygon([(xs[0], HZ + 2)] + pts + [(xs[-1], HZ + 2)], fill=255)
        for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
            d.line([(x0, y0), (x1, y1)], fill=line, width=2); xm = (x0 + x1) / 2
            for x_, y_ in ((x0, y0), (x1, y1)): d.line([(x_, y_), (xm + (x_ - xm) * 1.4, HZ)], fill=tuple(int(c * .45) for c in line), width=1)
    return np.asarray(im, np.float32) / 255, np.asarray(al, np.float32)[..., None] / 255


hill, hillA = hills()
base = base * (1 - hillA) + hill * hillA + blur(hill * hillA, 7) * .7
z = 1 / np.clip((Y - HZ) / (H - HZ), 1e-3, None)       # distance, 1 at our feet
gx = (X - VX) / (H - HZ) * z                            # across
below = (Y > HZ)
haze = np.exp(-(z - 1) / 11)
ground = mix(rgb('5a1560'), rgb('0b0524'), smooth(1, .16, 1 / z * 1.05)[..., None] * 0 + haze[..., None])
ROAD = 1.45
road = smooth(ROAD + .012, ROAD - .012, abs(gx))
mirror = np.clip(2 * HZ - Y, 0, HZ - 1).astype(int)


def car():
    S = 3; w, h = 620, 300; K = .68
    im = Image.new('RGBA', (w * S, h * S)); d = ImageDraw.Draw(im)
    def P(pts, fill): d.polygon([(x * S, y * S) for x, y in pts], fill=fill)
    def sym(pts): return pts + [(w - x, y) for x, y in reversed(pts)]
    P(sym([(52, 262), (60, 196), (126, 196), (130, 262)]), (0, 0, 0, 0))
    for x in (54, w - 54 - 92): d.rounded_rectangle([x * S, 178 * S, (x + 92) * S, 276 * S], 16 * S, fill=(6, 5, 12, 255))
    P(sym([(178, 92), (214, 34), (246, 24)]), (20, 14, 44, 255))                     # cabin
    P(sym([(196, 92), (225, 44), (250, 36)]), (66, 30, 104, 255))                    # rear glass
    P(sym([(212, 92), (236, 60), (256, 54)]), (150, 52, 132, 255))
    P(sym([(30, 176), (40, 128), (96, 100), (184, 88)]), (30, 20, 62, 255))          # shoulders
    P(sym([(40, 126), (98, 100), (184, 88), (190, 93), (100, 108)]), (140, 72, 190, 255))
    P(sym([(26, 178), (32, 142), (590 - 556, 140)]), (18, 12, 40, 255))
    P(sym([(26, 236), (28, 150), (300, 142)]), (17, 11, 38, 255))                    # tail
    P(sym([(44, 236), (70, 206), (300, 204)]), (8, 6, 20, 255))
    P(sym([(96, 250), (118, 216), (300, 214)]), (4, 3, 10, 255))
    for x in range(190, 431, 34): P([(x, 216), (x + 4, 216), (x + 6, 249), (x + 1, 249)], (38, 26, 66, 255))
    P(sym([(62, 86), (70, 72), (300, 66), (300, 76), (80, 82)]), (26, 17, 54, 255))    # wing
    P(sym([(70, 72), (300, 66), (300, 68), (71, 75)]), (190, 90, 210, 255))
    for x in (168, w - 180): P([(x, 76), (x + 12, 76), (x + 8, 100), (x + 2, 100)], (16, 10, 34, 255))
    glow = Image.new('RGB', im.size); g = ImageDraw.Draw(glow)
    def L(pts, fill, wd): g.line([(x * S, y * S) for x, y in pts], fill=fill, width=wd * S, joint='curve')
    L([(42, 158), (150, 164), (w - 150, 164), (w - 42, 158)], (255, 40, 96), 6)
    for m in (lambda x: x, lambda x: w - x): L([(m(42), 158), (m(54), 180), (m(140), 180)], (255, 40, 96), 4)
    for x in (230, 262, w - 262, w - 230): g.ellipse([(x - 11) * S, 226 * S, (x + 11) * S, 248 * S], outline=(255, 130, 60), width=3 * S)
    im = im.resize((int(w * K), int(h * K)), Image.LANCZOS); glow = glow.resize((int(w * K), int(h * K)), Image.LANCZOS)
    a = np.asarray(im, np.float32) / 255; return a[..., :3], a[..., 3:], np.asarray(glow, np.float32) / 255


CAR, CARA, CARG = car(); ch, cw = CAR.shape[:2]
pad = 90
GLOW = np.pad(CARG, ((pad, pad), (pad, pad), (0, 0))); GLOW = GLOW + blur(GLOW, 7) * 1.6 + blur(GLOW, 30) * 2.3


def line(v, w): return smooth(w, w * .35, abs(v))


def scene(p):
    img = base + (st * (.6 + .4 * np.sin(TAU * (2 * p) + ph)) * (1 - disc) * (1 - hillA[..., 0]))[..., None]
    travel = p * 24                                      # whole cells in one loop
    dz = 1.0
    zz = (z * 1.55 + travel) % dz; zz = np.minimum(zz, dz - zz)
    wz = np.clip(.02 * z * z * .5, .012, .5)               # a line never thinner than a pixel or so
    gz = line(zz, wz) * np.clip(.03 / wz * 1.4, 0, 1)
    xx = (gx - ROAD) % .62; xx = np.minimum(xx, .62 - xx)
    wx = .0038 * z + .006
    grid = np.maximum(gz, line(xx, wx) * np.clip(1.4 - z / 26, 0, 1)) * (1 - road)
    g = ground + (grid * haze)[..., None] * rgb('19d3ff') * .95
    asphalt = mix(rgb('4a1258'), rgb('0c0820'), haze[..., None])
    g = g * (1 - road[..., None]) + asphalt * road[..., None]
    g = g + (line(abs(gx) - ROAD, .017 + .003 * z) * (.35 + .65 * haze))[..., None] * rgb('ff3fa0') * 1.5
    dash = smooth(.47, .53, abs(((z * 1.55 + travel) / 2 % 1) - .5) * 2)
    g = g + (line(gx, .013 + .0025 * z) * dash * haze)[..., None] * rgb('ffe9ff') * .85
    refl = img[mirror, X.astype(int)]
    g = g + refl * (road * .3 * np.exp(-(Y - HZ) / 230))[..., None]
    img = np.where(below[..., None], g, img)
    bloom = blur(img[::4, ::4] ** 1.6, 5).repeat(4, 0).repeat(4, 1)
    img = img + bloom * .42 + (np.exp(-abs(Y - HZ) / 26) * .34)[..., None] * rgb('ff5aa8')
    # The car keeps to the right lane and breathes with the road.
    x0 = 1212 + int(round(5 * np.sin(TAU * p))); y0 = 556 + int(round(2.2 * np.sin(TAU * 3 * p)))
    sh = np.exp(-(((X - x0 - cw / 2) / 205) ** 2 + ((Y - 743) / 14) ** 2) ** 1.2)[..., None]
    img = img * (1 - .85 * sh)
    wet = np.exp(-np.clip(Y - 748, 0, None) / 62) * smooth(738, 756, Y) * np.exp(-((X - x0 - cw / 2) / 175) ** 2)
    img = img + wet[..., None] * rgb('ff2860') * .42
    s = np.s_[y0:y0 + ch, x0:x0 + cw]
    img[s] = img[s] * (1 - CARA) + CAR * CARA
    b = np.s_[y0 - pad:y0 + ch + pad, x0 - pad:x0 + cw + pad]
    img[b] = img[b] + GLOW * (.92 + .08 * np.sin(TAU * 4 * p))
    return pack(1 - np.exp(-np.clip(img, 0, None) * 1.32))


if __name__ == '__main__':
    film(scene, 10, sys.argv[1])
