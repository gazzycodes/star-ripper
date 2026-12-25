#!/usr/bin/env python3
"""Makes every sound in the game from scratch: four music layers that loop together, and the effects.
Usage: make_audio.py OUT_DIR [--wav DIR]   Needs numpy and scipy. The game reads 4-bit ADPCM (.sra)."""
import sys, os, struct, wave
import numpy as np
from multiprocessing import Pool
from scipy.signal import butter, sosfilt, fftconvolve

SR = 32000
BPM = 104.0
BEAT = 60 / BPM
BARS = 16
LOOP = int(round(BARS * 4 * BEAT * SR))
rng = np.random.default_rng(7)

def hz(m): return 440.0 * 2 ** ((m - 69) / 12)
def lp(x, f, o=2): return sosfilt(butter(o, min(f, SR * .49), 'low', fs=SR, output='sos'), x, axis=0)
def hp(x, f, o=2): return sosfilt(butter(o, f, 'high', fs=SR, output='sos'), x, axis=0)
def bp(x, a, b, o=2): return sosfilt(butter(o, [a, b], 'band', fs=SR, output='sos'), x, axis=0)

def sweep_lp(x, cut, q=0.9):
    """Low-pass whose cutoff moves (state-variable filter)."""
    lo = bd = 0.0; out = np.empty_like(x); f = 2 * np.sin(np.pi * np.minimum(cut, SR * .22) / SR); d = 1 / q
    for i in range(len(x)):
        lo += f[i] * bd; h = x[i] - lo - d * bd; bd += f[i] * h; out[i] = lo
    return out

def saw(f, n, ph=0.0):
    """Band-limited enough: polyBLEP saw."""
    dt = np.full(n, f / SR) if np.isscalar(f) else f / SR
    p = (np.cumsum(dt) + ph) % 1.0
    y = 2 * p - 1
    a = p < dt; t = p[a] / dt[a]; y[a] -= t + t - t * t - 1
    b = p > 1 - dt; t = (p[b] - 1) / dt[b]; y[b] -= t * t + t + t + 1
    return y

def env(n, a, d, s=0.0, r=0.0, hold=None):
    t = np.arange(n) / SR; hold = n / SR - r if hold is None else hold
    e = np.where(t < a, t / max(a, 1e-5), s + (1 - s) * np.exp(-(t - a) / max(d, 1e-5)))
    if r > 0: e = e * np.clip(1 - (t - hold) / r, 0, 1)
    return e

_ir = {}
def reverb(x, secs, wet, bright=6000, pre=0.012):
    k = (secs, bright)
    if k not in _ir:
        n = int(secs * SR); g = np.random.default_rng(3)
        ir = g.standard_normal((n, 2)) * np.exp(-6.2 * np.arange(n) / n)[:, None]
        ir = lp(hp(ir, 180), bright, 1); ir[:int(.004 * SR)] *= np.linspace(0, 1, int(.004 * SR))[:, None]
        _ir[k] = ir / np.sqrt((ir ** 2).sum(0)) * .9
    ir = _ir[k]; x2 = x if x.ndim == 2 else np.stack([x, x], 1)
    y = np.stack([fftconvolve(x2[:, c], ir[:, c]) for c in (0, 1)], 1)
    p = int(pre * SR); out = np.zeros((len(y) + p, 2)); out[p:] += y * wet; out[:len(x2)] += x2
    return out

class Track:
    """Two loops long; the second one is kept, so every tail wraps around the seam."""
    def __init__(s): s.b = np.zeros((LOOP * 3, 2))
    def add(s, x, beat, g=1.0, pan=0.0):
        if x.ndim == 1: x = np.stack([x * np.cos((pan + 1) * np.pi / 4), x * np.sin((pan + 1) * np.pi / 4)], 1) * 1.2
        for k in (0, 1):
            i = int(round(beat * BEAT * SR)) + k * LOOP
            e = min(len(s.b), i + len(x)); s.b[i:e] += x[:e - i] * g
    def loop(s, fx=None):
        b = fx(s.b) if fx else s.b
        return b[LOOP:2 * LOOP]

# A minor, slow turn: Am9, Fmaj9, Cadd9, Em11. All bells use A minor pentatonic, so anything you rip is in tune.
CH = [[57, 60, 64, 67, 71], [53, 57, 60, 64, 67], [48, 55, 60, 62, 64], [52, 55, 59, 62, 69]]
ROOT = [33, 29, 36, 28]

def duck(x, depth=.6):
    n = len(x); t = np.arange(n) / SR / BEAT
    return x * (1 - depth * np.exp(-((t % 1.0) * BEAT) / .11))[:, None]

def layer_pad():
    t = Track()
    for bar in range(0, BARS, 2):
        c = CH[(bar // 2) % 4]; n = int((8 * BEAT + 1.6) * SR); mix = np.zeros((n, 2))
        for m in c:
            for det, pan in ((-.09, -.8), (-.03, .5), (.04, -.4), (.10, .8)):
                s = saw(hz(m + det), n, rng.random()) * .055
                mix[:, 0] += s * np.cos((pan + 1) * np.pi / 4); mix[:, 1] += s * np.sin((pan + 1) * np.pi / 4)
        cut = 520 + 520 * np.sin(np.pi * np.arange(n) / n) ** 2 + 260 * (bar >= 8)
        mix = np.stack([sweep_lp(mix[:, k], cut) for k in (0, 1)], 1)
        e = env(n, 1.1, 9, .9, 1.6, 8 * BEAT); mix *= e[:, None]
        t.add(mix, bar * 4, 1.0)
        r = ROOT[(bar // 2) % 4]; tt = np.arange(n) / SR
        sub = (np.sin(2 * np.pi * hz(r) * tt) + .35 * np.sin(4 * np.pi * hz(r) * tt)) * env(n, .5, 9, .9, 1.2, 8 * BEAT) * .17
        t.add(sub, bar * 4, 1.0)
    return t.loop(lambda b: reverb(b, 3.4, .55, 4200))

def layer_pulse():
    t = Track(); pat = [0, 0, 12, 0, 0, 7, 12, 0]
    for bar in range(BARS):
        r = ROOT[(bar // 2) % 4] + 12
        if r > 45: r -= 12
        for i, o in enumerate(pat):
            n = int(.30 * SR); f = hz(r + o)
            x = saw(f, n, .1) * .5 + saw(f * 1.006, n, .6) * .5 + np.sin(2 * np.pi * f / 2 * np.arange(n) / SR) * .7
            cut = 160 + (900 + 700 * (i % 2 == 0)) * np.exp(-np.arange(n) / SR / .075)
            t.add(sweep_lp(x, cut, 1.6) * env(n, .003, .16, 0, .03), bar * 4 + i * .5, .34)
        a = CH[(bar // 2) % 4]
        for i in range(16):
            m = a[[0, 2, 4, 3, 1, 3, 4, 2][i % 8]] + 12
            n = int(.34 * SR); f = hz(m); tt = np.arange(n) / SR
            x = (saw(f, n, .3) * .35 + np.sin(2 * np.pi * f * tt + 1.6 * np.sin(4 * np.pi * f * tt) * np.exp(-tt / .06)) * .6) * env(n, .002, .10, 0, .03)
            t.add(lp(x, 3600), bar * 4 + i * .25, .13 * (1 if i % 4 else 1.35), pan=.55 * np.sin(i * 1.7))
    def fx(b):
        d = b.copy(); s = int(.75 * BEAT * SR)
        for k in range(1, 4): d[s * k:] += b[:-s * k][:, ::-1 if k % 2 else 1] * .34 ** k
        return duck(reverb(d, 1.6, .16), .55)
    return t.loop(fx)

def kick():
    n = int(.42 * SR); t = np.arange(n) / SR
    x = np.sin(2 * np.pi * (46 * t + 9.5 * (1 - np.exp(-t / .028)))) * np.exp(-t / .15)
    return np.tanh(x * 2.2) * .8 + hp(rng.standard_normal(n), 3000) * np.exp(-t / .004) * .25

def layer_drums():
    t = Track(); k = kick()
    n = int(.5 * SR); tt = np.arange(n) / SR
    sn = bp(rng.standard_normal(n), 900, 7500) * np.exp(-tt / .09) * .9 + np.sin(2 * np.pi * 190 * tt) * np.exp(-tt / .05) * .5
    sn = reverb(sn, .9, .35, 7000)
    for bar in range(BARS):
        for b in range(4): t.add(k, bar * 4 + b, .62)
        if bar % 4 == 3: t.add(k, bar * 4 + 3.75, .4)
        t.add(sn, bar * 4 + 1, .36); t.add(sn, bar * 4 + 3, .36)
        for i in range(16):
            m = int((.16 if i % 4 == 2 else .055) * SR)
            h = hp(rng.standard_normal(m), 7000) * np.exp(-np.arange(m) / SR / (.05 if i % 4 == 2 else .016))
            t.add(h, bar * 4 + i * .25 + (.012 if i % 2 else 0), .16 if i % 4 == 2 else .085, pan=.3 * (-1) ** i)
        if bar % 8 == 7:
            for i in range(6): t.add(sn, bar * 4 + 2.5 + i * .25, .10 + .045 * i)
    return t.loop()

def layer_sky():
    """High and wide: only when you are flying."""
    t = Track(); mel = [(0, 76), (1.5, 79), (3, 81), (4.5, 84), (6, 83), (7, 79)], [(0, 81), (1.5, 79), (3, 76), (5, 72), (6.5, 74)], [(0, 79), (1.5, 84), (3, 86), (4.5, 88), (6, 86), (7, 84)], [(0, 83), (2, 79), (3.5, 76), (5, 74), (6, 71)]
    for bar in range(0, BARS, 2):
        for b, m in mel[(bar // 2) % 4]:
            n = int(1.5 * SR); f = hz(m); tt = np.arange(n) / SR; vib = 1 + .0035 * np.sin(2 * np.pi * 5.2 * tt) * np.clip(tt / .4, 0, 1)
            x = sum(saw(f * d * vib, n, rng.random()) for d in (.994, 1, 1.006)) * .16 + np.sin(2 * np.pi * np.cumsum(f * vib) / SR) * .3
            t.add(lp(x, 2600) * env(n, .03, .55, .25, .4), bar * 4 + b, .22, pan=.2 * np.sin(b))
        c = CH[(bar // 2) % 4]
        for i in range(32):
            m = c[(i * 3) % 5] + 24; n = int(.2 * SR); tt = np.arange(n) / SR
            t.add(np.sin(2 * np.pi * hz(m) * tt) * np.exp(-tt / .05), bar * 4 + i * .25, .045, pan=np.sin(i * 2.4) * .9)
    def fx(b):
        d = b.copy(); s = int(.75 * BEAT * SR)
        for k in range(1, 5): d[s * k:] += b[:-s * k][:, ::-1 if k % 2 else 1] * .42 ** k
        return duck(reverb(d, 2.6, .45), .4)
    return t.loop(fx)

# ---------------------------------------------------------------- effects (mono)
def T(s): return np.arange(int(s * SR)) / SR
def noise(n): return rng.standard_normal(n)
def mono(x): return x.mean(1) if x.ndim == 2 else x

def fx_bell():      # A4; the game shifts it through the scale as your chain grows
    t = T(1.5); f = 440.0; y = 0
    for r, a, d in ((1, 1, .55), (2.0, .55, .35), (3.01, .35, .20), (4.2, .22, .12), (5.4, .15, .08), (8.9, .06, .03)): y = y + a * np.sin(2 * np.pi * f * r * t) * np.exp(-t / d)
    y = y * np.clip(t / .002, 0, 1) + hp(noise(len(t)), 5000) * np.exp(-t / .006) * .3
    return mono(reverb(y, 1.4, .30))
def fx_boom():
    t = T(1.5); y = np.sin(2 * np.pi * (34 * t + 7 * (1 - np.exp(-t / .07)))) * np.exp(-t / .38) * 1.2
    y += lp(noise(len(t)), 900) * np.exp(-t / .22) * 1.1 + bp(noise(len(t)), 1500, 6000) * np.exp(-t / .07) * .55
    return np.tanh(y * 1.5)
def fx_giant():
    t = T(4.0); y = np.sin(2 * np.pi * (24 * t + 16 * (1 - np.exp(-t / .22)))) * np.exp(-t / 1.4) * 1.5
    y += sweep_lp(noise(len(t)), 200 + 5200 * np.exp(-t / .5)) * np.exp(-t / .95) * 1.3
    return np.tanh(mono(reverb(np.tanh(y * 1.4), 3, .4))[:len(t)] * 1.2)
def fx_latch():
    t = T(.22); f = 320 + 900 * (1 - np.exp(-t / .03)); return (np.sin(2 * np.pi * np.cumsum(f) / SR) * .6 + saw(f, len(t)) * .15) * np.exp(-t / .055) * np.clip(t / .002, 0, 1)
def fx_fling():
    t = T(.55); y = noise(len(t)); return sweep_lp(y, 500 + 4200 * np.exp(-((t - .08) / .11) ** 2), 1.6) * np.exp(-((t - .10) / .15) ** 2) * .9
def fx_hit():
    t = T(1.1); y = np.sin(2 * np.pi * (40 * t + 14 * (1 - np.exp(-t / .04)))) * np.exp(-t / .22) * 1.4 + bp(noise(len(t)), 300, 3500) * np.exp(-t / .10) * 1.6
    y += np.sign(np.sin(2 * np.pi * 97 * t)) * np.exp(-t / .12) * .4; return np.tanh(y * 1.8)
def fx_death():
    t = T(2.6); f = 300 * np.exp(-t / .7) + 28; y = saw(f, len(t)) * .6 + np.sin(2 * np.pi * np.cumsum(f) / SR)
    y = sweep_lp(y, 180 + 3000 * np.exp(-t / .45)) * np.exp(-t / .8) + lp(noise(len(t)), 1400) * np.exp(-t / .35) * 1.1
    return np.tanh(mono(reverb(y, 2.2, .4))[:len(t)] * 1.4)
def fx_skim():
    t = T(.7); f = 1500 + 2400 * t / .7; y = np.sin(2 * np.pi * np.cumsum(f) / SR + 2 * np.sin(2 * np.pi * 31 * t)) * np.exp(-t / .14) * .5
    y += hp(noise(len(t)), 4500) * np.exp(-((t - .03) / .07) ** 2) * .7; return mono(reverb(y, 1.0, .4))
def fx_evolve():
    a = 1.0; t = T(3.6); rise = np.clip(t / a, 0, 1); f = 60 * 2 ** (rise * 3.2)
    y = sweep_lp(noise(len(t)), 200 + 6000 * rise ** 3) * rise ** 2 * (t < a) * .8 + saw(f, len(t)) * rise ** 2 * (t < a) * .3
    u = np.clip(t - a, 0, 9); y += (np.sin(2 * np.pi * (27 * u + 12 * (1 - np.exp(-u / .1)))) * 1.6 + lp(noise(len(t)), 700) * .7) * np.exp(-u / .8) * (t >= a)
    y += sum(np.sin(2 * np.pi * hz(m) * u) for m in (45, 52, 57, 64, 71)) * np.exp(-u / 1.1) * (t >= a) * .16
    return np.tanh(mono(reverb(y, 2.6, .4))[:len(t)] * 1.3)
def fx_wake():
    t = T(3.0); y = sum(saw(hz(m) * (1 + .002 * k), len(t), k * .3) for k, m in enumerate((29, 29, 36, 41, 48))) * .3
    y = sweep_lp(y, 120 + 1600 * np.exp(-((t - .5) / .55) ** 2), 1.3) * np.clip(t / .35, 0, 1) * np.exp(-np.clip(t - .8, 0, 9) / .7)
    return np.tanh(mono(reverb(y, 2.4, .5))[:len(t)] * 1.5)
def fx_warp():
    t = T(3.8); r = t / 3.8; y = sweep_lp(noise(len(t)), 300 + 5000 * np.sin(np.pi * r) ** 2, 2.0) * np.sin(np.pi * r) ** 1.5 * .7
    y += sum(np.sin(2 * np.pi * np.cumsum(hz(m) * (1 + .5 * r)) / SR) for m in (57, 64, 69, 76)) * np.sin(np.pi * r) ** 2 * .14; return mono(reverb(y, 2, .4))[:len(t)]
def fx_crumble():
    t = T(.9); y = bp(noise(len(t)), 250, 2200) * np.exp(-t / .16); g = (rng.random(len(t)) > .9965) * rng.random(len(t)); y += lp(fftconvolve(g, np.exp(-T(.03) / .006) * noise(len(T(.03))))[:len(t)], 5000) * np.exp(-t / .35) * 1.6; return np.tanh(y * 1.2)
def fx_tick():      # the ring is closing: a soft wooden knock, pitched up by the game as it gets later
    t = T(.10); return np.sin(2 * np.pi * 620 * t + 1.2 * np.sin(2 * np.pi * 1240 * t)) * np.exp(-t / .020) * .8 + bp(noise(len(t)), 900, 4000) * np.exp(-t / .006) * .35
def fx_now():       # LET GO: two hard, bright notes, nothing else in the game sounds like it
    t = T(.34); y = 0
    for at, m in ((0, 81), (.065, 88)):
        u = np.clip(t - at, 0, 9); y = y + (np.sign(np.sin(2 * np.pi * hz(m) * u)) * .35 + np.sin(2 * np.pi * hz(m) * u) * .6) * np.exp(-u / .075) * (t >= at) * np.clip(u / .002, 0, 1)
    return lp(y, 7000)
def fx_perfect():   # a glass chord that opens upward
    t = T(1.8); y = 0
    for k, m in enumerate((69, 76, 81, 84, 88, 93)):
        u = np.clip(t - k * .022, 0, 9); y = y + np.sin(2 * np.pi * hz(m) * u + .6 * np.sin(2 * np.pi * hz(m) * 3 * u) * np.exp(-u / .05)) * np.exp(-u / (.50 - .04 * k)) * (u > 0) * (.9 - .08 * k)
    y += hp(noise(len(t)), 5200) * np.exp(-((t - .04) / .06) ** 2) * .5
    return mono(reverb(y, 1.8, .42))[:len(t)]
def fx_layer():     # a giant's shell breaking: crack, drop, falling shards
    t = T(2.4); y = np.sin(2 * np.pi * (30 * t + 15 * (1 - np.exp(-t / .10)))) * np.exp(-t / .55) * 1.5
    y += bp(noise(len(t)), 700, 6500) * np.exp(-t / .055) * 1.5 + lp(noise(len(t)), 1100) * np.exp(-t / .30) * .9
    for k in range(26):
        at = .05 + .9 * rng.random() ** 1.6; u = np.clip(t - at, 0, 9); y += np.sin(2 * np.pi * hz([81, 84, 86, 88, 91, 93, 96][k % 7]) * u) * np.exp(-u / .05) * (t >= at) * .14
    return np.tanh(mono(reverb(y, 1.9, .30))[:len(t)] * 1.4)
def fx_zap():       # a beam across you
    t = T(.7); f = 1700 * np.exp(-t / .10) + 90; y = saw(f, len(t)) * .8 + noise(len(t)) * np.exp(-t / .09) * .7
    return np.tanh(sweep_lp(y * np.exp(-t / .16), 400 + 7000 * np.exp(-t / .12)) * 1.8)
def fx_power():     # a gift: rising fifths and a warm bottom
    t = T(2.4); y = 0
    for k, m in enumerate((45, 57, 64, 69, 76, 81)):
        u = np.clip(t - k * .07, 0, 9); y = y + (np.sin(2 * np.pi * hz(m) * u) + .25 * saw(hz(m) * 1.003, len(t))) * np.clip(u / .02, 0, 1) * np.exp(-u / .8) * .5
    return np.tanh(mono(reverb(lp(y, 5200), 2.2, .45))[:len(t)] * .8)
def fx_howl():      # the hunter has found you: a throat, far away, coming closer
    t = T(1.7); f = 92 + 70 * np.sin(np.pi * np.clip(t / 1.2, 0, 1)) ** 2 - 26 * np.clip((t - .9) / .8, 0, 1); f = f * (1 + .02 * np.sin(2 * np.pi * 27 * t))
    y = saw(f, len(t)) * .6 + saw(f * 1.507, len(t), .4) * .35 + saw(f * .5, len(t), .2) * .5
    v = bp(y, 260, 700) * 1.6 + bp(y, 900, 1500) * .9 + lp(y, 200) * .8 + bp(noise(len(t)), 500, 2200) * .10
    return np.tanh(mono(reverb(v * env(len(t), .22, 1.2, .3, .5), 2.0, .5, 3800))[:int(2.4 * SR)] * 2.0)
def fx_aim():       # it holds its breath: a rising, tightening rattle
    t = T(.8); r = 14 + 46 * (t / .8) ** 2; g = .5 + .5 * np.sign(np.sin(2 * np.pi * np.cumsum(r) / SR)); f = 150 + 190 * (t / .8) ** 2
    y = saw(f, len(t)) * .5 + saw(f * 1.414, len(t), .3) * .5
    return bp(y * lp(g, 400), 180, 2600) * np.clip(t / .06, 0, 1) * (.35 + .65 * t / .8)
def fx_snap():      # the lunge: air torn open and two jaws
    t = T(.55); y = bp(noise(len(t)), 300, 5000) * np.exp(-((t - .10) / .09) ** 2) * 1.3 + saw(260 * np.exp(-t / .16) + 60, len(t)) * np.exp(-t / .14) * .8
    k = np.clip(t - .20, 0, None); y += (t > .20) * (hp(noise(len(t)), 1800) * np.exp(-k / .012) * 1.5 + np.sin(2 * np.pi * 170 * k) * np.exp(-k / .03) * 1.4)
    return np.tanh(y * 1.5)
def fx_rise():      # the danger level climbs: two dark horns and a drum
    t = T(2.0); y = 0
    for m, s in ((45, 0), (51, .16)):
        k = np.clip(t - s, 0, None); f = hz(m); h = (t > s) * (1 - np.exp(-k / .03)) * np.exp(-k / .55)
        y = y + (saw(f, len(t)) + saw(f * 1.004, len(t), .5) + .7 * saw(f / 2, len(t), .3)) * h * .5
    y = sweep_lp(y, 250 + 1900 * np.exp(-t / .35)) + np.sin(2 * np.pi * (38 * t + 6 * (1 - np.exp(-t / .05)))) * np.exp(-t / .3) * 1.3
    return np.tanh(mono(reverb(y, 1.8, .35, 4500))[:len(t)] * 1.4)
def fx_wonder():    # something rare: a slow shimmer that opens
    t = T(2.6); y = 0
    for i, m in enumerate((69, 76, 81, 86, 88, 93)):
        s = i * .07; k = np.clip(t - s, 0, None); y = y + (t > s) * np.sin(2 * np.pi * hz(m) * t + 1.2 * np.sin(2 * np.pi * hz(m) * 2.003 * t) * np.exp(-k / .3)) * np.exp(-k / (.9 - .06 * i)) * (.8 - .08 * i)
    y += hp(noise(len(t)), 6000) * np.exp(-((t - .5) / .35) ** 2) * .10
    return mono(reverb(y, 2.6, .6, 9000))[:int(3.0 * SR)]
def fx_clang():     # you flew into something that didn't care: a dull bell and grit, no music in it
    t = T(.55); y = 0
    for f, a, d in ((311, 1, .16), (523, .7, .12), (874, .6, .08), (1390, .5, .05), (2270, .35, .03)): y = y + a * np.sin(2 * np.pi * f * t + .8 * np.sin(2 * np.pi * f * 1.41 * t)) * np.exp(-t / d)
    y += bp(noise(len(t)), 1200, 6500) * np.exp(-t / .012) * .9
    return np.tanh(mono(reverb(y, .7, .18))[:len(t)] * 1.3)
def fx_smack():     # you got it: a heavy thump, a crack, and something wet
    t = T(.8); y = np.sin(2 * np.pi * (46 * t + 9 * (1 - np.exp(-t / .035)))) * np.exp(-t / .16) * 1.6
    y += bp(noise(len(t)), 900, 7000) * np.exp(-t / .018) * 1.5 + bp(noise(len(t)), 200, 900) * np.exp(-((t - .05) / .05) ** 2) * .9
    y += saw(190 * np.exp(-t / .22) + 60, len(t)) * np.exp(-t / .14) * .35
    return np.tanh(mono(reverb(y, 1.0, .22))[:len(t)] * 1.7)
def fx_slither():   # the serpent has found your trail: scales over glass from far off, and a low breath under it
    t = T(2.1); r = np.clip(t / 1.5, 0, 1); g = .5 + .5 * np.sin(2 * np.pi * np.cumsum(19 + 15 * r) / SR); body = np.clip(t / .5, 0, 1) * np.exp(-np.clip(t - 1.35, 0, 9) / .22)
    y = sweep_lp(hp(noise(len(t)), 1700), 2300 + 3900 * r) * (.25 + .75 * g ** 3) * body * 1.1
    f = 62 + 34 * np.sin(np.pi * r); y += bp(saw(f, len(t)) + .6 * saw(f * 1.335, len(t), .3), 120, 620) * body * 1.0
    return np.tanh(mono(reverb(y, 1.9, .42, 6500))[:int(2.5 * SR)] * 1.7)
def fx_hiss():      # right behind you: two short tight hisses and dry clicks. Nothing else in the game breathes like it
    t = T(.62); y = 0
    for s in (0, .25):
        k = np.clip(t - s, 0, 9); y = y + (t >= s) * hp(noise(len(t)), 3400) * (1 - np.exp(-k / .015)) * np.exp(-k / .085) * 1.3 + (t >= s) * bp(noise(len(t)), 1500, 3200) * np.exp(-((k - .05) / .03) ** 2) * .8
    r = (np.sin(2 * np.pi * 52 * t) > .93) * np.exp(-t / .3); y += fftconvolve(r, np.exp(-T(.01) / .0016) * np.sin(2 * np.pi * 2100 * T(.01)))[:len(t)] * .25
    return np.tanh(y * 1.5)
def fx_slice():     # you cut it: a bright blade that rings on
    t = T(1.0); f = 2600 * np.exp(-t / .5) + 900; y = hp(noise(len(t)), 2800) * np.exp(-((t - .045) / .035) ** 2) * 1.5
    k = np.clip(t - .06, 0, 9); y += (t > .06) * (np.sin(2 * np.pi * 1760 * k + 1.8 * np.sin(2 * np.pi * 2637 * k)) * np.exp(-k / .16) * .55 + np.sin(2 * np.pi * 880 * k) * np.exp(-k / .30) * .45)
    y += (t > .05) * np.sin(2 * np.pi * (52 * t + 6 * (1 - np.exp(-t / .03)))) * np.exp(-k / .11) * 1.1
    return np.tanh(mono(reverb(y, 1.2, .26))[:len(t)] * 1.6)
def fx_tap():
    t = T(.09); return np.sin(2 * np.pi * 880 * t) * np.exp(-t / .016) * .7 + hp(noise(len(t)), 4000) * np.exp(-t / .004) * .3
def fx_count():     # score ticking up on the results
    t = T(.06); return np.sin(2 * np.pi * 1320 * t) * np.exp(-t / .012) * .5

LAYERS = dict(pad=layer_pad, pulse=layer_pulse, drums=layer_drums, sky=layer_sky)
FX = {k[3:]: v for k, v in list(globals().items()) if k.startswith('fx_')}
LEVEL = dict(pad=.50, pulse=.52, drums=.62, sky=.50)

STEP = [7,8,9,10,11,12,13,14,16,17,19,21,23,25,28,31,34,37,41,45,50,55,60,66,73,80,88,97,107,118,130,143,157,173,190,209,230,253,279,307,337,371,408,449,494,544,598,658,724,796,876,963,1060,1166,1282,1411,1552,1707,1878,2066,2272,2499,2749,3024,3327,3660,4026,4428,4871,5358,5894,6484,7132,7845,8630,9493,10442,11487,12635,13899,15289,16818,18500,20350,22385,24623,27086,29794,32767]
IDX = [-1, -1, -1, -1, 2, 4, 6, 8]

def adpcm(ch):
    p = 0; ix = 0; out = bytearray(len(ch))
    for i, s in enumerate(ch):
        st = STEP[ix]; d = s - p; c = 0
        if d < 0: c = 8; d = -d
        v = st >> 3
        if d >= st: c |= 4; d -= st; v += st
        if d >= st >> 1: c |= 2; d -= st >> 1; v += st >> 1
        if d >= st >> 2: c |= 1; v += st >> 2
        p = p - v if c & 8 else p + v
        p = 32767 if p > 32767 else -32768 if p < -32768 else p
        ix += IDX[c & 7]; ix = 0 if ix < 0 else 88 if ix > 88 else ix
        out[i] = c
    return out

def job(a):
    name, out, wav = a
    music = name in LAYERS
    x = (LAYERS if music else FX)[name]()
    if music: x = x / np.abs(x).max() * LEVEL[name]
    else:
        n = len(x); f = int(.02 * SR); x = x.copy(); x[-f:] *= np.linspace(1, 0, f); x = x / np.abs(x).max() * .9
    pcm = (np.clip(x, -1, 1) * 32000).astype(int)
    chans = [pcm[:, 0].tolist(), pcm[:, 1].tolist()] if music else [pcm.tolist()]
    if len(chans[0]) % 2: chans = [c + [0] for c in chans]
    with open(os.path.join(out, name + '.sra'), 'wb') as f:
        f.write(struct.pack('<4sIII', b'SRA1', len(chans), SR, len(chans[0])))
        for c in chans:
            n = np.frombuffer(bytes(adpcm(c)), np.uint8); f.write((n[0::2] | (n[1::2] << 4)).tobytes())
    if wav:
        with wave.open(os.path.join(wav, name + '.wav'), 'wb') as w:
            w.setnchannels(len(chans)); w.setsampwidth(2); w.setframerate(SR); w.writeframes(np.array(chans, np.int16).T.tobytes())
    return name, len(chans[0]) / SR, float(np.sqrt((x ** 2).mean()))

if __name__ == '__main__':
    out = sys.argv[1]; wav = sys.argv[3] if len(sys.argv) > 3 else None
    os.makedirs(out, exist_ok=True)
    if wav: os.makedirs(wav, exist_ok=True)
    only = os.environ.get('ONLY', '').split()
    with Pool(4) as p:
        for r in p.imap_unordered(job, [(n, out, wav) for n in list(LAYERS) + list(FX) if not only or n in only]): print('%-8s %.2fs rms %.3f' % r)
