from datetime import datetime, timezone

import pytest

from gestor_materias.domain.erros import (
    InvarianteViolada,
    MotivoObrigatorio,
    NumeroInvalido,
    NumeroOcupado,
    TransicaoInvalida,
)
from gestor_materias.domain.formatacao import formatar_numero
from gestor_materias.domain.numeracao import (
    Atribuicao,
    Escopo,
    EstadoAtribuicao,
    OrigemAtribuicao,
    Sequencia,
)

AGORA = datetime(2026, 12, 15, 13, 0, tzinfo=timezone.utc)


def protocolar(seq: Sequencia, materia_id: str) -> Atribuicao:
    a = seq.reservar_automatico(materia_id, AGORA)
    return seq.confirmar(a.id, AGORA)


# ------------------------------------------------------------------ AC01


def test_ac01_geral_avanca_e_cada_tipo_tem_sequencia_propria():
    geral = Sequencia(Escopo.geral(2026))
    pl = Sequencia(Escopo.materia(2026, "PL"))
    req = Sequencia(Escopo.materia(2026, "REQ"))

    for materia, seq_tipo in [("m1", pl), ("m2", req), ("m3", pl), ("m4", req), ("m5", req)]:
        protocolar(geral, materia)
        protocolar(seq_tipo, materia)

    assert [a.numero for a in geral.atribuicoes] == [1, 2, 3, 4, 5]
    assert [a.numero for a in pl.atribuicoes] == [1, 2]
    assert [a.numero for a in req.atribuicoes] == [1, 2, 3]


# ------------------------------------------------------------------ AC02


def test_ac02_virada_de_ano_reinicia_sem_alterar_historico():
    seq_2026 = Sequencia(Escopo.geral(2026))
    for m in ("a", "b", "c"):
        protocolar(seq_2026, m)
    snapshot = [(a.numero, a.estado) for a in seq_2026.atribuicoes]

    seq_2027 = Sequencia(Escopo.geral(2027))
    primeira = protocolar(seq_2027, "d")

    assert primeira.numero == 1
    assert [(a.numero, a.estado) for a in seq_2026.atribuicoes] == snapshot
    assert seq_2026.maior_atribuido == 3


# ------------------------------------------------------------------ AC03


def test_ac03_cancelar_preserva_historico_e_nao_retrocede_contador():
    seq = Sequencia(Escopo.geral(2026))
    protocolar(seq, "m1")
    m2 = protocolar(seq, "m2")
    protocolar(seq, "m3")

    seq.liberar(m2.id, "cancelamento", AGORA)

    assert m2.estado is EstadoAtribuicao.LIBERADA
    assert m2.motivo_encerramento == "cancelamento"
    assert seq.proximo_automatico() == 4, "lacuna não é preenchida automaticamente"
    assert seq.numeros_livres_para_reuso() == [2]


def test_ac03_reutilizacao_manual_exige_motivo_e_cria_novo_vinculo():
    seq = Sequencia(Escopo.geral(2026))
    protocolar(seq, "m1")
    antigo = protocolar(seq, "m2")
    seq.liberar(antigo.id, "cancelamento", AGORA)

    with pytest.raises(MotivoObrigatorio):
        seq.reservar_manual(2, "m9", "  ", AGORA)

    novo = seq.reservar_manual(2, "m9", "reutilização autorizada", AGORA)
    seq.confirmar(novo.id, AGORA)

    assert novo.id != antigo.id
    assert novo.origem is OrigemAtribuicao.MANUAL
    assert [(a.materia_id, a.estado) for a in seq.historico(2)] == [
        ("m2", EstadoAtribuicao.LIBERADA),
        ("m9", EstadoAtribuicao.VIGENTE),
    ]
    assert seq.proximo_automatico() == 3


# ------------------------------------------------------------------ unicidade


def test_nao_permite_numero_vigente_duplicado():
    seq = Sequencia(Escopo.geral(2026))
    protocolar(seq, "m1")
    with pytest.raises(NumeroOcupado):
        seq.reservar_manual(1, "m2", "tentativa", AGORA)


def test_nao_permite_reservar_numero_ja_reservado():
    seq = Sequencia(Escopo.geral(2026))
    seq.reservar_automatico("m1", AGORA)
    with pytest.raises(NumeroOcupado):
        seq.reservar_manual(1, "m2", "tentativa", AGORA)
    assert seq.reservar_automatico("m2", AGORA).numero == 2


@pytest.mark.parametrize("numero", [0, -1, 1.0, True, "3"])
def test_numero_manual_invalido(numero):
    seq = Sequencia(Escopo.geral(2026))
    with pytest.raises(NumeroInvalido):
        seq.reservar_manual(numero, "m1", "motivo", AGORA)


def test_materia_nao_tem_dois_numeros_vigentes_no_mesmo_escopo():
    seq = Sequencia(Escopo.geral(2026))
    protocolar(seq, "m1")
    nova = seq.reservar_manual(10, "m1", "correção", AGORA)
    with pytest.raises(TransicaoInvalida):
        seq.confirmar(nova.id, AGORA)


def test_correcao_de_numero_libera_antigo_e_confirma_novo():
    seq = Sequencia(Escopo.geral(2026))
    antigo = protocolar(seq, "m1")
    novo = seq.reservar_manual(7, "m1", "correção", AGORA)
    seq.liberar(antigo.id, "correção para 7", AGORA)
    seq.confirmar(novo.id, AGORA)

    assert seq.vigente_da_materia("m1") is novo
    assert seq.maior_atribuido == 7
    assert seq.proximo_automatico() == 8
    assert seq.numeros_livres_para_reuso() == [1, 2, 3, 4, 5, 6]


# ------------------------------------------------------------------ reservas


def test_reserva_descartada_que_era_a_ultima_nao_vira_lacuna():
    seq = Sequencia(Escopo.geral(2026))
    protocolar(seq, "m1")
    r = seq.reservar_automatico("m2", AGORA)
    seq.descartar_reserva(r.id, AGORA)

    assert r.estado is EstadoAtribuicao.DESCARTADA
    assert seq.maior_atribuido == 1
    assert seq.proximo_automatico() == 2


def test_reserva_descartada_abaixo_de_confirmada_vira_lacuna():
    seq = Sequencia(Escopo.geral(2026))
    r2 = seq.reservar_automatico("m2", AGORA)
    r3 = seq.reservar_automatico("m3", AGORA)
    seq.confirmar(r3.id, AGORA)
    seq.descartar_reserva(r2.id, AGORA)

    assert seq.proximo_automatico() == 3
    assert seq.numeros_livres_para_reuso() == [1]


def test_reserva_nao_consome_maior_atribuido():
    seq = Sequencia(Escopo.geral(2026))
    seq.reservar_automatico("m1", AGORA)
    assert seq.maior_atribuido == 0


def test_materia_nao_tem_duas_reservas_pendentes():
    seq = Sequencia(Escopo.geral(2026))
    seq.reservar_automatico("m1", AGORA)
    with pytest.raises(TransicaoInvalida):
        seq.reservar_automatico("m1", AGORA)


def test_transicoes_invalidas():
    seq = Sequencia(Escopo.geral(2026))
    vigente = protocolar(seq, "m1")
    with pytest.raises(TransicaoInvalida):
        seq.confirmar(vigente.id, AGORA)
    with pytest.raises(TransicaoInvalida):
        seq.descartar_reserva(vigente.id, AGORA)
    r = seq.reservar_automatico("m2", AGORA)
    with pytest.raises(TransicaoInvalida):
        seq.liberar(r.id, "motivo", AGORA)


def test_liberar_exige_motivo():
    seq = Sequencia(Escopo.geral(2026))
    a = protocolar(seq, "m1")
    with pytest.raises(MotivoObrigatorio):
        seq.liberar(a.id, "", AGORA)
    assert a.estado is EstadoAtribuicao.VIGENTE


def test_data_sem_fuso_rejeitada():
    seq = Sequencia(Escopo.geral(2026))
    with pytest.raises(ValueError):
        seq.reservar_automatico("m1", datetime(2026, 12, 15, 10, 0))


# ------------------------------------------------------------------ reconstituição


def _atrib(escopo, numero, materia, estado, confirmada=True, id_=None):
    return Atribuicao(
        id=id_ or f"{materia}-{numero}",
        escopo=escopo,
        numero=numero,
        materia_id=materia,
        origem=OrigemAtribuicao.AUTOMATICA,
        estado=estado,
        reservada_em=AGORA,
        confirmada_em=AGORA if confirmada else None,
    )


def test_reconstituir_valido():
    e = Escopo.geral(2026)
    seq = Sequencia.reconstituir(
        e,
        3,
        [
            _atrib(e, 1, "m1", EstadoAtribuicao.VIGENTE),
            _atrib(e, 2, "m2", EstadoAtribuicao.LIBERADA),
            _atrib(e, 2, "m3", EstadoAtribuicao.VIGENTE),
            _atrib(e, 3, "m4", EstadoAtribuicao.VIGENTE),
        ],
    )
    assert seq.proximo_automatico() == 4


def test_reconstituir_rejeita_duplicidade_vigente():
    e = Escopo.geral(2026)
    with pytest.raises(InvarianteViolada):
        Sequencia.reconstituir(
            e,
            1,
            [
                _atrib(e, 1, "m1", EstadoAtribuicao.VIGENTE),
                _atrib(e, 1, "m2", EstadoAtribuicao.VIGENTE),
            ],
        )


def test_reconstituir_rejeita_contador_abaixo_de_confirmado():
    e = Escopo.geral(2026)
    with pytest.raises(InvarianteViolada):
        Sequencia.reconstituir(e, 1, [_atrib(e, 5, "m1", EstadoAtribuicao.VIGENTE)])


def test_reconstituir_rejeita_outro_escopo():
    e = Escopo.geral(2026)
    outro = Escopo.materia(2026, "PL")
    with pytest.raises(InvarianteViolada):
        Sequencia.reconstituir(e, 1, [_atrib(outro, 1, "m1", EstadoAtribuicao.VIGENTE)])


# ------------------------------------------------------------------ escopo e formato


def test_escopo_invalido():
    with pytest.raises(ValueError):
        Escopo(26)
    with pytest.raises(ValueError):
        Escopo.materia(2026, " ")


def test_formatar_numero():
    assert formatar_numero(1, 2026) == "001/2026"
    assert formatar_numero(12, 2026, "PL") == "PL 012/2026"
    assert formatar_numero(1234, 2026, "REQ") == "REQ 1234/2026"
    assert formatar_numero(5, 2026, digitos=1) == "5/2026"
