"""Shared by MOMOTV's own rendered wallpapers: seamless noise, and frames piped into ffmpeg.

Every scene is a function of a phase p in [0, 1) that comes out the same at 0 and 1, so the film loops
with no visible join.
"""
import subprocess
import sys
from multiprocessing import Pool

import numpy as np
from scipy import ndimage

W, H, FPS = 1920, 1080, 30


def noise(h, w, beta, seed, lo=0):
    """A tileable field in [0, 1]: random phases under a 1/f^beta spectrum, without scales larger than 1/lo."""
    rng = np.random.default_rng(seed)
    f = np.hypot(np.fft.fftfreq(h)[:, None] * h, np.fft.rfftfreq(w)[None] * w)
    f[0, 0] = 1
    amp = f ** (-beta / 2) * (f >= lo)
    field = np.fft.irfft2(amp * np.exp(2j * np.pi * rng.random(f.shape)), s=(h, w))
    lo_, hi = np.percentile(field, [1, 99])
    return np.clip((field - lo_) / (hi - lo_), 0, 1).astype(np.float32)


def shifted(field, dy, dx):
    """The tileable field moved by a fraction of a pixel."""
    iy, ix = int(np.floor(dy)), int(np.floor(dx))
    fy, fx = dy - iy, dx - ix
    a = np.roll(field, (iy, ix), (0, 1))
    if fx: a = a * (1 - fx) + np.roll(a, 1, 1) * fx
    if fy: a = a * (1 - fy) + np.roll(a, 1, 0) * fy
    return a


def drift(field, p, dy, dx):
    """The field drifting by (dy, dx) over the loop at any speed: two copies half a loop apart, faded into each other."""
    q = (p + 0.5) % 1
    w = 1 - abs(2 * p - 1)
    a = shifted(field, dy * (p - .5), dx * (p - .5))
    b = np.roll(shifted(field, dy * (q - .5), dx * (q - .5)), (field.shape[0] // 3, field.shape[1] // 3), (0, 1))
    # Blending two fields flattens them; put the contrast back.
    return np.clip(.5 + (a * w + b * (1 - w) - .5) / np.sqrt(w * w + (1 - w) ** 2), 0, 1)


def ridge(seed, base, height, beta=2.2, w=W):
    n = noise(1, w * 2, beta, seed)[0]
    return base - height * n[:w]


def mix(a, b, t):
    return a + (b - a) * t


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def rgb(hexa):
    return np.array([int(hexa[i:i + 2], 16) / 255 for i in (0, 2, 4)], np.float32)


def blur(img, s):
    return ndimage.gaussian_filter(img, (s, s, 0) if img.ndim == 3 else s)


_DITHER = np.random.default_rng(9).random((H, W, 1)).astype(np.float32) - .5


def pack(img):
    """To 8 bits with a still dither: dark skies band without it, and moving noise costs bitrate."""
    return (np.clip(img + _DITHER / 170, 0, 1) * 255 + .5).astype(np.uint8).tobytes()


def film(scene, seconds, out, crf=19):
    n = int(seconds * FPS)
    if len(sys.argv) > 2:
        from PIL import Image
        for k in sys.argv[2:]:
            Image.frombytes('RGB', (W, H), scene(float(k))).save(f'{out}-{k}.png')
        return
    ff = subprocess.Popen(
        ['ffmpeg', '-y', '-loglevel', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', f'{W}x{H}', '-r', str(FPS), '-i', '-',
         '-c:v', 'libx264', '-preset', 'slow', '-crf', str(crf), '-pix_fmt', 'yuv420p', out], stdin=subprocess.PIPE)
    with Pool(2) as pool:
        for frame in pool.imap(scene, [i / n for i in range(n)], chunksize=2):
            ff.stdin.write(frame)
    ff.stdin.close()
    sys.exit(ff.wait())
