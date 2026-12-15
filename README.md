# Gestor de Matérias

Sistema desktop de protocolação de matérias legislativas para secretaria de Câmara Municipal.

O planejamento completo está em [`docs/Projeto_Protocolacao_Legislativa.md`](docs/Projeto_Protocolacao_Legislativa.md) (documento mestre). Em caso de conflito, vale o documento.

## Estado atual

Fundação do projeto e núcleo de numeração (domínio puro, sem interface, banco ou motor PDF).

| Módulo | Situação |
|---|---|
| `domain/numeracao.py` | Sequências por escopo (geral/ano e tipo/ano), reserva, confirmação, liberação, reutilização manual |
| `domain/formatacao.py` | Formato oficial `SIGLA 001/2026` |

## Estrutura

```
src/gestor_materias/
  domain/          regras de negócio puras (sem Qt, SQLite ou rede)
tests/             pytest
docs/              documento mestre e decisões
```

As camadas `application/`, `infrastructure/` e `presentation/` (§15) serão criadas quando houver código para elas.

## Desenvolvimento

```bash
python -m pip install -e ".[dev]"
```

```bash
python -m pytest
```
