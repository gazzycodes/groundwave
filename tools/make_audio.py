#!/usr/bin/env python3
"""Makes every sound in the game from scratch. There is no song: the game plays these one by one, on the beat of your slams.
Usage: make_audio.py OUT_DIR [--wav DIR]   Needs numpy and scipy. The game reads 4-bit ADPCM (.sra).
Notes are C5, basses C3, chords C4; the game shifts them."""
import sys, os, struct, wave
import numpy as np
from multiprocessing import Pool
from scipy.signal import butter, sosfilt, fftconvolve

SR = 32000
C3, C4, C5 = 130.813, 261.626, 523.251

def T(s): return np.arange(int(s * SR)) / SR
def noise(n, k=1): return np.random.default_rng(k).standard_normal(n)
def lp(x, f, o=2): return sosfilt(butter(o, min(f, SR * .49), 'low', fs=SR, output='sos'), x)
def hp(x, f, o=2): return sosfilt(butter(o, f, 'high', fs=SR, output='sos'), x)
def bp(x, a, b, o=2): return sosfilt(butter(o, [a, b], 'band', fs=SR, output='sos'), x)
def sweep(f): return np.sin(2 * np.pi * np.cumsum(f) / SR)
def att(t, a): return np.clip(t / a, 0, 1)
def room(x, secs, wet, bright=5000):
    n = int(secs * SR); ir = noise(n, 3) * np.exp(-6.2 * np.arange(n) / n); ir = lp(hp(ir, 200), bright, 1); ir /= np.sqrt((ir ** 2).sum())
    y = np.concatenate([x, np.zeros(n - 1)]); return y + fftconvolve(x, ir)[:len(y)] * wet
def drive(x, k): return np.tanh(x * k) / np.tanh(k)

# ------------------------------------------------------------------ toy city: wood, skin, a big happy drum
def toy_slam():
    t = T(1.0); f = 58 + 92 * np.exp(-t * 26); b = sweep(f) * np.exp(-t * 5.2); s = sweep(f * 1.59) * np.exp(-t * 11) * .45 + sweep(f * 2.14) * np.exp(-t * 16) * .3
    slap = bp(noise(len(t)), 500, 3800) * np.exp(-t * 70) * .8; return room(drive(b * 1.1 + s, 1.6) + slap, .5, .22, 3000)
def toy_low():
    t = T(.8); f = C3 / 2 * (1 + .03 * np.exp(-t * 40)); x = sum(np.sin(2 * np.pi * np.cumsum(f * k) / SR) * a * np.exp(-t * (3.2 + 2.2 * k)) for k, a in ((1, 1), (2, .75), (3, .4), (4, .18))); return drive(x, 1.3) * att(t, .004) + bp(noise(len(t), 2), 300, 900) * np.exp(-t * 90) * .2
def toy_note():       # a marimba bar with a music box inside
    t = T(1.3); x = np.sin(2 * np.pi * C5 * t) * np.exp(-t * 5.5) + .34 * np.sin(2 * np.pi * C5 * 3.93 * t) * np.exp(-t * 15) + .16 * np.sin(2 * np.pi * C5 * 2.0 * t) * np.exp(-t * 3.2) + .07 * np.sin(2 * np.pi * C5 * 6.3 * t) * np.exp(-t * 9)
    return room(x * att(t, .0015) + bp(noise(len(t), 4), 900, 3000) * np.exp(-t * 220) * .25, .5, .16)
def toy_pad():        # little pipes, like a street organ far away
    t = T(2.6); v = 1 + .004 * np.sin(2 * np.pi * 5.2 * t); p = 2 * np.pi * np.cumsum(C4 * v) / SR; x = np.sin(p) + .42 * np.sin(2 * p + .3) + .20 * np.sin(3 * p) + .10 * np.sin(5 * p); return lp(x, 2200) * att(t, .09) * np.clip((2.6 - t) / 1.3, 0, 1)
def toy_hat(): t = T(.09); return hp(noise(len(t), 5), 5500) * att(t, .012) * np.exp(-t * 52)
def toy_snap():
    t = T(.22); return np.sin(2 * np.pi * 1180 * t) * np.exp(-t * 60) * .8 + np.sin(2 * np.pi * 1730 * t) * np.exp(-t * 85) * .5 + bp(noise(len(t), 6), 1200, 5200) * np.exp(-t * 48) * .55
def toy_kick(): t = T(.30); return drive(sweep(52 + 110 * np.exp(-t * 42)) * np.exp(-t * 14), 1.4)
def toy_pop():        # out of the ground like a cork
    t = T(.30); f = 190 + 620 * np.clip(t / .055, 0, 1) ** 1.6; return sweep(f) * np.exp(-np.maximum(t - .045, 0) * 26) * att(t, .004) + bp(noise(len(t), 7), 700, 2600) * np.exp(-t * 60) * .35
def toy_land():
    t = T(.42); f = 150 * (1 + .55 * np.sin(2 * np.pi * 13 * t) * np.exp(-t * 9)); return sweep(f) * np.exp(-t * 10) + .4 * sweep(f * 2.1) * np.exp(-t * 16) + bp(noise(len(t), 8), 250, 1400) * np.exp(-t * 40) * .5

# ------------------------------------------------------------------ midnight reef: deep water, glass, whales
def reef_slam():
    t = T(1.5); f = 36 + 74 * np.exp(-t * 15); b = sweep(f) * np.exp(-t * 3.0); bub = np.zeros(len(t)); g = np.random.default_rng(9)
    for i in range(16):
        a = int((.04 + .75 * g.random()) * SR); q = T(.07); w = sweep(420 + 700 * g.random() + 5200 * q) * np.exp(-q * 55) * (.22 * (1 - a / SR)); bub[a:a + len(q)] += w
    return room(drive(b, 1.5) + lp(noise(len(t), 10), 900) * np.exp(-t * 12) * .9 + bub, .9, .35, 1800)
def reef_low(): t = T(1.2); p = 2 * np.pi * np.cumsum(C3 / 2 * (1 - .05 * np.exp(-t * 18))) / SR; return drive(np.sin(p) + .22 * np.sin(2 * p), 1.2) * att(t, .012) * np.exp(-t * 2.8)
def reef_note():      # a wet finger on glass, struck
    t = T(2.0); m = np.sin(2 * np.pi * C5 * 3.5 * t) * 1.3 * np.exp(-t * 6); x = np.sin(2 * np.pi * C5 * t + m) * np.exp(-t * 2.8) + .30 * np.sin(2 * np.pi * C5 * 1.003 * t) * np.exp(-t * 1.9); return room(x * att(t, .003), 1.2, .42, 4200)
def reef_pad():
    t = T(3.2); x = np.zeros(len(t))
    for d in (-.006, 0, .007): v = 1 + d + .006 * np.sin(2 * np.pi * 3.1 * t + d * 900); p = 2 * np.pi * np.cumsum(C4 * v) / SR; x += np.sin(p) + .5 * np.sin(2 * p) * (0.5 + .5 * np.sin(2 * np.pi * .8 * t)) + .15 * np.sin(3 * p)
    return room(lp(x, 1500) * att(t, .35) * np.clip((3.2 - t) / 1.6, 0, 1), .8, .3, 2000)
def reef_hat(): t = T(.11); return sweep(1500 + 2600 * (t / .05)) * np.exp(-t * 70) * att(t, .002)
def reef_snap(): t = T(.25); return room(np.sin(2 * np.pi * 820 * t) * np.exp(-t * 75) + bp(noise(len(t), 11), 1500, 3200) * np.exp(-t * 60) * .5, .6, .5, 3000)
def reef_kick(): t = T(.4); return sweep(44 + 60 * np.exp(-t * 30)) * np.exp(-t * 9)
def reef_pop():
    t = T(.34); x = sweep(240 + 1500 * np.clip(t / .13, 0, 1) ** 2.2) * np.exp(-np.maximum(t - .09, 0) * 32) * att(t, .008); return room(x, .5, .3, 3000)
def reef_land(): t = T(.5); return lp(noise(len(t), 12), 700) * np.exp(-t * 14) * 1.6 + sweep(70 + 80 * np.exp(-t * 20)) * np.exp(-t * 9)

# ------------------------------------------------------------------ fever dream: everything bends
def fever_slam():
    t = T(1.4); f = 42 + 170 * np.exp(-t * 20) + 5 * np.sin(2 * np.pi * 5 * t); b = drive(sweep(f) * np.exp(-t * 3.4), 4.0); g = sum(np.sin(2 * np.pi * h * t * (1 - .03 * t)) * np.exp(-t * d) * a for h, d, a in ((173, 3, .22), (281, 3.6, .18), (419, 5, .13), (633, 7, .09)))
    return room(b * .9 + g + hp(noise(len(t), 13), 1800) * np.exp(-t * 60) * .4, .7, .25, 4000)
def fever_low():
    t = T(.9); p = np.cumsum(np.full(len(t), C3 / 2)) / SR; saw = 2 * (p % 1) - 1; o = np.zeros(len(t)); lo = bd = 0.0; cut = 260 + 1500 * np.exp(-t * 5) * (.55 + .45 * np.sin(2 * np.pi * 7 * t)); k = 2 * np.sin(np.pi * cut / SR)
    for i in range(len(t)): lo += k[i] * bd; h = saw[i] - lo - .42 * bd; bd += k[i] * h; o[i] = lo
    return drive(o, 1.6) * att(t, .004) * np.exp(-t * 2.6)
def fever_note():     # a plucked string that slides into its note and buzzes
    t = T(1.4); v = 1 - .055 * np.exp(-t * 28) + .006 * np.sin(2 * np.pi * 6.3 * t) * att(t, .25); p = 2 * np.pi * np.cumsum(C5 * v) / SR; x = sum(np.sin(p * k * (1 + .0006 * k * k)) * np.exp(-t * (2.6 + .9 * k)) * (1 / k ** .8) for k in range(1, 9)); return room(drive(x, .9) * att(t, .002), .6, .22, 5000)
def fever_pad():
    t = T(2.8); x = np.zeros(len(t))
    for j, d in enumerate((-.010, .0, .011)): v = 1 + d + .011 * np.sin(2 * np.pi * (4.7 + .4 * j) * t); p = 2 * np.pi * np.cumsum(C4 * v) / SR; x += np.sin(p + 1.4 * np.sin(p)) * .8
    return lp(x, 1900) * att(t, .16) * np.clip((2.8 - t) / 1.2, 0, 1)
def fever_hat(): t = T(.10); return hp(noise(len(t), 14), 7000) * (t / .10) ** 3 + hp(noise(len(t), 15), 6000) * 0
def fever_snap():
    t = T(.28); e = sum(np.exp(-np.abs(t - a) * 420) * (t >= a) for a in (0, .011, .023)) * .7 + np.exp(-np.maximum(t - .026, 0) * 26) * (t > .026); return bp(noise(len(t), 16), 900, 4200) * e
def fever_kick(): t = T(.35); return drive(sweep(46 + 190 * np.exp(-t * 50)) * np.exp(-t * 11), 3)
def fever_pop(): t = T(.36); return sweep(320 + 260 * np.sin(2 * np.pi * 8 * t) + 900 * t) * np.exp(-t * 11) * att(t, .004)
def fever_land(): t = T(.45); return drive(sweep(210 * np.exp(-t * 6) + 50 + 40 * np.sin(2 * np.pi * 17 * t)) * np.exp(-t * 9), 2)

# ------------------------------------------------------------------ the same everywhere
def dive(): t = T(.16); return bp(noise(len(t), 20), 700, 6000) * (t / .16) ** 1.5 * .5 + sweep(1500 - 7000 * t) * (t / .16) * np.exp(-t * 3) * .28
def crash():
    t = T(1.3); x = sweep(40 + 230 * np.exp(-t * 9)) * np.exp(-t * 4) + bp(noise(len(t), 21), 200, 2600) * np.exp(-t * 9) * 1.1; g = np.random.default_rng(22)
    for i in range(18): a = int((.05 + .8 * g.random() ** 1.4) * SR); q = T(.10); f = 240 + 900 * g.random(); x[a:a + len(q)] += np.sin(2 * np.pi * f * q) * np.exp(-q * 45) * .42 * (1 - a / SR)
    y = room(drive(x, 1.3), .7, .25, 3000); u = T(.55); fall = sweep(620 * np.exp(-u * 2.6) + 14 * np.sin(2 * np.pi * 9 * u)) * np.exp(-u * 3) * .35; y[int(.12 * SR):int(.12 * SR) + len(u)] += fall; return y
def wall(): t = T(.16); return sweep(900 + 5200 * t) * np.exp(-t * 14) * .5 + bp(noise(len(t), 23), 1500, 5000) * np.exp(-t * 40) * .5
def giant():
    t = T(1.8); x = np.zeros(len(t))
    for i, k in enumerate((1, 1.25, 1.5, 2, 2.5, 3, 4)): a = int(i * .055 * SR); q = t[:len(t) - a]; x[a:] += (np.sin(2 * np.pi * C4 * k * q) + .5 * np.sin(4 * np.pi * C4 * k * q) + .25 * np.sin(6 * np.pi * C4 * k * q)) * np.exp(-q * 2.2) * .35
    return room(x + sweep(45 + 160 * np.exp(-t * 8)) * np.exp(-t * 3), .8, .3)
def cash():
    x = np.zeros(int(1.6 * SR)); g = np.random.default_rng(24)
    for i in range(26): a = int((.028 * i + .02 * g.random()) * SR); q = T(.4); f = C5 * 2 ** ([0, 2, 4, 7, 9][i % 5] / 12 + (i // 9)); x[a:a + len(q)] += np.sin(2 * np.pi * f * q) * np.exp(-q * 13) * (.5 + .5 * g.random())
    return room(x + bp(noise(len(x), 25), 2000, 9000) * np.exp(-T(1.6) * 5) * .25, .8, .3)
def gem(): t = T(.7); return room(np.sin(2 * np.pi * C5 * 2 * t) * np.exp(-t * 9) + .5 * np.sin(2 * np.pi * C5 * 3 * t) * np.exp(-t * 12) + .28 * np.sin(2 * np.pi * C5 * 5.02 * t) * np.exp(-t * 16), .5, .25)
def tap(): t = T(.09); return sweep(420 + 900 * np.exp(-t * 90)) * np.exp(-t * 48)
def best():
    x = np.zeros(int(1.5 * SR))
    for i, s in enumerate((0, 4, 7, 12, 16, 19)): a = int(i * .085 * SR); q = T(.9); q = q[:len(x) - a]; f = C5 * 2 ** (s / 12); x[a:a + len(q)] += (np.sin(2 * np.pi * f * q) + .4 * np.sin(2 * np.pi * f * 2 * q)) * np.exp(-q * 4.6)
    return room(x, .8, .3)
def open_(): t = T(.5); return sweep(180 + 700 * (t / .5) ** 2) * np.sin(np.pi * t / .5) * .6 + bp(noise(len(t), 26), 800, 5000) * np.sin(np.pi * t / .5) ** 2 * .4
def rock(): t = T(.5); return sweep(95 * (1 + .35 * np.sin(2 * np.pi * 11 * t) * np.exp(-t * 5))) * np.exp(-t * 7) + bp(noise(len(t), 27), 300, 1000) * np.exp(-t * 12) * (np.sin(2 * np.pi * 11 * t) > 0) * .4

FX = {k: v for k, v in list(globals().items()) if callable(v) and v.__module__ == '__main__' and k.split('_')[0] in ('toy', 'reef', 'fever')}
FX.update(dive=dive, crash=crash, wall=wall, giant=giant, cash=cash, gem=gem, tap=tap, best=best, open=open_, rock=rock)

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
    name, out, wav = a; x = FX[name](); f = int(.02 * SR); x = x.copy(); x[-f:] *= np.linspace(1, 0, f); x = x / np.abs(x).max() * .9
    # what nobody hears any more is not shipped
    loud = np.nonzero(np.abs(x) > .0018)[0]; x = x[:min(len(x), loud[-1] + 200)]; x[-150:] *= np.linspace(1, 0, 150)
    pcm = (np.clip(x, -1, 1) * 32000).astype(int).tolist(); pcm += [0] * (len(pcm) % 2)
    with open(os.path.join(out, name + '.sra'), 'wb') as h: h.write(struct.pack('<4sIII', b'SRA1', 1, SR, len(pcm))); n = np.frombuffer(bytes(adpcm(pcm)), np.uint8); h.write((n[0::2] | (n[1::2] << 4)).tobytes())
    if wav:
        with wave.open(os.path.join(wav, name + '.wav'), 'wb') as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(np.array(pcm, np.int16).tobytes())
    return name, len(pcm) / SR, float(np.sqrt((x ** 2).mean()))

if __name__ == '__main__':
    out = sys.argv[1]; wav = sys.argv[3] if len(sys.argv) > 3 else None; os.makedirs(out, exist_ok=True)
    if wav: os.makedirs(wav, exist_ok=True)
    with Pool(4) as p:
        for r in p.imap_unordered(job, [(n, out, wav) for n in FX]): print('%-12s %.2fs rms %.3f' % r)
