# Protocola

<img src="empacotamento/icone/protocola.svg" alt="Ícone do Protocola: folha com selo P" width="96" align="right">

Protocola é um sistema desktop de protocolação de matérias legislativas para secretaria de Câmara Municipal. Ele exige a importação do PDF da matéria, atribui o número do protocolo geral e o número por tipo, grava o selo no PDF (ou emite comprovante separado quando o selo não é compatível com as assinaturas) e guarda tudo no próprio computador, sem internet.

> **Versão de testes.** A interface gráfica tem todas as telas: Início, Protocolar matéria, Matérias (pesquisa, correção, cancelamento e numeração), Acervo de leis, Relatórios, Tipos e autores e Administração. O **console de testes** (menu em texto) continua no instalador com o nome **Protocola-Console**, para conferência. Use só dados fictícios ou públicos.

## Baixar

| Sistema | Instalador |
|---|---|
| Windows 10 e 11 (64 bits) | [Protocola-Windows.msi](https://github.com/Lauro-Santos/gestor_de_materias/releases/latest/download/Protocola-Windows.msi) |
| macOS (Apple Silicon: M1 ou mais novo) | [Protocola-macOS.dmg](https://github.com/Lauro-Santos/gestor_de_materias/releases/latest/download/Protocola-macOS.dmg) |
| Linux (Ubuntu e derivados, 64 bits) | [Protocola-Linux.deb](https://github.com/Lauro-Santos/gestor_de_materias/releases/latest/download/Protocola-Linux.deb) |

Os links baixam sempre a versão mais recente. As anteriores ficam em [Versões](https://github.com/Lauro-Santos/gestor_de_materias/releases). O repositório é privado: para baixar é preciso estar conectado ao GitHub com uma conta que tenha acesso a ele.

Cada instalador tem cerca de 110 MB porque traz o Java embutido; não é preciso instalar mais nada.

### Instalar e abrir

**Windows**
1. Abra o `Protocola-Windows.msi`. Como o instalador ainda não é assinado, o Windows pode mostrar "O Windows protegeu o computador": clique em **Mais informações** e depois em **Executar assim mesmo**.
2. Siga o instalador; ele permite escolher a pasta.
3. Abra pelo menu Iniciar: **Protocola** abre a interface gráfica; **Protocola-Console** abre o console de testes.

**macOS**
1. Abra o `Protocola-macOS.dmg` e arraste o **Protocola** para a pasta Aplicativos.
2. Como o app ainda não é assinado nem notarizado pela Apple, o macOS bloqueia a primeira abertura. Vá em **Ajustes do Sistema › Privacidade e Segurança** e clique em **Abrir Mesmo Assim**.
3. Abra o **Protocola** pela pasta Aplicativos (interface gráfica). O console de testes abre pelo Terminal:
   ```bash
   "/Applications/Protocola.app/Contents/MacOS/Protocola-Console"
   ```

**Linux**
1. Instale com:
   ```bash
   sudo apt install ./Protocola-Linux.deb
   ```
2. Abra pelo menu de aplicativos: **Protocola** (interface gráfica) ou **Protocola-Console** (console de testes, abre num terminal). Pelo terminal:
   ```bash
   /opt/protocola/bin/Protocola
   ```
   ```bash
   /opt/protocola/bin/Protocola-Console
   ```

Na primeira abertura, o programa pede para criar a conta de suporte e a do primeiro administrador. Para trazer os dados de um backup num computador novo, use **Restaurar um backup…** na própria configuração inicial. A interface e o console usam a mesma pasta de dados, mas não abrem ao mesmo tempo: feche um para abrir o outro.

### Onde ficam os dados

Os dados (banco, PDFs, relatórios e logs) ficam na pasta do usuário, não na pasta do programa:

| Sistema | Pasta de dados |
|---|---|
| Windows | `%LOCALAPPDATA%\Protocola` |
| macOS | `~/Library/Application Support/Protocola` |
| Linux | `~/.local/share/Protocola` |

Para usar outra pasta, defina a variável de ambiente `GESTOR_MATERIAS_DADOS` com o caminho. Desinstalar o programa **não apaga** os dados.

### Limites desta versão

- A v0.0.1 publicada abre só o console de testes; a interface gráfica vem na v0.0.2, que será publicada quando a cobrança do GitHub Actions for resolvida. Até lá, os links acima baixam a v0.0.1.
- A interface gráfica completa foi conferida no Linux; no Windows e no macOS, só a abertura da versão anterior (o GitHub Actions está parado pela cobrança da conta).
- Instaladores sem assinatura digital: por isso os avisos do Windows e do macOS.
- O OCR de PDFs digitalizados ainda não funciona no macOS; no Linux o instalador já traz o Tesseract como dependência.
- O pacote Linux foi testado no Ubuntu; em versões mais antigas e no Debian ainda não.

### Publicar uma nova versão

Os instaladores são gerados pelo workflow [Instaladores](.github/workflows/instaladores.yml) nos três sistemas, que também instala e abre cada um para conferir. Para publicar uma versão com os links acima, há dois caminhos:

- na aba **Actions**, escolha **Instaladores › Run workflow** e preencha a versão (por exemplo `v0.0.2`); ou
- crie uma tag começando por `v` e envie-a:
  ```bash
  git tag v0.0.2 && git push origin v0.0.2
  ```

Em ambos, o workflow gera os três instaladores, confere cada um e só então cria a versão.

Para gerar só o instalador do próprio sistema: `./gradlew instalador` (o arquivo sai em `build/instalador/`).

O planejamento completo está em [`docs/Projeto_Protocolacao_Legislativa.md`](docs/Projeto_Protocolacao_Legislativa.md) (documento mestre). Em caso de conflito, vale o documento.

## Estado atual

| Parte | Situação |
|---|---|
| Núcleo de numeração (`dominio/numeracao`) | Implementado e testado: sequências geral e por tipo/ano, reserva, confirmação, liberação, reutilização manual |
| Prova de conceito do selo em PDF assinado (`poc/`) | Parcial; ver [`poc/RELATORIO.md`](poc/RELATORIO.md) |
| Banco de dados da numeração (`infraestrutura/sqlite`) | SQLite com migração versionada, transações atômicas, recuperação de reservas e proteções no próprio banco |
| Cadastros de tipos de matéria e autores (`dominio/cadastros`) | Implementados e testados: duplicidade sem diferenciar acentos/caixa, ativar/desativar, autores por exercício, cópia confirmada entre exercícios |
| Matérias com versões (`dominio/materias`) | Implementadas e testadas: protocolo em duas etapas, correção com motivo e histórico de versões, cancelamento que libera os números |
| Usuários, permissões e auditoria (`dominio/identidade`, `dominio/auditoria`) | Implementados e testados: papéis suporte/administrador/operador, permissões por operador, senhas Argon2id, senha temporária, bloqueio de 15 min após 5 senhas erradas (exceto suporte), confirmação por senha em correção e cancelamento, auditoria imutável |
| Importação de PDF e rascunhos (`dominio/documentos`, `dominio/rascunhos`) | Implementados e testados: PDF guardado intacto pelo SHA-256, contagem de páginas e assinaturas, rascunho retomável que não consome número, bloqueio de PDF idêntico ao de matéria vigente, protocolo obrigatório a partir do rascunho com PDF, sem caminho alternativo que dispense a análise de duplicidade e semelhança, correção do PDF original |
| Selo e comprovante (`dominio/selo`, `infraestrutura/pdf`) | Implementados e testados: três modelos, grade 3 × 3, rotação, escala e ajuste por página, gravação incremental que preserva o original, prévia, alerta de possível sobreposição de conteúdo por página com reposicionamento ou confirmação auditada no protocolo e na correção do selo. PDF assinado recebe o selo quando a validação das assinaturas (DSS) confirma que continuam íntegras e o permitem; senão, comprovante separado com o motivo |
| Cópia externa (`dominio/externa`, `aplicacao/externa`) | Implementada e testada: pasta escolhida pelo administrador, só a versão vigente (`2026/Projeto de Lei/PL 001-2026.pdf`, comprovante ao lado), atualizada em correção e retirada no cancelamento, repetição de cópias pendentes, conflito sem sobrescrever arquivo alheio, verificação e restauração |
| Dados da Câmara (`dominio/instituicao`) | Implementados e testados: nome, departamento, município/UF, CNPJ (inclusive alfanumérico) e texto livre, com histórico; o administrador escolhe o que aparece no selo Institucional; o comprovante traz o cabeçalho da Câmara; logo SVG no selo Institucional e Minimalista (leitor próprio e seguro, recolorida em cinza claro ou na cor do selo); matérias já protocoladas mantêm os dados e a logo da época, mesmo corrigidas |
| Pesquisa e relatórios (`dominio/pesquisa`, `aplicacao/relatorios`) | Implementados e testados: pesquisa rápida e avançada em todos os exercícios, com palavras sem acento (índice FTS5); livro geral, canceladas, por tipo, por autor, produção mensal, resultado da pesquisa, correções, números escolhidos manualmente e auditoria por período, em PDF, CSV e XLSX; filtro por quem protocolou |
| Pesquisa no texto dos PDFs (`dominio/documentos/TextoDoPdf`) | Implementada e testada: o texto do PDF original é lido no computador ao importar e pode ser pesquisado sozinho ou com os outros filtros, com trecho do texto no resultado; PDF digitalizado fica sem texto até existir OCR |
| OCR (`infraestrutura/ocr/OcrTesseract`) | Implementado e testado no Linux: Tesseract (português) reconhece as páginas digitalizadas no computador, depois do protocolo, para a pesquisa no texto; Windows ainda não testado |
| Recuperação de acesso (`dominio/identidade/CodigoDeRecuperacao`) | Implementada e testada: código de recuperação do suporte e da Câmara, mostrado uma vez, de uso único, com bloqueio por tentativas erradas e auditoria |
| Extração assistida (`dominio/extracao/ExtracaoAssistida`) | Implementada e testada com textos fictícios: sugere tipo, ementa e autores cadastrados a partir do texto do PDF (com OCR, se digitalizado), mostra onde achou e só grava o que a pessoa confirmar |
| Acervo de leis (`dominio/acervo`, `aplicacao/acervo/ServicoDeAcervo`) | Implementado e testado: leis colocadas à mão, uma a uma ou por planilha CSV/XLSX com prévia, PDF opcional pesquisável; nos Projetos de Lei, leis semelhantes aparecem num alerta separado; sem conexão com portal |
| Diagnóstico técnico (`aplicacao/diagnostico/ServicoDeDiagnostico`, `InspecaoTecnicaSqlite`) | Implementado e testado: só o suporte; modos rápido e completo (estrutura do banco e SHA-256 dos PDFs); só aponta, não corrige; relatório em texto sem dados pessoais; auditado |
| Logs técnicos (`aplicacao/portas/RegistroTecnico`, `infraestrutura/logs`) | Implementado e testado: arquivo diário na pasta `logs`, 90 dias e 50 MB; abertura, protocolo, backup, cópia externa, OCR, diagnóstico e erros inesperados; sem dados pessoais; nunca interrompe a operação |
| Ementas semelhantes (`dominio/semelhanca`, `aplicacao/semelhanca`) | Implementadas e testadas: comparação por palavras (raiz RSLP, TF-IDF e trigramas) com as matérias do exercício, alerta no protocolo e na correção da ementa com confirmação auditada, nota mínima configurável; pronto para receber um modelo de IA de contexto local (comparação semântica escrita e testada com modelo falso; falta o adaptador do modelo) |
| Interrupções (`src/test/java/gestormaterias/interrupcao`) | Testadas: queda forçada em cada etapa da importação, do protocolo, da correção e do cancelamento (94 pontos) e no meio de cada migração do banco (45 quedas); a reabertura recupera sem perda, duplicidade nem número pulado |
| Virada do ano e relógio (`aplicacao/numeracao/ConferenciaDoRelogio`) | Implementadas e testadas: bloqueio quando o relógio voltou no tempo, reconhecimento do acerto de relógio adiantado, confirmação da data no primeiro protocolo de cada ano, sugestão dos autores do ano novo para rascunhos antigos e fuso da Câmara configurável pelo suporte |
| Selo por tipo e exclusão de cadastros (`aplicacao/cadastros`) | Implementados e testados: selo padrão por tipo de matéria, nome da Câmara exigido antes do primeiro protocolo e exclusão de tipos e autores nunca usados, pelo administrador ou suporte, com auditoria |
| Backup e restauração (`dominio/backup`, `aplicacao/backup`, `infraestrutura/backup`) | Implementados e testados: completo semanal e incremental diário, cifrados com a senha do backup (AES-256-GCM, obrigatória) e conferidos por SHA-256, retenção de 30 dias e 12 meses (regra configurável), avisos de atraso e falha, verificação periódica dos backups da pasta, limpeza das cópias preventivas do banco após 90 dias, restauração com cópia preventiva (também num computador novo) e cópia antes de atualizar o banco |
| Instaladores (`gradlew instalador`, `empacotamento/`) | Implementados e testados no GitHub Actions: `.msi`, `.dmg` e `.deb` com o Java embutido, ícone próprio e pasta de dados por sistema; instalação e abertura conferidas nos três sistemas; ainda sem assinatura digital |
| Interface gráfica (`apresentacao/`, JavaFX) | Todas as telas: configuração inicial (com restauração de backup), entrada (recuperação de acesso e senha temporária), Início, Protocolar matéria em 4 passos, Matérias (pesquisa rápida, filtros, texto dos PDFs, exportação, versões, correção com selo, cancelamento, numeração), Acervo de leis (cadastro, PDF, planilha com prévia), Relatórios, Tipos e autores (selo padrão por tipo) e Administração (usuários, Dados da Câmara com logo, fuso e acerto do relógio, backup e restauração, pasta externa, auditoria, nota do alerta e OCR, diagnóstico para o suporte); tema claro, escuro ou igual ao sistema. Testada abrindo a janela de verdade (`InterfaceTest`), no Linux |
| Console de testes (`console/`) | Menu em texto, mantido para conferência. **Não é a interface definitiva** |
| Confiança na cadeia de certificados (ICP-Brasil) | Não iniciada |

## Auditoria e validação de 2026-12-22

- [PR #1](https://github.com/Lauro-Santos/gestor_de_materias/pull/1): protocolo obrigatório com PDF/rascunho, sem atalho que contorne a duplicidade e a similaridade.
- [PR #2](https://github.com/Lauro-Santos/gestor_de_materias/pull/2): detecção de possível conteúdo sob o selo, indicação por página e confirmação específica auditada. Se o alerta for recusado, reposicione o selo; a operação não consome números nem confirma nova versão.
- Reteste do código dos dois PRs: Gradle, Java 25, Linux — 468 testes registrados, 457 aprovados, 11 testes de interface não executados por ausência de display. Os 11 passaram em execução JavaFX headless separada; dois testes independentes também passaram (470 testes distintos, zero falhas). Os testes independentes agora integram `RetesteIndependenteTest`.
- A matriz visual independente usou 24 páginas (3 modelos × 4 rotações de página × área ocupada/livre): 12 colisões e 12 áreas livres identificadas corretamente, conferidas no PDF renderizado. Os testes de selo/assinaturas também passaram; preservação criptográfica não equivale à confiança da cadeia de certificados.
- Limites: conteúdo muito claro/pequeno pode não ser detectado; fundos digitalizados não brancos podem gerar alertas. A conferência humana da prévia permanece necessária. Os instaladores e a homologação real em Windows/macOS não foram validados nesta rodada. O resultado se refere ao código-fonte, não a uma nova versão publicada para download.

Detalhes e critérios de aceitação: [documento mestre](docs/Projeto_Protocolacao_Legislativa.md#19-registro-de-implementação).

## Stack

Java 25 (LTS) com Gradle 9. Demais componentes no §15 do documento mestre.

## Estrutura

```
src/main/java/gestormaterias/
  dominio/         regras de negócio puras (sem interface, banco ou rede)
  aplicacao/       casos de uso e portas (interfaces para banco, relógio etc.)
  infraestrutura/  adaptadores (SQLite, pasta de documentos, PDFBox, Argon2id)
  apresentacao/    interface gráfica (JavaFX)
  console/         console de testes (provisório)
  Sistema.java     montagem do aplicativo (trava, banco, serviços, recuperação)
src/main/resources/db/migracao/   migrações do banco (Flyway)
src/test/java/     testes JUnit 5
docs/              documento mestre
poc/               provas de conceito (código descartável)
```

## Testar à mão

Interface gráfica, sem instalar (usa a mesma pasta `dados-de-teste/` do console):

```bash
./gradlew interface
```

No Windows: `gradlew interface`. No Linux sem tela, os testes da interface rodam com `xvfb-run ./gradlew test`; sem tela eles são pulados.

### Console de testes

Sem instalar: no Windows, dê dois cliques em `testar.bat` (ou rode-o no Prompt de Comando). No Linux ou macOS, rode `./testar.sh`.

Na primeira vez o Gradle baixa o Java 25 e as bibliotecas, o que leva alguns minutos; depois abre em segundos. Com o banco vazio, o console pede para criar a conta de suporte e a do primeiro administrador; depois é só entrar com uma delas. Os dados ficam em `dados-de-teste/`, separados de qualquer banco real. Para começar do zero, feche o console e apague essa pasta.

Para protocolar, use a opção 3: importe um PDF (no Windows, arraste o arquivo para a janela do console ou cole o caminho), preencha tipo, ementa e autores (E), configure o selo (S), veja a prévia (V) e protocole (P). Se houver alerta de sobreposição, confira as páginas indicadas, reposicione o selo ou confirme conscientemente o alerta; a confirmação fica na auditoria. O console mostra o caminho do PDF com selo, ou do comprovante quando a assinatura do PDF não permite o selo, para abrir no leitor de PDF. O PDF é copiado para `dados-de-teste/documentos/`; o arquivo de origem não é alterado. Use PDFs fictícios ou públicos.

Para a pasta de fácil acesso, use a opção 11: o administrador escolhe a pasta (C), que deve existir. A partir daí cada matéria protocolada, corrigida ou cancelada atualiza a cópia, e "Ver matéria" mostra o caminho. Para testar a proteção, apague ou edite um PDF da pasta e use V (verificar) e R (restaurar).

Para o nome da Câmara no selo e no comprovante, use a opção 12 (administrador ou suporte): preencha os dados e escolha os campos que aparecem no selo Institucional. Valem a partir do próximo protocolo; matérias já protocoladas mantêm os dados da época, mesmo corrigidas.

Para pesquisar e exportar relatórios, use a opção 13: R (rápida: número, "PL 12/2026" ou palavras), A (avançada, com filtros) e E (exportar, incluindo correções e números escolhidos manualmente com período, e, para administrador e suporte, o registro de auditoria). Os arquivos vão para a pasta `relatorios`, dentro da pasta de dados, ou para a que você indicar.

Para o backup, use a opção 14 (administrador e suporte): P escolhe a pasta (de preferência num pendrive, HD externo ou outro computador), G muda a regra (intervalo entre completos e quanto tempo guardar, com prévia do que seria apagado) e S define a senha do backup (ao menos 12 caracteres; sem ela nenhum backup é feito; guarde-a por escrito, porque sem ela os backups não abrem em outro computador), F faz um backup na hora, C lista as cópias preventivas do banco, V confere todos os arquivos (o que também é feito sozinho, ao abrir, com os backups não conferidos há 30 dias) e R restaura um backup; a restauração é aplicada quando o console reabre, o que ele faz sozinho. O backup devido no dia é feito automaticamente ao abrir o console. Num computador novo, a configuração inicial oferece restaurar um backup antes de criar as contas, pedindo a senha do backup; D abre os backups de outra senha.

Em qualquer pergunta, `-` desiste da operação sem alterar nada, e Enter mantém o valor atual nas alterações e correções.

## Desenvolvimento

Não é preciso instalar nada além de um Java qualquer para rodar o Gradle: o wrapper baixa o Gradle, e o Gradle baixa o JDK 25 se ele não estiver instalado.

```bash
./gradlew test
```

No Windows:

```bash
gradlew.bat test
```
