# Gestor de Matérias

Sistema desktop de protocolação de matérias legislativas para secretaria de Câmara Municipal.

O planejamento completo está em [`docs/Projeto_Protocolacao_Legislativa.md`](docs/Projeto_Protocolacao_Legislativa.md) (documento mestre). Em caso de conflito, vale o documento.

## Estado atual

| Parte | Situação |
|---|---|
| Núcleo de numeração (`dominio/numeracao`) | Implementado e testado: sequências geral e por tipo/ano, reserva, confirmação, liberação, reutilização manual |
| Prova de conceito do selo em PDF assinado (`poc/`) | Parcial; ver [`poc/RELATORIO.md`](poc/RELATORIO.md) |
| Banco de dados, interface, PDF, pesquisa, relatórios | Não iniciados |

## Stack

Java 21 com Gradle. Demais componentes no §15 do documento mestre.

## Estrutura

```
src/main/java/gestormaterias/
  dominio/         regras de negócio puras (sem interface, banco ou rede)
src/test/java/     testes JUnit 5
docs/              documento mestre
poc/               provas de conceito (código descartável)
```

As camadas `aplicacao`, `infraestrutura` e `apresentacao` serão criadas quando houver código para elas.

## Desenvolvimento

Requer JDK 21. O Gradle é baixado pelo wrapper.

```bash
./gradlew test
```

No Windows:

```bash
gradlew.bat test
```
