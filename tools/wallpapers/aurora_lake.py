"""极光雪山 / Aurora Lake"""
import sys
from common import *

Y, X = np.mgrid[0:H, 0:W].astype(np.float32)
HORIZON = 700
TAU = 2 * np.pi
rng = np.random.default_rng(4)

sky = mix(rgb('050a1c'), rgb('17405a'), smooth(0, HORIZON, Y)[..., None] ** 1.4)
milky = noise(H, W, 2.4, 77)
band = np.exp(-((Y - (420 - .32 * (X - 300))) / 170) ** 2)
sky = sky + (band * milky ** 2)[..., None] * rgb('2a3352') * .55

stars = np.zeros((H, W), np.float32); phase = np.zeros((H, W), np.float32); speed = np.ones((H, W), np.float32)
for _ in range(1900):
    x, y = rng.integers(2, W - 2), int(rng.random() ** 1.25 * HORIZON)
    b = rng.random() ** 5
    stars[y, x] = .25 + .9 * b; phase[y, x] = rng.random() * TAU; speed[y, x] = rng.integers(1, 5)
    if b > .55:
        for dy, dx in ((0, 1), (1, 0), (0, -1), (-1, 0)): stars[y + dy, x + dx] = .35 * b
        phase[y - 1:y + 2, x - 1:x + 2] = phase[y, x]; speed[y - 1:y + 2, x - 1:x + 2] = speed[y, x]

rays = noise(1, 2 * W, 1.5, 21, lo=8)[0]
glow = noise(1, 2 * W, 2.4, 22)[0]


def curtain(p, base, amp, k, seed, tall):
    x = X[0]
    r = np.random.default_rng(seed).random(6) * TAU
    yb = base + amp * (np.sin(x / 1920 * TAU * k + r[0] + .55 * np.sin(TAU * p + r[1])) + .5 * np.sin(x / 1920 * TAU * k * 2.3 + r[2] + .7 * np.sin(TAU * p + r[3])))
    a = drift(rays[None], p, 0, 170)[0][:W]; b = drift(rays[None, ::-1], p, 0, 120)[0][:W]
    env = smooth(.22, .8, drift(glow[None], p, 0, 260)[0][:W])
    ray = (.35 + .65 * a * b * 1.8) * env
    d = (yb - Y) / tall                      # 0 at the lower edge, 1 at the top
    body = smooth(-.05, .03, d) * np.exp(-np.clip(d, 0, None) * (2.1 + 1.4 * (1 - a))) * ray
    t = np.clip(d * 1.25, 0, 1)[..., None]
    return body[..., None] * mix(mix(rgb('3dffa2'), rgb('35d6c8'), smooth(0, .45, t)), rgb('8a5cf0'), smooth(.4, 1, t))


R = [ndimage.gaussian_filter1d(ridge(*a), 1.2) for a in ((31, 640, 250, 2.7), (35, 672, 190, 2.6), (44, 700, 110, 2.5))]
crag = noise(H, W, 2.6, 55)


def mountains(img, light):
    """Layers of clean silhouettes: moonlit along the top, sinking into the mist over the water."""
    tones = [('2c5870', '86b4c4'), ('17394c', '4c8196'), ('0b2230', '1f4a5a')]
    for i, (r, (body, top)) in enumerate(zip(R, tones)):
        m = np.clip(Y - r[None], 0, 1)[..., None]
        depth = Y - r[None]
        facing = smooth(-1.1, 1.1, np.gradient(ndimage.gaussian_filter1d(r, 14))[None] * 1.6 + (crag - .5) * 1.5)
        rim = np.exp(-np.clip(depth, 0, None) / (95, 60, 30)[i]) * (.25 + .75 * facing)
        c = mix(rgb(body), rgb(top), rim[..., None]) * (1 + light * (.8, .6, .4)[i])
        c = mix(c, rgb('2a6272'), (smooth(170, 0, HORIZON - Y) * (.75, .55, .25)[i])[..., None])
        img = img * (1 - m) + c * m
    return img


def trees():
    from PIL import Image, ImageDraw
    im = Image.new('L', (W * 2, H * 2), 0); d = ImageDraw.Draw(im)
    t = np.random.default_rng(8)
    x = -20
    while x < W + 20:
        edge = abs(x / W - .5) * 2
        h = (26 + 95 * edge ** 2.6) * (.65 + .7 * t.random())
        yb = HORIZON + 6
        for j in range(9):
            f = j / 9; hw = h * .19 * (f + .1) * (.8 + .4 * t.random()); y0 = yb - h * (1 - f)
            d.polygon([(2 * x, 2 * (y0 - h * .1)), (2 * (x - hw), 2 * (y0 + h * .13)), (2 * (x + hw), 2 * (y0 + h * .13))], fill=255)
        x += 5 + 15 * t.random() * (1.25 - edge * .7)
    d.rectangle([0, 2 * (HORIZON - 3), 2 * W, 2 * (HORIZON + 6)], fill=255)
    return np.asarray(im.resize((W, H), Image.LANCZOS), np.float32) / 255


TREES = trees()[..., None]
ripA = noise(540, W, 1.5, 61, lo=4); ripB = noise(540, W, 1.2, 62, lo=10)


def scene(p):
    a = curtain(p, 455, 58, .8, 1, 420) * 1.05 + curtain((p + .4) % 1, 335, 46, 1.15, 2, 330) * .62 + curtain((p + .7) % 1, 540, 32, .6, 3, 250) * .4
    img = sky + (stars * (.72 + .28 * np.sin(TAU * speed * p + phase)))[..., None] * rgb('dfeaff') * (1 - np.clip(a.sum(-1, keepdims=True), 0, .7))
    img = img + a * .92 + blur(a[::4, ::4], 14).repeat(4, 0).repeat(4, 1)[:H, :W] * .4
    light = a[380:560].mean((0,), keepdims=True)
    light = ndimage.gaussian_filter1d(light, 220, axis=1) * 2.2
    img = mountains(img, light)
    img = img * (1 - TREES) + rgb('02070b') * TREES
    # The lake: the scene upside down, stirred, darker towards the shore at our feet.
    n = H - HORIZON
    d = np.arange(n, dtype=np.float32)[:, None]
    near = d / n
    r1 = drift(ripA, p, 60, 25)[:n]; r2 = drift(ripB, p, -45, 50)[:n]
    sy = HORIZON - 1 - d * 1.55 + (r1 - .5) * (6 + 60 * near) + (r2 - .5) * (3 + 22 * near)
    sx = X[:n] + (r2 - .5) * (2 + 16 * near)
    sy = np.clip(sy, 0, HORIZON - 1); sx = np.clip(sx, 0, W - 1)
    soft = ndimage.gaussian_filter(img[:HORIZON], (5, 1, 0))
    refl = np.stack([ndimage.map_coordinates(soft[..., c], [sy, sx], order=1) for c in range(3)], -1)
    refl = refl * (.78 - .42 * near[..., None]) + rgb('06202e') * .35 + (smooth(.72, 1, r2 * .6 + r1 * .45) * (.05 + .05 * near))[..., None] * rgb('9fe8dc')
    img[HORIZON:] = refl
    mist = np.exp(-((Y - HORIZON - 2) / 13) ** 2)[..., None] * (.45 + .3 * drift(ripA, p, 0, 90)[0][None, :, None])
    img = mix(img, rgb('4c8c93'), mist * .38)
    vig = 1 - .28 * (((X - W / 2) / W * 2) ** 2 * .6 + ((Y - H * .45) / H * 2) ** 2 * .4)
    return pack(np.clip(img * vig[..., None], 0, None) ** .94)


if __name__ == '__main__':
    film(scene, 12, sys.argv[1])
