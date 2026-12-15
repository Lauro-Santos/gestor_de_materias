"""Formato oficial número/ano, com sigla do tipo quando aplicável (§2).

Quantidade de dígitos (zeros à esquerda) é REFERÊNCIA: o exemplo do documento
mestre usa ``PL 001-2026``; o valor deve virar configuração institucional.
"""

from __future__ import annotations


def formatar_numero(numero: int, exercicio: int, sigla: str | None = None, digitos: int = 3) -> str:
    if numero < 1:
        raise ValueError("número deve ser positivo")
    if digitos < 1:
        raise ValueError("dígitos deve ser positivo")
    base = f"{numero:0{digitos}d}/{exercicio}"
    sigla = (sigla or "").strip()
    return f"{sigla} {base}" if sigla else base
