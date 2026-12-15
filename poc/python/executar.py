"""Executa a prova de conceito completa e gera o relatório.

Uso: python executar.py <pasta_amostras> <pasta_saida> [raiz.pem]

Para cada PDF da pasta de amostras:
  1. aplica o selo com Python (pyHanko) e com Java (PDFBox);
  2. confere se o original foi preservado byte a byte como prefixo;
  3. valida as assinaturas antes e depois com pyHanko e com DSS (validação cruzada);
  4. renderiza em modo impressão (PDFium) e confere se o selo aparece em todas as páginas.
"""

from __future__ import annotations

import io
import json
import subprocess
import sys
from pathlib import Path

import pypdfium2 as pdfium

sys.path.insert(0, str(Path(__file__).parent))
from selo import aplicar_selo  # noqa: E402
from validar import validar_assinaturas  # noqa: E402

RAIZ_POC = Path(__file__).resolve().parents[1]
JAVA = RAIZ_POC / "java/build/install/poc-selo-java/bin/poc-selo-java"


def _java(*args: str) -> str:
    r = subprocess.run([str(JAVA), *args], capture_output=True, text=True)
    if r.returncode != 0:
        raise RuntimeError(r.stderr[-2000:])
    return r.stdout


def selar(impl: str, entrada: Path, saida: Path) -> str | None:
    saida.parent.mkdir(parents=True, exist_ok=True)
    try:
        if impl == "python":
            saida.write_bytes(aplicar_selo(entrada.read_bytes()))
        else:
            _java("selar", str(entrada), str(saida))
        return None
    except Exception as e:
        return f"{type(e).__name__}: {str(e)[:300]}"


def dss(raiz: Path | None, arquivos: list[Path]) -> dict:
    saida = _java("validar", str(raiz) if raiz else "-", *map(str, arquivos))
    return json.loads(saida)


def selo_visivel_na_impressao(original: Path, selado: Path) -> list[bool]:
    """Para cada página, True se a renderização de impressão mudou após o selo."""
    a, b = pdfium.PdfDocument(str(original)), pdfium.PdfDocument(str(selado))
    resultado = []
    for i in range(len(b)):
        ia = a[i].render(scale=1, draw_annots=True, optimize_mode="print").to_pil().convert("L")
        ib = b[i].render(scale=1, draw_annots=True, optimize_mode="print").to_pil().convert("L")
        diff = sum(1 for x, y in zip(ia.getdata(), ib.getdata()) if abs(x - y) > 40)
        resultado.append(diff > 200)
    return resultado


def _resumo_pyhanko(itens: list[dict]) -> str:
    if not itens:
        return "sem assinatura"
    partes = []
    for it in itens:
        if "erro" in it:
            partes.append(f"{it['campo']}: ERRO")
        else:
            ok = "íntegra" if it["intacta"] and it["valida"] else "QUEBRADA"
            partes.append(f"{it['campo']}: {ok}, {it['modificacao']}, docmdp_ok={it['docmdp_ok']}")
    return "<br>".join(partes)


def _resumo_dss(itens: list[dict] | dict) -> str:
    if isinstance(itens, dict):
        return "ERRO: " + itens.get("erro", "")[:120]
    if not itens:
        return "sem assinatura"
    partes = []
    for it in itens:
        integ = "íntegra" if it["integridade_ok"] == "true" else "QUEBRADA"
        alertas = []
        if it["alteracoes_indefinidas"]:
            alertas.append("alterações indefinidas")
        if "DocMDP" in it["avisos"] or "DocMDP" in it["erros"]:
            alertas.append("viola DocMDP")
        if it["paginas_com_diferenca_visual"] not in ("[]", ""):
            alertas.append("diferença visual")
        houve_alteracao = any(
            it[k] for k in ("alteracoes_anotacao", "alteracoes_assinatura_ou_formulario", "alteracoes_indefinidas")
        )
        if not alertas:
            alertas.append("só anotações/campos" if houve_alteracao else "sem alterações posteriores")
        partes.append(f"{it['campo']}: {integ}, {it['indicacao']} ({', '.join(alertas)})")
    return "<br>".join(partes)


def executar(amostras: Path, saida: Path, raiz: Path | None) -> dict:
    pdfs = sorted(amostras.glob("*.pdf"))
    resultados: dict = {}
    selados: dict[tuple[str, str], Path] = {}
    for impl in ("python", "java"):
        for pdf in pdfs:
            destino = saida / impl / pdf.name
            erro = selar(impl, pdf, destino)
            r = resultados.setdefault(pdf.name, {}).setdefault(impl, {})
            if erro:
                r["erro_selo"] = erro
                continue
            selados[(pdf.name, impl)] = destino
            r["original_preservado"] = destino.read_bytes().startswith(pdf.read_bytes())
            r["pyhanko"] = validar_assinaturas(destino.read_bytes(), raiz)
            r["impressao_paginas_com_selo"] = selo_visivel_na_impressao(pdf, destino)
        for pdf in pdfs:
            resultados[pdf.name].setdefault("antes_pyhanko", validar_assinaturas(pdf.read_bytes(), raiz))

    validacoes = dss(raiz, list(pdfs) + list(selados.values()))
    for pdf in pdfs:
        resultados[pdf.name]["antes_dss"] = validacoes.get(str(pdf))
    for (nome, impl), caminho in selados.items():
        resultados[nome][impl]["dss"] = validacoes.get(str(caminho))
    return resultados


def relatorio_md(resultados: dict) -> str:
    linhas = [
        "| Amostra | Impl. | Original preservado | Selo na impressão (páginas) | pyHanko depois | DSS depois |",
        "|---|---|---|---|---|---|",
    ]
    for nome, r in resultados.items():
        for impl in ("python", "java"):
            x = r[impl]
            if "erro_selo" in x:
                linhas.append(f"| {nome} | {impl} | ERRO: {x['erro_selo']} | | | |")
                continue
            pags = x["impressao_paginas_com_selo"]
            linhas.append(
                f"| {nome} | {impl} | {'sim' if x['original_preservado'] else 'NÃO'} "
                f"| {sum(pags)}/{len(pags)} | {_resumo_pyhanko(x['pyhanko'])} | {_resumo_dss(x['dss'])} |"
            )
    linhas += ["", "Antes do selo:", "", "| Amostra | pyHanko | DSS |", "|---|---|---|"]
    for nome, r in resultados.items():
        linhas.append(f"| {nome} | {_resumo_pyhanko(r['antes_pyhanko'])} | {_resumo_dss(r['antes_dss'])} |")
    return "\n".join(linhas) + "\n"


if __name__ == "__main__":
    amostras, saida = Path(sys.argv[1]), Path(sys.argv[2])
    raiz = Path(sys.argv[3]) if len(sys.argv) > 3 else None
    res = executar(amostras, saida, raiz)
    saida.mkdir(parents=True, exist_ok=True)
    (saida / "resultados.json").write_text(json.dumps(res, ensure_ascii=False, indent=2), encoding="utf-8")
    (saida / "resultados.md").write_text(relatorio_md(res), encoding="utf-8")
    print(relatorio_md(res))
