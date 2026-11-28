#!/usr/bin/env python3
"""
Gerador dos sprites pixel art do Project Fade To Black.

Cada personagem é um grid 16x16 desenhado em ASCII ('.' = transparente). Os PNGs gerados vão para
src/main/resources/sprites/ com layout fixo:
  linhas  : DOWN, LEFT, RIGHT, UP   (as 4 direções, nessa ordem)
  colunas : frame 0, frame 1        (caminhada / batida de asas / flutuação)
Cada célula tem 16x16 px; o jogo desenha em 2x (32x32 = hitbox) com suavização desligada.
LEFT é o espelho de RIGHT (convenção padrão de pixel art 4 direções).

Uso:  python3 tools/gerar_sprites.py        (requer Pillow)
"""
import base64
import io
import os
from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "sprites")
JAVA_DATA = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "java",
                         "cloud", "plataformatech", "fadetoblack", "rendering", "SpriteData.java")
EMBEDDED = {}   # nome -> PNG em Base64 (cópia dos sprites dentro do código, usada se o recurso não carregar)


def remember(name, sheet):
    buf = io.BytesIO()
    sheet.save(buf, format="PNG", optimize=True)
    EMBEDDED[name] = base64.b64encode(buf.getvalue()).decode("ascii")


def write_java_data():
    lines = [
        "package cloud.plataformatech.fadetoblack.rendering;",
        "",
        "import java.util.Map;",
        "",
        "/**",
        " * GERADO por tools/gerar_sprites.py - não edite à mão.",
        " *",
        " * <p>Cópia dos sprites em PNG/Base64 dentro do código. O {@link SpriteAtlas} usa estes dados quando",
        " * os arquivos de /sprites não são encontrados (por exemplo, JAR antigo ou empacotamento sem recursos),",
        " * de modo que os personagens em pixel art sempre aparecem.</p>",
        " */",
        "final class SpriteData {",
        "",
        "    private SpriteData() {",
        "    }",
        "",
        "    /** Nome do sprite (sem extensão) -> PNG em Base64. */",
        "    static final Map<String, String> PNG = Map.of(",
    ]
    items = list(EMBEDDED.items())
    for i, (name, b64) in enumerate(items):
        # divide em pedaços para não estourar o limite de 65535 bytes por constante
        chunks = [b64[j:j + 100] for j in range(0, len(b64), 100)]
        joined = '\n            + '.join('"%s"' % c for c in chunks)
        lines.append('            "%s",\n            %s%s' % (name, joined, "," if i < len(items) - 1 else ""))
    lines += ["    );", "}", ""]
    with open(JAVA_DATA, "w", encoding="utf-8") as f:
        f.write("\n".join(lines))


def rgb(h, a=255):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def build(rows, pal):
    assert len(rows) == 16, f"{len(rows)} linhas"
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        assert len(row) == 16, f"linha {y} tem {len(row)} colunas: {row!r}"
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x, y), pal[ch])
    return img


def flip(img):
    return img.transpose(Image.FLIP_LEFT_RIGHT)


def save_sheet(name, frames):
    order = ["DOWN", "LEFT", "RIGHT", "UP"]
    if "LEFT" not in frames:
        frames["LEFT"] = [flip(f) for f in frames["RIGHT"]]
    n = len(frames["DOWN"])
    sheet = Image.new("RGBA", (16 * n, 16 * 4), (0, 0, 0, 0))
    for r, d in enumerate(order):
        for c, f in enumerate(frames[d]):
            sheet.paste(f, (c * 16, r * 16))
    os.makedirs(OUT, exist_ok=True)
    sheet.save(os.path.join(OUT, name + ".png"))
    remember(name, sheet)
    return sheet


# =====================================================================================
# PALADINO — elmo prateado com pluma, tabardo azul-marinho com cruz dourada, escudo e espada
# =====================================================================================
PAL_P = {
    "K": rgb("#0b1020"), "S": rgb("#f1faee"), "s": rgb("#a9b8c9"), "d": rgb("#6c7f99"),
    "N": rgb("#1d3557"), "n": rgb("#457b9d"), "G": rgb("#ffd166"), "g": rgb("#c4871a"),
    "R": rgb("#b3202e"), "B": rgb("#7a4b22"), "W": rgb("#ffffff"),
}


# ---------------- DOWN (frente) ----------------
P_DOWN_TOP = [
    "......KRRK......",
    ".....KRRRRK...K.",
    "....KSSSSSsK.KSK",
    "....KSSSSSsK.KSK",
    "....KSKKKKsK.KSK",
    "....KSsKKssK.KSK",
    ".....KsSSsK..KSK",
    ".KKKKSSSSSSKKKSK",
    "KSSdKNNGGNNKdKSK",
    "KSGSKNNGGNNKKGGG",
    "KGGGKGGGGGGKKKBK",
    "KSGSKNNGGNNKKKgK",
    ".KSKKBBGGBBKK...",
    "....KNNGGNNK....",
]
P_DOWN = [
    P_DOWN_TOP + ["....KssKKssK....", "....KKKKKKKK...."],   # parado
    P_DOWN_TOP + ["....KKKKKssK....", ".........KKKK..."],   # passo esq. levantado
    P_DOWN_TOP + ["....KssKKKKK....", "....KKKK........"],   # passo dir. levantado
]

# ---------------- UP (costas): capa azul com bordado dourado, pluma pendendo ----------------
P_UP_TOP = [
    "......KRRK......",
    ".....KRRRRK..K..",
    "....KSSSSSsK.KSK",
    "....KSSSSSsK.KSK",
    "....KSSSSSsK.KSK",
    "....KSssssdK.KSK",
    ".....KsRRsK..KSK",
    ".KKKKSRRRRSKKKSK",
    "KSSdKNNNNNNKdKSK",
    "KSGSKNNGGNNKKGGG",
    "KGGGKNGGGGNKKKBK",
    "KSGSKNNGGNNKKKgK",
    ".KSKKNNNNNNKK...",
    "....KNNNNNNK....",
]
P_UP = [
    P_UP_TOP + ["....KssKKssK....", "....KKKKKKKK...."],
    P_UP_TOP + ["....KKKKKssK....", ".........KKKK..."],
    P_UP_TOP + ["....KssKKKKK....", "....KKKK........"],
]

# ---------------- RIGHT (perfil): pluma ao vento, escudo à frente, espada apontada ----------------
P_RIGHT_TOP = [
    "...KRRRK........",
    "..KRRRSSK.....K.",
    ".....KSSSSSK.KSK",
    ".....KSSSSSSKKSK",
    ".....KSSKKKsKKSK",
    ".....KsSSsssKKSK",
    "......KsSSsK.KSK",
    ".....KSSSSSSKKSK",
    ".....KSSGSSKdKSK",
    ".....KSGGGSKKGGG",
    ".....KSSGSSKKKBK",
    ".....KdSGSdKKKgK",
    "......KdSdKKK...",
    ".....KNNGNNK....",
]
P_RIGHT = [
    P_RIGHT_TOP + ["......KssK......", "......KKKK......"],
    P_RIGHT_TOP + ["......KKsK.KK...", ".........KKKK..."],
    P_RIGHT_TOP + ["....KKsK.K......", "....KKKK........"],
]


def mk(frames, pal):
    return [build(f, pal) for f in frames]


def legs3(top, legs_idle, legs_l, legs_r):
    return [top + legs_idle, top + legs_l, top + legs_r]


# =====================================================================================
# DEMÔNIO — corpo robusto vermelho, chifres escuros, olhos âmbar, garras (Bruiser Pesado)
# =====================================================================================
PAL_D = {
    "K": rgb("#1a0508"), "R": rgb("#d90429"), "r": rgb("#ff4d6d"), "D": rgb("#8d0a1e"),
    "H": rgb("#141115"), "h": rgb("#4a424f"), "Y": rgb("#ffba08"), "W": rgb("#f1faee"),
}
D_DOWN_TOP = [
    "..hK........Kh..",
    "..HHK......KHH..",
    "..KHHKKKKKKHHK..",
    "...KRRRRRRRRK...",
    "...KRYYRRYYRK...",
    "...KRRRDDRRRK...",
    "...KRWRWWRWRK...",
    "..KKRRRRRRRRKK..",
    ".KRRKRrrrrRKRRK.",
    ".KRRKRrDDrRKRRK.",
    ".KWWKRRDDRRKWWK.",
    "..KKKDDDDDDKKK..",
    "....KDDRRDDK....",
]
D_DOWN = legs3(D_DOWN_TOP,
    ["....KRRKKRRK....", "....KRRKKRRK....", "...KKKKKKKKKK..."],
    ["....KKKKKRRK....", "........KRRK....", "........KKKK...."],
    ["....KRRKKKKK....", "....KRRK........", "....KKKK........"])

D_UP_TOP = [
    "..hK........Kh..",
    "..HHK......KHH..",
    "..KHHKKKKKKHHK..",
    "...KRRRRRRRRK...",
    "...KRRRRRRRRK...",
    "...KRRDRRDRRK...",
    "...KDRRRRRRDK...",
    "..KKRRRDDRRRKK..",
    ".KRRKRRDDRRKRRK.",
    ".KRRKRRDDRRKRRK.",
    ".KWWKRRDDRRKWWK.",
    "..KKKDDRRDDKKK..",
    "....KDDDDDDK....",
]
D_UP = legs3(D_UP_TOP,
    ["....KRRKKRRK....", "....KRRKKRRK....", "...KKKKKKKKKK..."],
    ["....KKKKKRRK....", "........KRRK....", "........KKKK...."],
    ["....KRRKKKKK....", "....KRRK........", "....KKKK........"])

D_RIGHT_TOP = [
    ".....hK.........",
    ".....HHK........",
    "....KHHKKKKK....",
    ".....KRRRRRRK...",
    ".....KRRRYYRRK..",
    ".....KRRRRRRRRK.",
    ".....KRRRWRWRK..",
    "....KKRRRRRRK...",
    "..KKKRRrrRRRKWK.",
    ".KRRKRRrrRRKWWK.",
    "KRRK.KRRDDRKKK..",
    "KRK..KDDDDDK....",
    "KK...KDDRRDK....",
]
D_RIGHT = legs3(D_RIGHT_TOP,
    ["....KRRKRRK.....", "....KRRKRRK.....", "...KKKKKKKKK...."],
    ["....KKKKRRK.....", "........KRRK....", "........KKKK...."],
    ["....KRRKKKK.....", "....KRRK........", "....KKKK........"])

# =====================================================================================
# MORCEGO e FANTASMA — desenhados proceduralmente (polígonos sem suavização + contorno automático)
# =====================================================================================
from PIL import ImageDraw


def outline(img, color):
    """Adiciona contorno de 1 px (vizinhança-4) ao redor dos pixels opacos."""
    w, h = img.size
    src = img.copy()
    for y in range(h):
        for x in range(w):
            if src.getpixel((x, y))[3] == 0:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < w and 0 <= ny < h and src.getpixel((nx, ny))[3] > 0:
                        img.putpixel((x, y), color)
                        break
    return img


def poly(img, pts, color):
    layer = Image.new("L", img.size, 0)
    ImageDraw.Draw(layer).polygon(pts, fill=255)
    for y in range(img.height):
        for x in range(img.width):
            if layer.getpixel((x, y)):
                img.putpixel((x, y), color)


def px(img, pts, color):
    for (x, y) in pts:
        if 0 <= x < img.width and 0 <= y < img.height:
            img.putpixel((x, y), color)


# ---------- MORCEGO ----------
BV = rgb("#7b2cbf")      # violeta principal
BL = rgb("#c77dff")      # núcleo claro
BD = rgb("#4a1a78")      # sombra
BK = rgb("#16062b")      # contorno
BR = rgb("#ff1a1a")      # olhos
BW = rgb("#f1faee")      # presas

# wing_up: 0 = asas para cima, 1 = abertas, 2 = para baixo
def _bat_wings(img, wing):
    if wing == 0:
        L = [(5, 9), (4, 5), (1, 1), (1, 6), (3, 8), (3, 11)]
    elif wing == 1:
        L = [(5, 8), (4, 6), (0, 4), (1, 8), (3, 9), (3, 11)]
    else:
        L = [(5, 7), (4, 8), (1, 11), (1, 14), (3, 12), (4, 12)]
    R = [(15 - x, y) for x, y in L]
    poly(img, L, BV)
    poly(img, R, BV)
    # nervuras de sombra
    for (a, b) in ((L[1], L[2]),):
        pass


def bat_front(wing):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    _bat_wings(img, wing)
    # corpo
    poly(img, [(6, 4), (9, 4), (10, 6), (10, 11), (9, 12), (6, 12), (5, 11), (5, 6)], BL)
    px(img, [(5, 8), (5, 9), (5, 10), (6, 11), (6, 10)], BD)
    px(img, [(10, 8), (10, 9), (10, 10), (9, 11), (9, 10)], BD)
    # orelhas
    px(img, [(5, 2), (5, 3), (6, 3), (10, 2), (10, 3), (9, 3)], BV)
    # rosto
    px(img, [(6, 6), (9, 6)], BR)
    px(img, [(6, 8), (9, 8)], BW)
    px(img, [(7, 7), (8, 7)], BD)
    return outline(img, BK)


def bat_back(wing):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    _bat_wings(img, wing)
    poly(img, [(6, 4), (9, 4), (10, 6), (10, 11), (9, 12), (6, 12), (5, 11), (5, 6)], BV)
    px(img, [(5, 2), (5, 3), (6, 3), (10, 2), (10, 3), (9, 3)], BV)
    px(img, [(7, 6), (8, 6), (7, 7), (8, 7), (7, 8), (8, 8), (7, 9), (8, 9)], BD)
    px(img, [(7, 5), (8, 5)], BL)
    return outline(img, BK)


def bat_side(wing):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    # asa única (a mais próxima), que bate: cima / meio / baixo
    if wing == 0:
        W = [(8, 8), (6, 5), (2, 0), (3, 6), (5, 9), (6, 11)]
    elif wing == 1:
        W = [(8, 8), (5, 7), (0, 6), (2, 10), (5, 11), (7, 11)]
    else:
        W = [(8, 8), (6, 10), (2, 15), (4, 11), (6, 12), (7, 12)]
    poly(img, W, BD)
    # corpo + cabeça virados para a direita
    poly(img, [(6, 6), (11, 6), (13, 8), (13, 10), (11, 12), (7, 12), (5, 10), (5, 8)], BL)
    px(img, [(9, 4), (10, 4), (9, 5), (10, 5), (11, 5)], BV)       # orelha
    px(img, [(11, 8)], BR)                                          # olho
    px(img, [(12, 10)], BW)                                         # presa
    px(img, [(5, 10), (6, 11), (7, 11)], BV)                        # cauda/ventre
    return outline(img, BK)


BAT = {
    "DOWN": [bat_front(w) for w in (0, 1, 2)],
    "UP": [bat_back(w) for w in (0, 1, 2)],
    "RIGHT": [bat_side(w) for w in (0, 1, 2)],
}

# ---------- FANTASMA ----------
GC = rgb("#00b4d8")
GL = rgb("#90e0ef")
GH = rgb("#d8f6ff")
GD = rgb("#0087a8")
GK = rgb("#04465c")
GW = rgb("#ffffff")
G_HALF = [0, 3, 4, 5, 6, 6, 6, 6, 6, 6, 6, 6, 6]   # meia-largura por linha (y = 1..12)


def ghost_body(frame, shift=0):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(1, 12):
        hw = G_HALF[y]
        for x in range(8 - hw, 8 + hw):
            img.putpixel((x, y), GC)
    # barra ondulada (3 frames diferentes)
    for x in range(2, 14):
        depth = [(3, 1, 0, 2), (2, 0, 1, 3), (0, 2, 3, 1)][frame][(x + shift) % 4]
        for y in range(12, 12 + depth + 1):
            img.putpixel((x, y), GC)
    # luz no topo-esquerdo, sombra embaixo-direita
    for y in range(1, 16):
        for x in range(16):
            p = img.getpixel((x, y))
            if p[3] == 0:
                continue
            if (x + y) < 11 and y < 8:
                img.putpixel((x, y), GL)
            elif (x + y) > 19 or x > 11:
                img.putpixel((x, y), GD)
    px(img, [(4, 3), (5, 2), (6, 2)], GH)
    return img


def ghost_front(frame):
    img = ghost_body(frame)
    for ex in (4, 9):
        px(img, [(ex, 4), (ex + 1, 4), (ex, 5), (ex + 1, 5), (ex, 6), (ex + 1, 6)], GW)
        px(img, [(ex, 6), (ex + 1, 6)], GK)
    px(img, [(7, 9), (8, 9), (7, 10), (8, 10)], GK)
    # braços fantasmagóricos
    px(img, [(1, 8 + (frame % 2)), (14, 8 + ((frame + 1) % 2))], GL)
    return outline(img, GK)


def ghost_back(frame):
    img = ghost_body(frame, 2)
    px(img, [(6, 6), (7, 7), (8, 8), (9, 9)], GD)
    px(img, [(9, 6), (8, 7), (7, 8), (6, 9)], GD)
    px(img, [(1, 8 + (frame % 2)), (14, 8 + ((frame + 1) % 2))], GL)
    return outline(img, GK)


def ghost_side(frame):
    img = ghost_body(frame, 1)
    # cauda esvoaçante para trás (esquerda)
    px(img, [(1, 11), (0, 12), (1, 12), (0, 13 + (frame % 2))], GC)
    for ex in (8, 11):
        px(img, [(ex, 4), (ex + 1, 4), (ex, 5), (ex + 1, 5), (ex, 6), (ex + 1, 6)], GW)
        px(img, [(ex + 1, 6), (ex + 1, 5)], GK)
    px(img, [(11, 9), (12, 9)], GK)
    px(img, [(12, 8 + (frame % 2))], GL)
    return outline(img, GK)


GHOST = {
    "DOWN": [ghost_front(f) for f in range(3)],
    "UP": [ghost_back(f) for f in range(3)],
    "RIGHT": [ghost_side(f) for f in range(3)],
}

# =====================================================================================
# BOLA DE FOGO — projétil do Demônio (3 frames de tremulação; não depende da direção)
# =====================================================================================
FO = rgb("#ff6b00"); FY = rgb("#ffd60a"); FW = rgb("#fff3b0"); FR = rgb("#d90429"); FK = rgb("#3a0a05")


def fireball(frame):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    spikes = [[(3, 7), (12, 8), (7, 2), (8, 13)], [(4, 4), (11, 11), (11, 4), (4, 11)], [(2, 8), (13, 7), (8, 3), (7, 12)]][frame]
    poly(img, [(5, 5), (10, 5), (11, 7), (11, 9), (10, 11), (5, 11), (4, 9), (4, 7)], FR)
    px(img, spikes, FR)
    poly(img, [(6, 6), (9, 6), (10, 8), (9, 10), (6, 10), (5, 8)], FO)
    poly(img, [(7, 7), (8, 7), (9, 8), (8, 9), (7, 9)], FY)
    px(img, [(7, 8), (8, 8)], FW)
    return outline(img, FK)


def save_single(name, frames):
    sheet = Image.new("RGBA", (16 * len(frames), 16), (0, 0, 0, 0))
    for i, f in enumerate(frames):
        sheet.paste(f, (16 * i, 0))
    os.makedirs(OUT, exist_ok=True)
    sheet.save(os.path.join(OUT, name + ".png"))
    remember(name, sheet)
    return sheet


if __name__ == "__main__":
    paladino = save_sheet("paladino", {"DOWN": mk(P_DOWN, PAL_P), "RIGHT": mk(P_RIGHT, PAL_P), "UP": mk(P_UP, PAL_P)})
    demonio = save_sheet("demonio", {"DOWN": mk(D_DOWN, PAL_D), "RIGHT": mk(D_RIGHT, PAL_D), "UP": mk(D_UP, PAL_D)})
    morcego = save_sheet("morcego", dict(BAT))
    fantasma = save_sheet("fantasma", dict(GHOST))
    fogo = save_single("bola_de_fogo", [fireball(i) for i in range(3)])

    # contact sheet de conferência (não vai para o jogo)
    if os.environ.get("PREVIEW"):
        sheets = [paladino, demonio, morcego, fantasma]
        K = 6
        W = sum(s.width for s in sheets) * K + 20 * (len(sheets) + 1)
        Hh = 64 * K + 40 + 16 * K
        bg = Image.new("RGBA", (W, Hh), (46, 40, 58, 255))
        x = 20
        for s in sheets:
            bg.alpha_composite(s.resize((s.width * K, s.height * K), Image.NEAREST), (x, 20))
            x += s.width * K + 20
        bg.alpha_composite(fogo.resize((fogo.width * K, fogo.height * K), Image.NEAREST), (20, 64 * K + 30))
        bg.save("/tmp/work/prev_all.png")
    write_java_data()
    print("sprites gerados em", os.path.normpath(OUT))
    print("dados embutidos em", os.path.normpath(JAVA_DATA))
