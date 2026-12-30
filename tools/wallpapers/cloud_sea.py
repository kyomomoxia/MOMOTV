"""日出云海 / Sea of Clouds"""
import sys
from common import *

Y, X = np.mgrid[0:H, 0:W].astype(np.float32)
SUN = (1320, 330)
R2 = np.hypot(X - SUN[0], (Y - SUN[1]) * 1.05)
t = smooth(0, 620, Y)[..., None]
sky = mix(mix(rgb('3d5a98'), rgb('e9a08a'), smooth(.1, .72, t)), rgb('ffd9a0'), smooth(.62, 1, t))
sky = sky + (np.exp(-R2 / 330) * .5)[..., None] * rgb('ffc27a') + (np.exp(-R2 / 90) * .55)[..., None] * rgb('fff0c8')
sky = np.maximum(np.clip(sky, 0, 1), smooth(50, 40, R2)[..., None])
cir = noise(H, W, 2.3, 5)
cirrus = ndimage.zoom(noise(270, W // 2, 2.1, 6), (1, 2), order=1)
cirrus = np.pad(cirrus, ((40, H - 310), (0, 0)))

# Clouds in perspective: one tileable field, stretched wide far away and opening out towards us.
F = noise(1024, 2048, 3.1, 71)
G = noise(1024, 2048, 2.6, 72, lo=5)
LAYERS = [  # ridge(base, height, seed, tone, lit), cloud top, scale, drift, thickness
    ((560, 190, 11), '9a90ba', 560, 1.0, 26), ((655, 240, 14), '666a9c', 650, 1.5, 44),
    ((800, 250, 19), '414b7c', 770, 2.3, 76), ((1010, 215, 27), '262f55', 960, 3.4, 120)]
RID = [ndimage.gaussian_filter1d(ridge(s, b, h, 2.75), 1.4) for (b, h, s), *_ in LAYERS]


def clouds(p, i, top, scale, speed):
    f = drift(F, p, 0, speed); g = drift(G, p, 14, speed * 1.6)
    yy = (Y - top) / scale * 1.9 + 160 * i
    xx = X / scale + 311 * i
    a = ndimage.map_coordinates(f, [yy % 1024, xx % 2048], order=1, mode='wrap')
    b = ndimage.map_coordinates(g, [(yy * 1.7) % 1024, (xx * 1.6) % 2048], order=1, mode='wrap')
    return a * .74 + b * .26


def scene(p):
    img = sky + (smooth(.5, .95, cirrus) * smooth(330, 60, Y) * .3)[..., None] * rgb('ffd6c0')
    for i, (_, tone, top, scale, thick) in enumerate(LAYERS):
        r = RID[i]
        depth = Y - r[None]
        m = np.clip(depth, 0, 1)[..., None]
        slope = np.gradient(ndimage.gaussian_filter1d(r, 55))[None]
        # Lit from the sun's side.
        lit = np.exp(-np.clip(depth, 0, None) / 46) * smooth(-.6, .5, slope * np.tanh((X - SUN[0]) / 300))
        c = rgb(tone) + (lit * (.38 - .06 * i) * np.exp(-abs(X - SUN[0]) / 1300))[..., None] * rgb('ffb48a')
        c = mix(c, rgb('e6b2a6'), (smooth(0, 260, depth) * (.62 - .12 * i))[..., None])
        img = img * (1 - m) + c * m
        n = clouds(p, i, top, scale, 95 + 45 * i)
        up = clouds(p, i, top + 7 * scale, scale, 95 + 45 * i)    # the same cloud a little higher: its shaded side
        edge = top + (n - .5) * -thick * 2.6
        cover = smooth(-thick * .8, thick * .75, Y - edge) * smooth(.12, .5, n + smooth(0, thick * 3.2, Y - top) * .55)
        shade = np.clip(.5 + (up - n) * 4.2 + (n - .45) * .5, 0, 1)
        warm = np.exp(-abs(X - SUN[0]) / 900)[..., None]
        light = mix(rgb('f6dcd6'), rgb('ffe6bf'), warm); dark = mix(rgb('8b8fbd'), rgb('c78f98'), warm * .75)
        col = mix(dark, light, shade[..., None]) * (1 - .045 * i)
        img = mix(img, col, (cover * (.88 + .03 * i))[..., None])
    img = img + (np.exp(-R2 / 520) * .1)[..., None] * rgb('ffb070')
    return pack(np.clip(img, 0, None) ** 1.06 * .97)


if __name__ == '__main__':
    film(scene, 14, sys.argv[1])
