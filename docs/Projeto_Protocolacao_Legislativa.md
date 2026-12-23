# Sistema de Protocolação de Matérias Legislativas — Documento mestre

Versão 0.4 (documento) | 2026-12-22 | Estado: núcleo e interface implementados; correções 01 e 02 da auditoria validadas; homologação e demais pendências em andamento

## 0. Instruções para a IA que utilizar este documento

Este documento consolida o planejamento de Lauro para um aplicativo de secretaria de Câmara Municipal. Não iniciar código ou interface definitiva sem autorização. Preservar requisitos aprovados; distinguir propostas técnicas de decisões definitivas. Em caso de conflito, priorizar a decisão explícita mais recente. Não inventar regras regimentais, dados, capacidades de bibliotecas ou resultados de testes. Identificadores históricos RF são mantidos quando conhecidos; os primeiros requisitos foram consolidados por assunto, sem reconstruir artificialmente sua redação original. Registrar decisões futuras e atualizar este documento. As provas de conceito e os resultados de implementação estão registrados nos §§16 e 19 e em `poc/RELATORIO.md`.

Estados: **APROVADO** = decisão explícita do usuário; **REFERÊNCIA** = proposta técnica adotada como base de engenharia, sujeita à homologação; **PENDENTE** = decisão ou validação ainda necessária; **FUTURO** = fora da primeira versão.

## 1. Objetivo e escopo

**APROVADO:** aplicativo desktop inicialmente para um computador, usado por Lauro e eventualmente pessoas de confiança. Protocolar matérias legislativas do exercício atual a partir de PDFs; cadastrar metadados; atribuir duas numerações; aplicar selo; arquivar; consultar e exportar. Tipos configuráveis para diferentes regimentos internos. Não importar bancos antigos de protocolos nem criar protocolos retroativos de exercícios anteriores. Preservar histórico produzido pelo próprio sistema. O usuário publica manualmente no site e no sistema de tramitação existente. Não substituir a tramitação legislativa.

**FUTURO:** FUT001 publicação automática no portal; FUT002 serviço online; FUT003 banco centralizado; FUT004 acesso simultâneo em rede. Consulta online de leis é exceção aprovada, somente leitura, já no escopo.

## 2. Fluxo principal e regras de numeração

1. Importar PDF e verificar duplicidade e assinaturas.
2. Criar rascunho persistente; escolher extração manual ou assistida.
3. Selecionar tipo e autores; revisar ementa e dados extraídos.
4. Consultar similaridade de ementas; apresentar alertas sem decidir mérito legislativo.
5. Configurar selo e revisar todas as páginas; diante de possível sobreposição indicada pelo sistema, reposicionar ou confirmar explicitamente o alerta.
6. Confirmar; reservar números; gerar e validar PDF; arquivar internamente; confirmar transação; disponibilizar cópia externa; auditar.

**APROVADO:** protocolo geral independente da sequência por tipo de matéria. Ambas reiniciam anualmente. Formato oficial número/ano, com sigla do tipo quando aplicável. Correção, cancelamento e reutilização manual autorizada de ambas as numerações. ~~Nunca preencher lacunas automaticamente. Contadores normais não retrocedem.~~ **Substituído (2026-12-23, decisão do usuário):** o próximo número automático, no protocolo geral e no número por tipo, é o menor número livre até o maior já atribuído (liberado por cancelamento ou correção, ou lacuna); sem nenhum livre, segue do maior + 1. Não permitir duplicidade de números vigentes no mesmo escopo (geral: ano; matéria: tipo e ano). Identificador interno imutável, independente da numeração pública. Reutilização sujeita às normas internas da Câmara. Referência: manter maior número já atribuído como limite inferior da próxima sequência automática; reservar e liberar números em transações; registrar vínculo histórico de cada atribuição.

**IMPLEMENTADO E VALIDADO (2026-12-22, PR #1):** protocolar exige PDF original importado e rascunho válido, inclusive no serviço de aplicação. Não há caminho público que dispense PDF, verificação de duplicidade e conferência de semelhança. Tentativas recusadas não consomem números gerais ou por tipo. Registros legados permanecem consultáveis e corrigíveis conforme as regras existentes.

**PENDENTE:** comportamento exato da correção de data que atravessa exercício; proposta em vigor: impedir mudança de exercício na primeira versão, sem impedir correção de data dentro dele. Não alterar documentos já publicados externamente de forma automática. **APROVADO (2026-12-20):** fuso institucional configurável, rascunhos que atravessam a virada do ano e relógio incorreto — ver §19, "Virada do ano e relógio do computador".

## 3. Cadastros e extração

**APROVADO:** autores cadastrados manualmente por exercício; selecionar apenas autores existentes, sem texto livre ou criação automática; múltiplos autores por matéria; copiar cadastro anterior com confirmação manual. Tipos permanentes, definidos pelo usuário, com sequências anuais independentes. Referência: nome, sigla, descrição opcional, ativo/inativo; impedir exclusão de registros vinculados; preservar nomes históricos. Autor: ID, nome, natureza pessoa/órgão, exercício, situação.

RF030–035: extração manual e assistida, revisão humana, edição, identificação de campos ausentes, processamento local. Extrair tipo, ementa e autores candidatos; associar autores apenas aos cadastrados. Não inventar dados. OCR para digitalizações como referência; número e data atribuídos pelo sistema. RF036–040: cadastro anual de autores, seleção, múltiplos autores e cópia confirmada. RF058–061: cadastro permanente de tipos e sequências independentes.

## 4. Selos e processamento PDF

**APROVADO:** selo estreito e comprido, horizontal em sua forma natural, rotacionável para a lateral da página; posicionamento manual em células de grade; aplicar em todas as páginas; primeira página como referência; permitir posição, rotação e escala individual por página. Conteúdo textual personalizável. Modelos Institucional, Minimalista e Compacto em Linha. Logo somente nos dois primeiros, exclusivamente SVG, recolorido automaticamente em cinza claro ou na cor do selo. Compacto exclusivamente textual.

**APROVADO (decisão do usuário em 2026-12-22):** além das células da grade, o selo pode ficar em **posição livre**, arrastado com o mouse sobre a prévia da página. As células continuam como atalhos. Ver §19, "Selo em posição livre".

RF041–049: grade, posicionamento, rotação, escala, prévia, limites de página. RF050–057: aplicação global, ajustes por página, restauração de padrão. RF062–068: conteúdo e identidade configuráveis. RF069–076: importação SVG, recoloração, preservação de geometria e proporção, tamanho e posição. RN020–022: logo opcional somente nos modelos Institucional e Minimalista; Compacto textual.

**REFERÊNCIA:** dimensão inicial 75 × 15 mm ajustável; rotações de 90 graus; escala proporcional; grade não exportada; tamanho físico independente do zoom; alertar sobreposição de conteúdo; tratar páginas com tamanhos, CropBox e rotações diferentes. Campos essenciais: protocolo e identificação da matéria; opcionais: instituição, data/hora, município, departamento, CNPJ, texto livre. Fontes, borda, cor, transparência, espaçamento, ordem e logo configuráveis. Sanitizar SVG, rejeitar scripts, referências externas e raster embutido; preservar transparência. Guardar configuração histórica. **APROVADO (2026-12-21):** selo padrão por tipo, sem memória da última posição — ver §19, "Selo padrão por tipo, Dados da Câmara obrigatórios e exclusão de cadastros nunca usados".

**IMPLEMENTADO E VALIDADO (2026-12-22, PR #2):** a verificação de sobreposição renderiza somente para análise, página a página, até 144 dpi e 4096 px por lado, usando o retângulo calculado para a aplicação do selo (modelo, tamanho, rotação, CropBox e ajustes individuais). Pixels com algum canal RGB abaixo de 250 dentro do retângulo indicam possível conteúdo. A prévia lista as páginas; protocolo e correção exigem reposicionamento ou confirmação específica do alerta, vinculada ao PDF e à configuração analisados e registrada na auditoria. Recusar mantém o rascunho ou a versão vigente e não consome numeração. A confirmação não contorna a proteção existente da marca visível de assinatura digital. A heurística pode alertar em fundos não brancos e deixar passar conteúdo muito claro ou pequeno; a revisão visual humana continua necessária. Esta implementação sucede a dispensa histórica do alerta registrada em 2026-12-18 (§19).

**Assinaturas digitais:** não reconstruir nem rasterizar páginas. Candidato: anotação Stamp vetorial imprimível com aparência própria, gravada por atualização incremental. Uma imagem sobreposta também modifica o arquivo; preservar bytes assinados não garante aceitação da revisão posterior. DocMDP P1 proíbe alterações; P2 não autoriza carimbo como anotação; P3 pode admitir anotações, dependendo das demais restrições e do validador. Verificar todas as assinaturas antes/depois, permissões, revisões e confiança/certificados quando possível. Não confundir validade criptográfica com autorização de alterações. Não declarar selo coberto pela assinatura original. Testar Gov.br, ICP-Brasil, múltiplas assinaturas e visualizadores/impressão. Não remover assinatura nem achatar PDF assinado. Se incompatível ou inconclusivo, preservar original e sinalizar. **APROVADO (2026-12-16):** nesses casos, emitir comprovante de protocolo separado, sem alterar o PDF assinado: PDF de uma página com protocolo geral, identificação da matéria, tipo, data e hora oficial, autoria, ementa, nome do arquivo, páginas, assinaturas encontradas e SHA-256 do PDF assinado; na pasta externa, salvo ao lado do original, ex.: `PL 001-2026 - comprovante.pdf`. Não entregar silenciosamente PDF com assinatura comprometida.

## 5. Armazenamento e consistência

**APROVADO:** arquivamento automático, nomes gerados pelo software, pasta interna e pasta de fácil acesso escolhida pelo usuário. Banco com metadados; cópia externa para upload manual. RF024–029: diretório configurável, subpastas automáticas, arquivamento e acesso ao arquivo/pasta.

**REFERÊNCIA:** preservar original e PDF protocolado internamente, incluindo versões; essa retenção amplia a decisão inicial de guardar somente o PDF final e é necessária para correções e assinaturas. Confirmar política de retenção permanente. Exemplo interno `documentos/<id>/v001/`; externo `2026/Projetos de Lei/PL 001-2026.pdf`. Usar caminhos relativos, nomes sanitizados, impedir colisões e travessia de diretório. Somente versão vigente na pasta externa. Abrir PDF/pasta, copiar caminho ou salvar cópia são funções propostas. Não considerar cópia no mesmo disco um backup.

RF092–103: detectar assinaturas, analisar permissões, gravação incremental, validar após selo, preservar original, cópia interna, cópia externa nomeada, SHA-256, recuperação de operações, restaurar cópias externas, regenerar em correções e detectar divergências.

### Protocolo transacional recuperável

SQLite e arquivos não compartilham uma transação ACID única. Usar diário persistente e operações idempotentes: registrar intenção e reserva; gerar arquivos temporários; validar e sincronizar gravações; promover arquivos internos por renomeação atômica no mesmo volume; confirmar registro e números em transação SQLite; publicar cópia externa por arquivo temporário e substituição segura; concluir diário. Na reinicialização, reconciliar diário, banco e hashes; liberar reservas não consolidadas ou completar publicação já confirmada, sem duplicar matéria. Falha externa não desfaz protocolo confirmado: marcar exportação pendente e permitir repetição. Não sobrescrever arquivo externo não reconhecido sem aviso. Correção mantém versão anterior vigente até confirmação. Falha interna após commit exige recuperação, não reutilização automática de números. Testar interrupções em cada etapa.

## 6. Rascunhos, correções e cancelamento

**APROVADO:** rascunhos automáticos retomáveis sem consumo de números. RF104–111: criar, salvar automaticamente, retomar, múltiplos rascunhos, excluir, recuperar, preservar selo por página, prévia provisória. Referência: guardar PDF, dados, autores, modelo, posição por página, responsável, timestamps; não incluir em relatórios oficiais nem gerar cópia externa; sem expiração automática.

Estados conceituais: importada → rascunho/revisão → processamento → protocolada. Correção cria nova versão; cancelamento é terminal. Estado de exportação externa separado do estado oficial. Rascunho não é protocolo.

**APROVADO:** exatamente nove campos corrigíveis: número geral; número da matéria; tipo; ementa; autores; posição/escala/rotação do selo; modelo/aparência do selo; PDF original; data/hora oficial. Demais campos não editáveis diretamente. RF112–120: correção dos campos, versionamento, dados anteriores, justificativa, consulta histórica, cópia externa vigente, deduplicação interna, preservação da versão vigente em falha, data real independente da oficial. Referência: senha e permissão, justificativa obrigatória, snapshot integral de cada versão, nova validação do PDF substituído, regenerar a partir do original sem sobrepor selo anterior; compartilhar blobs idênticos por hash sem alterar versões. Data real da auditoria não editável. Alterar tipo exige validar sequência do novo tipo; alterar números libera antigos conforme autorização e regras regimentais.

**APROVADO:** cancelamento definitivo, sem reativação; matéria pode ser novamente importada como novo registro. RF121–125: cancelar, impedir reativação, preservar histórico, liberar números (o menor livre volta pelo próximo automático, §19 2026-12-23; a escolha manual autorizada continua possível), retirar cópia externa. Referência: justificativa, senha, preservar originais e versões. Não confundir cancelamento de protocolo com revogação de lei.

## 7. Usuários, permissões e suporte

**APROVADO:** administrador cria usuários; permissões individualmente configuráveis; suporte (Lauro) com acesso integral para manutenção. Segurança local sofisticada não é prioridade inicial. RF077–085: autenticação, administrador inicial, cadastro, controle de acesso, ativação/desativação, proteção de senhas, auditoria, reautenticação sensível, redefinição de senha. RF086–091: permissões granulares, superadmin, proteção da conta de suporte, manutenção, auditoria técnica e diagnóstico.

Referência: suporte > administrador institucional > operador. Administrador gerencia usuários e permissões operacionais; não altera conta de suporte. Operações configuráveis: protocolar, consultar, exportar, corrigir, cancelar, reutilizar números, cadastrar autores/tipos, configurar selos. Gestão institucional, backup/restauração e usuários reservados ao ADM/suporte como padrão proposto. Diagnóstico, reparação, migração e parâmetros técnicos exclusivos do suporte. Senhas Argon2id, sem senha mestra universal. Chave digital exclusiva de suporte foi considerada interessante, mas implementação adiada; definir recuperação de acesso. Acesso integral funcional não significa poder burlar invariantes de integridade. Auditoria registra usuário, ação, objeto, valores anteriores/novos, motivo e data real. Proteção local não é inviolável contra administrador do sistema operacional.

## 8. Duplicidade e similaridade

**APROVADO:** bloquear duplicidade de matérias vigentes; alertar sobre ementas semelhantes para análise humana. PDF idêntico cancelado pode ser reimportado. Referência: detectar SHA-256 de original e versão protocolada, inclusive ao corrigir; excluir a própria matéria da comparação; oferecer retomada de rascunho idêntico. Hash não detecta documentos semanticamente iguais com bytes diferentes. Não permitir bypass de duplicidade exata em fluxo normal.

RF126–136: hash, bloqueio, normalização, similaridade lexical e semântica, alerta, sensibilidade configurável, ordenação, consulta a documentos, confirmação humana, processamento local. Modelo semântico não determina redundância jurídica; resultados são escores, não probabilidades. Limiar inicial sugerido 75/100, a calibrar; 60 foi usado em simulação, não aprovado como padrão. Registrar confirmação do alerta como referência.

**APROVADO:** análise automática ordinária apenas no exercício atual; exceção Projetos de Lei para detectar legislação existente sobre mesmo assunto. RF137–141: escopo anual, configuração por tipo, pesquisa de PLs anteriores como referência, comparação com leis, distinguir projetos de leis. Excluir canceladas da análise automática como proposta. A pesquisa manual histórica não sofre essa restrição. PL anterior não equivale a lei vigente; distinguir explicitamente.

## 9. Acervo legislativo híbrido

**APROVADO:** consultar acervo local e site oficial. RF142–152: acervo local, cadastro manual, importação PDF/CSV/Excel, consulta portal, conectores por fornecedor, modos local/online/híbrido, deduplicação, origem, sincronização, avisos de falha, protocolação offline. Não importar protocolos antigos por esse mecanismo. Lei: número, ano, tipo normativo, ementa, publicação, situação (vigente/revogada/parcial/desconhecida), texto integral, PDF/link, fonte, última coleta. Identidade deve incluir jurisdição e tipo normativo. Não inferir vigência sem evidência. Preservar divergências de fontes e permitir consulta oficial. API oficial preferida; HTML, PDFs e automação de navegação como alternativas. Respeitar condições do portal e limites de acesso. Falha online não bloqueia protocolo; mostrar cobertura incompleta. Não enviar documentos inéditos a serviços externos. **APROVADO (2026-12-21):** por enquanto o acervo é colocado manualmente pelo usuário (uma a uma ou por planilha, PDF opcional), ver §19, "Acervo de leis". **PENDENTE:** identificar portal real, validar conector e política de atualização.

## 10. Backup e restauração

**APROVADO:** híbrido completo semanal + incremental diário, destino configurável, retenção sugerida diária 30 dias e mensal 12 meses, compressão, verificação, backup manual e antes de atualizações, recuperação assistida. RF153–166: completo semanal, incremental diário, frequência/retenção, destino, execução pendente ao abrir, compressão, integridade, manual, pré-atualização, restauração por data, cópia preventiva, limpeza, notificação, consistência banco/documentos.

Referência: destino em outro dispositivo físico; incluir banco, PDFs, versões, rascunhos, usuários, configurações, acervo e diário. Excluir cópias externas regeneráveis e índices reconstruíveis se documentado. Capturar snapshot consistente com API de backup SQLite e manifesto de arquivos imutáveis; não copiar banco ativo isoladamente ignorando WAL. Pausar alterações críticas durante snapshot ou usar geração consistente. Manifesto com hashes, versão, dependências e data. Limpeza preserva cadeias necessárias; restaurar em área temporária, validar, criar cópia preventiva, trocar dados com aplicativo fechado para escrita, reconciliar cópias externas. Backup no mesmo disco não protege contra falha física. RPO alvo 24h condicionado a backup bem-sucedido; RTO a definir. Testar restauração real, não apenas criação.

## 11. Consultas e relatórios

**REFERÊNCIA aprovada como base técnica:** pesquisa rápida (número, autor, palavras), avançada (filtros combináveis), documental (texto integral e OCR), semântica (significado). Histórico de todos exercícios registrados. Filtros: protocolo e número exatos/intervalo, ano, tipos, autores, período, situação, ementa, usuário, correções e assinaturas. Ordenação, paginação, abrir documento, filtros favoritos. Índice FTS5 e vetores locais; indexar versão vigente e separar consulta histórica. Reindexação recuperável; falha de índice não impede protocolo.

Relatórios: livro geral de protocolos, por tipo, por autor, produção mensal/anual, canceladas, reutilizações, correções, auditoria, resultado personalizado. Exportar PDF, XLSX e CSV; XLS legado não confirmado. PDF com identidade institucional, período, filtros, data, emissor, paginação. CSV UTF-8 e separador configurável como proposta; proteger exportação tabular contra interpretação de fórmulas. Definir contagem de coautorias (matéria única no total, presença por autor), critérios de inclusão de canceladas e ordenação do livro. Respeitar permissões. Não misturar rascunhos com registros oficiais.

## 12. Configurações gerais

Institucionais: nome, município/UF, CNPJ, logo, departamento, identidade; protocolo e formatação; selos; armazenamento; sensibilidade de pesquisa; acervo e portal; backup; usuários; atualizações. Individuais: tema claro/escuro/sistema, filtros favoritos, ordenação e visualização. Técnicas: diagnóstico, parâmetros internos, migração, integridade. Alterações de identidade e modelos não modificam retroativamente documentos. Guardar snapshots históricos. Validar mudança de diretório e migrar arquivos de modo recuperável. **APROVADO (2026-12-21):** padrão de selo por tipo; nome da instituição obrigatório antes do primeiro protocolo (ver §19). Pendente: política de mudança de pasta e atualização.

## 13. Requisitos não funcionais (metas propostas, não medidas)

Referência de qualidade ISO/IEC 25010:2023. Máquina de referência: Windows 11 x64, SSD, CPU 4 núcleos, RAM 8 GB (máquinas de referência para Linux e macOS: PENDENTE, ver §19 de 2026-12-21). RNF001 inicialização até 5 s; RNF002 busca por número até 300 ms; RNF003 textual até 1 s; RNF004 semântica até 3 s; RNF005 protocolo PDF comum até 5 s; RNF006 autosave até 1 s; RNF007 exportação 10 mil registros até 15 s. Definir corpus, tamanho de PDF comum, percentil, cache frio/quente e condições de medição; OCR e validação online separados. Capacidade de referência: 100 mil matérias, 100 GB de acervo, PDF 200 MB, 20+ exercícios; não limites artificiais.

RNF008 offline essencial; 009 unicidade vigente; 010 recuperação de operações; 011 originais preservados; 012 integridade; 013 histórico; 014 recuperação de rascunhos; 015 falhas externas isoladas; 016 RPO 24h condicionado. RNF017 Argon2id; 018 autorização no núcleo; 019 auditoria; 020 proteção contra exclusão acidental; 021 português brasileiro; 022 Windows, Linux e macOS (**APROVADO em 2026-12-21**, ver §19; antes: Windows 11 x64); 023 escalas/resoluções; 024 interface responsiva durante tarefas longas; 025 atualizações sem perda; 026 migrações versionadas; 027 modularidade; 028 testes automatizados críticos; 029 logs técnicos; 030 proteção de dados pessoais conforme legislação aplicável. Referência adicional: teclado, contraste, mensagens claras, progresso e cancelamento seguro; não registrar senhas ou conteúdo sensível desnecessário em logs.

## 14. Modelo de dados lógico preliminar

SQLite local; PDFs no filesystem. PKs internas imutáveis; FKs habilitadas; timestamps reais com fuso/UTC e data oficial separada; índices únicos condicionais para atribuições vigentes. Modelo abaixo é conceitual, não DDL definitivo.

| Entidade | Campos/relacionamentos essenciais |
|---|---|
| exercicios | id, ano único |
| tipos_materia | id, nome, sigla, ativo, política de busca |
| sequencias | exercício, escopo geral/tipo, maior número atribuído; chave única por escopo |
| materias | id, estado, versão vigente, criação real, usuário criador |
| materia_versoes | id, matéria, versão, exercício, tipo, números, ementa, data oficial, snapshot selo/tipo, motivo, autor da alteração, data real |
| numeracoes | id, exercício, escopo, tipo quando aplicável, número, matéria/versão, estado reserva/vigente/liberada, datas |
| autores | id, exercício, nome, natureza, ativo |
| versao_autores | versão, autor, snapshot nome; relação N:N |
| documentos | id, SHA-256, caminho relativo, tamanho, criação; blob imutável |
| versao_documentos | versão, documento, papel original/protocolado/comprovante se aprovado |
| assinaturas | documento, assinatura/revisão, resultado, permissões, validador, data |
| rascunhos | id, usuário, documento, dados em preparação, selo, timestamps |
| modelos_selo | id, tipo de modelo, configuração, versão |
| posicoes_selo | versão/rascunho, página, coordenadas, escala, rotação |
| usuarios | id, login único, nome, hash senha, nível, ativo |
| permissoes | id, código único |
| usuario_permissoes | usuário, permissão, concessão |
| auditoria | id, usuário, ação, objeto, valores, motivo, data real |
| configuracoes | chave, valor tipado, escopo institucional/técnico |
| preferencias_usuario | usuário, chave, valor |
| leis | id, jurisdição, tipo, número, ano, ementa, texto, situação |
| fontes_legislativas | lei, origem, URL, coleta, dados de origem |
| indices_textuais | índice FTS5 derivado |
| vetores_semanticos | entidade/versão, modelo, vetor, hash texto |
| backups | id, tipo, base, manifesto, destino, data, estado |
| operacoes_pendentes | id idempotente, tipo, etapa, reserva, manifesto, erro |
| migracoes | versão de esquema, data, resultado |

Cardinalidades: matéria 1:N versões; versão N:N autores/documentos; documento 1:N assinaturas; exercício 1:N autores/sequências; tipo 1:N sequências/versões; usuário N:N permissões; lei 1:N fontes. Unicidade geral e por tipo em atribuições ativas; tratar NULL do escopo geral explicitamente em índices SQLite. Unicidade de documento vigente via tabela/índice de vínculos ativos, não unicidade global que impediria reimportação cancelada. Versões históricas imutáveis; ponteiro vigente atualizado atomicamente. Não excluir autores/tipos vinculados (**APROVADO 2026-12-21:** os nunca usados podem ser excluídos pelo administrador ou suporte, ver §19). Pendente: DER físico, DDL, índices, migrações, regras de integridade e testes de concorrência.

## 15. Arquitetura de referência

Monólito modular, arquitetura hexagonal, offline-first. Um aplicativo instalável, sem servidor obrigatório. Apresentação → casos de uso → domínio; portas definem contratos; adaptadores implementam persistência, PDF, arquivos, OCR, IA, portal, backup, relatórios. Domínio não depende de interface gráfica, SQLite ou rede. Interface não acessa banco diretamente. Serviços de aplicação verificam permissões e coordenam transações. Tarefas longas em workers com progresso; escrita coordenada e instância única como referência. Adaptadores substituíveis; futura migração para PostgreSQL/serviço online não garantida sem trabalho adicional.

Módulos: protocolação/numeração; matérias/versões; autores/tipos; selo/PDF; identidade/permissões; auditoria; pesquisa; acervo; relatórios; armazenamento/backup; configuração; suporte. Dependências explícitas, sem ciclos. Estrutura conceitual: `domain/`, `application/`, `infrastructure/`, `presentation/`, `shared/`, `resources/`, `migrations/`, `tests/`, `docs/`, `installer/`.

### Stack

**APROVADO (2026-12-15):** linguagem única **Java**, decidida após a prova de conceito de selo em PDF assinado (`poc/RELATORIO.md`). Os demais componentes são **REFERÊNCIA** até prova de compatibilidade.

| Componente | Tecnologia |
|---|---|
| Linguagem | Java — **APROVADO**; versão 25 LTS — **APROVADO** (2026-12-15) |
| Build | Gradle 9 (wrapper no repositório; JDK baixado automaticamente pelo toolchain) |
| Desktop | JavaFX (candidato) |
| Banco | SQLite via sqlite-jdbc (inclui FTS5); migrações versionadas (Flyway como candidato) |
| PDF incremental / selo | Apache PDFBox 3 (anotação /Stamp incremental validada na PoC) |
| Validação de assinaturas | DSS da Comissão Europeia (classificou anotação, DocMDP e alterações indefinidas na PoC) |
| Visualização PDF | renderizador do PDFBox ou PDFium via binding (avaliar fidelidade) |
| OCR | Tesseract via Tess4J |
| Semântica | ONNX Runtime Java + tokenizers (DJL); modelo candidato paraphrase-multilingual-MiniLM-L12-v2 |
| Relatórios | Apache POI (XLSX), PDFBox/OpenPDF (PDF), CSV padrão |
| Senhas | Argon2id (Bouncy Castle ou argon2-jvm) |
| Portal | java.net.http + jsoup; adaptadores específicos |
| Testes | JUnit 5 |
| Distribuição | jpackage (runtime embutido) + instalador para Windows, Linux e macOS (APROVADO em 2026-12-21: os três sistemas); avaliar assinatura de código (no macOS, também a notarização) |

Python (pyHanko) foi avaliado e descartado como stack principal: grava o selo corretamente, mas seu validador não reconhece anotações em PDFs assinados (classifica como alteração não explicada). Avaliar licenças: DSS (LGPL 2.1), JavaFX (GPL com Classpath Exception), PDFBox e POI (Apache 2.0), sqlite-jdbc (Apache 2.0), Lucene analysis-common (Apache 2.0, só o radical RSLP), modelos e fontes. Alternativa futura: PostgreSQL para serviço centralizado.

## 16. Critérios de aceitação e provas de conceito

| ID | Cenário | Resultado esperado |
|---|---|---|
| AC01 | Protocolar dois tipos no mesmo ano | Geral avança em ambos; cada tipo tem sequência própria |
| AC02 | Virada de ano | Novas sequências começam sem alterar histórico |
| AC03 | Cancelar e reutilizar | Cancelada permanece histórica; novo ID; reutilização apenas manual autorizada |
| AC04 | Importar PDF vigente idêntico | Bloqueio inclusive por suporte em fluxo normal |
| AC05 | Ementa semelhante | Alerta, consulta e decisão humana; escopo anual correto |
| AC06 | PL com lei semelhante | Resultado distingue lei de projeto e indica fonte |
| AC07 | Portal offline | Protocolo disponível, cobertura da busca sinalizada |
| AC08 | Fechar durante rascunho | Retomar dados persistidos sem número consumido |
| AC09 | PDF com páginas mistas | Selo em todas as páginas permitidas, ajustes individuais preservados |
| AC10 | PDF assinado | Original intacto; validar revisão antes/depois; incompatibilidade sinalizada |
| AC11 | Corrigir qualquer dos nove campos | Nova versão, histórico intacto, auditoria e cópia vigente |
| AC12 | Falha durante correção | Versão anterior permanece vigente se não houve commit |
| AC13 | Interromper em cada etapa de protocolo | Recuperação idempotente, sem duplicidade ou perda silenciosa |
| AC14 | Excluir/modificar cópia externa | Detectar e restaurar a partir do interno |
| AC15 | Operador sem permissão | Operação negada também no caso de uso |
| AC16 | Backup incremental e restauração | Banco e documentos correspondem ao mesmo ponto, hashes conferem |
| AC17 | Atualizar identidade | PDFs históricos inalterados |
| AC18 | Exportar relatório filtrado | Dados, totais e filtros corretos em PDF/XLSX/CSV |
| AC19 | Migração interrompida | Recuperação ou rollback sem perda de dados |
| AC20 | Corpus e máquina de referência | Medir metas RNF e documentar desvios |
| AC21 | Tentar protocolar sem PDF/rascunho válido | Recusar no serviço; não consumir numeração geral ou de tipo |
| AC22 | Selo sobre conteúdo visível no PDF | Listar páginas com possível sobreposição; exigir reposicionamento ou confirmação auditada; sem alteração de versão/numeração se recusado |
| AC23 | Confirmar alerta de outra configuração/PDF | Exigir uma confirmação correspondente ao alerta atual; não dispensar a proteção de assinatura digital |

Provas prioritárias: PDF assinado Gov.br/ICP-Brasil (P1/P2/P3, sem DocMDP, múltiplas assinaturas), visualização e impressão; extração/OCR em documentos reais; similaridade lexical/semântica calibrada com ementas rotuladas; portal real; interrupções de energia simuladas; restauração de cadeias; desempenho; licenças. Testes unitários, integração, ponta a ponta e homologação pelo usuário. Não usar documentos confidenciais em testes externos sem autorização.

## 17. Pendências e sequência de trabalho

1. Revisar decisões pendentes: PDF incompatível com selo, retenção de originais/versões, datas entre exercícios, permissões finais, configurações padrão e recuperação de senha/suporte.
2. Definir portal oficial e amostras de documentos; executar provas de conceito antes de comprometer motor PDF e IA.
3. Detalhar DER físico, dicionário de dados, matriz de permissões, regras de estados e transações, contratos entre módulos.
4. Consolidar SRS e rastreabilidade RF/RNF → critérios de aceitação → testes; IDs RF001–023 e demais redações históricas não recuperadas literalmente devem ser reconciliados, não inventados. Novos requisitos de consultas/configurações receberão IDs após revisão.
5. Definir instalador, atualizações, migrações, rollback, desinstalação sem apagar dados, manual técnico e licenciamento.
6. Definir fluxos de UX e interface definitiva somente após autorização; implementar núcleo, depois interface, testar e homologar.

## 18. Referências técnicas para verificação futura

- ITI: https://validar.iti.gov.br/ — validação oficial; não pressupor que aceita toda anotação.
- pyHanko: https://docs.pyhanko.eu/
- Apache PDFBox: https://pdfbox.apache.org/ — alternativa a investigar.
- SQLite: https://sqlite.org/whentouse.html ; https://sqlite.org/fts5.html ; https://sqlite.org/backup.html
- Qt for Python: https://doc.qt.io/qtforpython-6/
- OWASP Password Storage Cheat Sheet: https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html
- Sentence Transformers: https://www.sbert.net/
- ISO/IEC 25010:2023 — modelo de qualidade.

Estas referências são pontos de partida, não evidência de testes executados. Este documento não constitui código, homologação, parecer jurídico ou garantia de preservação de assinaturas.

## 19. Registro de implementação

**2026-12-15 — APROVADO:** início da implementação pela fundação do projeto e pelo núcleo de numeração em domínio puro (Python, pytest), sem interface, banco ou motor PDF.

Decisões de **REFERÊNCIA** tomadas no código (hoje `src/main/java/gestormaterias/dominio/numeracao/Sequencia.java`), sujeitas à homologação:

- Cada escopo (geral/ano; tipo/ano) é um agregado `Sequencia`; a reinicialização anual decorre de o exercício fazer parte do escopo.
- Estados da atribuição: reservada, vigente, liberada (foi vigente; cancelamento ou correção) e descartada (reserva abandonada antes da confirmação, nunca vigente).
- O maior número atribuído só avança na confirmação. Reserva descartada que ainda era o maior número em uso volta a ser o próximo automático; se um número maior já foi confirmado, ela vira lacuna ~~reutilizável apenas manualmente~~ (desde 2026-12-23, o menor número livre é o próximo automático).
- Atribuição manual (reutilização ou correção) exige justificativa no domínio; a permissão é verificada na camada de aplicação. Número manual acima do maior é aceito e, confirmado, eleva o limite da sequência automática.
- Uma matéria tem no máximo um número vigente e uma reserva pendente por escopo; correção de número = reservar novo, liberar antigo, confirmar novo, na mesma transação.
- Datas reais em `Instant` (UTC). Formato padrão com 3 dígitos (`PL 001/2026`), a tornar configurável.

Testes cobrem AC01, AC02 e AC03 no nível de domínio. AC02 ainda não trata data oficial, fuso institucional nem rascunhos na virada (pendentes no §2).

**2026-12-15 — Prova de conceito de selo em PDF assinado:** concluída com amostras sintéticas (P1/P2/P3, múltiplas assinaturas, páginas mistas) e uma assinatura real Gov.br. Selo como anotação /Stamp incremental preservou a integridade em todos os casos; P1 e P2 são detectados como violação de DocMDP. Pendentes: veredito do ITI e do Adobe, Gov.br com duas assinaturas, ICP-Brasil embutida (adiada pelo usuário). Detalhes em `poc/RELATORIO.md`.

**2026-12-15 — APROVADO:** stack Java (ver §15). Núcleo de numeração reescrito em Java com os mesmos testes; implementação Python removida.

**PENDENTE (novo):** tratamento de PDFs que mencionam assinatura externa sem assinatura embutida (registrar código de verificação?) e de arquivos CAdES `.p7s`.

**2026-12-15 — Persistência da numeração (REFERÊNCIA):** SQLite via sqlite-jdbc e Flyway (`src/main/resources/db/migracao/V1__numeracao.sql`). Tabelas `sequencias` e `numeracoes`; escopo geral com `tipo_id` NULL e índices com `IFNULL(tipo_id, '')`. Configuração: WAL, `synchronous=FULL` (transação confirmada sobrevive a queda de energia, conforme garantia do SQLite; não testado fisicamente), chaves estrangeiras, transações `IMMEDIATE` com espera de bloqueio de 10 s. Proteções no próprio banco: índices únicos parciais (número ativo por escopo; uma vigência e uma reserva por matéria e escopo), gatilhos que impedem contador retroceder, exclusão de histórico, alteração do vínculo histórico, transições de estado inválidas e número vigente acima do contador. Fluxo: reservar geral + tipo numa transação; gerar arquivos fora dela; confirmar ambos numa transação; ao iniciar, descartar reservas pendentes. Testado: AC01 com reinício, ida e volta, correção, falha no meio da transação, queda entre reserva e confirmação (AC13, parcial), 40 reservas simultâneas sem repetição e cada proteção do banco. Pendente: diário de operações com arquivos (§5), permissões no serviço (§7) e tabela de tipos de matéria (o `tipo_id` ainda não tem chave estrangeira).

**2026-12-15 — Cadastros de tipos e autores (REFERÊNCIA, migração V2):**

- Tipo: ID interno imutável, nome (até 120), sigla opcional (até 12; letras, números, ponto ou hífen, sem espaços), descrição opcional, ativo. Nome e sigla não se repetem, comparados sem acentos, caixa ou espaços extras ("Projeto de Lei" = "PROJETO DE LEI").
- Autor: ID, exercício, nome (até 200), natureza pessoa/órgão, ativo e referência ao registro de origem quando copiado. Nome não se repete no mesmo exercício, com a mesma comparação.
- Cópia entre exercícios: recebe a lista escolhida pelo usuário; se houver homônimo no destino, nada é copiado (tudo ou nada). A cópia começa ativa, mesmo que a origem esteja inativa.
- **Sem exclusão física** de tipos e autores nesta versão: o banco recusa a exclusão e o usuário desativa. Registro inativo continua no histórico e nas consultas, mas não pode ser usado em novos protocolos. Isso é mais restritivo que "impedir exclusão de registros vinculados"; ~~**PENDENTE**: confirmar ou permitir excluir registros nunca usados~~ — decidido em 2026-12-21: permitir excluir os nunca usados (ver "Selo padrão por tipo, Dados da Câmara obrigatórios e exclusão de cadastros nunca usados").
- A numeração só reserva números para tipo cadastrado e ativo; o banco recusa sequência de tipo inexistente.
- Ainda não implementados: política de busca de similaridade por tipo (§8), permissões e auditoria dos cadastros (§7).

**2026-12-15 — APROVADO:** Java 25 (LTS mais recente) no lugar de Java 21, para maior período de suporte. Gradle atualizado de 8.14 para 9.9.4. Testes executados com `--enable-native-access=ALL-UNNAMED`, exigido pelo Java 25 para a biblioteca nativa do sqlite-jdbc; o mesmo parâmetro deverá constar do lançador do aplicativo. Versões curtas (26, 27) descartadas por terem suporte de apenas seis meses. A PoC em `poc/java` permanece em Java 21 por ser código descartável.

**2026-12-16 — Revisão do código e correções:**
- Exercício do protocolo passa a ser calculado pelo relógio no fuso institucional; o serviço não aceita mais ano informado por quem chama (impede protocolo retroativo, §1). **REFERÊNCIA aprovada pelo usuário:** fuso padrão `America/Fortaleza` (horário de Brasília, sem horário de verão), a tornar configuração institucional.
- Datas reais gravadas em UTC com largura fixa (microssegundos), para que a ordem do texto seja a cronológica em consultas e relatórios.
- Normalização de texto trata espaço não separável, espaços Unicode e caracteres invisíveis; a chave de comparação usa NFKD ("1º" = "1o").
- Trava de instância única na pasta de dados (`TravaDeInstancia`), pré-requisito para descartar reservas pendentes ao iniciar.
- Consultas em conexão somente leitura, que não esperam gravações em curso (WAL).
- Validações de dados do usuário lançam erros de domínio, não erros técnicos.

**2026-12-16 — Matéria com versões (REFERÊNCIA):** agregado `Materia` (identificador interno imutável, estado PROTOCOLADA/CANCELADA) com lista de `VersaoDaMateria` imutáveis; migração `V3__materias.sql` (`materias`, `materia_versoes`, `versao_autores`). Cada versão guarda exercício, tipo (com nome e sigla da época), os dois números e o vínculo às atribuições de numeração, ementa, autores em ordem (com nome da época), data oficial, campos alterados, motivo e data real. Protocolo em duas transações (reserva → [PDF, futuro] → confirmação + versão 1), descartando a reserva em caso de falha. Correção implementada para 6 dos 9 campos aprovados (números geral e da matéria, tipo, ementa, autores, data oficial); selo e PDF original entram com o módulo de PDF. Mudança de tipo dá o próximo número automático do novo tipo (ou número manual) e libera o antigo. Data oficial corrigida deve ficar no mesmo exercício e não pode estar no futuro (proposta do §2 adotada como referência). Autor já vinculado e depois desativado pode permanecer na correção; autor novo precisa estar ativo. Cancelamento definitivo libera os dois números. Proteções no banco: versões e autores de versão imutáveis, nada excluído, cancelamento terminal, versão vigente só avança de uma em uma, números de versão nova devem ser atribuições vigentes da própria matéria. Pendente: permissões, auditoria, senha na correção/cancelamento (§7), duplicidade por hash (§8), PDF e selo (§4).

**2026-12-16 — Console de testes (provisório):** a pedido do usuário, para testar de tempos em tempos conforme o código avança. Menu em texto (`gestormaterias.console.ConsoleDeTestes`) aberto por `testar.bat` (Windows) ou `testar.sh`, com banco próprio em `dados-de-teste/`. Cobre tipos, autores, protocolo, listagem, histórico de versões, correção, cancelamento e situação da numeração. **Não é a interface definitiva** (§11 continua dependendo de autorização); será removido ou mantido só como ferramenta de desenvolvimento quando a interface existir. Montagem do aplicativo em `gestormaterias.Sistema`: trava de instância única → banco com migrações → descarte de reservas pendentes. Testado neste ambiente (Linux) com acentos em terminal real e com entrada redirecionada; no Windows ainda não foi testado.

**2026-12-16 — Usuários, permissões e auditoria (§7) — REFERÊNCIA:**
- *Papéis:* suporte, administrador e operador. Suporte e administrador têm todas as permissões operacionais; o operador tem só as concedidas, entre: protocolar, consultar, corrigir, cancelar, reutilizar números (escolher número manualmente na correção), gerir cadastros de tipos e autores, exportar e configurar selos (as duas últimas ainda sem operação correspondente). Tipos e autores são visíveis a qualquer usuário ativo, porque são necessários para protocolar.
- *Contas:* a configuração inicial (banco sem usuários) cria a conta de suporte e a do primeiro administrador. Administrador cria usuários com senha temporária, que precisa ser trocada no primeiro acesso antes de qualquer operação. Login não muda e usuário não é excluído (só desativado), para preservar a auditoria. Só o suporte altera, desativa ou redefine a senha da conta de suporte e só ele atribui esse papel. Ninguém desativa a própria conta nem muda o próprio papel. Sempre resta ao menos um administrador ativo (regra também no banco).
- *Senhas:* de 8 a 128 caracteres, diferentes do login. Argon2id (Bouncy Castle) com 64 MiB, 3 passagens e 1 faixa, no formato PHC, com normalização NFC; cerca de 0,46 s por verificação no ambiente de desenvolvimento (medir na máquina de referência, §13). Compatibilidade conferida com a implementação de referência (argon2-cffi), nos dois sentidos, com e sem acentos. Sem senha mestra.
- *Reautenticação (RF084):* correção, cancelamento e redefinição de senha de outro usuário pedem a senha de quem faz. A permissão é conferida antes de pedir a senha.
- *Verificação:* permissões e situação da conta são lidas do banco a cada operação, dentro da transação; revogar permissão ou desativar conta vale imediatamente, mesmo com a sessão aberta (AC15 atendido no caso de uso).
- *Auditoria (RF083):* gravada na mesma transação da operação, imutável no banco. Registra data real, usuário (login da época), ação, registro afetado, valores anteriores e novos (só os campos alterados) e motivo. Registra entradas, entradas recusadas (inclusive com o login digitado), senha de confirmação incorreta, gestão de usuários, cadastros, protocolo, correção, cancelamento, configuração inicial e recuperação de reservas na abertura. Consultas não são registradas. Consulta à auditoria reservada a administrador e suporte.
- *PENDENTE:* ~~recuperação de acesso se todas as senhas de gestor forem perdidas~~ (APROVADO em 2026-12-21: códigos de recuperação, ver "Recuperação de acesso"); chave digital de suporte (adiada pelo §7); se o login digitado em tentativa recusada deve continuar na auditoria (pode conter senha digitada por engano no campo de login); relatório de auditoria com filtros por período (§11).

**2026-12-16 — Bloqueio por senhas erradas (§7) — REFERÊNCIA, implementado a pedido do usuário:** 5 senhas erradas seguidas bloqueiam a conta por 15 minutos. Contam as senhas erradas ao entrar e ao confirmar operação sensível (correção, cancelamento, redefinição de senha, troca da própria senha). Durante o bloqueio a senha nem é conferida (nem a certa entra) e novas tentativas não prolongam o prazo. Senha certa zera a contagem; vencido o bloqueio, a contagem recomeça do zero. O bloqueio é temporário de propósito, para que ninguém consiga trancar de vez a conta do único administrador errando a senha. Administrador desbloqueia antes do prazo (a conta de suporte, só o suporte); redefinir a senha também desbloqueia. Bloqueio e desbloqueio ficam na auditoria. Login inexistente não tem contagem (não há conta a bloquear). Migração `V5__bloqueio_de_senha.sql`.

**2026-12-16 — Suporte isento do bloqueio (APROVADO pelo usuário):** a conta de suporte nunca é bloqueada por senhas erradas. As tentativas continuam contadas e registradas na auditoria (entrada recusada, senha de confirmação incorreta), mas não geram bloqueio. Quem recebe o papel de suporte deixa de estar bloqueado. Consequência conhecida: tentativas de adivinhar a senha do suporte não são interrompidas; o custo do Argon2id (cerca de 0,5 s por tentativa) as torna lentas, e senha forte nessa conta é essencial.

**2026-12-16 — Importação de PDF, rascunhos e duplicidade (§2 passos 1–3, §5, §6, §8) — REFERÊNCIA:**
- *Guarda interna:* cada PDF é copiado para `<pasta de dados>/documentos/ab/<sha256>.pdf`, endereçado pelo SHA-256 do conteúdo; o mesmo conteúdo é guardado uma vez e compartilhado por rascunhos e versões. A cópia vai primeiro para `documentos/tmp/` (calculando o hash), é gravada no disco (`fsync`), analisada e só então promovida por renomeação atômica, antes da transação que a registra no banco: falha deixa no máximo um arquivo sem referência, nunca referência sem arquivo. O arquivo analisado é a cópia, não o do usuário, que pode mudar durante a importação. Arquivos guardados ficam somente leitura; o banco proíbe alterar ou excluir o registro (`documentos`). Cópias temporárias que sobram de uma queda são apagadas na abertura. Limite de 100 MB por PDF, a confirmar com o uso real. Arquivos sem referência ainda não são removidos (a tratar com o backup, §10).
- *Análise (PDFBox 3.0.8):* confere o cabeçalho `%PDF-`, abre sem alterar, conta páginas e assinaturas e lê o nível DocMDP (P1/P2/P3) da assinatura certificadora. Recusa arquivo que não é PDF, danificado, sem páginas ou com senha de abertura; aceita PDF criptografado sem senha de abertura, marcado como protegido. **Contar assinaturas não é validá-las:** validação criptográfica e de alterações permitidas fica para o módulo do selo (DSS, §15). PDF assinado é sinalizado ao usuário e guardado intacto.
- *Rascunho:* criado na importação; guarda PDF, nome do arquivo, tipo, ementa e autores (pode ficar incompleto), responsável e datas; não consome número, sem expiração. Estados ABERTO → PROTOCOLADO ou DESCARTADO, ambos terminais (descartar não apaga, para histórico). Importar um PDF que já tem rascunho aberto retoma esse rascunho (no banco: no máximo um rascunho aberto por PDF). Visibilidade dos rascunhos: ver a entrada seguinte (APROVADO: só quem criou). Auditoria registra criação e descarte; o preenchimento não, por não ser ato oficial. Ainda não guarda selo nem posição por página (módulo do selo).
- *Protocolo a partir do rascunho:* transação 1 confere rascunho completo, tipo, autores e duplicidade e reserva os números; fora de transação, confere que o PDF guardado existe e não foi alterado (ponto em que o selo será gerado); transação 2 confirma os números, grava a versão 1 com o PDF original e encerra o rascunho. Se o rascunho mudar entre as etapas, o protocolo é recusado e a reserva descartada. O protocolo sem PDF existia só para testes nesta etapa histórica; foi removido na correção 01 da auditoria, em 2026-12-22.
- *Duplicidade (§8, AC04):* PDF com o mesmo SHA-256 do original vigente de matéria protocolada é recusado na importação, no protocolo e na correção, para qualquer usuário, inclusive suporte, informando a matéria. Matéria cancelada não conta: o PDF pode ser importado de novo como novo registro. No banco, a tabela `documentos_vigentes` (PDF → matéria, ambos únicos) é mantida por gatilhos ao gravar versão e ao cancelar. Por enquanto só o PDF original é comparado; o PDF protocolado (com selo) entra com o selo.
- *Correção do PDF original (7º dos 9 campos):* cria nova versão apontando o novo PDF; as versões anteriores mantêm o seu, que continua guardado. Exige permissão, senha e motivo, como as demais correções; não aceita PDF de outra matéria vigente; o PDF pode ser substituído mas não removido (regra também no banco). Matérias protocoladas antes deste módulo ficam sem PDF até uma correção.
- Migração `V6__documentos_e_rascunhos.sql`; bancos existentes são atualizados sem perda (conferido abrindo um banco da versão anterior).
- *PENDENTE:* exclusão de rascunhos e de arquivos sem referência. (Fluxo de PDF assinado incompatível e visibilidade dos rascunhos decididos na entrada seguinte.)

**2026-12-16 — Decisões do usuário sobre PDF assinado e rascunhos (APROVADO):**
- *PDF assinado que não aceita o selo (§4):* comprovante de protocolo separado. O PDF assinado é guardado e entregue sem alteração, acompanhado do comprovante. A implementar com o módulo do selo; pendentes o conteúdo e o formato do comprovante e como ele aparece na pasta externa.
- *Rascunhos privados (§6):* cada rascunho é visto, retomado, alterado, protocolado e descartado só por quem o criou, inclusive em relação a administrador e suporte. Para os demais o rascunho não existe ("rascunho não encontrado"), sem revelar de quem é. Migração `V7__rascunhos_por_usuario.sql`: no máximo um rascunho aberto por usuário e PDF.
- *Consequência (REFERÊNCIA):* dois usuários podem preparar o mesmo PDF sem saber um do outro; o primeiro a protocolar vence e o segundo recebe o bloqueio de duplicidade (§8), sem consumir número. **APROVADO:** rascunhos abertos de usuário desativado continuam guardados, sem efeito na numeração, e ninguém os vê; voltam a aparecer se a conta for reativada.

**2026-12-16 — Selo e comprovante (§4, §6, §8) — REFERÊNCIA, salvo indicação:**
- *Selo:* anotação /Stamp vetorial e imprimível, com aparência própria, gravada por atualização incremental (técnica validada na PoC): o PDF protocolado começa byte a byte com o original, que continua guardado à parte. A página não é reconstruída nem rasterizada; anotações existentes são preservadas. Após gerar, o sistema confere que os bytes do original ficaram intactos, que o número de páginas é o mesmo e que há um selo em cada página.
- *Modelos (APROVADO):* Institucional (moldura, "PROTOCOLO GERAL Nº", identificação, data e hora), Minimalista (filete lateral, duas linhas) e Compacto em linha (uma linha, só texto). Tamanho 75 × 15 mm (compacto 75 × 7 mm), cor azul-escura, fonte Helvetica; texto reduzido automaticamente se não couber. Conteúdo: os campos essenciais (protocolo geral e identificação) e a data e hora oficial. Ainda não implementados: instituição e demais campos opcionais, ~~logo SVG~~ (feita, ver "Logo da Câmara no selo"), cores, fontes e transparência configuráveis (dependem das configurações institucionais, §12).
- *Posição:* grade 3 × 3 sobre a área visível da página (CropBox e rotação da página considerados), margem de 10 mm, rotação 0/90/180/270° e escala de 50% a 200%. Uma posição vale para todas as páginas e cada página pode ter ajuste próprio (RF050–057). Selo que não cabe na página é recusado com a página indicada. Padrão: Institucional no topo à direita, deitado, 100%; "memória da última posição" e padrão por tipo continuam pendentes (§4). (Atualizado em 2026-12-22: também posição livre; ver "Selo em posição livre".)
- *Comprovante (APROVADO, conteúdo conforme sugestão aceita):* PDF assinado ou protegido pelo autor nunca é alterado; recebe o comprovante. Como a validação de assinaturas (DSS) ainda não foi implementada, a compatibilidade com o selo não pode ser confirmada, então todo PDF assinado recebe comprovante por enquanto.
- *Prévia (RF111):* gerada a partir do rascunho com números "000" e a hora atual, num arquivo à parte, sobrescrito a cada prévia; não consome número.
- *Protocolo:* o PDF protocolado é gerado entre a reserva e a confirmação dos números; se a geração ou a conferência falhar, a reserva é descartada e o rascunho continua aberto.
- *Correção:* toda correção de matéria com PDF regenera o PDF protocolado a partir do original, nunca sobre o selo anterior; versões anteriores mantêm os seus arquivos. Implementados os dois campos que faltavam: modelo/aparência do selo e posição/escala/rotação, completando os 9 campos aprovados (§6). Trocar o PDF original por um assinado passa a entregar comprovante. A geração na correção ocorre dentro da transação, para que a versão nova só exista com o seu arquivo.
- *Duplicidade:* o PDF protocolado também passa a contar (§8): PDF com selo baixado do portal e reimportado é recusado.
- *Matérias da etapa anterior:* versões com PDF original e sem PDF protocolado são aceitas; uma correção (inclusive só de selo) gera o PDF protocolado.
- Migração `V8__selo.sql`. Verificado visualmente (páginas renderizadas) para os três modelos, selo em pé, escala, página girada e CropBox deslocado; nos testes automáticos, por amostragem de pixels.
- *Pendentes:* ~~cópia externa na pasta de fácil acesso~~ (implementada em seguida, ver abaixo); validação de assinaturas antes e depois (DSS) para permitir selo em PDF assinado compatível (P3, sem DocMDP); ~~alerta de sobreposição do selo com o conteúdo da página~~ (dispensado pelo usuário, ver "Fundo branco no selo"); testes em visualizadores e impressão reais.

**2026-12-16 — Cópia externa na pasta de fácil acesso (§5, §6, §11, AC14) — REFERÊNCIA, salvo indicação:**
- *Pasta (APROVADO: escolhida pelo usuário):* escolhida pelo administrador ou suporte, que informa o caminho completo de uma pasta existente com permissão de gravação. Fica no banco e na auditoria. Ao trocar de pasta, todas as matérias são copiadas para a nova; os arquivos da pasta anterior ficam onde estão. Sem pasta escolhida, nada é copiado e as cópias ficam pendentes.
- *Nomes:* `<exercício>/<nome do tipo>/<identificação>.pdf`, por exemplo `2026/Projeto de Lei/PL 001-2026.pdf`, com "/" da identificação trocada por "-". O exemplo da §5 usava o plural ("Projetos de Lei"); como o plural não é cadastrado e gerá-lo seria inventar regra, usa-se o nome do tipo como está. Se for preciso o plural, ele entra como campo do tipo. O nome do tipo vem da versão: renomear o cadastro não move arquivos já copiados. Nomes são higienizados para Windows (caracteres proibidos, nomes reservados, pontos finais, tamanho).
- *Conteúdo (APROVADO para o comprovante):* só a versão vigente. PDF com selo; ou PDF assinado intacto com `... - comprovante.pdf` ao lado; matérias protocoladas antes do selo copiam o PDF original. Matéria sem PDF não gera cópia.
- *Diário:* protocolo, correção e cancelamento marcam a cópia como pendente na mesma transação e a fazem logo depois de confirmados. Falha na pasta externa não desfaz a operação: a matéria fica pendente, com o motivo, e a cópia é repetida na abertura do aplicativo. A gravação usa arquivo temporário na mesma pasta, confere o SHA-256 e substitui numa só etapa. Pasta ausente (unidade de rede desconectada) não é recriada.
- *Segurança dos arquivos do usuário:* o sistema registra cada arquivo que grava (caminho e SHA-256) e só substitui ou apaga arquivo registrado com o mesmo conteúdo. Arquivo desconhecido no destino, ou alterado fora do sistema, deixa a matéria em *conflito* e não é tocado. Na correção, a cópia é substituída e, se o nome mudou (tipo ou número), a antiga é apagada; no cancelamento, é retirada (RF125). Arquivo a retirar que foi alterado fora do sistema é mantido, com aviso.
- *Verificação e restauração (AC14):* a verificação confere todas as matérias pelo SHA-256, grava o que falta ou está desatualizado e lista os conflitos. A restauração renomeia o arquivo divergente para `... (arquivo anterior).pdf`, sem apagar nada, grava a cópia certa e fica na auditoria. Ambas usam a permissão "exportar", que até aqui não tinha operação; escolher a pasta é do administrador e do suporte.
- Migração `V9__copia_externa.sql` (configurações, situação das cópias e registro de arquivos gravados). Testado com banco da etapa anterior: as matérias existentes foram copiadas ao escolher a pasta e a cancelada não.
- *Pendentes:* abrir o PDF ou a pasta e copiar o caminho a partir da interface definitiva; cópia em pasta de rede sob uso concorrente (arquivo aberto no leitor de PDF no Windows impede a substituição: a cópia fica pendente e é repetida); plural do tipo, se desejado; lembrar que cópia no mesmo disco não é backup (§5).

**2026-12-18 — Selo em PDF assinado, com validação das assinaturas (§4, RF092–096) — REFERÊNCIA, salvo indicação:**
- *Validador:* DSS 6.5.1 (Comissão Europeia), o mesmo da prova de conceito, sem acesso à rede. A confiança na cadeia de certificados (ICP-Brasil, Gov.br) não entra na decisão, conforme a decisão de não usar por enquanto o resultado do ITI: o selo não altera essa confiança, e conferi-la exige raízes e listas de revogação ainda não configuradas. Entram: integridade criptográfica de cada assinatura e carimbo do tempo, intervalo assinado e classificação das alterações.
- *Sem tentativa de selo (comprovante direto):* PDF protegido (criptografado) e assinatura certificadora P1 ou P2 (APROVADO no §4: bloquear).
- *Com tentativa de selo:* PDF com assinatura de aprovação sem DocMDP, ou certificação P3. O selo é gravado na revisão incremental e as assinaturas são validadas antes e depois. O selo só é entregue se: todas as assinaturas e carimbos já conferiam no PDF recebido e continuam conferindo; o PDF recebido não tinha alteração indefinida depois de assinado; o selo só acrescenta criação de anotação (nenhuma alteração nova de formulário, assinatura, extensão ou indefinida); não há diferença visual ou de páginas nova na revisão assinada. Alterações que o PDF já tinha, como uma segunda assinatura, não contam contra o selo.
- *Selo sobre a marca visível de uma assinatura ou outra anotação:* protocolo e prévia são recusados com a página indicada, sem consumir número, para que o usuário escolha outra posição.
- *Demais recusas ou resultado inconclusivo (inclusive falha do validador):* entrega por comprovante (APROVADO), com o motivo impresso no comprovante ("Selo não aplicado: ...") e registrado na auditoria.
- *Correção:* mantém a forma de entrega da versão vigente, salvo troca do PDF original ou pedido expresso de selo. Assim, corrigir a ementa de uma matéria entregue com comprovante não a passa para selo. Pedido de selo que a validação recusa é erro, com o motivo; não vira comprovante em silêncio. Passar de comprovante a selo com o mesmo PDF corrige modelo e posição do selo; o contrário, a aparência.
- *Verificado:* testes automáticos com assinaturas criptográficas reais feitas com certificado de teste gerado na hora (aprovação, P1, P2, P3, duas assinaturas, marca visível, PDF alterado depois de assinado, alteração de conteúdo); amostra real R1 do Gov.br (fora do Git): selo aceito, como na prova de conceito. Validação de um PDF de uma página: cerca de 0,2 s, e 1,4 s na primeira do dia (carga do validador).
- *Pendentes:* veredito do validar.iti.gov.br e do Adobe sobre PDFs selados pelo aplicativo; amostras com várias assinaturas Gov.br, ICP-Brasil embutida (PAdES) e carimbo do tempo/LTV (PAdES-LT/LTA), que não puderam ser testadas; confiança na cadeia ICP-Brasil, se for desejada como informação no comprovante.

**2026-12-18 — Dados da Câmara no selo e no comprovante (§4, §7, §12, RF062–068) — REFERÊNCIA, salvo indicação:**
- *Campos:* nome da instituição (obrigatório), departamento, município com UF (sempre juntos; UF conferida entre as 27 siglas), CNPJ e texto livre do selo (até 80 caracteres), todos opcionais. O CNPJ é conferido pelos dígitos verificadores e aceita o formato alfanumérico da Receita Federal (IN RFB 2.229/2024, letras valendo o código ASCII menos 48). A Câmara escolhe quais campos opcionais aparecem no selo; o padrão sugerido ao preencher pela primeira vez é só o nome.
- *Quem altera:* administrador ou suporte ("gestão institucional", §7); qualquer usuário consulta. Cada alteração é registrada na auditoria com os valores anteriores e novos.
- *Histórico (§12, "snapshots"):* cada alteração é um registro novo, protegido no banco contra alteração e exclusão. A versão da matéria guarda o registro usado no protocolo, e a correção reaproveita esse registro: mudar os dados da Câmara não muda nenhuma matéria já protocolada, nem quando ela é corrigida e o selo é refeito. Matérias protocoladas antes do preenchimento continuam sem os dados. A prévia usa os dados atuais.
- *Selo:* os campos opcionais aparecem só no modelo Institucional, acima dos essenciais, nesta ordem: instituição; departamento; município/UF, CNPJ e texto livre numa linha. Cada linha a mais aumenta o selo em 3 mm (de 15 até 24 mm de altura; a largura continua 75 mm). O Minimalista e o Compacto em linha ficam como aprovados, só com os campos essenciais, porque não há espaço legível para mais texto em 75 mm. **APROVADO (2026-12-18).**
- *Comprovante:* cabeçalho com todos os dados preenchidos (nome, departamento, município/UF e CNPJ), independente da escolha do selo; o texto livre é só do selo.
- *Preenchimento:* não é obrigatório para protocolar (os campos obrigatórios são pendência do §12); o console avisa enquanto não estiverem preenchidos.
- *Verificado:* testes automáticos (CNPJ numérico e alfanumérico, validação, permissão, auditoria, imutabilidade no banco, selo, comprovante, prévia e correção mantendo os dados da época); no console, com PDFs fictícios assinados de verdade, o selo com três linhas de cabeçalho foi aceito pela validação das assinaturas, e a correção feita depois da troca do nome manteve o nome antigo.
- *Pendentes:* ~~logo SVG (§4, RF069–076)~~ (feita, ver "Logo da Câmara no selo"); ~~fuso institucional como configuração~~ (feito, ver "Virada do ano e relógio do computador"); cores, fontes e transparência do selo; ~~campos obrigatórios~~ (nome da instituição, ver "Selo padrão por tipo, Dados da Câmara obrigatórios…").

**2026-12-18 — Pesquisa e relatórios (§11, AC18) — REFERÊNCIA, salvo indicação:**
- *Decisões do usuário (APROVADO, 2026-12-18):* o livro geral de protocolos lista só as matérias protocoladas, e as canceladas têm relatório próprio; a ordem do livro é a do número do protocolo geral; no relatório por autor, a matéria conta para cada coautor, e o total geral conta cada matéria uma vez; exportação em PDF, CSV e XLSX já neste passo.
- *Pesquisa rápida:* um campo. Número ("45" ou "45/2026") procura o protocolo geral; sigla e número ("PL 12/2026") procura a matéria do tipo; o resto procura palavras. Inclui as canceladas, marcadas, para que nada fique escondido de quem procura.
- *Pesquisa avançada:* filtros combináveis: exercício (ou todos), intervalo do protocolo geral e do número da matéria, tipos, autores (do exercício escolhido, porque o cadastro de autores é anual), período pela data oficial no fuso institucional, palavras, situação (protocoladas, canceladas ou todas), corrigidas ou não, com PDF assinado ou não. Ordem: protocolo geral (crescente ou decrescente), data oficial, tipo e número, ou relevância (só com palavras). Paginação de 20 em 20 no console.
- *Palavras:* índice textual FTS5 do SQLite sobre a versão vigente: identificação (com o protocolo geral), tipo, autores e ementa. Não diferencia maiúsculas nem acentos, aceita o começo da palavra ("denomin" acha "denominação") e exige todas as palavras. O texto digitado nunca é interpretado como sintaxe da busca. O índice é atualizado na mesma transação que grava a matéria (protocolo, correção, cancelamento) e foi preenchido na migração para as matérias existentes.
- *Relatórios:* livro geral de protocolos, matérias canceladas (com data e motivo), por tipo, por autor (presença, como autor principal e como coautor), produção mensal (tipos nas colunas) e resultado da pesquisa. Todos aceitam os filtros da pesquisa; os textos são os da versão vigente. Rascunhos nunca entram.
- *Formatos:* PDF em A4 deitado, com os dados da Câmara, título, filtros, data e emissor, cabeçalho das colunas repetido em cada página, linhas longas continuadas na página seguinte e "Página x de y". CSV em UTF-8 com BOM (para o Excel reconhecer os acentos), separador ponto e vírgula por padrão (vírgula ou tabulação como opção), só a tabela. XLSX (Apache POI 6.0.1) com cabeçalho institucional, filtro automático, cabeçalho congelado e notas. Proteção contra fórmulas: no CSV, texto que começa com =, +, -, @, tabulação ou retorno recebe um apóstrofo; no XLSX, todo texto é gravado como texto, nunca como fórmula.
- *Arquivos:* gravados na pasta escolhida (padrão: `relatorios` dentro da pasta de dados), com nome como `Livro geral de protocolos - 2026-12-18 1015.pdf`; nunca sobrescrevem (acrescentam " (2)"), e um arquivo pela metade é apagado se a gravação falhar.
- *Permissões:* pesquisar e montar relatórios exigem "consultar"; exportar exige também "exportar". Consultas e exportações não são registradas na auditoria, como as demais consultas (§7).
- *Verificado:* testes automáticos de filtros, palavras sem acento, sintaxe digitada, fuso no período, ordens, paginação, pesquisa rápida, índice após correção e cancelamento, permissões, conteúdo de cada relatório, coautoria, e leitura de volta dos arquivos PDF (inclusive com várias páginas e uma ementa de 4.000 caracteres), CSV e XLSX; no console, a migração indexou as matérias já existentes e as exportações abriram corretamente.
- *Pendentes:* relatórios de correções, de reutilizações de número e de auditoria com filtros por período; filtro por usuário que protocolou; ~~pesquisa no texto integral dos PDFs~~ (feita, ver "Pesquisa no texto dos PDFs"); ~~OCR~~ (feito, ver "OCR dos PDFs digitalizados"); pesquisa semântica; consulta de versões anteriores (a pesquisa olha a versão vigente); filtros favoritos; medição dos tempos de RNF002, RNF003 e RNF007 na máquina de referência.


**2026-12-18 — Backup e restauração (§10, RF153–166, AC16) — REFERÊNCIA, salvo indicação:**
- *Regra (APROVADO no §10):* completo a cada 7 dias e incremental diário; guarda todos os backups dos últimos 30 dias e o último completo de cada um dos últimos 12 meses; destino escolhido pelo administrador ou suporte; compressão; verificação; backup manual; restauração assistida. Dias contados no fuso institucional.
- *Incremental:* cada backup traz o retrato completo do banco, que é pequeno; o incremental economiza nos PDFs, que são o grosso, e traz só os guardados depois do último completo. Os demais são lidos desse completo na restauração. Assim, restaurar qualquer backup exige no máximo dois arquivos, e a perda de um incremental não afeta os outros. Tecnicamente, é um backup diferencial em relação ao completo da semana; um incremental encadeado (cada dia dependendo do anterior) economizaria pouco mais e tornaria a restauração frágil. **APROVADO (2026-12-18).**
- *Sem serviço em segundo plano:* o backup devido é feito ao abrir o aplicativo ("execução pendente ao abrir") e a interface definitiva também deve verificar de tempos em tempos enquanto estiver aberta. Sem pasta configurada, nada é feito e o administrador é avisado ao entrar.
- *Arquivo:* ZIP comum (`<destino>/gestor-materias-backups/2026-12-18 093000 completo.zip`), legível por qualquer descompactador, com `manifesto.txt` (identificação, tipo, completo de base, versão do banco, SHA-256 e tamanho do banco e de cada PDF, e em qual backup cada PDF está), `banco.db` e `documentos/ab/<sha256>.pdf`.
- *Consistência banco/PDFs (AC16):* o banco é copiado com `VACUUM INTO` numa transação de leitura (retrato consistente sem parar o uso e sem copiar o arquivo em uso nem o diário WAL) e conferido com `integrity_check`. Os PDFs incluídos são exatamente os registrados nesse retrato, conferidos pelo SHA-256 enquanto são copiados. Como a guarda interna nunca altera nem apaga um PDF, todos existem no momento do retrato. Rascunhos, usuários, configurações, auditoria e histórico entram junto, porque estão no banco. Ficam de fora a pasta externa (regenerável), as prévias e os temporários.
- *Gravação e verificação:* nome provisório `.zip.parcial`, gravação forçada no disco e renomeação; depois o arquivo é relido por inteiro e cada parte conferida com o manifesto antes de o backup ser dado como concluído. A opção "verificar" relê todos os backups da pasta (arquivo danificado, PDF alterado, completo de base ausente).
- *Retenção:* aplicada só depois de um backup bem-sucedido. Nunca apaga o backup mais recente nem um completo do qual dependa um incremental guardado, e só toca nos arquivos que reconhece como seus. A remoção fica na auditoria.
- *Histórico e avisos:* cada execução (concluída ou com falha, com o motivo) fica na tabela `backups` (migração `V12__backups.sql`, protegida contra alteração e exclusão). Ao entrar, o administrador e o suporte são avisados de: pasta não configurada; pasta no mesmo disco dos dados (aceita, com aviso permanente, porque não protege contra falha do disco); pasta inacessível; arquivo ilegível na pasta; último backup com falha; dois dias ou mais sem backup concluído.
- *Restauração:* escolhe-se o backup pela data, na pasta configurada ou em outra (outro disco). Pede a senha e a digitação de "RESTAURAR", depois de avisar que tudo o que foi feito depois daquela data deixa de constar e que os números protocolados depois dela ficam livres de novo. Em duas fases. Com o aplicativo aberto: confere os arquivos, extrai e confere o banco numa área de preparo (`restauracao/`) e recoloca na guarda interna os PDFs que faltarem, também conferidos; nada muda nos dados em uso. Na abertura seguinte, antes de abrir o banco: o banco atual vai para a cópia preventiva (`antes-da-restauracao/<data>/`, não é apagado) e o preparado entra no lugar. Cada passo pode ser repetido se o computador desligar no meio. A restauração fica na auditoria do banco anterior (agendada) e na do restaurado (aplicada), e todas as cópias externas são marcadas para conferência. Pode ser cancelada antes de reabrir. Backup de versão mais nova do aplicativo é recusado.
- *Computador novo:* na configuração inicial, antes de criar as contas, é possível restaurar um backup; só é permitido enquanto o banco não tiver usuários.
- *Antes de atualizar:* quando há migração pendente num banco existente, uma cópia do banco é feita antes (`antes-da-atualizacao/`); se a cópia falhar, a atualização não é aplicada. Fica no mesmo disco: protege contra atualização mal sucedida, não contra falha do disco.
- *Quem faz:* configurar, fazer à mão, verificar, ver o histórico e restaurar são do administrador e do suporte (padrão proposto no §7).
- *Verificado:* testes automáticos de agenda e retenção (um ano e meio de backups simulados), manifesto, completo e incremental, verificação de arquivo danificado e de PDF alterado dentro do ZIP, falha com pasta retirada, 45 dias de backups automáticos com retenção, permissões, senha; e restauração de verdade, com o aplicativo fechado e reaberto: banco de volta ao ponto do backup, PDF apagado da guarda recolocado com hash conferido, cópia preventiva guardada, restauração aplicada uma vez só, restauração em instalação nova e cópia antes da atualização. No console, com a base de demonstração: backup de 46 KB com 7 PDFs, tipo cadastrado depois do backup desfeito pela restauração, e computador novo restaurado com usuários, senhas e matérias.
- *Pendentes:* ~~criptografia do backup~~ (feita: ver "Criptografia do backup" abaixo); ~~frequência e retenção configuráveis pela interface~~ (feito: ver "Regra de backup configurável" abaixo); ~~verificação periódica automática dos backups antigos~~ (feita: ver "Verificação periódica dos backups" abaixo); ~~limpeza das cópias de antes da atualização e de antes da restauração~~ (feita: ver "Limpeza das cópias preventivas" abaixo); desfazer uma restauração pela interface (hoje a cópia preventiva é recolocada pelo suporte); RTO a definir; backup completo no destino antes de atualizar o aplicativo, a fazer junto com o instalador; arquivos sem referência na guarda interna continuam sem remoção.

**2026-12-18 — Relatórios de correções, números escolhidos manualmente e auditoria; filtro por quem protocolou (§11, §7) — REFERÊNCIA, salvo indicação:**
- *Correções de matérias:* uma linha por correção (versão 2 em diante), na ordem da data da correção: data, protocolo geral e identificação da versão criada, número da versão, campos alterados, motivo, quem corrigiu e situação atual da matéria. Aceita os filtros da pesquisa (olhando a versão vigente) e um período próprio, pela data da correção. Quem corrigiu vem da auditoria da correção, gravada na mesma transação da versão nova.
- *Números escolhidos manualmente:* todo número confirmado com escolha manual (reutilização autorizada ou troca de número na correção), com escopo (protocolo geral ou tipo), número, matéria, se o número já tinha sido usado antes por outra matéria, motivo, quem escolheu e se o número continua em uso ou foi liberado depois (com data e motivo). Filtros: exercício e período pela data da escolha. Números automáticos nunca se repetem e não constam. Reservas descartadas também não. Quem escolheu é o usuário da operação (protocolo ou correção) registrada na auditoria logo depois da reserva do número.
- *Registro de auditoria:* só administrador e suporte, como a consulta à auditoria (§7). Filtros: período (data real do registro, no fuso institucional), usuário e ações. Ordem cronológica, com o registro afetado em linguagem legível (identificação da matéria, login, nome do tipo ou do autor, "dados da Câmara") e as alterações como "campo: antes → depois". Limitado a 20.000 linhas por relatório (REFERÊNCIA), com aviso para escolher um período menor.
- *Filtro por quem protocolou:* novo filtro da pesquisa avançada e de todos os relatórios de matérias, a partir da auditoria do protocolo. No console, só aparece para administrador e suporte, porque a lista de usuários é deles.
- *Formatos e permissões:* os mesmos dos demais relatórios (PDF, CSV, XLSX; consultar e exportar), salvo a auditoria, reservada a administrador e suporte.
- *Verificado:* testes automáticos com correções feitas por usuários diferentes, reutilização de número liberado por cancelamento e por correção, períodos, filtro por usuário, ações, campo vazio, permissões e exportação em CSV e PDF; no console, com a base de demonstração, os relatórios de correções em PDF e de auditoria em CSV.
- *Pendentes:* índice por data na auditoria, se o relatório ficar lento com muitos anos de registro (medir na máquina de referência); relatório de rascunhos abertos, se desejado.

**2026-12-18 — Criptografia do backup (§10, §7) — APROVADO, salvo indicação:**
- *Decisão do usuário (2026-12-18):* criptografia **obrigatória**, com **senha do backup** escolhida pelo administrador. Nenhum backup é gravado sem criptografia: enquanto a senha não for definida, nenhum backup é feito e o administrador e o suporte são avisados ao entrar. A senha tem ao menos 12 caracteres e deve ser guardada por escrito em lugar seguro: **esquecida a senha, os backups não abrem em outro computador; não há recuperação.** Os backups antigos, sem criptografia, continuam restauráveis.
- *Por quê:* o backup sai do computador (pendrive, HD externo, pasta de rede) e leva dados pessoais, documentos e os resumos das senhas dos usuários.
- *Formato (REFERÊNCIA):* arquivo `.gmbk` com o mesmo ZIP de antes (manifesto, banco e PDFs) cifrado por inteiro: nada do conteúdo, nem os nomes dos arquivos internos nem o manifesto, aparece em claro. AES-256-GCM em segmentos de 1 MiB (construção STREAM: número do segmento e marca de último segmento no nonce, cabeçalho autenticado em cada segmento), o que detecta bit trocado, segmentos trocados de lugar, arquivo truncado (inclusive na divisa de um segmento) e bytes acrescentados. A chave vem da senha por Argon2id (64 MiB, 3 passagens, os mesmos parâmetros das senhas dos usuários, gravados no cabeçalho); cada arquivo tem a sua chave, derivada da chave da senha e de um sal próprio. Um verificador no cabeçalho distingue senha errada de arquivo danificado. Só o Java e o Bouncy Castle, já usados no projeto.
- *Onde fica a chave (REFERÊNCIA):* no arquivo `backup.chave` da pasta de dados, para que os backups automáticos sigam sem pedir a senha a ninguém. Fica fora do banco, então nenhum backup leva a própria chave; no Linux e no macOS só o usuário que roda o aplicativo pode lê-lo. Quem tem acesso à pasta de dados já tem o banco e os PDFs: a criptografia protege a cópia que sai do computador.
- *Troca de senha:* pede a senha de entrada de quem troca, a nova senha duas vezes e não aceita a própria senha de entrada. Fica na auditoria (sem a senha). As chaves anteriores continuam guardadas neste computador, então os backups já feitos seguem restauráveis aqui; o próximo backup depois de uma troca é completo, para que nenhum incremental dependa de um backup de outra senha.
- *Computador novo ou backup de outra senha:* a listagem mostra os backups "protegidos por outra senha"; informada a senha, eles passam a ser lidos, e a chave fica guardada no computador (a senha atual não muda). Num computador novo, depois de restaurar, o administrador define a senha do backup daquele computador (pode ser a mesma frase).
- *Leitura:* toda leitura do backup (listagem, verificação, restauração) passou a ser sequencial, como exige o arquivo cifrado; na restauração, os PDFs que faltam são extraídos de cada arquivo numa só leitura.
- *Verificado:* testes automáticos do formato (tamanhos de 0 a 2 MiB e mais, cada forma de adulteração, senha certa e errada, arquivo de chaves), backup sem senha recusado e sem gravar nada, regras da senha, troca de senha com completo forçado, outro computador abrindo cada backup só com a senha certa, backup antigo `.zip` verificado e restaurado, e restauração de verdade com reabertura. No console, com a base de demonstração: backup recusado sem senha, senha definida, backup cifrado de 47 KB que não abre num descompactador comum, verificação dos dois formatos, restauração num computador novo (senha errada recusada, a certa aceita, 7 PDFs recolocados, matérias de volta) e nova senha nesse computador.
- *Pendentes:* trocar os parâmetros do Argon2id depois de medir o tempo na máquina de referência (§13); em Windows, a proteção do `backup.chave` depende das permissões da pasta de dados (a definir com o instalador).

**2026-12-18 — Regra de backup configurável (§10, RF frequência/retenção) — REFERÊNCIA, salvo indicação:**
- *O que se configura:* os três números da regra APROVADA no §10, que continua sendo o padrão: dias entre backups completos (7), dias em que todos os backups são guardados (30) e meses em que se guarda o último completo de cada mês (12). Nos dias sem completo, o backup é incremental; com intervalo 1, todo backup é completo. Meses zero desliga a guarda mensal.
- *Limites:* 1 a 31 dias entre completos; 7 a 3.650 dias de guarda, para que um engano de digitação não apague quase todos os backups; 0 a 120 meses. **APROVADO (2026-12-18).**
- *Segurança:* antes de confirmar, o administrador vê quais backups da pasta a nova regra apagaria. Nada é apagado na troca: a limpeza continua sendo feita só depois do próximo backup bem-sucedido, e nunca apaga o backup mais recente nem o completo de que dependa um incremental guardado. Se a regra gravada estiver ilegível, vale a padrão, para nunca deixar de fazer backup.
- *Onde fica:* nas configurações do banco (`politica_backup`). Por isso vai junto no backup e volta com a restauração. A troca fica na auditoria, com a regra anterior e a nova, e aparece como "regra de backup" no relatório de auditoria.
- *Quem faz:* administrador e suporte, como o restante do backup.
- *Verificado:* testes automáticos dos limites, da conversão, de completo diário sem guarda mensal (60 backups: ficam os 8 dos últimos 7 dias), de dez dias de backups com a prévia de dois a apagar confirmada pela limpeza do backup seguinte, das permissões, da auditoria e da regra ilegível. No console, com a base de demonstração: intervalo zero recusado, regra "completo todo dia, 7 dias, sem mensal" aplicada com prévia e registrada na auditoria, e depois a regra padrão restabelecida.

**2026-12-18 — Verificação periódica dos backups (§10, RF integridade) — REFERÊNCIA, salvo indicação:**
- *O que faz:* relê por inteiro (descriptografando e conferindo o SHA-256 de cada parte com o manifesto, e a presença do completo de base dos incrementais) os backups da pasta que não são conferidos há 30 dias. A gravação conta como conferência, porque cada backup é relido ao ser gravado. Detecta a mídia que se degradou com o tempo antes que o backup seja necessário.
- *Quando:* como o backup automático, sem serviço em segundo plano: ao abrir o aplicativo, depois do backup do dia; a interface definitiva também deve chamá-la de tempos em tempos e, de preferência, fora da tela principal, para não atrasar o uso. Para não atrasar a abertura, cada execução relê no máximo 2 GB, do backup conferido há mais tempo para o mais recente; o que passar fica para a próxima. Um backup maior que o limite é verificado sozinho.
- *Histórico:* cada verificação, periódica ou pedida pelo administrador (opção "verificar"), fica na tabela `verificacoes_de_backup` (migração `V13__verificacoes_de_backup.sql`, protegida contra alteração e exclusão), com data, resultado e problema.
- *Backup com problema:* fica na auditoria ("backup com problema na verificação") e gera aviso ao administrador e ao suporte ao entrar, até que uma nova verificação o encontre íntegro. O arquivo não é apagado: a decisão fica com o administrador. Se o problema for no completo mais recente, o próximo backup é completo, para que nenhum incremental dependa dele. Arquivo que nem chega a ser lido continua aparecendo como "ilegível" e não serve de base.
- *Não verificados:* backups protegidos por outra senha só podem ser verificados depois de abertos com ela.
- *Verificado:* testes automáticos simulando 60 dias: backups recém-gravados não são relidos; o completo é relido aos 30 dias e o incremental no dia seguinte; o completo de base apagado da pasta é detectado no incremental, com aviso e auditoria; verificação com falha anterior impede o incremental e é desfeita por uma verificação manual íntegra, registrada com o usuário. No console, a abertura com a migração nova (cópia do banco antes da atualização feita) e a verificação manual da pasta de demonstração. O limite de 2 GB não foi exercitado com arquivos desse tamanho.
- *Valores:* 30 dias entre verificações de cada backup e 2 GB por execução. **APROVADO (2026-12-18).**
- *Pendentes:* medir o tempo de leitura na máquina de referência (§13) e rodar a verificação em segundo plano na interface definitiva.

**2026-12-18 — Limpeza das cópias preventivas do banco (§10, RF limpeza) — APROVADO, salvo indicação:**
- *Decisão do usuário (2026-12-18):* as cópias do banco feitas antes de atualizar o aplicativo (`antes-da-atualizacao/`) e antes de restaurar um backup (`antes-da-restauracao/`) são guardadas por **90 dias**, com limpeza **automática**.
- *Garantias:* nunca apaga a cópia mais recente de cada tipo; nunca apaga uma cópia sem backup concluído depois dela (a cópia de antes da restauração é o único lugar com o trabalho feito entre o backup restaurado e a restauração, até o próximo backup); nada é apagado enquanto houver restauração agendada; só toca no que o aplicativo grava (arquivos `.db` em `antes-da-atualizacao/` e pastas em `antes-da-restauracao/`). REFERÊNCIA: a data da cópia é a do nome, gravada em UTC; na falta, a do arquivo.
- *Quando:* ao abrir, junto com o backup do dia e a verificação periódica. A remoção fica na auditoria ("cópias preventivas antigas do banco removidas"), com os nomes.
- *Consulta:* o administrador e o suporte veem as cópias guardadas, com data, tipo, tamanho e caminho, no menu de backup.
- *Verificado:* testes automáticos com cópias de datas variadas: nada sai sem backup concluído nem com restauração agendada; saem as velhas anteriores ao backup; ficam a mais recente de cada tipo, as de menos de 90 dias, a velha feita depois do último backup e um arquivo estranho na pasta; a remoção vai para a auditoria; a consulta é só de administrador e suporte. No console, a lista das três cópias reais da base de demonstração (todas recentes, nenhuma apagada).

**2026-12-18 — Logo da Câmara no selo (§4, RF069–076, RN020–022) — REFERÊNCIA, salvo indicação:**
- *APROVADO (§4):* logo opcional, só nos modelos Institucional e Minimalista; o Compacto em linha continua só texto; exclusivamente SVG; recolorida automaticamente em cinza claro ou na cor do selo; geometria e proporção preservadas. *Decisão do usuário (2026-12-18):* leitor próprio de SVG em vez de biblioteca externa (Batik).
- *Leitor de SVG (`dominio/selo/LeitorDeSvg`):* lê um subconjunto do SVG e o transforma em formas vetoriais; o PDF recebe vetores, nunca imagem. Aceita `path` (todos os comandos, inclusive arcos, convertidos em curvas), `rect` (com cantos arredondados), `circle`, `ellipse`, `line`, `polyline`, `polygon` e `g`; transformações `matrix`, `translate`, `scale`, `rotate` e `skewX/Y`; estilo herdado por atributo ou `style` (preenchimento, contorno, largura, opacidades, regra par-ímpar, `display` e `visibility`); área pelo `viewBox` ou pela largura e altura. Ignora título, descrição, metadados, `defs` e elementos de editores (Inkscape, Illustrator).
- *Segurança (§4 "sanitizar SVG"):* XML lido sem DOCTYPE e sem entidades externas (recusa XXE e "bomba de entidades"); recusa script, atributos de evento, `href`, `javascript:`, imagem embutida (bitmap), `foreignObject`, `use`, `style`, `a`, animações, texto (com a orientação de converter o texto em curvas no editor), `svg` aninhado, recorte, máscara, filtro, gradiente e qualquer elemento desconhecido, também dentro de formas e de `defs`. Limites: 512 KB por arquivo e 50.000 segmentos.
- *Recoloração:* cada cor vira a sua luminosidade (Rec. 709); o preto vira a cor escolhida, o branco continua branco e os tons intermediários ficam entre os dois. O cinza claro é 62% (RGB 158). Transparência real (§4, "preservar transparência"): as opacidades do SVG (`opacity`, `fill-opacity`, `stroke-opacity`) viram transparência no PDF, e o que está embaixo da logo aparece através dela; as partes sem forma são sempre transparentes. REFERÊNCIA: a opacidade de um grupo vale para cada forma dele; o resultado difere do SVG só onde formas do mesmo grupo semitransparente se sobrepõem.
- *Posição e tamanho:* à esquerda ou à direita do texto, com altura de 50% a 100% da altura útil do selo (padrão 100%). A largura da logo fica limitada a 35% do selo: se for mais larga, a logo é reduzida mantendo a proporção. O texto ocupa o espaço que sobra e continua sendo reduzido automaticamente se não couber. O desenho é recortado na área do `viewBox`.
- *Histórico:* a logo (o texto SVG conferido, cor, lado e tamanho) faz parte dos dados da Câmara (migração V14), num registro protegido contra alteração. O banco recusa valores fora das regras e logo incompleta. Matérias já protocoladas mantêm a logo da época, inclusive quando corrigidas; trocar ou retirar a logo vale a partir do próximo protocolo e das prévias. A auditoria identifica a logo pelo início do SHA-256 do arquivo, com a cor, o lado e o tamanho.
- *Console:* em "Dados da Câmara" → "Alterar", depois dos campos: manter, carregar outra logo (caminho do `.svg`), ajustar cor, lado e tamanho, ou retirar. O SVG é conferido antes das demais perguntas, e a recusa diz o motivo.
- *Verificado:* testes automáticos do leitor (formas, comandos relativos e absolutos, números compactados, arcos, transformações, cores, herança, cada recusa, DOCTYPE/XXE), da logo (limites e igualdade), do selo (gravação incremental que preserva o original, logo à esquerda e à direita, tamanho, cor do selo, Minimalista, Compacto sem logo, texto do selo inalterado) e do banco (gravação e leitura, auditoria, restrições, logo da época mantida na correção). Imagem do selo renderizada nos quatro casos (os dois modelos, as duas cores e os dois lados), com uma logo fictícia. No console, com os dados de demonstração: SVG com texto recusado com orientação, logo fictícia gravada e no histórico, e um requerimento protocolado com a logo no selo.
- *Pendentes:* ~~transparência real~~ (feita no mesmo dia, abaixo); gradientes (hoje recusados, com orientação para trocar por cor sólida); teste com a logo real da Câmara, quando enviada e autorizada; prévia da logo na interface definitiva.

**2026-12-18 — Transparência real da logo do selo (§4) — REFERÊNCIA:**
- *O que mudou:* a opacidade do SVG deixou de ser convertida em tom mais claro (que cobria o que estava embaixo) e passou a ser transparência no PDF (estado gráfico com alfa de preenchimento e de contorno), só nas formas semitransparentes. Formas opacas continuam como antes.
- *Correção junto:* cor, largura do contorno e transparência de cada forma da logo passaram a ser definidas antes do caminho; antes, a cor vinha entre a construção do caminho e a pintura, o que a especificação do PDF não permite (os leitores costumavam tolerar).
- *Verificado:* testes automáticos: num PDF todo vermelho, a logo opaca fica cinza (RGB 158) e a de 50% deixa ver metade do vermelho (R ≈ 206, G ≈ 79); o fluxo de conteúdo do selo não tem operador de cor nem de transparência dentro de caminho, e só a forma semitransparente muda a transparência; o leitor guarda a opacidade separada da cor, multiplicada pela dos grupos. Os dois testes do gerador falham com a versão anterior.

**2026-12-18 — Fundo branco no selo (§4) — APROVADO, salvo indicação:**
- *Decisão do usuário (2026-12-18):* o selo tem fundo branco, para continuar legível quando fica sobre texto ou imagem do documento. Vale para os três modelos (Institucional, Minimalista e Compacto em linha).
- *Consequência:* o que estiver embaixo do selo fica escondido na visualização e na impressão. O conteúdo original continua no arquivo, intacto (gravação incremental), e o selo é uma anotação por cima. *Decisão do usuário (2026-12-18):* o **alerta de sobreposição** do §4 é dispensado: o selo é posicionado manualmente (grade, ajuste por página) e quem protocola o move para uma área sem texto ou com o mínimo de informação, conferindo na prévia. REFERÊNCIA: o fundo cobre todo o retângulo do selo; a moldura, o filete e a logo são desenhados por cima. Atualização de 2026-12-22: o alerta foi implementado na correção 02 da auditoria, conforme §4 e registro abaixo; a decisão anterior fica mantida aqui apenas como histórico.
- *Verificado:* testes automáticos: num PDF todo vermelho, o interior do selo fica branco nos três modelos e a página continua vermelha fora dele; a transparência da logo agora aparece sobre o próprio desenho da logo ou sobre o fundo branco; PDFs assinados continuam recebendo o selo com a validação das assinaturas. Imagem renderizada com texto do documento passando por baixo do selo.

**2026-12-18 — Alerta de ementas semelhantes (§2 passo 4, §8, RF126–136, AC05) — REFERÊNCIA, salvo indicação:**
- *Decisões do usuário (2026-12-18):* começar pela comparação por palavras, feita no computador; deixar o código preparado para um **modelo de IA de contexto rodando na máquina**, que analise os textos junto com os demais métodos. IA externa está fora (§9: não enviar documentos inéditos a serviços externos).
- *Preparação do texto:* minúsculas; sem as fórmulas de toda ementa ("dispõe sobre", "dá outras providências", "no âmbito do Município" e variantes) e sem palavras sem conteúdo ("de", "a", "para"); números mantidos; cada palavra reduzida à raiz pelo algoritmo RSLP (Orengo e Huyck, 2001), na implementação do Apache Lucene (`lucene-analysis-common` 10.6.1, só para isso), com a mesma raiz para a palavra escrita com e sem acento ("câmeras"/"cameras"). As listas de fórmulas e de palavras sem conteúdo são proposta inicial, a revisar com ementas reais.
- *Comparação por palavras:* TF-IDF com cosseno sobre as raízes (palavras raras entre as ementas comparadas pesam mais) e trigramas de letras (coeficiente de Dice, tolera erro de digitação); nota = 70% + 30%, de 0 a 100. A tela mostra as palavras em comum, das mais raras às mais comuns.
- *Preparado para IA local:* cada método implementa a mesma interface (`MetodoDeComparacao`) e as notas são combinadas por média ponderada (pesos iguais até haver calibração). A comparação semântica já está escrita (`ComparacaoSemantica`): pede o vetor de cada ementa ao modelo (porta `ModeloDeVetores`), lendo a frase sem as fórmulas, guarda os vetores no banco por modelo e SHA-256 do texto (migração V15, `vetores_de_texto`, dados derivados) e compara pelo cosseno. Falta só o adaptador do modelo (ONNX Runtime, modelo candidato do §15) e a calibração; enquanto não houver modelo, só a comparação por palavras é usada e nada é guardado.
- *Onde entra:* no protocolo, antes de reservar os números, e na correção que muda a ementa, antes de pedir a senha. Havendo matéria semelhante não conferida, a operação para e mostra a lista; quem protocola decide seguir, e as matérias conferidas, com a nota, ficam na auditoria do protocolo ou da correção ("ementas semelhantes conferidas"). O PDF repetido (bloqueio) é conferido antes do alerta. O rascunho e a pesquisa também permitem analisar uma ementa a qualquer momento.
- *Escopo:* matérias protocoladas do mesmo exercício (§8, APROVADO), de todos os tipos; canceladas e a própria matéria (na correção) não entram; até 10 alertas, da maior nota para a menor. **PENDENTE:** ~~a exceção dos Projetos de Lei (comparar com as leis existentes) depende do acervo legislativo (§9)~~ (feita em 2026-12-21, com o acervo colocado à mão; ver "Acervo de leis"); configuração por tipo (RF138), hoje só a comparação com as leis; o caminho provisório de protocolo sem PDF não conferia semelhança nesta etapa histórica; removido em 2026-12-22 (correção 01).
- *Sensibilidade (RF131):* nota mínima configurável pelo administrador ou suporte, de 30 a 100, na auditoria. Padrão 75, a sugestão do §8, **ainda não calibrada**.
- *Medição com ementas fictícias (não é calibração):* a mesma ementa sem acentos e com a fórmula final: 100; pedido de informação sobre iluminação pública em outro bairro: 83; denominação de outra rua projetada no mesmo bairro: 63; título de cidadão a outra pessoa: 65; "câmeras de segurança nas escolas" contra "câmeras de videomonitoramento nas escolas": 57; proibição de fogos com outras palavras: 53; "monitoramento por vídeo nas unidades escolares" contra "câmeras de videomonitoramento nas escolas": 25 (sinônimos: só a comparação semântica alcança); assunto sem relação: 6. Com 75, só quase-repetições e pedidos iguais para lugares diferentes dão alerta; mesmo assunto com outras palavras fica entre 50 e 65. A nota mínima deve ser escolhida com ementas reais rotuladas da Câmara.
- *Verificado:* testes automáticos da preparação, da comparação, da combinação, do RSLP e da integração: análise no exercício (canceladas, outro exercício e a própria matéria fora), protocolo que para no alerta sem reservar número e segue com a confirmação auditada, PDF repetido antes do alerta, correção da ementa, sensibilidade (permissão, limites, auditoria) e permissão de análise; com um modelo de IA falso, a comparação semântica entra junto da por palavras (paráfrase sem palavras em comum vira alerta), o modelo lê a frase sem fórmulas e os vetores ficam guardados (a segunda análise não chama o modelo). No console, com os dados de demonstração: análise pela pesquisa, nota mínima alterada para 60, alerta no rascunho e no protocolo, recusa sem consumir número e protocolo confirmado com a auditoria.
- *Pendentes:* adaptador do modelo de IA local (ONNX) e sua calibração; calibração da nota mínima e dos pesos com ementas reais; ~~acervo de leis para os Projetos de Lei~~ (feito, ver "Acervo de leis"); abrir a matéria semelhante direto do alerta na interface definitiva.

**2026-12-18 — Testes de interrupção do protocolo, da correção, do cancelamento, da importação e das migrações (§5, AC12, AC13, AC19, RNF010) — REFERÊNCIA, salvo indicação:**
- *Como a queda é simulada:* a operação roda num processo à parte, com os mesmos adaptadores do aplicativo (SQLite, pasta de documentos, PDFBox, pasta externa), e o processo é encerrado à força (`Runtime.halt`) num ponto escolhido: nenhum tratamento de erro, `finally` ou encerramento roda, como num encerramento forçado pelo sistema operacional. Pontos: antes e depois de cada chamada às portas de arquivos e PDFs (guardar, selar, conferir, copiar para a pasta externa, apagar) e, em cada transação, antes e depois do commit. Para cada operação o teste derruba o processo no 1º ponto, depois no 2º, e assim até a operação terminar sem queda; cada rodada começa de uma pasta nova. Depois de cada queda abre o `Sistema`, que faz a recuperação de abertura. Testes em `src/test/java/gestormaterias/interrupcao/`.
- *Pontos conferidos:* importação de PDF 10, protocolo 32, correção (troca de tipo e ementa, com novo PDF selado e renomeação da cópia externa) 38, cancelamento (retirada da cópia externa) 14; migrações do banco: as 15, cada uma derrubada no início, depois da primeira instrução e no fim, antes de confirmar (45 quedas).
- *O que é conferido após cada queda:* banco íntegro; nenhuma reserva de número pendente; todo PDF registrado no banco presente e com o mesmo SHA-256; nenhuma cópia temporária sobrando, nem na pasta de documentos nem na pasta externa; a operação valeu por inteiro ou não aconteceu; a cópia externa em dia, sem pendência nem conflito, igual ao PDF interno; e, repetindo a operação que não aconteceu, o resultado é o mesmo de uma operação sem queda: mesmos números (PL 001, protocolo geral 001, sem número pulado nem repetido) e um só registro da operação na auditoria. Nas migrações: reabrir conclui a atualização, o dado gravado antes continua lá, nenhuma migração fica registrada como falha e a cópia preventiva está íntegra, na versão anterior.
- *Prova de que os testes detectam falhas:* desligando de propósito o descarte das reservas pendentes na abertura, o teste do protocolo acusou o número pulado (PL 002 no lugar de PL 001) em 18 pontos; desligando a limpeza descrita abaixo, o teste da cópia externa falhou. As duas alterações foram desfeitas.
- *Defeito encontrado e corrigido (migrações):* reabrir o aplicativo no mesmo segundo de uma atualização interrompida falhava: a nova cópia preventiva tentava o nome da anterior (o nome tem a hora até os segundos) e o banco não abria. Agora a cópia ganha " (2)", " (3)"… quando o nome já existe; as duas cópias são mantidas e a limpeza das cópias preventivas (§10) continua lendo a data do nome. A cópia também passou a ser gravada com nome provisório (`.parcial`) e renomeada ao fim, para que uma queda durante a cópia não deixe um arquivo pela metade com nome de cópia válida; a sobra `.parcial` é apagada na cópia seguinte.
- *Melhoria (pasta externa):* uma queda durante a gravação da cópia externa deixava um arquivo oculto `.~<identificador>.tmp` na pasta da Câmara, para sempre. Agora cada gravação apaga, na pasta em que grava, os temporários do próprio sistema que sobraram (só o nome exato `.~<UUID>.tmp`, nunca outro arquivo, e nunca um que esteja sendo gravado). A cópia que caiu fica pendente e é refeita na abertura, na mesma pasta, então a sobra some na reabertura. Testado com uma sobra pela metade e com um arquivo `.~anotacoes.tmp` de outra pessoa, que é mantido.
- *Limites (não testado):* queda de energia real, que também perde o que estava só no cache do disco: depende do `synchronous=FULL` do SQLite, do `fsync` dos arquivos e do disco cumprir o que promete; a medir na máquina de referência (AC20). A queda dentro de uma gravação de arquivo não é simulada ponto a ponto; os arquivos são gravados com nome provisório e renomeados ao fim, e as sobras são apagadas como descrito.
- *Pendentes:* PDFs que sobram na pasta de documentos sem registro no banco depois de uma queda (por exemplo, o PDF selado de um protocolo que não chegou ao commit). Não fazem mal: o banco nunca aponta para arquivo ausente, e a repetição da operação reaproveita o mesmo arquivo quando o conteúdo é igual. Ainda não são apagados, porque depois de uma restauração de backup podem ser os PDFs do banco anterior, guardado na cópia preventiva para desfazer a restauração. Decidido na entrada seguinte: ficam onde estão.

**2026-12-20 — PDFs sem registro depois de uma queda: ficam onde estão (§5, §10) — APROVADO:**
- *Decisão do usuário (2026-12-20):* "a opção mais segura". Entre manter, mover para uma pasta à parte e apagar após um prazo, a mais segura é **manter**: o sistema não apaga nem move automaticamente nenhum PDF da pasta de documentos.
- *Por quê:* "sem registro" é medido só contra o banco atual. Depois de uma restauração de backup, os PDFs do banco anterior aparecem como sem registro, mas a cópia preventiva desse banco ainda aponta para eles e é ela que permite desfazer a restauração. Mover ou apagar quebraria essa cópia. Manter custa só espaço em disco, e o conteúdo é endereçado pelo SHA-256: o mesmo PDF nunca ocupa espaço duas vezes, e repetir a operação interrompida reaproveita o arquivo que sobrou.
- *Consequência:* a pasta de documentos só cresce. O backup leva os PDFs do banco atual (§10). Se algum dia o espaço pesar, a limpeza será uma decisão nova, feita por uma pessoa e com aviso, não automática.

**2026-12-20 — Virada do ano e relógio do computador (§2, §3, §12, AC02) — APROVADO, salvo indicação:**
- *Decisões do usuário (2026-12-20):* (1) relógio errado: **bloquear e confirmar**; (2) rascunho aberto num ano e protocolado no seguinte: **sugerir e confirmar** os autores do ano novo; (3) fuso: **configurável, padrão horário de Brasília**.
- *Relógio que voltou no tempo:* protocolo, correção, cancelamento e confirmação do ano são bloqueados se a hora do computador for anterior ao registro de **data mais alta** da auditoria, com folga de 5 minutos para acertos automáticos (REFERÊNCIA). Usa a data mais alta, não a do último registro: entrar no sistema com o relógio atrasado grava auditoria e não pode desarmar a conferência (testado). Nada é reservado. Índice novo na data da auditoria (migração `V16__auditoria_por_data.sql`), que também serve ao relatório de auditoria por período.
- *Relógio que esteve adiantado:* os registros gravados com a data adiantada bloqueariam tudo até aquela data chegar. O suporte registra o acerto do relógio, com senha e motivo; a auditoria guarda a data mais alta que havia e a hora do computador. Os registros anteriores deixam de contar na conferência, mas não mudam (a auditoria é imutável); a conferência continua valendo para o que vier depois. **APROVADO (2026-12-21): só o suporte**; o administrador recebe acesso negado. Enquanto o suporte não registra o acerto, a Câmara não protocola: é o preço de ninguém da Câmara poder desarmar a conferência.
- *Primeiro protocolo do exercício:* enquanto o exercício atual não tem nenhum protocolo, o protocolo para e mostra a data e a hora do computador; quem tem permissão de protocolar confirma, e a confirmação fica na auditoria com a data e a hora vistas. Vale também para o primeiro protocolo de uma instalação nova. Confirmar um ano que não é o atual é recusado. Recusar a confirmação não consome número.
- *Rascunho que atravessa o ano:* o rascunho continua guardado. No protocolo, se algum autor não for do exercício atual, o sistema para (sem reservar número) e, para cada autor, sugere o autor **ativo** de mesmo nome no ano novo (sem diferenciar acentos e maiúsculas). Nada é criado nem trocado sozinho: a pessoa confere, o rascunho é gravado com os autores sugeridos e o protocolo segue. Se algum autor não tiver correspondente, o sistema pede para cadastrar ou copiar os autores (cópia de cadastro já existente, RF040).
- *Fuso horário:* guardado no banco e aplicado **na abertura** do aplicativo, para que o exercício e as horas não mudem no meio do expediente. Só o suporte troca, só entre os 16 fusos do Brasil (lista com as regiões de cada um), com auditoria. Protocolos já feitos guardam o instante exato e não mudam; só a hora mostrada passa a seguir o novo fuso. Padrão `America/Fortaleza`. *Correção:* o comentário do código dizia "fuso oficial do Rio Grande do Norte"; o padrão vale para MA, PI, CE, RN e PB.
- *Console:* o protocolo pergunta a confirmação do ano e oferece a troca dos autores; no menu 12 (Dados da Câmara) aparecem o fuso em uso, o registro do acerto do relógio e a troca do fuso (ambos só para o suporte).
- *Verificado:* testes automáticos do primeiro protocolo do ano (auditoria, ano errado recusado, nada reservado, numeração começando em 001/2027), permissão para confirmar, relógio atrasado em protocolo, correção e cancelamento, folga de 5 minutos, entrada com relógio atrasado que não desarma a conferência, relógio adiantado e reconhecimento do acerto (só suporte: operador e administrador recusados; motivo, senha, auditoria), autores do ano novo (sem cadastro, grafia diferente, autor inativo não sugerido, rascunho não trocado sozinho) e fuso (permissão, fuso inválido, auditoria, valendo na próxima abertura). Os testes de interrupção e de migração passam com a V16. No console, conferido só o menu 12; a confirmação do ano e a troca de autores não foram vistas no console, porque ele usa o relógio real do computador.
- *Pendentes:* rascunho com tipo desativado depois da virada (hoje o protocolo recusa com a mensagem de tipo inativo); a correção de data que atravessa exercício continua com a proposta do §2 (impedida).

**2026-12-21 — Selo padrão por tipo, Dados da Câmara obrigatórios e exclusão de cadastros nunca usados (§3, §4, §12, §14) — APROVADO, salvo indicação:**
- *Decisões do usuário (2026-12-21):* (1) **padrão por tipo**; (2) **não lembrar** a última posição usada; (3) **exigir o nome** da instituição antes de protocolar; (4) **permitir excluir** tipos e autores nunca usados.
- *Selo padrão por tipo:* cada tipo pode ter modelo e posição próprios (coluna `tipos_materia.selo_padrao`, migração `V17`); sem definição, vale o selo geral (Institucional, topo à direita). Ajustes de páginas específicas não entram no padrão do tipo, porque dependem de cada PDF. Quem gere cadastros define ou volta ao geral; a mudança fica na auditoria como alteração do tipo (campo "selo padrão").
- *Sem memória da última posição:* cada rascunho começa pelo selo padrão do seu tipo. Ao trocar o tipo de um rascunho, o selo passa ao padrão do novo tipo **somente** se o rascunho ainda estiver com o padrão do tipo anterior; um selo já ajustado à mão é mantido. Matérias protocoladas não mudam (REFERÊNCIA).
- *Dados da Câmara obrigatórios:* o protocolo é recusado, antes de reservar número, enquanto o nome da instituição não estiver preenchido; a mensagem indica que o administrador ou o suporte preenche em Dados da Câmara. Os demais campos continuam opcionais.
- *Exclusão de tipos e autores:* só o administrador ou o suporte exclui, e só registro **nunca usado** (tipo sem versão, rascunho nem sequência de numeração; autor sem versão, rascunho nem cópia para outro exercício). O banco também recusa (gatilhos novos substituem os que proibiam toda exclusão). A auditoria guarda os dados excluídos (`TIPO_EXCLUIDO`, `AUTOR_EXCLUIDO`). Registro já usado continua só podendo ser desativado.
- *Console:* no menu de tipos, "s selo padrão" e "x excluir"; no de autores, "x excluir" (com confirmação).
- *Verificado:* testes automáticos (`SeloPorTipoEExclusaoSqliteTest`, ajustes em `InstituicaoSqliteTest`, `CadastrosSqliteTest`) do selo do tipo no rascunho novo, da troca de tipo com e sem ajuste manual, da recusa de ajustes por página no padrão, do protocolo recusado sem o nome da instituição, da exclusão por gestor e da recusa ao operador e a registros usados (serviço e banco). Suíte completa: 380 testes, nenhuma falha. Console conferido com dados fictícios: definir e voltar ao selo geral; recusa de excluir tipo usado; exclusão de tipo novo.

**2026-12-21 — Pesquisa no texto dos PDFs (§11, pesquisa documental) — REFERÊNCIA:**
- *O que faz:* pesquisa as palavras no texto do PDF original da versão vigente de cada matéria, sozinha (opção "T" do menu de pesquisa) ou combinada com os demais filtros da pesquisa avançada e dos relatórios. Mesmas regras das palavras da ementa: sem diferenciar acentos e maiúsculas, começo da palavra basta, todas precisam aparecer, nada do que se digita vira sintaxe. O resultado mostra um trecho do texto com as palavras encontradas entre colchetes. Rascunhos continuam fora; canceladas só quando pedidas.
- *Leitura do texto:* feita no próprio computador, com o PDFBox, sem enviar o PDF a lugar nenhum. Acontece na importação do PDF e na correção do PDF original, fora da transação; o resultado é gravado na mesma transação que registra o documento. Falha de leitura nunca impede a importação: fica registrada como "leitura falhou". PDF protegido só com senha de permissões é lido; com senha de abertura já é recusado na importação.
- *Normalização:* ligaduras desfeitas, hífen opcional removido, palavra partida no fim da linha emendada ("legis-/lação" vira "legislação"; hífen antes de maiúscula fica), espaços e linhas vazias reduzidos. Não se usa a normalização NFKC, que trocaria "1º" e "Nº" por "1o" e "No".
- *Situação de cada PDF:* com texto; com páginas sem texto; sem texto (digitalizado); leitura falhou. Página com menos de 20 letras ou algarismos conta como sem texto. PDF digitalizado **não** é encontrado pelo texto até existir OCR (§3, ainda não feito); a tela da matéria mostra a situação, e a pesquisa mostra quantas matérias estão em cada situação.
- *Limites (REFERÊNCIA):* até 2 milhões de caracteres por PDF (o excedente é cortado e marcado); trecho de 16 palavras.
- *PDFs guardados antes desta função:* ficam aguardando e são lidos na primeira pesquisa no texto, aos poucos (50 por vez), cada um na sua transação. O leitor tem número de versão: se a leitura melhorar, os PDFs lidos pela versão anterior voltam a aguardar. A leitura não altera matéria nenhuma e não vai para a auditoria; exige a permissão de consultar.
- *Banco:* migração `V18` com a tabela `textos_documentos` (situação de cada PDF) e o índice `pesquisa_textos` (FTS5, um registro por PDF, para todas as versões e rascunhos abertos). Entra no backup junto com o banco.
- *Verificado:* testes automáticos da normalização e das situações (`TextoDoPdfTest`), da leitura por página, de página só com desenho e de PDF com senha (`AnalisadorPdfBoxTest`) e da pesquisa (`PesquisaNoTextoSqliteTest`): acentos, começo da palavra, palavras em páginas diferentes, filtros combinados, sintaxe neutralizada, trecho, PDF digitalizado sem texto, PDF protegido sem senha de abertura, rascunho fora, cancelada só quando pedida, troca do texto na correção do PDF, leitura dos pendentes aos poucos e permissão. Suíte completa: 390 testes, nenhuma falha. Console conferido nos dados fictícios da demonstração (3 PDFs antigos lidos na primeira pesquisa, trechos e situação na tela da matéria).
- *Pendentes:* ~~OCR de PDFs digitalizados~~ (feito, ver "OCR dos PDFs digitalizados"); tempo da pesquisa no texto (RNF003, até 1 s) não medido na máquina de referência; pesquisa no texto de versões anteriores.

**2026-12-21 — OCR dos PDFs digitalizados (§3, §11, §15) — REFERÊNCIA:**
- *Motor:* Tesseract pela API em C, via Tess4J 5.22.0 (Apache 2.0), como previsto no §15, com o modelo de português `por.traineddata` da coleção `tessdata_fast` (Apache 2.0; origem e SHA-256 em `src/main/resources/tessdata/LEIA-ME.txt`). O modelo vai dentro do aplicativo e é copiado para `<pasta de dados>/ocr/tessdata` na primeira vez, conferido pelo SHA-256 (arquivo corrompido é substituído). Tudo acontece no computador; nenhuma imagem ou texto sai da máquina.
- *Bibliotecas nativas:* no Windows, o Tess4J traz a biblioteca do Tesseract 5.5; no Linux, usa a do sistema (pacote `libtesseract5`). O aplicativo usa a interface de ligação tardia do Tess4J, porque a de ligação direta exige funções que o Tesseract 5.3 do Ubuntu não tem. Sem a biblioteca, o OCR fica indisponível com o motivo na tela, e o resto do aplicativo funciona normalmente.
- *Como funciona:* só as páginas **sem texto próprio** vão para o OCR (até 300 por PDF). Cada página é desenhada em tons de cinza a 300 dpi; página muito grande, com resolução menor, até 40 milhões de pixels. O texto reconhecido entra no mesmo índice da pesquisa no texto, com as mesmas regras; página com texto próprio nunca é trocada. Guardam-se as páginas feitas por OCR e a confiança média informada pelo Tesseract (0 a 100; não é probabilidade de acerto), mostradas na tela da matéria.
- *Quando:* o OCR leva segundos por página e por isso **não** entra no protocolo nem em transação: o PDF digitalizado é protocolado na hora e fica "aguardando OCR". No console, a pesquisa no texto oferece fazer o OCR dos que aguardam, um PDF por vez, mostrando o andamento; cada PDF é gravado na sua transação. Na interface definitiva, a proposta é fazer isso em segundo plano.
- *Falhas:* falha do OCR fica registrada no PDF ("OCR falhou: …") e não volta para a fila. Os PDFs voltam a aguardar só se a versão do OCR mudar (outro modelo ou motor). Exige a permissão de consultar; não altera matéria e não vai para a auditoria.
- *Banco:* migração `V19` (`paginas_ocr`, `confianca_ocr`, `versao_ocr` em `textos_documentos`).
- *Verificado:*
  - OCR real (Tesseract 5.3.4 no Linux do ambiente de desenvolvimento): página digitalizada fictícia gerada no teste, a 300 dpi; o texto saiu com acentos ("Praça", "Esperança", "público"), a confiança passou de 70 e a página em branco veio vazia.
  - Testes também da cópia e conferência do modelo, das páginas mistas (só as sem texto vão para o OCR), da falha registrada, do OCR indisponível e da pesquisa encontrando o texto reconhecido.
  - Suíte completa: 397 testes, nenhuma falha, nenhum pulado.
  - Console: um requerimento digitalizado fictício protocolado na cópia da demonstração, reconhecido com confiança 95% e encontrado pelo texto.
- *Pendentes:*
  - Teste no Windows, com a biblioteca que vem no Tess4J. Não conferido aqui: se ela precisa do Visual C++ Redistributable, que entraria no instalador.
  - Calibração com digitalizações reais da Câmara: inclinação, carimbos, manuscritos, baixa resolução. O teste usou imagem limpa e sintética.
  - Página digitalizada de lado: sem detecção de orientação, porque falta o modelo `osd`.
  - OCR em segundo plano na interface definitiva.
  - ~~Uso do texto reconhecido na extração assistida (§3).~~ Feito em 2026-12-21, ver "Extração assistida".

**2026-12-21 — Recuperação de acesso (§7, RF085) — APROVADO, salvo indicação:**
- *Decisões do usuário (2026-12-21):*
  1. Recuperar com **código de recuperação**.
  2. **Dois códigos:** um do suporte e outro da Câmara, guardado pelo administrador, para que a Câmara não dependa do suporte para voltar a entrar.
- *O código:*
  - 24 caracteres aleatórios (120 bits) do alfabeto de Crockford, em seis grupos de quatro (REFERÊNCIA). Não usa I, L, O e U, que se confundem.
  - Na digitação, hífens, espaços e maiúsculas não importam, e O, I e L valem 0, 1 e 1.
  - É mostrado **uma única vez**, ao ser gerado, para anotar ou imprimir. Só o resumo Argon2id fica no banco; o código nunca vai para a auditoria.
  - Gerar um código novo invalida o anterior do mesmo tipo.
- *Quem gera:* o do suporte, só o suporte; o da Câmara, o administrador ou o suporte. Exige a senha de quem gera e fica na auditoria.
- *Uso:*
  - Na tela de entrada (no console, "?" no login), sem entrar no sistema: tipo do código, código, login e senha nova.
  - O código do suporte vale só para conta de suporte; o da Câmara, só para administrador. A conta precisa estar ativa.
  - A senha nova segue as regras de senha e é definitiva. A conta é desbloqueada.
  - **O código vale uma vez:** depois do uso deixa de valer, e o gestor é avisado ao entrar até gerar outro.
- *Tentativas erradas:* contam como senha errada. Cinco seguidas bloqueiam a recuperação daquele tipo por 15 minutos (a mesma política da senha), e cada uma fica na auditoria com o login informado. Erro no login ou na senha nova não consome o código.
- *Aviso:* ao entrar, o administrador é avisado se não houver código da Câmara vigente; o suporte, se faltar qualquer dos dois.
- *Banco:* migração `V20` (`codigos_de_recuperacao`).
- *Restauração de backup (REFERÊNCIA):* o backup leva o estado dos códigos. Restaurar um backup anterior ao uso de um código faz esse código voltar a valer. Recomenda-se gerar códigos novos depois de uma restauração.
- *Verificado:*
  - Testes automáticos (`CodigoDeRecuperacaoTest`, `RecuperacaoDeAcessoSqliteTest`) do formato e da digitação, de quem pode gerar, dos avisos e de que o código não vai para a auditoria.
  - Também: recuperação do administrador bloqueado e do suporte, uso único, código de um papel recusado no outro, código substituído, conta desativada, regras da senha nova e bloqueio de 15 minutos por tipo.
  - Suíte completa: 404 testes, nenhuma falha.
  - Console, com os dados fictícios: aviso ao entrar, geração do código da Câmara, recuperação com ele, segundo uso recusado e aviso de novo.
- *Pendentes:* imprimir o código numa folha pronta, na interface definitiva; a chave digital de suporte continua adiada (§7).

**2026-12-21 — Extração assistida (§3, RF030–035) — REFERÊNCIA, salvo indicação:**
- *Pedido do usuário (2026-12-21):* "Recuperação de acesso, depois a extração assistida dos dados do pdf".
- *Princípio (APROVADO pelo §3):* o sistema só **sugere**. Tudo vem do texto do PDF e é processado no computador, sem serviço externo. Cada sugestão mostra o trecho em que foi achada, e nada é gravado no rascunho sem a confirmação da pessoa. Um campo que não foi achado fica vazio e é apontado como ausente; nada é inventado.
- *Quando:* depois de importar um PDF, o console pergunta se a pessoa quer a extração assistida ou preencher à mão. No rascunho, a opção "X" refaz a extração quando se quiser. É preciso ter a permissão de protocolar e ser o autor do rascunho.
- *Tipo:*
  - Procura o nome de um tipo ativo nos primeiros 1.500 caracteres. Vale o que aparece primeiro; se dois começam no mesmo lugar, o nome mais longo ("Projeto de Lei Complementar" e não "Projeto de Lei").
  - Se nenhum nome aparece, aceita a sigla seguida de número ("REQ. nº 7/2026"). Uma sigla solta não basta.
  - Acentos e maiúsculas não importam, e só valem palavras inteiras.
- *Ementa:*
  - Se houver o rótulo "Ementa:", usa o texto depois dele.
  - Senão, procura nas 60 primeiras linhas a primeira que começa por um verbo típico de ementa (dispõe, institui, denomina, autoriza, altera, requer, solicita, indica e outros).
  - Junta as linhas seguintes até o ponto final, com limite de 8 linhas e 1.500 caracteres. Para antes de "Art.", "A Câmara Municipal", "Justificativa", "Sala das Sessões" e semelhantes.
  - A pessoa pode aceitar, editar ou recusar a ementa.
- *Autores:*
  - Sugere só autores **cadastrados e ativos** no exercício atual, na ordem em que aparecem no texto.
  - O nome é procurado com ou sem o título ("Vereadora Ana Lima" ou "Ana Lima"). Sem o título, o nome precisa ter ao menos duas palavras e seis letras, para "Zé" sozinho não apontar ninguém.
  - Nomes depois de "Vereador" ou "Vereadora" que não estão cadastrados aparecem como aviso, para cadastro se forem autores (até 10). Nunca são associados.
- *Número e data:* um número do tipo "nº 41/2026" no começo do PDF aparece só como aviso. O número e a data continuam sendo atribuídos pelo sistema no protocolo (§2).
- *PDF digitalizado:* se o PDF tem páginas sem texto e o OCR está disponível, o console oferece o OCR na hora. A extração usa então o texto reconhecido.
- *Preparado para depois:* as regras ficam em `dominio/extracao/ExtracaoAssistida`, sem dependência do banco. Um modelo local de IA poderia somar sugestões no futuro (ideia pausada pelo usuário), mantida a confirmação humana.
- *Verificado:*
  - Testes automáticos com textos fictícios (`ExtracaoAssistidaTest`): projeto de lei com nome mais longo, ementa em duas linhas, autores na ordem, nome não cadastrado e número do PDF; rótulo "Ementa:" com sigla e número; texto sem dados não inventa nada; nome parecido ("Ana Limaverde") não vira autor; texto em maiúsculas e sem acentos, como sai do OCR.
  - Integração (`ExtracaoAssistidaSqliteTest`): sugerir não grava nada; autor desativado não é sugerido; rascunho de outra pessoa é recusado; PDF digitalizado é sugerido depois do OCR (falso, no teste).
  - Suíte completa: 410 testes, nenhuma falha.
  - Console, com a cópia da demonstração: requerimento fictício com tipo, ementa e autora sugeridos e aceitos, nome de vereador não cadastrado avisado e número do PDF ignorado.
- *Pendentes:*
  - Calibração com PDFs reais da Câmara (cabeçalhos, ementas sem verbo inicial, autores em tabela ou em assinatura digital). As regras foram testadas só com textos fictícios.
  - Lista de verbos e de paradas a ajustar com o uso.
  - Mostrar o trecho destacado sobre a página, na interface definitiva.

**2026-12-21 — Acervo de leis colocado à mão e alerta de leis nos Projetos de Lei (§8, §9, AC06) — APROVADO, salvo indicação:**
- *Decisões do usuário (2026-12-21):*
  1. "O acervo tem que ser colocado manualmente pelo usuário por enquanto": sem consulta a portal.
  2. Entrada **uma a uma e por planilha** (CSV ou XLSX).
  3. **PDF da lei opcional**.
  4. Ao protocolar um Projeto de Lei, as leis semelhantes aparecem num **alerta separado**.
- *A lei (REFERÊNCIA):*
  - Identidade: jurisdição, tipo normativo, número e ano. A jurisdição não diferencia acentos nem maiúsculas. Lei repetida é recusada.
  - Jurisdição sugerida: o município dos Dados da Câmara, como "Município de X (UF)".
  - Tipos normativos: Lei Orgânica, Emenda à Lei Orgânica, Lei Complementar, Lei Ordinária, Decreto Legislativo, Resolução e Decreto. É a lista usual de um município; pode crescer quando a Câmara precisar.
  - Outros dados: ementa, data de publicação (opcional), situação, observação da situação (ex.: "revogada pela Lei nº 50/2020"), link no portal (só http ou https) e fonte ("cadastro manual" ou "planilha <arquivo>").
  - Situação: vigente, revogada, revogada em parte ou **situação não informada**, o padrão. O sistema nunca deduz a vigência (§9).
  - Número só com algarismos. Lei com letra no número ("1.234-A") ainda não é aceita.
- *PDF da lei:*
  - Guardado como os demais, pelo SHA-256, sem alterar o arquivo. Um mesmo PDF não pode ser o texto de duas leis.
  - O texto é lido no computador para a pesquisa. PDF digitalizado entra na fila do OCR (menu 13 > T).
  - Dá para anexar, trocar ou retirar o PDF. O arquivo continua na guarda interna. Fica registrado entre os PDFs guardados, que o backup leva; não há teste específico do backup com leis.
- *Planilha:*
  - A primeira linha tem os nomes das colunas, em qualquer ordem. Obrigatórias: tipo, número e ano (ou "12/2020" no número) e ementa. Opcionais: publicação, situação, observação, link e jurisdição.
  - Tipo e situação são reconhecidos pelo nome ou pela sigla, sem diferenciar acentos. "Lei" vale Lei Ordinária.
  - CSV em UTF-8 ou no padrão do Excel (Windows-1252), separado por ponto e vírgula, vírgula ou tabulação. XLSX: a primeira aba. XLS antigo é recusado, com a orientação de salvar como .xlsx. Limites (REFERÊNCIA): 50 MB e 20.000 linhas.
  - **Prévia antes de gravar**: cada linha aparece como nova, já cadastrada igual, já cadastrada com outros dados (mostra as diferenças), repetida na planilha ou com erro (diz o motivo).
  - Só as novas são gravadas, numa única transação. A lei já cadastrada **não é alterada pela planilha**: a divergência é mostrada para a pessoa conferir e alterar à mão, preservando o registro anterior (§9).
  - Nada é adivinhado: valor que não se entende vira erro na linha.
- *Pesquisa:*
  - Por palavras na identificação (inclusive a sigla, ex.: "LO 12/2020"), na ementa e, se pedido, no texto do PDF, com trecho do texto.
  - Filtros: tipo, número, intervalo de anos e situação. Ordem: das mais novas para as mais antigas.
  - Sem diferenciar acentos. O texto digitado nunca vira sintaxe da busca.
- *Permissões e auditoria:*
  - Nova permissão "gerir acervo" para cadastrar, importar, alterar e excluir. Pesquisar exige "consultar" ou "gerir acervo".
  - Cadastro, alteração (só o que mudou), exclusão (com os dados apagados) e importação (com as contagens) ficam na auditoria.
- *Alerta nos Projetos de Lei:*
  - Cada tipo de matéria tem a opção "comparar com as leis do acervo" (menu de tipos, "l"), na auditoria.
  - REFERÊNCIA: a opção vem ligada nos tipos cujo nome começa por "Projeto de Lei", inclusive os que já existiam (migração `V21`). O gestor muda.
  - Nesses tipos, a ementa é comparada também com **todas as leis do acervo**, de qualquer ano e situação, pelos mesmos métodos e com a mesma nota mínima do alerta de ementas.
  - As leis aparecem numa lista à parte, como lei e não como matéria, com situação, jurisdição e fonte (AC06). No máximo 10.
  - No protocolo, como no alerta de ementas: para antes de reservar números e segue com a confirmação. As leis conferidas, com a nota, ficam na auditoria ("leis do acervo semelhantes conferidas").
  - Na correção, a comparação com as leis acontece quando a ementa muda, pelo tipo novo se ele também mudar. Mudar só o tipo não refaz a análise (REFERÊNCIA).
- *Banco:* migração `V21` (`leis`, índice `pesquisa_leis` e coluna `compara_com_leis` nos tipos).
- *Verificado:*
  - Testes automáticos (`PlanilhaDeLeisTest`, `LeitorDePlanilhasPoiTest`, `AcervoSqliteTest`).
  - Cobrem: colunas, erros por linha, CSV UTF-8 com BOM e Windows-1252, aspas e quebra de linha, XLSX com data, formatos recusados; cadastro, lei repetida, alteração e exclusão auditadas, permissões; PDF lido para a pesquisa, PDF repetido recusado, filtros, retirar e anexar; prévia com os cinco destinos, importação só das novas, sem duplicar ao repetir; alerta separado no Projeto de Lei, nada reservado antes da confirmação, auditoria, requerimento sem leis, desligar a opção; PDF digitalizado da lei na fila do OCR.
  - Suíte completa: 424 testes, nenhuma falha.
  - Console, com a cópia da demonstração e dados fictícios: planilha com 3 leis novas e 1 linha com erro; lei cadastrada à mão com PDF, achada por uma palavra do texto do PDF; Projeto de Lei com a extração assistida; alerta da lei semelhante (nota 94), confirmado, e protocolo feito.
  - Migração num banco antigo da demonstração: o "Projeto de Lei" existente ficou marcado e o "Requerimento", não.
- *Pendentes:*
  - Conector do portal oficial (§9 PENDENTE).
  - Calibrar a nota mínima entre ementas de projetos e de leis reais: a redação das leis difere da dos projetos.
  - Número de lei com letra; tipos normativos adicionais, se a Câmara usar.
  - Relatório do acervo; exportar o acervo.
  - Comparação semântica, quando houver o modelo local (a mesma interface já serve às leis).

**2026-12-21 — Diagnóstico técnico do suporte (§7 RF091, §12 configurações técnicas) — REFERÊNCIA, salvo indicação:**
- *Pedido do usuário (2026-12-21):* "Vamos fazer o diagnóstico".
- *Quem usa:* só a conta de suporte (§7: diagnóstico exclusivo do suporte). O administrador e o operador são recusados, mesmo com todas as permissões. No console, a opção 16 só aparece para o suporte.
- *O que faz:* só lê e aponta. **Nada é corrigido automaticamente**; a reparação continua sendo decisão do suporte.
- *Dois modos:*
  - **Rápido:** conferência rápida do banco (`quick_check`); PDFs pela existência e pelo tamanho.
  - **Completo:** estrutura inteira do banco (`integrity_check`) e o SHA-256 de cada PDF guardado, com progresso. Pode demorar com muitos PDFs.
- *Áreas conferidas (cada item é ok, informação, aviso ou problema):*
  - Computador: versão do aplicativo, Java, sistema, pasta de dados. Espaço livre em disco: aviso abaixo de 1 GB, problema abaixo de 200 MB.
  - Banco de dados: versão do esquema e do SQLite, tamanho do banco e do diário; estrutura; referências entre registros (`foreign_key_check`); integridade dos três índices de pesquisa (matérias, textos dos PDFs, leis); contagens; reservas de número pendentes.
  - PDFs guardados: registrados, ausentes e alterados fora do sistema (problema); arquivos sem registro e temporários deixados por interrupção (informação; os PDFs órfãos continuam guardados, conforme decidido antes).
  - Relógio e exercício: relógio do computador antes do último registro é problema; data e hora no fuso da Câmara; situação do exercício.
  - Câmara: dados não preenchidos (aviso).
  - Contas: contas bloqueadas, nenhum administrador ativo, códigos de recuperação do suporte ou da Câmara não emitidos (aviso).
  - Backup: último backup concluído e os alertas da situação do backup.
  - Pasta externa: cópias com problema (aviso).
  - Texto dos PDFs: leitura e OCR pendentes; OCR indisponível (aviso).
  - Área que não pôde ser conferida vira aviso "não foi possível conferir", e as demais continuam.
- *Relatório:*
  - Pode ser gravado em `<pasta de dados>/diagnosticos/diagnostico <data hora>.txt`, sem sobrescrever outro.
  - **Não contém nomes, logins, ementas nem dados da Câmara**: só contagens, versões, caminhos técnicos e o começo do SHA-256 dos PDFs com problema. Serve para mandar ao suporte (§13 RNF030).
- *Auditoria:* cada execução fica registrada ("diagnóstico executado"), com o modo e o resultado.
- *Versão do aplicativo:* vem do manifesto do JAR (`build.gradle`); fora do JAR aparece "em desenvolvimento".
- *Verificado:*
  - Testes automáticos (`DiagnosticoSqliteTest`): só o suporte; ambiente em ordem sem problema e com todas as áreas; relatório sem dados pessoais, gravado sem sobrescrever; auditoria; PDF apagado (rápido e completo), PDF alterado com o mesmo tamanho (só o completo acusa), arquivo sem registro, progresso; índice de pesquisa inconsistente; relógio atrasado.
  - Suíte completa: 428 testes, nenhuma falha.
  - Console, numa pasta nova com contas fictícias: diagnóstico completo como suporte, com os avisos esperados (dados da Câmara, códigos de recuperação, backup), e relatório gravado.
- *Pendentes:*
  - ~~Logs técnicos (§13 RNF029)~~: feitos em seguida (ver a entrada "Logs técnicos").
  - Reparações assistidas pelo suporte (ex.: reconstruir um índice de pesquisa), se forem aprovadas.
  - Medir o tempo do modo completo com o volume real, no computador de referência com Windows.

**2026-12-21 — Logs técnicos (§13 RNF029, RNF030) — REFERÊNCIA, salvo indicação:**
- *Pedido do usuário (2026-12-21):* "Sim" à proposta de fazer os logs técnicos depois do diagnóstico.
- *O que são:* o rastro técnico para o suporte entender uma falha ou uma lentidão. Ficam separados da auditoria: a auditoria registra os atos das pessoas e continua sendo a fonte oficial; o log não substitui nenhum registro dela.
- *Onde:* `<pasta de dados>/logs/`, em texto UTF-8. Um arquivo por dia, pela data em UTC (`tecnico-2026-12-21.log`); passando de 10 MB, continua em `tecnico-2026-12-21.2.log`.
- *Retenção:* 90 dias e, no máximo, 50 MB no total, apagando primeiro os mais antigos. Só são apagados arquivos com o nome dos logs; o que mais houver na pasta fica.
- *Formato:* uma linha por evento, com a hora em UTC, o nível (INFO, AVISO, ERRO), a linha de execução, o evento e os dados (`chave=valor`). Os erros trazem a pilha nas linhas seguintes, com as causas.
- *O que é registrado:*
  - Abertura do aplicativo: versão, Java, sistema operacional, reservas descartadas, cópias externas refeitas e com problema, tempo de abertura. Restauração aplicada (só a data do backup). Fechamento. Falha ao abrir.
  - Protocolo concluído, com a duração (ajuda a medir as metas de §13 no computador de referência); protocolo não concluído (aviso) ou com falha inesperada (erro).
  - Backup concluído (tipo, modo, tamanho, PDFs, duração), backup com falha, limpeza com falha, verificação com problema ou não feita, falha na limpeza das cópias preventivas.
  - Cópia externa com falha.
  - Leitura do texto do PDF com falha; OCR concluído (páginas e duração) ou com falha.
  - Diagnóstico executado (modo, contagens e duração).
  - Erro inesperado no console e qualquer erro não tratado de uma linha de execução.
- *Dados pessoais (RNF030):*
  - Quem registra só passa dados técnicos: identificadores internos, o começo do SHA-256 do PDF, contagens e durações. **Não vão para o log:** senhas, nomes, logins, ementas, dados da Câmara e nomes de arquivo.
  - Rede de segurança nas mensagens de erro: texto entre aspas, caminhos de arquivo (Windows, rede e Linux), e-mails, CPF e CNPJ são trocados por marcas como `<caminho>`. Números de protocolo e datas ficam. Cada valor tem no máximo 300 caracteres.
- *Nunca atrapalha:* gravar o log nunca lança exceção. Se o disco falhar, o evento se perde e a operação segue.
- *No diagnóstico:* nova área "Logs técnicos", com a pasta e os erros e avisos dos últimos 7 dias. Com erro, vem aviso e a linha do último erro.
- *Verificado:*
  - Testes automáticos:
    - `RegistroTecnicoEmArquivoTest`: formato, higienização, pilha com causas, troca por tamanho e por dia, retenção e limite total sem apagar outros arquivos, falha de gravação sem exceção, resumo.
    - `RegistroTecnicoSqliteTest`: protocolo e OCR com falha registrados, sem ementa, nomes, login nem nome do arquivo; o diagnóstico mostra o erro recente.
    - `SistemaLogsTest`: abertura, erro não tratado de outra linha de execução e fechamento; o tratador anterior volta ao fechar.
  - Suíte completa: 438 testes, nenhuma falha.
  - Console, numa pasta com contas fictícias: abertura, diagnóstico (com a nova área) e fechamento registrados no arquivo do dia.
- *Pendentes:*
  - Ver os logs pelo aplicativo (hoje: abrir a pasta). Na interface definitiva, um botão "abrir a pasta dos logs" ou "copiar para o suporte".
  - Nível de detalhe configurável, se for preciso.
  - Registro do tempo das demais operações (pesquisa, relatórios), quando as metas de §13 forem medidas.

**2026-12-21 — Sistemas operacionais: Windows, Linux e macOS (§13 RNF022, §15 Distribuição) — APROVADO, salvo indicação:**
- *Decisão do usuário (2026-12-21):* "a ideia é funcionar em Windows, Linux e Mac"; "Sim, registre os três sistemas". Substitui "Windows 11 x64" como único alvo do RNF022.
- *Situação atual, conferida no código e nas bibliotecas:*
  - O código é todo em Java (262 arquivos), mais as migrações em SQL. Caminhos montados pelo Java, sem separador fixo.
  - Só Java, sem parte nativa: PDFBox, DSS, Bouncy Castle (Argon2id e criptografia do backup), Apache POI, Lucene, Flyway.
  - SQLite (sqlite-jdbc 3.55): o pacote traz a biblioteca nativa para Windows (x86_64, aarch64), Linux (x86_64, aarch64 e outros) e macOS (x86_64 e aarch64).
  - OCR (Tess4J): o pacote traz o Tesseract só para Windows x86_64. No Linux usa o do sistema (`libtesseract5`). No macOS ainda não há solução: instalar à parte ou levar no instalador (PENDENTE). Sem OCR, o resto funciona e o diagnóstico avisa.
  - Os nomes da pasta externa já seguem as regras do Windows, que são as mais restritas; valem também no Linux e no macOS.
- *Verificado:* apenas no Linux (todos os testes e o console). **Não testado no Windows nem no macOS.**
- *Pendentes:*
  - Rodar a suíte de testes e o console no Windows e no macOS. Pontos a conferir: arquivo somente leitura na guarda, trava de instância única, espaço em disco, pasta de rede, terminal com acentos.
  - OCR no macOS; no Windows, conferir se precisa do Visual C++ Redistributable (já pendente).
  - Instalador de cada sistema com o jpackage, gerado no próprio sistema: Windows (.msi ou .exe), macOS (.dmg ou .pkg, com assinatura e notarização da Apple), Linux (.deb e, se preciso, .rpm).
  - Pasta de dados padrão de cada sistema e as permissões dela (protege o `backup.chave`).
  - Versões mínimas de cada sistema e máquinas de referência de Linux e macOS para as metas de §13.
  - Interface definitiva (§11, depende de autorização): precisa rodar nos três; em Java (JavaFX ou Swing) isso é natural.

**2026-12-21 — Testes automáticos nos três sistemas (GitHub Actions) — REFERÊNCIA:**
- *Pedido do usuário (2026-12-21):* "Sim, configure o GitHub Actions".
- `.github/workflows/testes.yml`: a cada envio ao GitHub (e à mão, pela aba Actions), a suíte roda em Windows, Linux (Ubuntu) e macOS, com Java 25. Um sistema com falha não interrompe os outros.
- OCR: no Windows, o Tesseract do Tess4J; no Linux, `libtesseract5`; no macOS, o do Homebrew, cujo caminho vai ao JNA pela variável `JNA_LIBRARY_PATH` (`build.gradle`). Sem Tesseract, os testes de OCR real são pulados e aparecem como pulados.
- Cada execução mostra um resumo (testes, falhas e pulados por sistema) e guarda o relatório por 14 dias.
- `.gitattributes`: quebras de linha LF em todos os sistemas (CRLF só nos `.bat`), para que a cópia no Windows não altere arquivos.
- Limites: são máquinas virtuais do GitHub, sem tela; não substituem o teste no computador da Câmara, as medições de §13 nem o teste dos instaladores.
- *Primeira execução (commit f2d7c4d):* Linux e macOS sem falha. Windows: 438 testes, 2 falhas, ambas dos testes (não do aplicativo). Os testes apagavam um PDF da guarda para simular a perda, e no Windows um arquivo somente leitura não pode ser apagado. Os testes passaram a liberar a escrita antes de apagar. O aplicativo não apaga PDFs da guarda; as cópias preventivas guardam só o banco.
- *Segunda execução (commit 39fa8c1):* **438 testes, nenhuma falha e nenhum pulado** no Windows, no Linux e no macOS. Como nada foi pulado, os testes de OCR real rodaram nos três:
  - no Windows, com o Tesseract que vem no Tess4J;
  - no macOS, com o do Homebrew.
- *O que isso ainda não prova:*
  - Se o Visual C++ Redistributable é necessário no Windows: as máquinas do GitHub já o têm instalado.
  - O OCR no Mac de quem usa: ele não terá o Homebrew. O Tesseract precisa ir no instalador (continua PENDENTE).

**2026-12-22 — Projeto da interface gráfica, primeira parte: fluxo do dia a dia (§11, §12, §17 item 6) — REFERÊNCIA, salvo indicação:**
- *Pedido do usuário:* "Antes precisamos projetar a interface gráfica, seguindo boas práticas de IU". É autorização para **projetar**; a implementação da interface definitiva continua dependendo de outra autorização.
- *Decisões do usuário (APROVADO):*
  - Navegação por **barra lateral**.
  - Primeiro desenho com o **fluxo do dia a dia**; as telas administrativas ficam para um segundo passo.
  - Tom **institucional sóbrio**: base clara neutra e o azul-escuro do selo como destaque, com tema claro e escuro (§12).
- *Protótipo navegável:* canvas privado "Gestor de Matérias — interface (fluxo do dia a dia)", no Claude, com dados fictícios. Telas:
  - Entrar, Início, Matérias e pesquisa, Detalhe da matéria.
  - Protocolar em quatro passos: escolher o PDF, dados da matéria, posicionar o selo, conferir e protocolar. Depois, a tela de protocolo concluído.
- *Boas práticas aplicadas:*
  - O protocolo é um assistente de passos, com o passo atual indicado, "Voltar" sempre disponível e rascunho salvo automaticamente ("Salvar e sair").
  - Nenhum número é reservado antes da confirmação, e a tela diz isso. Os números aparecem como previsão até o fim.
  - Prevenção de erro:
    - sugestões do PDF sempre conferidas pela pessoa;
    - autor sem cadastro destacado, com o atalho para cadastrar;
    - alerta de ementas e leis parecidas exige marcar a conferência;
    - aviso quando o selo fica sobre o texto.
  - Visibilidade do estado:
    - situação de cada matéria;
    - pendências no Início (backup, cópias externas, OCR);
    - o que acontece ao confirmar e o resultado depois.
  - Atalhos de teclado: Ctrl N para protocolar, Ctrl K para pesquisar, Ctrl Enter para confirmar.
  - Rótulos visíveis em todos os campos, alvos de clique com pelo menos 44 px e contraste mínimo de 4,5:1. A situação é escrita por extenso, não só indicada por cor. Linguagem simples, sem termos técnicos.
- *Pendentes:*
  - Revisão do usuário.
  - Tema escuro desenhado.
  - Telas administrativas: cadastros, usuários, auditoria, backup, Dados da Câmara, acervo, relatórios e diagnóstico.
  - Correção e cancelamento.
  - Comprovante, para PDF que não aceita o selo.
  - Escolha final da biblioteca: JavaFX, candidato em §15.

**2026-12-22 — Interface: revisão de UX e acessibilidade (WCAG 2.2 AA como meta) — REFERÊNCIA:**
- *Pedido do usuário:* "Agora vamos melhorar usando boas práticas de UX, também pensando em acessibilidade". Revisão feita no protótipo do fluxo do dia a dia, tela por tela, contra a WCAG 2.2 nível AA.
- *Contraste (1.4.3, 1.4.11):*
  - os textos ficam entre 4,5:1 e 11:1;
  - a borda dos campos e botões passou de 1,5:1 para 3,4–3,7:1 (cor #7A8799);
  - o atalho no item ativo do menu estava em 4,46:1 e passou a mais de 6:1;
  - textos de apoio subiram de 11–12 px para 12–13 px.
- *Teclado e foco (2.1.1, 2.4.1, 2.4.3, 2.4.7):*
  - anel de foco de 3 px em todos os controles; no menu escuro, em azul claro;
  - link "Pular para o conteúdo" no início de cada tela;
  - abas com um só ponto de parada e setas entre elas;
  - após o protocolo, o foco vai para o título "Matéria protocolada".
- *Selo sem arrastar (2.5.7):* botões de mover para cima, baixo, esquerda e direita, com a posição anunciada em texto ("topo, direita"). A grade continua servindo ao mouse sem encher a navegação por Tab. (A grade 4 × 8 desta revisão foi trocada pela 3 × 3 do código; ver a entrada "Correção e comprovante".)
- *Alvos (2.5.8):* todos os controles com pelo menos 44 × 44 px, incluindo sair, páginas da prévia e mostrar senha.
- *Formulários e erros (1.3.1, 3.3.1, 3.3.2, 3.3.3, 4.1.2):*
  - campos obrigatórios escritos por extenso e marcados como obrigatórios;
  - dicas ligadas aos campos;
  - "Continuar" nunca fica desativado: sem a conferência das semelhanças, mostra um resumo do que falta, com link para o item, e marca o campo com erro em texto, ícone e cor;
  - período da pesquisa com rótulos "de" e "até" visíveis;
  - tabela de resultado com legenda para leitor de tela.
- *Entrada (3.3.8):*
  - sem quebra-cabeça nem CAPTCHA; o gerenciador de senhas pode preencher;
  - "Mostrar senha" informa o estado;
  - mensagens anunciadas para senha errada (tentativas restantes) e conta bloqueada (horário de liberação);
  - aviso de Caps Lock com ícone.
- *Prevenção de erro (3.3.4):* cancelar a matéria abre um diálogo que:
  - explica que é definitivo, sem reativação;
  - diz o que acontece: histórico guardado, números livres só para reutilização manual autorizada, cópia externa retirada, auditoria;
  - pede motivo e senha;
  - deixa o foco em "Manter a matéria"; Esc fecha sem cancelar.
- *Cor não é a única pista (1.4.1):* na prévia do PDF, o nome sem cadastro tem contorno tracejado além do fundo laranja. A situação das matérias é sempre escrita.
- *Movimento:* a preferência do sistema por menos movimento é respeitada.
- *Para a implementação (PENDENTE):*
  - repetir a verificação na biblioteca escolhida: JavaFX expõe acessibilidade ao Narrador (Windows) e ao VoiceOver (macOS); o suporte no Linux deve ser confirmado;
  - seguir a escala de texto do sistema e oferecer tamanho do texto até 200%;
  - testar com leitor de tela e só teclado nos três sistemas;
  - desenhar e medir o contraste do tema escuro.

**2026-12-22 — Interface: telas de gestão e administração (§7, §9, §10, §11) — REFERÊNCIA:**
- *Pedido do usuário:* "Telas administrativas". Desenhadas no mesmo protótipo, com as mesmas regras de acessibilidade e com textos conferidos contra o código e este documento.
- *Navegação:* os itens "Acervo de leis", "Relatórios", "Tipos e autores" e "Administração" da barra lateral passaram a levar às telas. A Administração tem seções próprias: Usuários, Dados da Câmara, Backup, Pasta externa e Auditoria.
- *Usuários:*
  - lista com papel, situação (ativa, bloqueada até a hora de liberação, desativada) e último acesso;
  - ao lado, a edição: nome, papel (Operador ou Administrador) e, para o operador, as 9 permissões de `Permissao` em linguagem simples;
  - ações: redefinir senha, gerar código de recuperação e desativar; desbloquear direto na lista;
  - a conta de suporte aparece como "só o suporte altera";
  - contas não são excluídas.
- *Dados da Câmara:*
  - nome (obrigatório), departamento, município/UF, CNPJ e texto livre;
  - logo em SVG ou PNG;
  - escolha das linhas a mais no selo Institucional, com prévia que muda na hora;
  - aviso de que os dados valem só para os próximos protocolos;
  - fuso e relógio só leitura, porque são do suporte.
- *Backup:*
  - situação (último backup, próximo completo, última verificação);
  - alerta de backup danificado, que não é apagado;
  - lista com restauração por backup, que explica o efeito e pede senha e "RESTAURAR";
  - pasta, senha e a regra 7/30/12, com volta ao padrão.
- *Pasta externa:* para que serve, totais em dia, pendentes e em conflito, e a lista do que precisa de atenção. "Restaurar a cópia" renomeia o arquivo alterado para "(arquivo anterior)" sem apagar nada.
- *Auditoria:* filtros por período, usuário, grupo de ação e texto. A tabela mostra quem, quando, o quê, objeto e detalhes com o motivo. Ela é só leitura; a exportação fica em Relatórios.
- *Tipos e autores (abas):*
  - tipos com sigla, selo padrão, "compara com as leis", próximo número e situação;
  - autores por exercício, com cadastro rápido, "copiar de 2025" e aviso de nome encontrado em PDF sem cadastro;
  - excluir só o que nunca foi usado.
- *Acervo de leis:*
  - pesquisa por palavras, tipo normativo, situação e ano;
  - tabela com publicação, situação e se há PDF;
  - cadastrar, importar planilha com prévia, e as colunas obrigatórias e opcionais.
- *Relatórios:*
  - os 9 relatórios de `TipoDeRelatorio`, com descrição curta;
  - período com atalhos, tipo e autor;
  - formato PDF, CSV ou XLSX, explicado.
- *Exemplo coerente:* o aviso do Início passou a apontar o backup danificado mostrado na tela de Backup.
- *Pendentes:*
  - diagnóstico técnico (só suporte);
  - telas de correção e de comprovante;
  - prévia da importação de planilha;
  - histórico de execuções do backup e de alterações dos Dados da Câmara;
  - tema escuro.

**2026-12-22 — Interface: correção de matéria e comprovante (§4, §6) — REFERÊNCIA:**
- *Pedido do usuário:* "Correção e comprovante".
- *Corrigir matéria:* aberta pelo "Corrigir…" do detalhe.
  - Mostra os 9 campos corrigíveis aprovados no §6, com a regra de cada um ao lado:
    - tipo (próximo número do novo tipo, ou um escolhido, e libera o atual);
    - números (manter, ou escolher outros como reutilização autorizada, com permissão própria e relatório);
    - ementa e autores;
    - data e hora oficial (dentro do exercício e nunca no futuro; a data real fica à parte);
    - modelo, posição, escala e rotação do selo;
    - troca do PDF original (as mesmas conferências; se for assinado e recusar o selo, passa a comprovante).
  - Campos alterados ficam marcados, com o valor anterior.
  - O resumo ao lado diz o que vai acontecer: versão 2, PDF regerado do original e nunca por cima do selo anterior, cópia externa substituída.
  - Pede motivo obrigatório e senha. A saída "Desistir, sem alterar nada" fica sempre à vista.
- *Comprovante:* página com o documento A4 usando os campos e textos que `GeradorDeSeloPdfBox` já gera:
  - cabeçalho da Câmara;
  - "COMPROVANTE DE PROTOCOLO", protocolo geral e matéria;
  - tipo, data e hora oficial, autoria e ementa;
  - arquivo, páginas, assinaturas encontradas, SHA-256 e "Selo não aplicado" com o motivo real do código;
  - o parágrafo final.
  - Ao lado: os dois arquivos na pasta externa e a regra da correção (§19, "Selo em PDF assinado").
- *Entrega por comprovante no protocolo:* os passos "Conferir e protocolar" e "Matéria protocolada" ganharam a variante "entrega: comprovante".
  - "Conferir" avisa que o selo não pode ser gravado, diz o motivo e que não há nada a fazer.
  - "Ao confirmar" e o resultado mudam de acordo.
  - "Matéria protocolada" mostra "Abrir o comprovante" e "Abrir o PDF recebido".
- *Correção do protótipo:* o passo "Posicionar o selo" usava uma grade 4 × 8 sem escala, que o sistema não tem. Passou a seguir `PosicaoDoSelo`: grade 3 × 3 com margem de 10 mm (topo/meio/base × esquerda/centro/direita), rotação 0/90/180/270° e tamanho de 50% a 200%.
- *Decidido depois:* o selo passou a ter posição livre, arrastada com o mouse (entrada seguinte, "Selo em posição livre").

**2026-12-22 — Selo em posição livre (§4) — APROVADO (decisão) / REFERÊNCIA (detalhes):**
- *Decisão do usuário:* "Posição livre, arrastando com o mouse". Responde à questão deixada em aberto na entrada anterior.
- *Domínio (`PosicaoDoSelo`):* além da célula 1–9, aceita a posição livre (célula 0).
  - A posição livre guarda a distância do canto superior esquerdo do retângulo do selo, já girado, até a borda esquerda e o topo da página como ela aparece na tela. A CropBox e a rotação da página são consideradas.
  - Resolução de 0,1 mm, guardada em décimos inteiros, para não depender de comparação de números com vírgula. Limite de sanidade: 2.000 mm.
  - Forma de guardar e digitar: `L<esquerda>/<topo>[:rotação[:escala]]` em milímetros, com ponto decimal (ex.: `L120/12.5:0:100`). A barra evita conflito com a vírgula e o `=` que separam os ajustes por página em `ConfiguracaoDoSelo`.
  - Códigos de célula já gravados (`3:0:100`) continuam válidos, sem migração do banco.
  - Rotação, escala e ajuste por página funcionam igual para as duas formas.
- *Geração (`GeradorDeSeloPdfBox`):* na posição livre o selo precisa caber inteiro na página. Se não couber, a geração recusa, indica a página e o tamanho dela e pede para ajustar a posição daquela página; nunca move o selo sozinha. A margem de 10 mm vale só para as células. A recusa já existente de selo sobre a marca visível de uma assinatura vale também para a posição livre.
- *Console:* os prompts de posição explicam a forma `L esquerda/topo`.
- *Testes:* 7 novos, 445 no total, todos passando neste ambiente (Linux).
  - Domínio: códigos antigos, ida e volta da forma livre, configuração com ajustes livres, valores recusados.
  - Gerador: selo onde foi solto (conferido no retângulo da anotação e na imagem renderizada), página girada usando a vista da tela, recusa fora da página.
- *Interface (protótipo, REFERÊNCIA):* no passo "Posicionar o selo", o selo é arrastado com o mouse sobre a prévia.
  - Alternativas sem arrastar (WCAG 2.5.7): setas do teclado no próprio selo (1 mm; com Shift, 10 mm); botões de 5 mm; campos "da esquerda" e "do topo" em mm com os limites para a página; 9 posições prontas a 10 mm das bordas.
  - A grade clicável saiu. Uma linha tracejada mostra a margem de 10 mm só como referência.
  - O aviso "selo sobre o texto" saiu: o sistema não detecta texto sob o selo. No lugar, a nota diz o que ele detecta: selo sobre a marca visível de uma assinatura.
  - Pendente: o arraste do protótipo não foi exercitado com mouse real nesta revisão, só conferido o desenho da tela. Também não houve teste com leitor de tela.

**2026-12-22 — Interface: prévia da importação de planilha do acervo — REFERÊNCIA:**
- *Pedido:* o usuário deixou a escolha da próxima tela a critério do assistente. Foi escolhida esta, que o pessoal da Câmara vai usar para carregar o acervo; o diagnóstico fica para depois.
- *Base no código:* `ServicoDeAcervo.prever` / `importar` e `PlanilhaDeLeis`. A tela não promete nada além do que existe.
  - 5 destinos por linha, com contagem em cartões que filtram a lista: serão cadastradas, já no acervo e iguais, já no acervo com outros dados, repetidas na planilha, com erro.
  - Divergências mostradas campo a campo ("no acervo" × "na planilha") para ementa, publicação, situação, observação e link. A tela orienta alterar à mão, porque a importação não altera lei já cadastrada.
  - Erros com o texto real do código (tipo, data, ano diferente do número, número vazio). Sem identificação da lei, porque a linha com erro não foi lida.
  - Colunas não reconhecidas avisadas como ignoradas. Número da linha contando o cabeçalho. Limite de 20.000 linhas.
  - Só as novas são gravadas, numa transação. A importação fica na auditoria. "Cancelar" não grava nada.
- *Ligação:* o botão "Importar planilha…" da tela Acervo abre esta prévia.
- *Fora desta tela (não existe no código):* baixar a lista de erros e corrigir linhas dentro do sistema. Ficam como possíveis melhorias, não aprovadas.

**2026-12-22 — Interface: diagnóstico técnico do suporte (§7 RF091) — REFERÊNCIA:**
- *Pedido do usuário:* "Sim" (desenhar a tela de diagnóstico).
- *Onde fica:* nova aba "Diagnóstico" na Administração. Só aparece para a conta de suporte, porque `ServicoDeDiagnostico` recusa qualquer outro papel. A barra lateral do protótipo ganhou a variante "conta: suporte".
- *Base no código:* `ServicoDeDiagnostico`.
  - Modo rápido (existência e tamanho dos PDFs, conferência rápida do banco) ou completo (banco inteiro e SHA-256 de cada PDF, com progresso).
  - As 10 áreas na ordem do código; 4 gravidades (OK, informação, aviso, problema), mostradas com texto e símbolo, não só com cor.
  - Resumo "1 problema, 3 avisos"; filtro "Só problemas e avisos".
  - Relatório sem nomes, logins, ementas ou textos, salvo na pasta `diagnosticos` com data e hora no nome. A execução fica na auditoria. Só lê e aponta, nada corrige.
  - Os números fictícios batem com as outras telas do protótipo: 3 PDFs aguardando OCR, 1 cópia pendente, backup de 05/12 danificado.
- *Ajuste necessário na implementação:* algumas mensagens do código citam os menus do console ("menu de backup", "menu 11", "menu 13, T") e usam "(s)" no plural. Na interface gráfica elas devem apontar para as telas ("Administração › Backup") e concordar no singular e no plural, como o protótipo mostra. O conteúdo das mensagens não muda.
- *Fora desta tela (não existe no código):* corrigir problemas a partir do diagnóstico. O desenho segue a regra de só ler e apontar.

**2026-12-22 — Interface: histórico do backup — REFERÊNCIA:**
- *Pedido do usuário:* "Backups" (desenhar o histórico do backup).
- *Onde fica:* a tela abre pelo link "Ver histórico de execuções", na aba Backup da Administração. É só leitura: fazer, verificar e restaurar continuam na tela Backup. O acesso é o mesmo do backup, para administrador e suporte.
- *Base no código:*
  - **Execuções**: vêm de `ServicoDeBackup.historico` (`RegistroDeBackup`), da mais recente para a mais antiga. Cada linha mostra data e hora, tipo, concluído ou falhou, arquivo gravado com PDFs e tamanho, ou o motivo da falha, e quem pediu (login ou "automático"). O botão "Mostrar execuções mais antigas" aumenta o limite da consulta.
  - **Cópias preventivas do banco**: vêm de `copiasPreventivas`. A tela mostra antes da atualização ou antes da restauração e explica a regra dos 90 dias.
  - O exemplo de falha usa uma mensagem real do código: "a pasta de backup não está acessível: …".
- *Fora desta tela:* o histórico completo de verificações. O repositório guarda só a última verificação de cada backup (`ultimasVerificacoes`), que já aparece na tela Backup.
- *Correção:* o diagnóstico do protótipo passou a mostrar o mesmo último backup da tela Backup (22/12 08:02, incremental).

**2026-12-22 — Interface: tema escuro (§10 preferências individuais, §13 contraste) — REFERÊNCIA:**
- *Pedido do usuário:* "Vamos ao tema escuro". Atende às pendências "Tema escuro desenhado" e "desenhar e medir o contraste do tema escuro".
- *Escolha:* é uma preferência de cada usuário, como já prevê o §10 (claro, escuro ou do sistema). O padrão proposto é "Igual ao sistema". O botão no alto do Início abre um menu com as três opções e anuncia a aparência atual. Não existe preferência individual no código ainda: falta gravar essa escolha na conta (PENDENTE).
- *Cores:* cada cor do tema claro tem uma equivalente escura com o mesmo papel. O contraste foi medido com a fórmula de luminância relativa do WCAG 2.2 (script do protótipo):

  | Par | Claro | Escuro |
  |---|---|---|
  | Texto principal | 15,5:1 | 13,6:1 |
  | Texto de apoio | 6,2:1 | 6,6:1 |
  | Acento | 11,5:1 | 8,7:1 |
  | Botão principal | 11,5:1 | 9,4:1 |
  | Borda de controle | 3,7:1 | 4,6:1 |
  | Sucesso | 5,6:1 | 7,8:1 |
  | Atenção | 8,4:1 | 9,1:1 |
  | Problema | 6,3:1 | 7,3:1 |
  | Informação | 9,8:1 | 7,7:1 |

  Mínimos: 4,5:1 para texto e 3:1 para borda de controle. A tabela completa está no quadro "Tema escuro — cores, contraste e regras" do protótipo.
- *Regras:*
  - a folha do PDF, a prévia do selo e a logo continuam brancas, como papel;
  - relatórios, comprovante e selo não mudam com o tema;
  - a situação continua escrita por extenso;
  - o foco tem contorno de 3 px na cor de acento;
  - a barra lateral fica mais escura que o fundo.
- *Desenhado:* Início, dados do protocolo (com a folha do PDF branca), Matérias, Backup, e os componentes barra lateral, passos e abas. As outras telas seguem a mesma tabela de cores.
- *PENDENTE na implementação:* medir de novo o contraste na biblioteca escolhida e conferir o modo de alto contraste de cada sistema.

**2026-12-22 — Interface: histórico dos Dados da Câmara (§10 snapshots históricos) — REFERÊNCIA:**
- *Pedido do usuário:* "Histórico de dados primeiro".
- *Onde fica:*
  - Abre pelo link "Ver histórico de alterações" da tela Dados da Câmara.
  - É só leitura.
  - O acesso é o mesmo do código (`exigirGestor`): administrador e suporte.
- *Base no código:*
  - `ServicoDeInstituicao.historico` devolve as versões (`RegistroInstitucional`), da mais recente para a mais antiga.
  - Cada versão traz a data em que passou a valer, quem alterou e os campos de `DadosInstitucionais.descrever()`. Os campos vazios não aparecem.
  - A logo aparece pela descrição do código (início do SHA-256, formas, cor, lado e tamanho).
- *A tela compara cada versão com a anterior:*
  - marca "Alterado" e mostra o valor de antes;
  - a versão em uso recebe "Em uso", e as demais, "Substituída".
  - Essa comparação é só de tela, sem dado novo no banco.
  - O código guarda o id de quem alterou; a tela mostra o nome da conta.
- *Fuso horário:* fica fora das versões. Ele é gravado à parte, só pelo suporte (`configurarFuso`), e auditado. A tela avisa isso.

**2026-12-22 — Instaladores para Windows, macOS e Linux (§15 Distribuição, §13 RNF022) — REFERÊNCIA, salvo indicação:**
- *Pedido do usuário:* "Vamos aos instaladores".
- *Como são gerados:*
  - `gradlew instalador` usa o jpackage do Java 25 e gera, no sistema em que roda, um instalador com o Java embutido: `.msi` no Windows, `.dmg` no macOS e `.deb` no Linux.
  - Cada sistema só gera o próprio. O workflow `Instaladores` gera os três, instala, abre o programa instalado e guarda os arquivos por 30 dias na aba Actions.
  - O workflow roda quando muda `build.gradle` ou o código principal, com tag `v*`, ou à mão.
  - Tamanhos: 111 MB no Windows, 113 MB no macOS e 102 MB no Linux.
- *O que é instalado por enquanto:* o console de testes, porque a interface definitiva ainda não existe (§11). Quando ela existir, a mesma tarefa passa a instalá-la; muda só a classe principal.
- *Pasta de dados (`PastaDeDados`):*
  - Ordem de escolha: a pasta passada como argumento; depois a variável `GESTOR_MATERIAS_DADOS`; e, no programa instalado, a pasta de dados do usuário no sistema:
    - Windows: `%LOCALAPPDATA%\GestorDeMaterias`;
    - macOS: `~/Library/Application Support/GestorDeMaterias`;
    - Linux: `$XDG_DATA_HOME` ou `~/.local/share/GestorDeMaterias`.
  - Fora do instalador continua `dados-de-teste`, como antes.
  - A pasta do programa nunca guarda dados, porque no Windows e no macOS ela não aceita gravação por usuário comum.
  - Desinstalar não apaga os dados (conferido no Linux).
  - Coberto por 6 testes novos. Total: 451 testes, 0 falhas, nos três sistemas (GitHub Actions).
- *Testado:*
  - **Linux, nesta máquina:**
    - gerei o `.deb` e instalei;
    - no programa instalado: contas, Dados da Câmara, tipo, autor, importação de um PDF fictício com extração assistida e protocolo do PL 001/2026 com selo;
    - conferi o selo na imagem da página;
    - o Java embutido tem todos os módulos que o código usa (conferido com o jdeps);
    - desinstalei e os dados ficaram.
  - **Windows 2025, macOS 26 (arm64) e Ubuntu 26.04, no GitHub Actions:** instalação silenciosa e abertura do programa instalado. Cada um mostrou a pasta de dados do próprio sistema e a configuração inicial.
- *Limites conhecidos (PENDENTE):*
  - **Assinatura de código:** nenhum instalador é assinado. O Windows mostra o aviso do SmartScreen, e o macOS bloqueia o app sem assinatura e notarização da Apple; para abrir, use o botão direito e "Abrir", ou Ajustes do Sistema › Privacidade e Segurança. Assinar exige certificado próprio (Windows) e conta de desenvolvedor Apple.
  - **Versão no macOS:** o macOS recusa versão de pacote começando por 0. Enquanto o aplicativo estiver em 0.x, só o pacote do macOS usa 1.y.z (hoje 1.0.1). O aplicativo continua se identificando como 0.0.1. A numeração das versões ainda precisa ser decidida.
  - **Console no macOS e no Linux:** um console aberto pelo Finder ou pelo menu não mostra janela de terminal. Nesses sistemas, por enquanto, abra pelo Terminal:
    - macOS: `"/Applications/Protocola.app/Contents/MacOS/Protocola"`;
    - Linux: `"/opt/protocola/bin/Protocola"`.
    - No Windows o atalho do menu Iniciar abre a janela de console. Isso foi gerado, mas não testado com clique.
  - **Linux:** o `.deb` é gerado no Ubuntu do GitHub Actions e declara as bibliotecas com os nomes dessa versão. A instalação em versões mais antigas do Ubuntu ou no Debian não foi testada. O pacote exige `libtesseract5` para o OCR.
  - **OCR no macOS:** continua sem o Tesseract no instalador (já PENDENTE desde 2026-12-21).
  - **Acentos:** no Linux, num terminal sem idioma UTF-8 os acentos saem como "?". Em desktops comuns o idioma já é UTF-8.
  - **Testes que faltam:** instalar e usar no seu computador (Windows), testar a atualização de uma versão para a seguinte e testar a desinstalação no Windows e no macOS.

**2026-12-22 — Nome do software: Protocola — APROVADO pelo usuário:**
- *Escolha do usuário:* "Vamos usar "Protocola"", entre as sugestões Chancela, Protocola, Selo Legislativo e Registra.
- *Onde o nome aparece:* instalador e atalhos (Windows: grupo "Protocola" no menu Iniciar; macOS: `Protocola.app`; Linux: pacote `protocola`, em `/opt/protocola`), console de testes, relatório de diagnóstico, comentário dos backups e protótipo da interface.
- *Pasta de dados:* passa a se chamar `Protocola` (Windows `%LOCALAPPDATA%\Protocola`, macOS `~/Library/Application Support/Protocola`, Linux `~/.local/share/Protocola`). Ainda não havia instalação em uso, por isso não há migração da pasta antiga.
- *O que não muda:* os nomes internos do código (pacote Java `gestormaterias`, arquivo do banco `gestor-materias.db`) e o nome do repositório. Eles não aparecem para quem usa o programa.
- *PENDENTE:* busca de marca no INPI antes de divulgar o nome (não foi feita).

**2026-12-22 — Ícone do Protocola — APROVADO pelo usuário:**
- *Escolha do usuário:* "Vamos usar a opção "B" mas com o "selo" da opção "B" sendo o "P" da opção "C"". Ou seja, a folha com o canto dobrado, com o selo redondo no canto trazendo o monograma P.
- *Desenho:* quadrado azul `#1F3A5F` com cantos arredondados, folha branca, dobra `#9EC1EA` e selo azul de borda branca com o P em branco.
- *Versão simplificada* para 16, 24 e 32 px: sem as linhas de texto e sem o anel interno, com selo maior. Na versão completa o P virava um borrão a 16 px (conferido ampliando a imagem).
- *Arquivos em `empacotamento/icone/`:*
  - os dois desenhos em SVG, que são a fonte;
  - `protocola.ico` (Windows, 16 a 256 px);
  - `protocola.icns` (macOS, 32 a 1024 px);
  - `protocola.png` (Linux, 256 px).
  - Os arquivos de imagem foram gerados a partir dos SVG. Para mudar o ícone, mude os SVG e gere de novo.
- *Instalador:* `gradlew instalador` passa o ícone de cada sistema ao jpackage.
- *Atalho do menu no Linux:*
  - abre num terminal (`Terminal=true`), porque o programa por enquanto é o console; o jpackage gerava `Terminal=false`. Arquivo `empacotamento/linux/Protocola.desktop`.
  - Os scripts do pacote (`empacotamento/linux/postinst` e `prerm`) registram o atalho pelo `xdg-desktop-menu`. Se esse comando falhar, o que acontece em sistemas sem menu de desktop (como o Ubuntu do GitHub Actions), eles copiam o atalho para `/usr/share/applications`. Assim o atalho nunca impede a instalação.
  - Os scripts padrão do jpackage derrubavam a instalação nesse caso. Isso foi conferido: instalação e remoção nesta máquina.
- *Protótipo:* a barra lateral e a tela de entrada usam o ícone novo; o quadro "Protocola — nome e ícone" mostra o escolhido e as três opções originais.
- *Não conferido:* a aparência do ícone no Explorador do Windows e no Finder do macOS (o ícone só foi visto nas imagens geradas e no pacote do Linux).

**2026-12-22 — Download dos instaladores pelo README — REFERÊNCIA:**
- *Pedido do usuário:* "Atualize o readme, e coloque o instalador pra baixar com um link pelo readme".
- *Como funciona:*
  - O workflow `Instaladores` ganhou o passo "Publicar a versão". Ele cria uma versão (Release) no GitHub com nomes fixos: `Protocola-Windows.msi`, `Protocola-macOS.dmg` e `Protocola-Linux.deb`.
  - O passo só roda depois que os três instaladores foram gerados, instalados e abertos com sucesso.
  - Dispara de duas formas: com uma tag `v*`, ou pela aba Actions ("Run workflow") com a versão preenchida.
  - O README aponta para `releases/latest/download/<arquivo>`, então os links baixam sempre a versão mais recente.
- *README:* apresentação, download, instalação e abertura em cada sistema (inclusive os avisos de app sem assinatura), pasta de dados, limites desta versão e como publicar uma versão.
- *Acesso:* o repositório é privado, então os links só funcionam para quem estiver conectado ao GitHub com acesso a ele.
- *Versão v0.0.1 publicada:*
  - Disparada pela aba Actions com autorização do usuário. Os três instaladores foram gerados, instalados e abertos, e a versão foi criada com 112 MB (Windows), 113 MB (macOS) e 102 MB (Linux).
  - O `.deb` baixado da versão foi conferido: pacote `protocola` 0.0.1.
  - Sem login no GitHub o link responde 404, como esperado num repositório privado.

**2026-12-22 — Interface gráfica em JavaFX, 1ª etapa — APROVADO (tecnologia) / REFERÊNCIA (telas):**
- *Pedido do usuário:* "Sim, pode implementar a interface em JavaFX". Plano apresentado: entrar e Início; protocolar em 4 passos; matérias, pesquisa, correção e comprovante; administração; tema escuro. O console continua como ferramenta de apoio e as regras não mudam: a interface usa os mesmos serviços já testados.
- *Biblioteca:* OpenJFX 27.0.1 (Maven Central), módulos base, graphics e controls, com a variante do sistema em que se compila (cada instalador é gerado no próprio sistema). O JavaFX fica no classpath; por isso a classe de entrada `Iniciar` não estende `Application` e o JavaFX escreve no início o aviso "Unsupported JavaFX configuration: classes were loaded from 'unnamed module'". O aviso não impede nada; colocar o JavaFX no runtime pelo jlink (module path) fica PENDENTE, se o aviso incomodar.
- *Feito nesta etapa (pacote `gestormaterias.apresentacao`):*
  - Abertura com a mesma ordem do console: pasta de dados, recuperação, cópias externas pendentes, backup devido, limpeza das cópias preventivas e verificação periódica, fora da linha da interface; os resultados viram avisos no Início. Se a pasta já está aberta por outro programa, mostra o motivo e não abre.
  - Configuração inicial: conta de suporte e do primeiro administrador. A restauração num computador novo continua no console (aviso na própria tela).
  - Entrar: nome da Câmara no painel (lido sem sessão por `ServicoDeInstituicao.nomeParaEntrada()`, só o nome), mostrar ou ocultar a senha, aviso de Caps Lock, mensagem de bloqueio com o horário do fim, troca obrigatória da senha temporária, recuperação de acesso com o código do suporte ou da Câmara.
  - Janela principal: barra lateral do protótipo (Início, Protocolar matéria Ctrl+N, Matérias Ctrl+K, Acervo de leis, Relatórios; Gestão: Tipos e autores e, para gestores, Administração), conta no rodapé com aparência, troca de senha e sair.
  - Início: avisos (Dados da Câmara, backup, código de recuperação ausente, abertura), números do exercício (protocoladas e canceladas, próximo protocolo geral, cópias externas, PDFs aguardando OCR), rascunhos da própria pessoa e últimos protocolos.
  - Tema claro, escuro ou igual ao sistema (padrão), guardado por usuário do computador (`java.util.prefs`), com as cores do protótipo. Os avisos têm ícone e título além da cor.
  - As outras seções dizem que ainda estão sendo feitas e apontam o Protocola-Console.
- *Instalador:* o atalho principal abre a interface (sem janela de console no Windows); o segundo lançador, `Protocola-Console` (`empacotamento/console.properties`), abre o console de testes. No Linux, dois atalhos no menu (o do console com `Terminal=true`); `postinst` e `prerm` tratam os dois.
- *Conferência:* `--verificar-interface arquivo` abre a janela, anota a tela a que chegou e a pasta de dados, e fecha; o workflow Instaladores usa isso nos três sistemas, além de abrir o console. No Linux, o `.deb` foi instalado nesta máquina: a interface chegou à configuração inicial e o console abriu.
- *Testes:* `InterfaceTest` abre a janela de verdade (no Linux sem tela, com `xvfb-run`; sem tela é pulado): configuração inicial, senha errada, entrada, Início com o próximo protocolo 001, tema escuro e seção ainda não feita. `-Ptelas=pasta` salva as telas em PNG; elas foram conferidas a olho (claro e escuro). Total: 457 testes, 0 falhas, nesta máquina. O workflow Testes passou a rodar no Linux com `xvfb-run`. No GitHub Actions: Windows e Linux com 457 testes, 0 falhas; no macOS o `InterfaceTest` travou na abertura do JavaFX (a linha principal do processo de testes do Gradle está ocupada, e no macOS o JavaFX precisa dela) e passou a ser pulado lá. No macOS a interface é conferida pelo instalador, que chegou à configuração inicial nos três sistemas.
- *Não conferido:* a interface no Windows e no macOS de verdade (só pelo workflow); leitor de tela; telas com muitas matérias.

**2026-12-22 — Interface gráfica: Protocolar matéria em 4 passos — REFERÊNCIA:**
- *Pedido do usuário:* "Pode fazer o Protocolar em 4 passos".
- *Começo:* arrastar o PDF para a tela ou escolher o arquivo; lista dos rascunhos da própria pessoa para continuar (também pelo link "Continuar" do Início). PDF já em rascunho aberto é retomado, como no console.
- *Passo 1, Arquivo:* páginas, assinatura, impressão digital (SHA-256), entrega prevista (selo ou comprovante) e botão para abrir o PDF. Em PDF assinado, o aviso de que o selo depende da validação.
- *Passo 2, Dados:* tipo, ementa e autores em ordem (o primeiro é o principal; subir e remover). "Sugerir a partir do texto do PDF" mostra cada sugestão da extração assistida com onde foi achada e um botão "Usar"; com páginas digitalizadas, oferece o OCR. Nada é gravado sem a pessoa usar e avançar; ao sair do passo, o rascunho é salvo.
- *Passo 3, Selo:* a página aparece como imagem (nova função `AnalisadorDePdf.desenharPagina`, com a mesma caixa visível e rotação que o gerador do selo usa) e o selo é um retângulo do tamanho real do modelo, que se arrasta com o mouse ou se move com as setas (1 mm; com Shift, 10 mm). Modelo, rotação (0, 90, 180, 270), escala (50 a 200%), posição rápida pela grade, navegação entre páginas e "Só esta página" para ajuste de uma página. O selo não sai da página ao arrastar. Cada mudança é gravada no rascunho; "Ver a prévia" abre o PDF de prévia no leitor do sistema. PDF que só aceita comprovante mostra o motivo e a prévia do comprovante.
- *Passo 4, Conferir e protocolar:* resumo, próximo protocolo geral (só informativo: o número é atribuído ao confirmar), ementas e leis semelhantes já analisadas. As confirmações que o serviço exige viram diálogos: ementas semelhantes, data e hora no primeiro protocolo do ano e troca de autores de outro ano. Desistir mostra que nenhum número foi consumido.
- *Depois do protocolo:* identificação, protocolo geral, data oficial, entrega, situação da cópia externa e botão para abrir o PDF com selo ou o comprovante.
- *Testes:* o `InterfaceTest` percorre os 4 passos com um PDF fictício (Câmara Municipal de Exemplo, Vereadora Ana Lima): usa as sugestões do PDF, move o selo com Shift+seta para baixo, confirma a data do primeiro protocolo e protocola PL 001/2026. Depois confere, na imagem do PDF protocolado, que o selo está exatamente no retângulo mostrado no editor (125 mm da esquerda, 20 mm do topo) e nada acima ou abaixo. Total: 458 testes, 0 falhas, nesta máquina (Linux com xvfb). As telas foram conferidas a olho.
- *Não conferido:* o arrasto com o mouse de verdade (o teste usa o teclado, que passa pelo mesmo cálculo); Windows e macOS (o GitHub Actions está parado pela cobrança da conta); PDF assinado e PDF com páginas giradas pela interface (as regras já têm testes próprios).

**2026-12-22 — Interface gráfica completa — REFERÊNCIA:**
- *Pedido do usuário:* "Pode fazer todas as telas, só pode quando finalizar toda a interface gráfica".
- *Matérias:* pesquisa rápida (Ctrl+K; protocolo, sigla e número ou palavras), opção de procurar também no texto dos PDFs, filtros (exercício, números, tipos, autores do ano, período, palavras, texto do PDF, situação, correção, assinatura, ordem e, para gestores, quem protocolou), resultado paginado com trechos e "Exportar este resultado". A matéria mostra as versões da mais nova para a mais antiga (campos corrigidos e motivo), os PDFs, a cópia externa (com restauração em conflito) e, para gestores, a auditoria. Correção numa tela própria: só os campos alterados entram; números só para quem pode reutilizar; selo pelo mesmo editor, sobre a página do PDF original (nova função `ServicoDeRascunhos.desenharDocumento`); senha no fim e confirmação de ementas semelhantes. Cancelamento com motivo e senha. Numeração por exercício, com histórico de um número.
- *Tipos e autores:* cadastro, alteração, ativação e exclusão (só gestor); selo padrão do tipo no mesmo editor, sobre uma folha A4 de referência e sem ajuste por página; comparação com as leis; autores por exercício, com cópia de outro ano.
- *Acervo de leis:* pesquisa (palavras, texto do PDF, tipo, situação e anos), cadastro e alteração com PDF opcional, anexar, trocar ou retirar o PDF, exclusão e importação de planilha com a prévia linha a linha antes de gravar.
- *Relatórios:* um cartão por relatório, com exercício e período quando cabe; auditoria só para gestores, com período, usuário e ações; formato PDF, CSV (separador) ou XLSX e pasta; o arquivo gravado pode ser aberto na hora.
- *Administração:* usuários (papel, permissões do operador, senha temporária, desbloqueio, histórico e código de recuperação); Dados da Câmara (campos do selo, logo SVG com cor, lado e tamanho, histórico; fuso e acerto do relógio só para o suporte); backup (pasta, senha, regra com prévia do que seria apagado, backup na hora, verificação, histórico, cópias preventivas, backups de outra senha e restauração, que exige digitar RESTAURAR e a senha e reabre o programa sozinho); pasta externa; auditoria com filtros; nota mínima do alerta de semelhança e leitura/OCR dos PDFs; diagnóstico (só suporte), que pode ser gravado em arquivo.
- *Configuração inicial:* "Restaurar um backup…" traz os dados de um computador antigo antes de criar as contas.
- *Testes:* o `InterfaceTest` passou a percorrer também pesquisa, abertura, correção e cancelamento da matéria; cadastro de tipo; cadastro de lei; geração do Livro geral em PDF; as abas da administração com um backup feito pela tela; e a restauração desse backup pela tela, que reabre o programa e some com o que veio depois. Total: 463 testes, 0 falhas, nesta máquina (Linux com xvfb). As telas foram conferidas a olho, em imagens.
- *Não conferido:* Windows e macOS (GitHub Actions parado pela cobrança da conta); a escolha de pastas e arquivos nas janelas do sistema (os testes chegam aos mesmos serviços por outro caminho); importação de planilha e logo SVG pela tela (as regras já têm testes próprios). As ações de diálogo rodam na linha da interface: uma restauração de backup grande pode deixar a janela parada alguns segundos.

**2026-12-23 — Versão 0.0.2 preparada no branch principal de trabalho — APROVADO:**
- *Pedido do usuário:* publicar a v0.0.2; depois, "Vamos ignorar e apagar a branch lize/preparar-v0.0.2, e fazer a nossa".
- *Feito:* a versão passou a 0.0.2 no `build.gradle` (o pacote do macOS sai como 1.0.2, pela regra já registrada). O branch `lize/preparar-v0.0.2`, que só mudava a versão e trazia um script para gerar o MSI no Windows, não foi usado. O script não entrou.
- *Conferido nesta máquina (Linux):* 470 testes, 0 falhas, já com as correções mescladas (PDF original obrigatório e conteúdo sob o selo). O `.deb` gerado instalou como `protocola` 0.0.2, com os dois atalhos, e o programa instalado abriu a interface na configuração inicial informando a versão 0.0.2.
- *PENDENTE:* publicar. O workflow Instaladores foi disparado com `v0.0.2`, mas o GitHub não iniciou as máquinas por causa da cobrança da conta; nada foi publicado e o README segue baixando a v0.0.1. Também pendente apagar o branch `lize/preparar-v0.0.2`: esta sessão não tem permissão para apagar branches no GitHub.

**2026-12-23 — GitHub Actions: gastar o mínimo da cota grátis — APROVADO:**
- *Pedido do usuário:* "Eu não vou pagar nada, tenta encontrar uma opção sem custo".
- *Causa:* não foi pagamento recusado; acabou a cota grátis do mês do repositório privado. Pela duração dos trabalhos registrados, o mês somou cerca de 156 min de Linux, 346 de Windows e 136 de macOS, perto de 2.208 minutos-equivalentes (Windows conta 2, macOS conta 10) para 2.000 grátis. Os testes nos três sistemas a cada envio custavam uns 75 minutos-equivalentes cada; gerar e publicar os três instaladores custa uns 34.
- *Feito:* a cada envio, os testes rodam só no Linux (e não rodam se o envio só muda documentação); os três sistemas rodam quando o workflow Testes é disparado à mão. Os instaladores deixam de ser gerados a cada envio: só com tag `v*` ou à mão.
- *Opções sem custo (PENDENTE, decisão do usuário):* tornar o repositório público (Actions grátis nos executores padrão; o histórico não tem PDFs reais e os e-mails dos commits são os endereços "noreply"); ou esperar a cota do mês seguinte e então publicar a v0.0.2 (cabe com folga); ou gerar os instaladores nos próprios computadores (Linux aqui, MSI num Windows, DMG num Mac) e anexar à versão pela página do GitHub.

**2026-12-23 — Repositório público e versão v0.0.2 publicada — APROVADO:**
- *Decisão do usuário:* "Tornar o repositório público" (feito por ele nas configurações do GitHub). Antes, uma varredura nos arquivos não achou segredos nem dados pessoais (o único CPF é fictício, num teste); o histórico não tem PDFs reais e os e-mails dos commits são "noreply".
- *Publicação:* o workflow Instaladores, disparado à mão com `v0.0.2` no commit ef2dbcd, gerou, instalou e abriu o programa nos três sistemas (Windows, macOS e Ubuntu nas máquinas do GitHub) e criou a versão `v0.0.2` como a mais recente, com `Protocola-Windows.msi`, `Protocola-macOS.dmg` e `Protocola-Linux.deb`.
- *Conferido:* os três links do README (`releases/latest/download/...`) respondem sem login; o `.deb` baixado por eles é o pacote `protocola` 0.0.2.
- *PENDENTE:* instaladores sem assinatura; os três branches `lize` (já mesclados) a apagar pelo usuário.

**2026-12-23 — Datas em inglês no programa instalado — APROVADO (correção):**
- *Relato do usuário (Windows, v0.0.2):* o Início mostrava "Tue, 22 de Dec de 2026".
- *Causa:* o Java embutido pelo jpackage não incluía os dados de idioma (`jdk.localedata`); sem eles, o pt-BR cai no padrão em inglês. Afetava datas por extenso e também números (ponto no lugar da vírgula). Os testes não pegaram porque rodam num Java completo.
- *Correção:* o instalador passa a incluir `jdk.localedata`, só com português e inglês, mantendo os demais módulos que já iam. A conferência do instalador (`--verificar-interface`) agora anota uma data e um número formatados, e o workflow exige "terça-feira, 22 de dezembro · 1,5".
- *Conferido (Linux):* o `.deb` gerado instalou e anotou exatamente essa linha. Windows e macOS serão conferidos pelo workflow na próxima versão publicada (a correção não está na v0.0.2 publicada).

**2026-12-23 — Número cancelado volta a ser o próximo automático — APROVADO (substitui regra de §2 e §6):**
- *Relato e pedido do usuário:* depois de cancelar a 001/2026, o Início mostrava "Próximo protocolo geral 002/2026"; "devia ser o mesmo cancelado, 001/2026". Escolhas: "Automática, menor livre"; vale para "Os dois" (protocolo geral e número por tipo).
- *Regra nova:* o próximo número automático é o menor número livre até o maior já atribuído, em cada escopo (geral por ano; tipo por ano). Livre = liberado por cancelamento ou por correção de número, ou lacuna (reserva descartada, ou número pulado por escolha manual acima do maior). Sem nenhum livre, o próximo é o maior + 1. A escolha manual autorizada de número na correção continua igual.
- *Histórico:* o número reutilizado ganha uma atribuição nova; a anterior continua registrada como liberada, com a matéria cancelada, o motivo e a data. Nunca há dois números vigentes iguais no mesmo escopo.
- *Consequência a notar:* se uma correção escolher um número bem acima do maior (por exemplo, 7 com o maior em 1), os números de 2 a 6 passam a ser preenchidos pelos próximos protocolos.
- *Feito:* `Sequencia.proximoAutomatico`; textos do cancelamento, da numeração e do relatório de canceladas; testes que conferiam a regra antiga passaram a conferir a nova (inclusive: cancelar a 001 e protocolar de novo dá protocolo 001/2026 e PL 001/2026). 470 testes, 0 falhas.
- *PENDENTE:* o relatório "Números escolhidos manualmente" (reutilizações) continua listando só escolhas manuais; reutilizações automáticas aparecem no histórico do número (Matérias › Numeração), não nesse relatório.

**2026-12-23 — Versão v0.0.3 publicada — APROVADO:**
- *Pedido do usuário:* "Publicar v0.0.3".
- *Conteúdo:* datas e números em português no programa instalado e reutilização automática do menor número livre.
- *Publicação:* workflow Instaladores, disparado à mão com `v0.0.3` no commit 6b7a8f9: Windows, macOS e Ubuntu instalaram e abriram o programa, e os três passaram pela nova conferência do idioma ("terça-feira, 22 de dezembro · 1,5"). A versão `v0.0.3` foi criada como a mais recente, com os três instaladores.
- *Conferido:* os links do README baixam a v0.0.3 (o `.deb` baixado é o pacote 0.0.3; MSI e DMG respondem).

**2026-12-22 — Auditoria, correções 01 e 02 e reteste combinado — IMPLEMENTADO E VALIDADO:**

- *Correção 01 ([PR #1](https://github.com/Lauro-Santos/gestor_de_materias/pull/1), commit `f09ae8052835657a9a1cc6e9c489d8baf03c8428`):* removido o atalho público de `ServicoDeMaterias.protocolar` que aceitava dados sem PDF/rascunho e não conferia similaridade. Novo protocolo exige importação, rascunho válido, bloqueio de duplicidade, análise de semelhança, geração de PDF/ comprovante e confirmação transacional. Preservada a compatibilidade de registros legados; nenhuma migração de esquema.
- *Correção 02 ([PR #2](https://github.com/Lauro-Santos/gestor_de_materias/pull/2), código retestado no commit `a3699a229bd91ca98c79d155e8550468f551a806`):* `GeradorDeSeloPdfBox.paginasSobrepostas` usa a geometria do carimbo e renderização limitada da página original; prévia informa as páginas conflitantes, alertas específicos em protocolo e correção na interface e no console. Confirmação vinculada à identidade do original, configuração e páginas, com auditabilidade; recusa não consome número nem cria versão vigente. Sem mudança na gravação incremental, validação DSS ou emissão de comprovante. Sem nova migração do banco.
- *Reteste completo:* código local conferido com os 325 arquivos de código, configuração e recursos do commit do PR #2. Java 25 e Gradle 9.9.4 em Linux; `gradle test --rerun-tasks --no-daemon --console=plain` terminou em 4 min 26 s, BUILD SUCCESSFUL. 468 testes registrados: 457 aprovados, 11 de interface pulados por falta de display, zero falhas. Execução separada de `InterfaceTest` em JavaFX headless: 11/11 aprovados. Repetição dirigida de `SeloSqliteTest` e `GeradorDeSeloPdfBoxTest`: 40/40 aprovados (já incluídos na contagem geral). Recuperação após interrupções aprovada. Na primeira rodada da correção 01 houve falha intermitente de interface, que passou em repetição; a espera da pesquisa foi ajustada na correção 02.
- *Dois testes independentes adicionais:* ambos aprovados, executados separadamente via JUnit. O primeiro usa 24 páginas fictícias (3 modelos, 4 rotações de página, CropBox deslocada, posições livres, rotações e escalas do selo): 12 páginas com marcas vermelhas sobrepostas detectadas e 12 páginas livres sem falso alerta; raster antes/depois comprovou a diferença visual. O segundo usa SQLite real com dados fictícios: rejeita acesso sem rascunho, verifica inexistência da antiga assinatura do método, ausência de consumo de ambas as numerações na recusa, reposicionamento, emissão 001/2026 e preservação byte a byte do original e do conteúdo livre. Total do reteste: 470 testes distintos aprovados sem falhas, em execuções separadas. Os dois testes foram incorporados ao repositório como `src/test/java/gestormaterias/infraestrutura/sqlite/RetesteIndependenteTest.java` para repetição futura; não constituem uma nova execução integral de 470 testes em uma única chamada Gradle.
- *Limites e próximos passos:* conteúdo com pixels quase brancos ou muito pequenos pode passar; fundo de digitalização pode alertar mesmo sem texto; revisar todas as páginas. Não houve validação de instaladores nesta rodada, homologação em Windows/macOS, nova prova de confiança da cadeia ICP-Brasil nem publicação de release. O estado é de validação técnica do código, não homologação final. Manter os demais achados da auditoria para correções separadas.
