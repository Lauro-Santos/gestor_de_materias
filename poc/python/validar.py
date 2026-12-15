"""Valida assinaturas antes/depois do selo e resume o resultado em JSON.

Uso: python validar.py <original.pdf> <selado.pdf> [raiz.pem]

Para cada assinatura do PDF selado, informa integridade criptográfica,
confiança na cadeia (se a raiz for informada), cobertura, nível de modificação
detectado pela análise de diferenças do pyHanko e conformidade DocMDP.
Também confere se os bytes do original foram preservados como prefixo.
"""

from __future__ import annotations

import io
import json
import sys
from pathlib import Path

from pyhanko.keys import load_cert_from_pemder
from pyhanko.pdf_utils.reader import PdfFileReader
from pyhanko.sign.diff_analysis import DEFAULT_DIFF_POLICY
from pyhanko.sign.validation import validate_pdf_signature
from pyhanko_certvalidator import ValidationContext


def _contexto(raiz: Path | None) -> ValidationContext:
    if raiz is None:
        return ValidationContext(allow_fetching=False)
    return ValidationContext(
        trust_roots=[load_cert_from_pemder(str(raiz))],
        allow_fetching=False,
        revocation_mode="soft-fail",
    )


def validar_assinaturas(dados: bytes, raiz: Path | None = None) -> list[dict]:
    leitor = PdfFileReader(io.BytesIO(dados), strict=False)
    resultado = []
    for sig in leitor.embedded_signatures:
        item: dict = {"campo": sig.field_name}
        try:
            st = validate_pdf_signature(
                sig, signer_validation_context=_contexto(raiz), diff_policy=DEFAULT_DIFF_POLICY
            )
            diff = st.diff_result
            item.update(
                intacta=st.intact,
                valida=st.valid,
                confiavel=st.trust_problem_indic is None,
                cobertura=st.coverage.name if st.coverage else None,
                modificacao=(
                    st.modification_level.name if st.modification_level is not None else None
                ),
                docmdp_ok=st.docmdp_ok,
                docmdp=sig.docmdp_level.name if sig.docmdp_level else None,
                diff_detalhe=None if diff is None or hasattr(diff, "modification_level") else str(diff),
                conclusao=st.bottom_line,
            )
        except Exception as e:  # registro de falha também é resultado
            item.update(erro=f"{type(e).__name__}: {e}")
        resultado.append(item)
    return resultado


def avaliar(original: Path, selado: Path, raiz: Path | None) -> dict:
    a, b = original.read_bytes(), selado.read_bytes()
    return {
        "arquivo": original.name,
        "original_preservado_como_prefixo": b.startswith(a),
        "bytes_adicionados": len(b) - len(a),
        "antes": validar_assinaturas(a, raiz),
        "depois": validar_assinaturas(b, raiz),
    }


if __name__ == "__main__":
    raiz = Path(sys.argv[3]) if len(sys.argv) > 3 else None
    print(json.dumps(avaliar(Path(sys.argv[1]), Path(sys.argv[2]), raiz), ensure_ascii=False, indent=2))
