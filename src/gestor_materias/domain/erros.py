"""Exceções do domínio."""


class ErroDeDominio(Exception):
    """Violação de uma regra de negócio."""


class NumeroOcupado(ErroDeDominio):
    """O número já está vigente ou reservado no mesmo escopo."""


class NumeroInvalido(ErroDeDominio):
    """Número fora do intervalo permitido."""


class TransicaoInvalida(ErroDeDominio):
    """Operação incompatível com o estado atual da atribuição."""


class AtribuicaoInexistente(ErroDeDominio):
    """Atribuição não pertence a esta sequência."""


class MotivoObrigatorio(ErroDeDominio):
    """Operação exige justificativa."""


class InvarianteViolada(ErroDeDominio):
    """Dados reconstituídos são inconsistentes."""
