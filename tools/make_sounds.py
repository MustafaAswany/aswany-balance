"""Writes the app's alert sounds. Run once; the WAV files are committed."""
import wave, numpy as np
R = 44100
OUT = "app/src/main/res/raw/"

def save(name, x):
    x = x / max(1e-9, np.abs(x).max()) * 0.89
    f = np.minimum(1, np.arange(len(x)) / 60) * np.minimum(1, np.arange(len(x))[::-1] / 400)
    with wave.open(OUT + name + ".wav", "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(R)
        w.writeframes((x * f * 32767).astype("<i2").tobytes())

def t(d): return np.arange(int(R * d)) / R

def bell(f, d, partials=((1, 1, 5), (2.76, .45, 9), (5.4, .2, 16))):
    x = t(d)
    return sum(a * np.sin(2 * np.pi * f * m * x) * np.exp(-k * x) for m, a, k in partials)

def at(total, *parts):
    out = np.zeros(int(R * total))
    for start, x in parts:
        i = int(start * R); n = min(len(x), len(out) - i); out[i:i + n] += x[:n]
    return out

# Level reached: a glass tap rising a fourth.
save("level_chime", at(1.1, (0, bell(1318.5, .9)), (.11, bell(1760, .99))))
# Parking-sensor tick and its solid "you're there" tone.
x = t(.07); save("tick", (np.sin(2*np.pi*1150*x) + .35*np.sin(2*np.pi*2300*x)) * np.exp(-6*x))
x = t(.9); save("solid", np.sin(2*np.pi*1150*x) + .35*np.sin(2*np.pi*2300*x))
# Site foreman's whistle: two short pea-whistle blasts.
def whistle(d):
    x = t(d); trill = .6 + .4*np.sin(2*np.pi*38*x)
    return trill * np.sin(2*np.pi*2650*x + 1.5*np.sin(2*np.pi*38*x))
save("whistle", at(.62, (0, whistle(.17)), (.25, whistle(.36))))
# A reading was taken.
save("captured", at(.3, (0, bell(2093, .12)), (.07, bell(2637, .22))))
# Level lost.
save("lost", bell(330, .22, ((1, 1, 18), (2, .3, 30))))
