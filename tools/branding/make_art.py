"""Makes assets/logo.png (512x512) and assets/banner.png (1280x420).

Uses item sprites and the 1.20 title panorama from a local Minecraft install (Modrinth App or launcher).
Run from the project root: python tools/branding/make_art.py   (needs Pillow)
"""
import glob, io, json, os, zipfile
from PIL import Image, ImageChops, ImageDraw, ImageEnhance, ImageFilter, ImageFont

SS = 4  # supersampling
INK = (9, 5, 16, 255)
RED = (240, 48, 62, 255)
ROOTS = [os.environ['APPDATA'] + '/ModrinthApp/meta', os.environ['APPDATA'] + '/.minecraft']
TAGLINE = 'Combat tagging, cooldowns and item limits for PvP'
BLOCKED = ['ender_pearl', 'trident', 'mace', 'elytra', 'harming_arrow', 'horse']
GRADIENT = [(120, 240, 232), (170, 150, 255), (255, 120, 205)]
FONT = {
    'C': '01111 10000 10000 10000 01111', 'E': '11111 10000 11110 10000 11111',
    'L': '10000 10000 10000 10000 11111', 'S': '01111 10000 01110 00001 11110',
    'T': '11111 00100 00100 00100 00100', 'O': '01110 10001 10001 10001 01110',
    'M': '10001 11011 10101 10001 10001', 'B': '11110 10001 11110 10001 11110',
    'A': '01110 10001 11111 10001 10001', 'X': '10001 01010 00100 01010 10001',
    'R': '11110 10001 11110 10010 10001',
}


def texture(path):
    for jar in glob.glob(ROOTS[0] + '/versions/*/*.jar') + glob.glob(ROOTS[1] + '/versions/*/*.jar'):
        with zipfile.ZipFile(jar) as z:
            if path in z.namelist():
                return Image.open(io.BytesIO(z.read(path))).convert('RGBA')
    raise SystemExit(f'{path} not found')


def horse_head():
    """Side view of the horse's head, put together from the entity skin (there is no horse item sprite)."""
    skin = texture('assets/minecraft/textures/entity/horse/horse_chestnut.png')
    out = Image.new('RGBA', (14, 16))
    # skin box (left, top, width, height) -> position: mane, neck, head, muzzle, ear
    for u, v, w, h, x, y in ((56, 38, 2, 14, 0, 2), (0, 42, 7, 9, 2, 7), (0, 20, 7, 5, 2, 2), (0, 30, 5, 5, 9, 2), (19, 17, 1, 3, 3, 0)):
        out.paste(skin.crop((u, v, u + w, v + h)), (x, y))
    return out


def sprite(name):
    if name == 'horse':
        return horse_head()
    if name == 'harming_arrow':  # Harming II: the tipped arrow head is tinted with the potion colour
        head = sprite('tipped_arrow_head')
        tint = Image.new('RGBA', head.size, (0xA9, 0x65, 0x6A, 255))
        out = sprite('tipped_arrow_base')
        out.alpha_composite(ImageChops.multiply(head, tint))
        return out
    return texture(f'assets/minecraft/textures/item/{name}.png')


def panorama(face):
    for root in ROOTS:
        index = root + '/assets/indexes/5.json'  # 1.20 cherry grove at dusk
        if os.path.exists(index):
            entry = json.load(open(index))['objects'][f'minecraft/textures/gui/title/background/panorama_{face}.png']
            path = f"{root}/assets/objects/{entry['hash'][:2]}/{entry['hash']}"
            if os.path.exists(path):
                return Image.open(path).convert('RGB')
    raise SystemExit('1.20 panorama not found')


def grade(img, light):
    img = ImageEnhance.Color(img).enhance(1.55)
    tint = Image.new('RGB', img.size, (112, 58, 196))
    return ImageEnhance.Brightness(Image.blend(img, tint, 0.26)).enhance(light)


def outlined(name, px, angle, border):
    """Sprite at px output pixels per texel, outlined first so corners stay square, then tilted."""
    s, b = px * SS, border * SS
    img = sprite(name)
    img = img.crop(img.getbbox())
    img = img.resize((round(img.width * s), round(img.height * s)), Image.NEAREST)
    big = Image.new('RGBA', (img.width + 2 * b, img.height + 2 * b))
    big.paste(img, (b, b))
    alpha = big.getchannel('A').point(lambda a: 255 if a else 0)
    ring = alpha
    for dx in (-b, 0, b):
        for dy in (-b, 0, b):
            ring = ImageChops.lighter(ring, ImageChops.offset(alpha, dx, dy))
    out = Image.new('RGBA', big.size)
    out.paste(INK, (0, 0), ring)
    out.alpha_composite(big)
    return out.rotate(angle, Image.BICUBIC, expand=True)


def place(canvas, item, centre, shadow=True):
    x, y = (round(c * SS - d / 2) for c, d in zip(centre, item.size))
    layer = Image.new('RGBA', canvas.size)
    layer.paste(item, (x, y))
    if shadow:
        a = ImageChops.offset(layer.getchannel('A'), 6 * SS, 8 * SS)
        a = a.filter(ImageFilter.GaussianBlur(7 * SS)).point(lambda v: int(v * 0.6))
        canvas.paste((6, 2, 14, 255), (0, 0), a)
    canvas.alpha_composite(layer)


def rounded(size, box, radius):
    m = Image.new('L', size)
    ImageDraw.Draw(m).rounded_rectangle([v * SS for v in box], radius * SS, fill=255)
    return m


def cluster(canvas, cx, cy, k):
    """Crystal and chorus fruit behind, sword across the front. k scales the group."""
    b = max(4, round(8 * k))
    place(canvas, outlined('end_crystal', 13.5 * k, 9, b), (cx - 112 * k, cy - 108 * k))
    place(canvas, outlined('chorus_fruit', 14 * k, -11, b), (cx + 118 * k, cy + 106 * k))
    place(canvas, outlined('diamond_sword', 24.5 * k, 5, b), (cx + 2 * k, cy + 2 * k))


def logo():
    size = (512 * SS,) * 2
    bg = panorama(0).crop((190, 190, 830, 830)).resize(size, Image.BICUBIC)
    canvas = grade(bg.filter(ImageFilter.GaussianBlur(5 * SS)), 0.55)
    canvas.paste(grade(bg.filter(ImageFilter.GaussianBlur(1.6 * SS)), 1.3), (0, 0), rounded(size, (26, 26, 486, 486), 62))
    canvas = canvas.convert('RGBA')
    cluster(canvas, 256, 256, 1)
    return canvas.convert('RGB').resize((512, 512), Image.LANCZOS)


def title(canvas, text, x, y, cell, span):
    mask = Image.new('L', canvas.size)
    d = ImageDraw.Draw(mask)
    cx, c = x, cell * SS
    for ch in text:
        for r, row in enumerate(FONT[ch].split()):
            for q, bit in enumerate(row):
                if bit == '1':
                    px, py = (cx + q * cell) * SS, (y + r * cell) * SS
                    d.rectangle((px, py, px + c - 1, py + c - 1), fill=255)
        cx += 6 * cell
    h, ring = c // 2, mask
    for dx in (-h, 0, h):
        for dy in (-h, 0, h, c, c + h):
            ring = ImageChops.lighter(ring, ImageChops.offset(mask, dx, dy))
    canvas.paste(INK, (0, 0), ring)
    ramp = Image.new('RGBA', (span + 1, 1))
    for i in range(span + 1):
        t = i / span * (len(GRADIENT) - 1)
        n = min(int(t), len(GRADIENT) - 2)
        ramp.putpixel((i, 0), tuple(round(a + (b - a) * (t - n)) for a, b in zip(GRADIENT[n], GRADIENT[n + 1])) + (255,))
    fill = Image.new('RGBA', canvas.size)
    fill.paste(ramp.resize((span * SS, canvas.height)), (x * SS, 0))
    canvas.paste(fill, (0, 0), mask)


def no_sign(canvas, name, cx, cy, d):
    """Item inside a red prohibition ring, with the slash across the front."""
    box = [(cx - d / 2) * SS, (cy - d / 2) * SS, (cx + d / 2) * SS, (cy + d / 2) * SS]
    disc = Image.new('RGBA', canvas.size)
    ImageDraw.Draw(disc).ellipse(box, fill=(20, 10, 34, 190))
    canvas.alpha_composite(disc)
    img = sprite(name)
    img = img.crop(img.getbbox())
    size, angle, dx = (0.68, -28, -2) if name == 'horse' else (0.8, 0, 0)  # tilted so the muzzle clears the ring
    place(canvas, outlined(name, d * size / max(img.size), angle, 3), (cx + dx, cy), shadow=False)
    w, o, d2 = d * 0.075, d / 2 * 0.64, ImageDraw.Draw(canvas)
    line = [(cx - o) * SS, (cy - o) * SS, (cx + o) * SS, (cy + o) * SS]
    d2.ellipse([box[0] - 4 * SS, box[1] - 4 * SS, box[2] + 4 * SS, box[3] + 4 * SS], outline=INK, width=round((w + 8) * SS))
    d2.line(line, fill=INK, width=round((w * 0.85 + 8) * SS))
    d2.ellipse(box, outline=RED, width=round(w * SS))
    d2.line(line, fill=RED, width=round(w * 0.85 * SS))


def banner():
    W, H = 1280, 420
    size = (W * SS, H * SS)
    wide = Image.new('RGB', (2048, 1024))
    for i in range(2):
        wide.paste(panorama(i), (i * 1024, 0))
    bg = wide.crop((200, 270, 200 + 1500, 270 + 492)).resize(size, Image.BICUBIC)
    canvas = grade(bg.filter(ImageFilter.GaussianBlur(3 * SS)), 0.95).convert('RGBA')
    cluster(canvas, 246, 210, 0.8)
    title(canvas, 'CELESTCOMBAT', 484, 40, 10, 710)
    title(canvas, 'XTRA', 484, 116, 10, 710)
    font = ImageFont.truetype('C:/Windows/Fonts/segoeuib.ttf', 28 * SS)
    ImageDraw.Draw(canvas).text((482 * SS, 186 * SS), TAGLINE, font=font, fill='white', stroke_width=3 * SS, stroke_fill=INK)
    for i, name in enumerate(BLOCKED):
        no_sign(canvas, name, 535 + i * 131, 318, 128)
    canvas.putalpha(rounded(size, (0, 0, W - 0.25, H - 0.25), 24))
    return canvas.resize((W, H), Image.LANCZOS)


if __name__ == '__main__':
    logo().save('assets/logo.png', optimize=True)
    banner().save('assets/banner.png', optimize=True)
    print('wrote assets/logo.png and assets/banner.png')
