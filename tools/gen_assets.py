#!/usr/bin/env python3
"""Generates the whole resource pack (textures, item models, sounds.json, .ogg sounds).
Everything is procedural and original. Requires: Pillow, ffmpeg (with libvorbis).
Run:  python3 tools/gen_assets.py
"""
import json, os, subprocess, random
from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources")
NS = os.path.join(ROOT, "assets", "nightmare_night")
random.seed(1313)

def w(path, data, mode="w"):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, mode) as f:
        f.write(data if isinstance(data, str) else json.dumps(data, indent=2))

# ------------------------------------------------------------------ textures (32x32; rows 0-27 face, 28-31 skin strip)
def noise(img, base, amt=14):
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            if a:
                d = random.randint(-amt, amt)
                px[x, y] = (max(0, min(255, r + d)), max(0, min(255, g + d)), max(0, min(255, b + d)), 255)

def eyes(d, y, x1=8, x2=22, size=4, col=(255, 230, 80)):
    d.rectangle([x1, y, x1 + size, y + size], fill=col); d.rectangle([x2, y, x2 + size, y + size], fill=col)

def teeth(d, y, x1, x2, col=(230, 225, 205)):
    for x in range(x1, x2, 2): d.rectangle([x, y, x, y + 3], fill=col)

def sasquatch(d):
    d.rectangle([0, 0, 31, 7], fill=(60, 40, 25)); d.rectangle([0, 8, 5, 27], fill=(70, 45, 28)); d.rectangle([26, 8, 31, 27], fill=(70, 45, 28))
    d.rectangle([6, 9, 25, 11], fill=(30, 20, 12)); eyes(d, 12, 9, 20, 3, (255, 200, 60)); d.rectangle([12, 17, 19, 20], fill=(40, 28, 18)); d.rectangle([10, 22, 21, 26], fill=(30, 18, 12)); teeth(d, 22, 11, 21)
def mothman(d):
    d.rectangle([0, 0, 31, 27], fill=(40, 40, 46)); d.line([4, 0, 10, 8], fill=(90, 90, 100), width=1); d.line([27, 0, 21, 8], fill=(90, 90, 100), width=1)
    d.ellipse([3, 9, 14, 22], fill=(220, 20, 20)); d.ellipse([17, 9, 28, 22], fill=(220, 20, 20)); d.ellipse([6, 12, 10, 18], fill=(255, 140, 120)); d.ellipse([20, 12, 24, 18], fill=(255, 140, 120)); d.rectangle([14, 23, 17, 26], fill=(20, 20, 24))
def el_silbon(d):
    d.rectangle([0, 0, 31, 27], fill=(205, 200, 180)); d.rectangle([0, 0, 31, 6], fill=(200, 170, 90)); d.rectangle([0, 6, 31, 8], fill=(90, 60, 30))
    d.ellipse([7, 11, 13, 18], fill=(10, 10, 10)); d.ellipse([18, 11, 24, 18], fill=(10, 10, 10)); d.rectangle([15, 19, 16, 22], fill=(120, 110, 90)); d.rectangle([9, 24, 22, 25], fill=(20, 20, 20)); teeth(d, 24, 9, 22, (245, 245, 235))
def krampus(d):
    d.rectangle([0, 0, 31, 27], fill=(55, 38, 28)); d.rectangle([5, 10, 12, 13], fill=(20, 12, 8)); d.rectangle([19, 10, 26, 13], fill=(20, 12, 8)); eyes(d, 12, 7, 20, 3, (255, 60, 20))
    d.rectangle([12, 18, 19, 20], fill=(25, 15, 10)); d.rectangle([13, 22, 18, 27], fill=(190, 30, 50)); teeth(d, 21, 9, 23)
def kitsune(d):
    d.rectangle([0, 0, 31, 27], fill=(240, 236, 228)); d.line([2, 6, 12, 12], fill=(210, 40, 30), width=2); d.line([29, 6, 19, 12], fill=(210, 40, 30), width=2)
    d.line([10, 4, 10, 20], fill=(210, 40, 30), width=1); d.line([21, 4, 21, 20], fill=(210, 40, 30), width=1); d.rectangle([7, 13, 13, 15], fill=(40, 200, 220)); d.rectangle([18, 13, 24, 15], fill=(40, 200, 220)); d.polygon([(14, 19), (17, 19), (15.5, 21)], fill=(30, 30, 30)); d.line([11, 23, 21, 23], fill=(200, 40, 40), width=1)
def wendigo(d):
    d.rectangle([0, 0, 31, 27], fill=(90, 82, 74)); d.ellipse([6, 9, 14, 18], fill=(5, 5, 5)); d.ellipse([17, 9, 25, 18], fill=(5, 5, 5)); d.rectangle([9, 12, 10, 13], fill=(255, 40, 20)); d.rectangle([20, 12, 21, 13], fill=(255, 40, 20))
    d.rectangle([14, 18, 17, 21], fill=(30, 28, 26)); d.rectangle([8, 23, 23, 27], fill=(15, 8, 8)); teeth(d, 23, 9, 23, (215, 210, 190)); d.line([4, 3, 8, 8], fill=(60, 55, 50), width=1)
def banshee(d):
    d.rectangle([0, 0, 31, 27], fill=(200, 215, 235)); d.rectangle([0, 0, 4, 27], fill=(150, 165, 190)); d.rectangle([27, 0, 31, 27], fill=(150, 165, 190)); d.rectangle([0, 0, 31, 4], fill=(150, 165, 190))
    d.ellipse([7, 10, 12, 16], fill=(20, 30, 60)); d.ellipse([19, 10, 24, 16], fill=(20, 30, 60)); d.ellipse([12, 18, 19, 27], fill=(10, 10, 25)); d.line([9, 17, 9, 26], fill=(120, 160, 220), width=1); d.line([22, 17, 22, 26], fill=(120, 160, 220), width=1)
def kuchisake(d):
    d.rectangle([0, 0, 31, 27], fill=(238, 228, 224)); d.rectangle([0, 0, 31, 6], fill=(14, 12, 14)); d.rectangle([0, 0, 5, 27], fill=(14, 12, 14)); d.rectangle([26, 0, 31, 27], fill=(14, 12, 14))
    d.rectangle([8, 11, 13, 12], fill=(10, 10, 10)); d.rectangle([18, 11, 23, 12], fill=(10, 10, 10)); d.ellipse([9, 13, 12, 16], fill=(10, 10, 10)); d.ellipse([19, 13, 22, 16], fill=(10, 10, 10))
    d.line([5, 17, 26, 22], fill=(150, 10, 20), width=2); d.line([5, 22, 26, 17], fill=(150, 10, 20), width=2); d.rectangle([9, 19, 22, 21], fill=(150, 10, 20)); teeth(d, 19, 10, 22, (240, 240, 240))
def doppelganger(d):
    d.rectangle([0, 0, 31, 27], fill=(150, 150, 154)); d.rectangle([8, 11, 12, 13], fill=(100, 100, 106)); d.rectangle([19, 11, 23, 13], fill=(100, 100, 106)); d.rectangle([14, 16, 17, 19], fill=(130, 130, 136))
    d.line([9, 23, 22, 23], fill=(60, 60, 64), width=1)
    for x in range(10, 22, 3): d.line([x, 21, x, 25], fill=(60, 60, 64), width=1)
    d.line([3, 3, 28, 24], fill=(170, 170, 176), width=1)
def hollow(d):
    d.rectangle([0, 0, 31, 27], fill=(8, 8, 10)); d.rectangle([9, 6, 11, 17], fill=(235, 235, 245)); d.rectangle([20, 6, 22, 17], fill=(235, 235, 245))
    d.line([6, 24, 25, 24], fill=(30, 30, 38), width=1); d.line([2, 0, 2, 27], fill=(24, 24, 30), width=1); d.line([29, 0, 29, 27], fill=(24, 24, 30), width=1)


# ------------------------------------------------------------------ textures
# 32x32 sheet: rows 0-27 = face art (head front only); rows 28-31 = four colour bands used by every other face.
BANDS = {"skin": [0, 14, 4, 16], "cloth": [4, 14, 8, 16], "accent": [8, 14, 12, 16], "dark": [12, 14, 16, 16]}

def texture(role, colors, draw_fn):
    skin, cloth, accent, dark = colors
    img = Image.new("RGBA", (32, 32), skin + (255,))
    d = ImageDraw.Draw(img)
    for i, c in enumerate((skin, cloth, accent, dark)):
        d.rectangle([i * 8, 28, i * 8 + 7, 31], fill=c + (255,))
    draw_fn(d)
    noise(img, skin, 10)
    img.save(os.path.join(NS, "textures", "item", f"role_{role}.png"))

# role: (skin, cloth, accent, dark, face_fn)
ROLES = {
    "sasquatch":      ((95, 65, 40), (80, 52, 32), (60, 40, 25), (50, 33, 20), sasquatch),
    "mothman":        ((55, 55, 62), (45, 45, 52), (110, 110, 125), (30, 30, 36), mothman),
    "el_silbon":      ((205, 200, 180), (70, 90, 55), (200, 170, 90), (50, 40, 30), el_silbon),
    "krampus":        ((70, 48, 34), (55, 38, 28), (215, 205, 185), (35, 24, 18), krampus),
    "kitsune":        ((236, 232, 224), (215, 60, 45), (250, 250, 245), (60, 60, 70), kitsune),
    "wendigo":        ((88, 80, 72), (70, 64, 58), (215, 210, 190), (45, 40, 36), wendigo),
    "banshee":        ((205, 218, 236), (170, 190, 220), (120, 150, 200), (120, 140, 175), banshee),
    "kuchisake_onna": ((236, 226, 222), (150, 20, 30), (14, 12, 14), (30, 20, 24), kuchisake),
    "doppelganger":   ((150, 150, 154), (110, 110, 116), (170, 170, 176), (80, 80, 86), doppelganger),
    "hollow_warden":  ((10, 10, 12), (14, 14, 18), (22, 22, 28), (6, 6, 8), hollow),
}

# ------------------------------------------------------------------ part models
# Every part's joint sits at the model centre (8,8,8): the server rotates it about that point.
# Front of a creature = model NORTH (-z). Pixel units, 16 px = 1 block, Steve-like proportions (32 px tall).
FACE = [0, 0, 16, 14]

def cube(f, t, band, front_face=False):
    uv = BANDS[band]
    faces = {s: {"uv": uv, "texture": "#0"} for s in ("north", "east", "south", "west", "up", "down")}
    if front_face: faces["north"] = {"uv": FACE, "texture": "#0"}
    return {"from": f, "to": t, "faces": faces}

HEAD_EXTRAS = {   # accent-coloured extras on the head (above joint y=8..16)
    "sasquatch": [([3.5, 15, 3.5], [12.5, 17, 12.5])],
    "mothman": [([5, 16, 7], [6, 22, 8]), ([10, 16, 7], [11, 22, 8])],
    "el_silbon": [([0, 16, 0], [16, 17, 16]), ([4, 17, 4], [12, 21, 12])],
    "krampus": [([3, 15, 6], [5, 20, 8]), ([11, 15, 6], [13, 20, 8]), ([2, 19, 6], [4, 24, 8]), ([12, 19, 6], [14, 24, 8])],
    "kitsune": [([4, 16, 6], [7, 22, 8]), ([9, 16, 6], [12, 22, 8])],
    "wendigo": [([3, 16, 6], [4, 25, 7]), ([12, 16, 6], [13, 25, 7]), ([0, 20, 6], [3, 21, 7]), ([13, 20, 6], [16, 21, 7]), ([1, 23, 6], [3, 24, 7]), ([13, 23, 6], [15, 24, 7])],
    "banshee": [([3, -8, 11], [13, 16, 13])],
    "kuchisake_onna": [([3, -6, 11], [13, 16, 13]), ([3, -4, 4], [4, 15, 12]), ([12, -4, 4], [13, 15, 12])],
    "doppelganger": [],
    "hollow_warden": [([6, 16, 6], [10, 26, 10])],
}
BODY_EXTRAS = {   # on the body (y 2..14)
    "mothman": [([-6, 0, 10], [4, 16, 11]), ([12, 0, 10], [22, 16, 11])],                              # wings
    "el_silbon": [([5, 0, 10], [11, 10, 14])],                                                          # bone sack
    "kitsune": [([4, 2, 10], [7, 6, 18]), ([9, 2, 10], [12, 6, 18]), ([6.5, 6, 10], [9.5, 10, 18])],    # three tails
    "krampus": [([3, 4, 10], [13, 12, 14])],                                                            # basket
    "wendigo": [([3, 12, 5.5], [13, 14, 10.5])],                                                        # hunched shoulders
}

DISPLAY = {"head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}}

def part_model(role, part):
    if part == "head":
        els = [cube([4, 8, 4], [12, 16, 12], "skin", True)] + [cube(f, t, "accent") for f, t in HEAD_EXTRAS[role]]
    elif part == "body":
        els = [cube([4, 2, 6], [12, 14, 10], "cloth")] + [cube(f, t, "accent") for f, t in BODY_EXTRAS.get(role, [])]
    elif part == "arm":
        els = [cube([6, -4, 6], [10, 8, 10], "skin")]
    else:  # leg
        els = [cube([6, -4, 6], [10, 8, 10], "dark")]
    tex = f"nightmare_night:item/role_{role}"
    return {"textures": {"0": tex, "particle": tex}, "elements": els}

# ------------------------------------------------------------------ sounds (ffmpeg synth)
def ff(name, src, post="", dur=2.0, vol=1.0):
    out = os.path.join(NS, "sounds", f"{name}.ogg")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    chain = (post + "," if post else "") + f"afade=t=in:d=0.02,afade=t=out:st={max(0.0, dur - 0.15):.2f}:d=0.15,volume={vol}"
    cmd = ["ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-i", src, "-af", chain, "-ac", "1", "-ar", "44100", "-c:a", "libvorbis", "-q:a", "4", out]
    subprocess.run(cmd, check=True)

def synth():
    S = 44100
    ev = {}
    def add(event, name, src, post="", dur=2.0, vol=1.0):
        ff(name, f"{src}:s={S}:d={dur}" if src.startswith("aevalsrc") else src.replace("D", str(dur)), post, dur, vol)
        ev[event] = name
    add("ambient.whisper", "ambient_whisper", "anoisesrc=d=D:c=pink:r=44100:a=0.6", "bandpass=f=2800:w=2200,tremolo=f=9:d=0.95,lowpass=f=6000", 3.0, 120)
    add("ambient.heartbeat", "ambient_heartbeat", "aevalsrc='0.9*sin(2*PI*55*t)*exp(-16*t)+0.7*sin(2*PI*48*(t-0.22))*exp(-16*(t-0.22))*gte(t,0.22)'", "", 0.8, 1.6)
    add("event.start", "event_start", "aevalsrc='0.35*sin(2*PI*55*t)+0.25*sin(2*PI*82.4*t)*(1+0.3*sin(2*PI*0.7*t))+0.2*sin(2*PI*329.6*t)*exp(-1.1*t)+0.15*sin(2*PI*349.2*t)*exp(-1.1*t)'", "aecho=0.8:0.7:600:0.4", 5.0, 1.2)
    add("wheel.tick", "wheel_tick", "aevalsrc='0.8*sin(2*PI*1400*t)*exp(-90*t)'", "", 0.12, 4.0)
    add("wheel.spin", "wheel_spin", "anoisesrc=d=D:c=white:r=44100:a=0.4", "lowpass=f=900,tremolo=f=12:d=0.8", 1.5, 5.0)
    add("wheel.reveal", "wheel_reveal", "aevalsrc='0.9*sin(2*PI*50*t)*exp(-3*t)+0.5*sin(2*PI*100*t)*exp(-5*t)+0.2*sin(2*PI*660*t)*exp(-4*t)'", "aecho=0.8:0.6:300:0.5", 2.0, 1.4)
    add("ability.roar", "ability_roar", "aevalsrc='0.6*sin(2*PI*(75+25*sin(2*PI*8*t))*t)+0.3*sin(2*PI*(150+40*sin(2*PI*11*t))*t)'", "lowpass=f=900,acrusher=bits=6:mix=0.3", 1.4, 1.5)
    add("ability.omen", "ability_omen", "aevalsrc='0.35*sin(2*PI*880*t)+0.3*sin(2*PI*1320*t)*(1+sin(2*PI*5*t))+0.2*sin(2*PI*1760*t)'", "tremolo=f=6:d=0.5,aecho=0.8:0.7:200:0.5", 1.6, 0.9)
    add("ability.whistle", "ability_whistle", "aevalsrc='0.6*sin(2*PI*(1700-300*t+90*sin(2*PI*5*t))*t)'", "aecho=0.8:0.6:250:0.4", 1.8, 1.2)
    add("ability.chain", "ability_chain", "aevalsrc='0.7*sin(2*PI*2300*t)*exp(-30*mod(t,0.12))+0.4*sin(2*PI*3100*t)*exp(-45*mod(t,0.12))'", "", 0.9, 0.9)
    add("ability.foxfire", "ability_foxfire", "aevalsrc='0.4*sin(2*PI*(500+400*t)*t)+0.2*sin(2*PI*(1000+800*t)*t)'", "tremolo=f=14:d=0.6,aecho=0.8:0.7:150:0.5", 1.4, 1.0)
    add("ability.howl", "ability_howl", "aevalsrc='0.6*sin(2*PI*(230+110*sin(PI*t/2.6)+6*sin(2*PI*6*t))*t)+0.2*sin(2*PI*(460+220*sin(PI*t/2.6))*t)'", "aecho=0.8:0.7:450:0.4,lowpass=f=2500", 2.8, 1.3)
    add("ability.wail", "ability_wail", "aevalsrc='0.5*sin(2*PI*(900+500*t+40*sin(2*PI*8*t))*t)+0.3*sin(2*PI*(1800+900*t)*t)'", "aecho=0.8:0.7:300:0.5", 2.0, 1.2)
    add("ability.whisper_pretty", "ability_whisper_pretty", "anoisesrc=d=D:c=pink:r=44100:a=0.7", "bandpass=f=3200:w=1800,tremolo=f=7:d=0.9", 1.2, 120)
    add("ability.swap", "ability_swap", "aevalsrc='0.5*sin(2*PI*(1200-1000*t)*t)'", "aecho=0.8:0.6:120:0.4", 0.7, 1.0)
    add("ability.lightsout", "ability_lightsout", "aevalsrc='0.7*sin(2*PI*(160-55*t)*t)+0.3*sin(2*PI*(80-25*t)*t)'", "aecho=0.8:0.8:500:0.4", 2.4, 1.4)
    return ev

def main():
    os.makedirs(os.path.join(NS, "textures", "item"), exist_ok=True)
    cases = []
    for r, (skin, cloth, accent, dark, fn) in ROLES.items():
        texture(r, (skin, cloth, accent, dark), fn)
        for part in ("head", "body", "arm", "leg"):
            w(os.path.join(NS, "models", "item", f"part_{r}_{part}.json"), part_model(r, part))
            cases.append({"when": f"part_{r}_{part}", "model": {"type": "minecraft:model", "model": f"nightmare_night:item/part_{r}_{part}"}})

    # vanilla paper item -> creature parts when custom_model_data string is "part_<role>_<part>"
    w(os.path.join(ROOT, "assets", "minecraft", "items", "paper.json"), {"model": {
        "type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 0,
        "cases": cases, "fallback": {"type": "minecraft:model", "model": "minecraft:item/paper"}}})

    ev = synth()
    w(os.path.join(NS, "sounds.json"), {e: {"sounds": [f"nightmare_night:{n}"], "subtitle": f"nightmare_night.subtitle.{e}"} for e, n in ev.items()})
    w(os.path.join(NS, "lang", "en_us.json"), {f"nightmare_night.subtitle.{e}": e.replace(".", ": ").replace("_", " ").title() for e in ev})
    w(os.path.join(os.path.dirname(__file__), "pack.mcmeta"), {"pack": {"description": "Nightmare Night - creatures and sounds", "pack_format": 75, "min_format": 75, "max_format": 75}})
    print("generated", len(ROLES), "creatures (", len(cases), "part models ),", len(ev), "sounds")

if __name__ == "__main__":
    main()
