"""Numeração de protocolos (documento mestre, §2).

Cada ``Sequencia`` é o agregado de um escopo de numeração:

* protocolo geral: um escopo por exercício (ano);
* matéria: um escopo por tipo de matéria e exercício.

Como o exercício faz parte do escopo, a reinicialização anual é estrutural:
um exercício novo é uma sequência nova, e as anteriores não mudam.

Regras aprovadas aplicadas aqui:

* nunca há dois números vigentes (ou reservados) iguais no mesmo escopo;
* o contador automático não retrocede e nunca preenche lacunas;
* cancelamento/correção libera o número, que só volta a ser usado por
  atribuição manual com justificativa (a permissão é verificada na camada
  de aplicação, não aqui);
* cada atribuição guarda vínculo histórico com a matéria.

Decisões de referência (ver docs, §19):

* ``maior_atribuido`` só avança na confirmação. Uma reserva descartada antes
  de confirmar não chegou a ser atribuída; se ainda era o maior número em
  uso, o próximo automático volta a ser ela. Se outro número maior já tiver
  sido confirmado, ela vira lacuna, preenchível somente por reutilização
  manual.
* Atribuição manual acima do maior número é permitida (com justificativa) e,
  ao ser confirmada, eleva o limite inferior da sequência automática.
"""

from __future__ import annotations

import uuid
from dataclasses import dataclass, field
from datetime import datetime
from enum import Enum
from typing import Iterable

from .erros import (
    AtribuicaoInexistente,
    InvarianteViolada,
    MotivoObrigatorio,
    NumeroInvalido,
    NumeroOcupado,
    TransicaoInvalida,
)


class EstadoAtribuicao(Enum):
    RESERVADA = "reservada"
    VIGENTE = "vigente"
    LIBERADA = "liberada"
    """Foi vigente e deixou de ser (cancelamento ou correção)."""
    DESCARTADA = "descartada"
    """Reserva abandonada antes da confirmação; nunca foi vigente."""

    @property
    def ocupa_numero(self) -> bool:
        return self in (EstadoAtribuicao.RESERVADA, EstadoAtribuicao.VIGENTE)


class OrigemAtribuicao(Enum):
    AUTOMATICA = "automatica"
    MANUAL = "manual"


@dataclass(frozen=True)
class Escopo:
    """Escopo de numeração. ``tipo_id`` ``None`` indica o protocolo geral."""

    exercicio: int
    tipo_id: str | None = None

    def __post_init__(self) -> None:
        if not 1900 <= self.exercicio <= 9999:
            raise ValueError(f"exercício inválido: {self.exercicio}")
        if self.tipo_id is not None and not self.tipo_id.strip():
            raise ValueError("tipo_id vazio; use None para o protocolo geral")

    @classmethod
    def geral(cls, exercicio: int) -> Escopo:
        return cls(exercicio)

    @classmethod
    def materia(cls, exercicio: int, tipo_id: str) -> Escopo:
        return cls(exercicio, tipo_id)

    @property
    def e_geral(self) -> bool:
        return self.tipo_id is None


@dataclass
class Atribuicao:
    """Vínculo histórico entre um número e uma matéria.

    Os campos são alterados apenas pela ``Sequencia`` que a contém.
    """

    id: str
    escopo: Escopo
    numero: int
    materia_id: str
    origem: OrigemAtribuicao
    estado: EstadoAtribuicao
    reservada_em: datetime
    motivo: str | None = None
    confirmada_em: datetime | None = None
    encerrada_em: datetime | None = None
    motivo_encerramento: str | None = None


def _exigir_utc(momento: datetime) -> None:
    if momento.tzinfo is None or momento.utcoffset() is None:
        raise ValueError("datas reais devem ter fuso horário (use UTC)")


def _exigir_motivo(motivo: str | None) -> str:
    if motivo is None or not motivo.strip():
        raise MotivoObrigatorio("informe a justificativa")
    return motivo.strip()


@dataclass
class Sequencia:
    escopo: Escopo
    maior_atribuido: int = 0
    _atribuicoes: list[Atribuicao] = field(default_factory=list, repr=False)

    def __post_init__(self) -> None:
        self._validar_invariantes()

    # ------------------------------------------------------------------ consulta

    @property
    def atribuicoes(self) -> tuple[Atribuicao, ...]:
        return tuple(self._atribuicoes)

    def proximo_automatico(self) -> int:
        """Próximo número automático: nunca abaixo do maior já usado."""
        em_uso = [a.numero for a in self._atribuicoes if a.estado.ocupa_numero]
        return max([self.maior_atribuido, *em_uso]) + 1

    def ocupante(self, numero: int) -> Atribuicao | None:
        for a in self._atribuicoes:
            if a.numero == numero and a.estado.ocupa_numero:
                return a
        return None

    def vigente_da_materia(self, materia_id: str) -> Atribuicao | None:
        return self._da_materia(materia_id, EstadoAtribuicao.VIGENTE)

    def numeros_livres_para_reuso(self) -> list[int]:
        """Números até o maior atribuído que não estão em uso.

        Inclui números liberados e lacunas; só podem ser usados por
        atribuição manual autorizada.
        """
        ocupados = {a.numero for a in self._atribuicoes if a.estado.ocupa_numero}
        return [n for n in range(1, self.maior_atribuido + 1) if n not in ocupados]

    def historico(self, numero: int) -> list[Atribuicao]:
        return [a for a in self._atribuicoes if a.numero == numero]

    # ------------------------------------------------------------------ comandos

    def reservar_automatico(self, materia_id: str, em: datetime) -> Atribuicao:
        return self._reservar(
            self.proximo_automatico(), materia_id, OrigemAtribuicao.AUTOMATICA, None, em
        )

    def reservar_manual(
        self, numero: int, materia_id: str, motivo: str, em: datetime
    ) -> Atribuicao:
        """Reutilização ou correção de número, sempre justificada."""
        return self._reservar(
            numero, materia_id, OrigemAtribuicao.MANUAL, _exigir_motivo(motivo), em
        )

    def confirmar(self, atribuicao_id: str, em: datetime) -> Atribuicao:
        _exigir_utc(em)
        a = self._obter(atribuicao_id)
        if a.estado is not EstadoAtribuicao.RESERVADA:
            raise TransicaoInvalida(f"só reservas podem ser confirmadas ({a.estado.value})")
        if self.vigente_da_materia(a.materia_id) is not None:
            raise TransicaoInvalida(
                "a matéria já tem número vigente neste escopo; libere-o antes"
            )
        a.estado = EstadoAtribuicao.VIGENTE
        a.confirmada_em = em
        self.maior_atribuido = max(self.maior_atribuido, a.numero)
        return a

    def descartar_reserva(
        self, atribuicao_id: str, em: datetime, motivo: str = "reserva não consolidada"
    ) -> Atribuicao:
        _exigir_utc(em)
        a = self._obter(atribuicao_id)
        if a.estado is not EstadoAtribuicao.RESERVADA:
            raise TransicaoInvalida(f"só reservas podem ser descartadas ({a.estado.value})")
        a.estado = EstadoAtribuicao.DESCARTADA
        a.encerrada_em = em
        a.motivo_encerramento = _exigir_motivo(motivo)
        return a

    def liberar(self, atribuicao_id: str, motivo: str, em: datetime) -> Atribuicao:
        """Libera número vigente (cancelamento ou correção). Contador não retrocede."""
        _exigir_utc(em)
        motivo = _exigir_motivo(motivo)
        a = self._obter(atribuicao_id)
        if a.estado is not EstadoAtribuicao.VIGENTE:
            raise TransicaoInvalida(f"só números vigentes podem ser liberados ({a.estado.value})")
        a.estado = EstadoAtribuicao.LIBERADA
        a.encerrada_em = em
        a.motivo_encerramento = motivo
        return a

    # ------------------------------------------------------------------ internos

    def _reservar(
        self,
        numero: int,
        materia_id: str,
        origem: OrigemAtribuicao,
        motivo: str | None,
        em: datetime,
    ) -> Atribuicao:
        _exigir_utc(em)
        if not materia_id or not materia_id.strip():
            raise ValueError("materia_id obrigatório")
        if isinstance(numero, bool) or not isinstance(numero, int) or numero < 1:
            raise NumeroInvalido(f"número deve ser inteiro positivo: {numero!r}")
        if (ocupante := self.ocupante(numero)) is not None:
            raise NumeroOcupado(
                f"número {numero} já está {ocupante.estado.value} em {self.escopo}"
            )
        if self._da_materia(materia_id, EstadoAtribuicao.RESERVADA) is not None:
            raise TransicaoInvalida("a matéria já tem reserva pendente neste escopo")
        a = Atribuicao(
            id=uuid.uuid4().hex,
            escopo=self.escopo,
            numero=numero,
            materia_id=materia_id,
            origem=origem,
            estado=EstadoAtribuicao.RESERVADA,
            reservada_em=em,
            motivo=motivo,
        )
        self._atribuicoes.append(a)
        return a

    def _obter(self, atribuicao_id: str) -> Atribuicao:
        for a in self._atribuicoes:
            if a.id == atribuicao_id:
                return a
        raise AtribuicaoInexistente(atribuicao_id)

    def _da_materia(self, materia_id: str, estado: EstadoAtribuicao) -> Atribuicao | None:
        for a in self._atribuicoes:
            if a.materia_id == materia_id and a.estado is estado:
                return a
        return None

    def _validar_invariantes(self) -> None:
        if self.maior_atribuido < 0:
            raise InvarianteViolada("maior_atribuido negativo")
        ids: set[str] = set()
        ocupados: set[int] = set()
        por_materia: set[tuple[str, EstadoAtribuicao]] = set()
        maior_confirmado = 0
        for a in self._atribuicoes:
            if a.escopo != self.escopo:
                raise InvarianteViolada(f"atribuição {a.id} de outro escopo")
            if a.id in ids:
                raise InvarianteViolada(f"atribuição repetida: {a.id}")
            ids.add(a.id)
            if a.estado.ocupa_numero:
                if a.numero in ocupados:
                    raise InvarianteViolada(f"número {a.numero} duplicado em {self.escopo}")
                ocupados.add(a.numero)
                chave = (a.materia_id, a.estado)
                if chave in por_materia:
                    raise InvarianteViolada(
                        f"matéria {a.materia_id} com mais de uma atribuição {a.estado.value}"
                    )
                por_materia.add(chave)
            if a.confirmada_em is not None:
                maior_confirmado = max(maior_confirmado, a.numero)
        if maior_confirmado > self.maior_atribuido:
            raise InvarianteViolada(
                f"maior_atribuido {self.maior_atribuido} abaixo de número já confirmado "
                f"{maior_confirmado}"
            )

    @classmethod
    def reconstituir(
        cls, escopo: Escopo, maior_atribuido: int, atribuicoes: Iterable[Atribuicao]
    ) -> Sequencia:
        """Recria o agregado a partir da persistência, validando invariantes."""
        return cls(escopo, maior_atribuido, list(atribuicoes))
