"""Draws textures/misc/gray_fog.png: a soft, seamlessly tiling bank of fog (white; alpha holds the shape).
Run from the project folder: python tools/make_gray_fog.py"""
import numpy as np
from PIL import Image

N = 256
rng = np.random.default_rng(1349)
# noise shaped in frequency space tiles by itself
fx, fy = np.meshgrid(np.fft.fftfreq(N) * N, np.fft.fftfreq(N) * N)
f = np.sqrt(fx ** 2 + fy ** 2)


def layer(power, low, high):
    spectrum = np.where((f >= low) & (f <= high), np.maximum(f, 1) ** -power, 0) * np.exp(2j * np.pi * rng.random((N, N)))
    v = np.fft.ifft2(spectrum).real
    return (v - v.mean()) / v.std()


v = layer(2.0, 1, 28)
a = np.clip(0.42 + 0.27 * v, 0, 1)
a = a * a * (3 - 2 * a)
shade = np.clip(225 + 11 * layer(1.8, 1, 16), 190, 255)
Image.fromarray(np.dstack([shade, shade, np.minimum(255, shade + 4), a * 255]).astype("uint8"), "RGBA").save(
    "src/main/resources/assets/tensuralotm/textures/misc/gray_fog.png")
