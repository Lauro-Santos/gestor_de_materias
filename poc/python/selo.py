"""Aplica o selo de protocolo como anotação /Stamp vetorial, por atualização incremental.

Uso: python selo.py <entrada.pdf> <saida.pdf>

Especificação comum às implementações Python e Java (ver poc/README.md):
- selo de 75 x 15 mm, anotação /Stamp com aparência própria (/AP /N), flags Print + Locked;
- todas as páginas; canto superior direito visual, margem de 10 mm;
- na página 2 o selo é girado 90 graus e encostado na margem direita (teste de rotação);
- posição calculada em coordenadas visuais, considerando /CropBox e /Rotate da página;
- o arquivo original não é reescrito: os objetos novos são anexados ao final.
"""

from __future__ import annotations

import io
import sys
import uuid
from datetime import datetime, timezone
from pathlib import Path

from pyhanko.pdf_utils import generic
from pyhanko.pdf_utils.generic import NameObject as N
from pyhanko.pdf_utils.incremental_writer import IncrementalPdfFileWriter

MM = 72 / 25.4
LARGURA = 75 * MM
ALTURA = 15 * MM
MARGEM = 10 * MM
LINHAS = (
    "CÂMARA MUNICIPAL DE TESTE",
    "PROTOCOLO GERAL Nº 001/2026 - PL 001/2026",
    "15/12/2026 13:00",
)


def _num(v: float) -> generic.FloatObject:
    return generic.FloatObject(round(v, 4))


def _arr(*vals: float) -> generic.ArrayObject:
    return generic.ArrayObject([_num(v) for v in vals])


def _texto_pdf(s: str) -> str:
    """String literal PDF em WinAnsi (cp1252) com escapes."""
    b = s.encode("cp1252")
    out = []
    for byte in b:
        ch = chr(byte)
        if ch in "()\\":
            out.append("\\" + ch)
        elif byte < 32 or byte > 126:
            out.append(f"\\{byte:03o}")
        else:
            out.append(ch)
    return "(" + "".join(out) + ")"


def conteudo_aparencia() -> bytes:
    return "\n".join(
        [
            "q",
            "0.1 0.2 0.5 RG 0.8 w",
            f"0.4 0.4 {LARGURA - 0.8:.3f} {ALTURA - 0.8:.3f} re S",
            "0.1 0.2 0.5 rg",
            "BT /Helv 7.5 Tf 11 TL",
            f"5 {ALTURA - 12:.3f} Td",
            *(f"{_texto_pdf(linha)} Tj T*" for linha in LINHAS),
            "ET",
            "Q",
        ]
    ).encode("latin-1")


def _herdado(pagina: generic.DictionaryObject, chave: str):
    no = pagina
    while no is not None:
        if chave in no:
            return no[chave]
        no = no.get("/Parent")
        no = no.get_object() if no is not None else None
    return None


def visual_para_usuario(u: float, v: float, w: float, h: float, rot: int) -> tuple[float, float]:
    """Converte coordenadas visuais (como exibidas) para espaço de usuário relativo à CropBox."""
    if rot == 0:
        return u, v
    if rot == 90:
        return w - v, u
    if rot == 180:
        return w - u, h - v
    if rot == 270:
        return v, h - u
    raise ValueError(rot)


def calcular_rect(caixa, rot_pagina: int, rot_selo: int):
    """Retorna (Rect em espaço de usuário, ângulo da /Matrix)."""
    x0, y0, x1, y1 = caixa
    w, h = x1 - x0, y1 - y0
    vis_w, vis_h = (h, w) if rot_pagina in (90, 270) else (w, h)
    # dimensões visuais do selo
    sw, sh = (ALTURA, LARGURA) if rot_selo in (90, 270) else (LARGURA, ALTURA)
    u1 = vis_w - MARGEM
    u0 = u1 - sw
    v1 = vis_h - MARGEM
    v0 = v1 - sh
    cantos = [visual_para_usuario(u, v, w, h, rot_pagina) for u in (u0, u1) for v in (v0, v1)]
    xs = [c[0] + x0 for c in cantos]
    ys = [c[1] + y0 for c in cantos]
    # o leitor gira a página no sentido horário; a aparência gira no anti-horário para compensar
    angulo = (rot_pagina + rot_selo) % 360
    return (min(xs), min(ys), max(xs), max(ys)), angulo


def _matriz(angulo: int) -> generic.ArrayObject:
    return {
        0: _arr(1, 0, 0, 1, 0, 0),
        90: _arr(0, 1, -1, 0, 0, 0),
        180: _arr(-1, 0, 0, -1, 0, 0),
        270: _arr(0, -1, 1, 0, 0, 0),
    }[angulo]


def aplicar_selo(dados: bytes, rotacoes: dict[int, int] | None = None) -> bytes:
    rotacoes = rotacoes if rotacoes is not None else {1: 90}
    w = IncrementalPdfFileWriter(io.BytesIO(dados))
    fonte = w.add_object(
        generic.DictionaryObject(
            {
                N("/Type"): N("/Font"),
                N("/Subtype"): N("/Type1"),
                N("/BaseFont"): N("/Helvetica"),
                N("/Encoding"): N("/WinAnsiEncoding"),
            }
        )
    )
    agora = generic.pdf_date(datetime.now(timezone.utc))
    total = int(w.root["/Pages"]["/Count"])
    for i in range(total):
        page_ref, _ = w.find_page_for_modification(i)
        pagina = page_ref.get_object()
        caixa = [float(v) for v in (_herdado(pagina, "/CropBox") or _herdado(pagina, "/MediaBox"))]
        rot_pagina = int(_herdado(pagina, "/Rotate") or 0) % 360
        rect, angulo = calcular_rect(caixa, rot_pagina, rotacoes.get(i, 0))

        ap = generic.StreamObject(
            {
                N("/Type"): N("/XObject"),
                N("/Subtype"): N("/Form"),
                N("/BBox"): _arr(0, 0, LARGURA, ALTURA),
                N("/Matrix"): _matriz(angulo),
                N("/Resources"): generic.DictionaryObject(
                    {N("/Font"): generic.DictionaryObject({N("/Helv"): fonte})}
                ),
            },
            stream_data=conteudo_aparencia(),
        )
        ap.compress()
        anot = generic.DictionaryObject(
            {
                N("/Type"): N("/Annot"),
                N("/Subtype"): N("/Stamp"),
                N("/Rect"): _arr(*rect),
                N("/F"): generic.NumberObject(4 | 128),  # Print | Locked
                N("/Name"): N("/ProtocoloCamara"),
                N("/NM"): generic.TextStringObject(f"protocolo-{uuid.uuid4().hex}"),
                N("/Contents"): generic.TextStringObject(" | ".join(LINHAS)),
                N("/M"): generic.TextStringObject(agora),
                N("/P"): page_ref,
                N("/AP"): generic.DictionaryObject({N("/N"): w.add_object(ap)}),
            }
        )
        anot_ref = w.add_object(anot)

        bruto = pagina.raw_get("/Annots") if "/Annots" in pagina else None
        if isinstance(bruto, generic.IndirectObject):
            arr = bruto.get_object()
            arr.append(anot_ref)
            w.update_container(arr)
        else:
            arr = generic.ArrayObject(list(bruto) if bruto is not None else [])
            arr.append(anot_ref)
            pagina[N("/Annots")] = arr
            w.update_container(pagina)

    out = io.BytesIO()
    w.write(out)
    return out.getvalue()


if __name__ == "__main__":
    entrada, saida = Path(sys.argv[1]), Path(sys.argv[2])
    saida.parent.mkdir(parents=True, exist_ok=True)
    saida.write_bytes(aplicar_selo(entrada.read_bytes()))
    print(saida)
