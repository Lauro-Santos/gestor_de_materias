# Sistema de Protocolação de Matérias Legislativas — Documento mestre

Versão 0.3 | 2026-12-15 | Estado: implementação iniciada (fundação e numeração); stack Java aprovada

## 0. Instruções para a IA que utilizar este documento

Este documento consolida o planejamento de Lauro para um aplicativo de secretaria de Câmara Municipal. Não iniciar código ou interface definitiva sem autorização. Preservar requisitos aprovados; distinguir propostas técnicas de decisões definitivas. Em caso de conflito, priorizar a decisão explícita mais recente. Não inventar regras regimentais, dados, capacidades de bibliotecas ou resultados de testes. Identificadores históricos RF são mantidos quando conhecidos; os primeiros requisitos foram consolidados por assunto, sem reconstruir artificialmente sua redação original. Registrar decisões futuras e atualizar este documento. Nenhuma prova de conceito foi executada.

Estados: **APROVADO** = decisão explícita do usuário; **REFERÊNCIA** = proposta técnica adotada como base de engenharia, sujeita à homologação; **PENDENTE** = decisão ou validação ainda necessária; **FUTURO** = fora da primeira versão.

## 1. Objetivo e escopo

**APROVADO:** aplicativo desktop inicialmente para um computador, usado por Lauro e eventualmente pessoas de confiança. Protocolar matérias legislativas do exercício atual a partir de PDFs; cadastrar metadados; atribuir duas numerações; aplicar selo; arquivar; consultar e exportar. Tipos configuráveis para diferentes regimentos internos. Não importar bancos antigos de protocolos nem criar protocolos retroativos de exercícios anteriores. Preservar histórico produzido pelo próprio sistema. O usuário publica manualmente no site e no sistema de tramitação existente. Não substituir a tramitação legislativa.

**FUTURO:** FUT001 publicação automática no portal; FUT002 serviço online; FUT003 banco centralizado; FUT004 acesso simultâneo em rede. Consulta online de leis é exceção aprovada, somente leitura, já no escopo.

## 2. Fluxo principal e regras de numeração

1. Importar PDF e verificar duplicidade e assinaturas.
2. Criar rascunho persistente; escolher extração manual ou assistida.
3. Selecionar tipo e autores; revisar ementa e dados extraídos.
4. Consultar similaridade de ementas; apresentar alertas sem decidir mérito legislativo.
5. Configurar selo e revisar todas as páginas.
6. Confirmar; reservar números; gerar e validar PDF; arquivar internamente; confirmar transação; disponibilizar cópia externa; auditar.

**APROVADO:** protocolo geral independente da sequência por tipo de matéria. Ambas reiniciam anualmente. Formato oficial número/ano, com sigla do tipo quando aplicável. Correção, cancelamento e reutilização manual autorizada de ambas as numerações; nunca preencher lacunas automaticamente. Contadores normais não retrocedem. Não permitir duplicidade de números vigentes no mesmo escopo (geral: ano; matéria: tipo e ano). Identificador interno imutável, independente da numeração pública. Reutilização sujeita às normas internas da Câmara. Referência: manter maior número já atribuído como limite inferior da próxima sequência automática; reservar e liberar números em transações; registrar vínculo histórico de cada atribuição.

**PENDENTE:** comportamento exato da correção de data que atravessa exercício; proposta: impedir mudança de exercício na primeira versão, sem impedir correção de data dentro dele. Definir fuso institucional, regras de virada de ano, rascunhos remanescentes e tratamento de relógio incorreto. Não alterar documentos já publicados externamente de forma automática.

## 3. Cadastros e extração

**APROVADO:** autores cadastrados manualmente por exercício; selecionar apenas autores existentes, sem texto livre ou criação automática; múltiplos autores por matéria; copiar cadastro anterior com confirmação manual. Tipos permanentes, definidos pelo usuário, com sequências anuais independentes. Referência: nome, sigla, descrição opcional, ativo/inativo; impedir exclusão de registros vinculados; preservar nomes históricos. Autor: ID, nome, natureza pessoa/órgão, exercício, situação.

RF030–035: extração manual e assistida, revisão humana, edição, identificação de campos ausentes, processamento local. Extrair tipo, ementa e autores candidatos; associar autores apenas aos cadastrados. Não inventar dados. OCR para digitalizações como referência; número e data atribuídos pelo sistema. RF036–040: cadastro anual de autores, seleção, múltiplos autores e cópia confirmada. RF058–061: cadastro permanente de tipos e sequências independentes.

## 4. Selos e processamento PDF

**APROVADO:** selo estreito e comprido, horizontal em sua forma natural, rotacionável para a lateral da página; posicionamento manual em células de grade; aplicar em todas as páginas; primeira página como referência; permitir posição, rotação e escala individual por página. Conteúdo textual personalizável. Modelos Institucional, Minimalista e Compacto em Linha. Logo somente nos dois primeiros, exclusivamente SVG, recolorido automaticamente em cinza claro ou na cor do selo. Compacto exclusivamente textual.

RF041–049: grade, posicionamento, rotação, escala, prévia, limites de página. RF050–057: aplicação global, ajustes por página, restauração de padrão. RF062–068: conteúdo e identidade configuráveis. RF069–076: importação SVG, recoloração, preservação de geometria e proporção, tamanho e posição. RN020–022: logo opcional somente nos modelos Institucional e Minimalista; Compacto textual.

**REFERÊNCIA:** dimensão inicial 75 × 15 mm ajustável; rotações de 90 graus; escala proporcional; grade não exportada; tamanho físico independente do zoom; alertar sobreposição de conteúdo; tratar páginas com tamanhos, CropBox e rotações diferentes. Campos essenciais: protocolo e identificação da matéria; opcionais: instituição, data/hora, município, departamento, CNPJ, texto livre. Fontes, borda, cor, transparência, espaçamento, ordem e logo configuráveis. Sanitizar SVG, rejeitar scripts, referências externas e raster embutido; preservar transparência. Guardar configuração histórica. Pendente: padrão global versus padrão por tipo e memória da última posição.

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

**APROVADO:** cancelamento definitivo, sem reativação; matéria pode ser novamente importada como novo registro. RF121–125: cancelar, impedir reativação, preservar histórico, liberar números para reutilização manual autorizada, retirar cópia externa. Referência: justificativa, senha, preservar originais e versões, não retroceder contadores. Não confundir cancelamento de protocolo com revogação de lei.

## 7. Usuários, permissões e suporte

**APROVADO:** administrador cria usuários; permissões individualmente configuráveis; suporte (Lauro) com acesso integral para manutenção. Segurança local sofisticada não é prioridade inicial. RF077–085: autenticação, administrador inicial, cadastro, controle de acesso, ativação/desativação, proteção de senhas, auditoria, reautenticação sensível, redefinição de senha. RF086–091: permissões granulares, superadmin, proteção da conta de suporte, manutenção, auditoria técnica e diagnóstico.

Referência: suporte > administrador institucional > operador. Administrador gerencia usuários e permissões operacionais; não altera conta de suporte. Operações configuráveis: protocolar, consultar, exportar, corrigir, cancelar, reutilizar números, cadastrar autores/tipos, configurar selos. Gestão institucional, backup/restauração e usuários reservados ao ADM/suporte como padrão proposto. Diagnóstico, reparação, migração e parâmetros técnicos exclusivos do suporte. Senhas Argon2id, sem senha mestra universal. Chave digital exclusiva de suporte foi considerada interessante, mas implementação adiada; definir recuperação de acesso. Acesso integral funcional não significa poder burlar invariantes de integridade. Auditoria registra usuário, ação, objeto, valores anteriores/novos, motivo e data real. Proteção local não é inviolável contra administrador do sistema operacional.

## 8. Duplicidade e similaridade

**APROVADO:** bloquear duplicidade de matérias vigentes; alertar sobre ementas semelhantes para análise humana. PDF idêntico cancelado pode ser reimportado. Referência: detectar SHA-256 de original e versão protocolada, inclusive ao corrigir; excluir a própria matéria da comparação; oferecer retomada de rascunho idêntico. Hash não detecta documentos semanticamente iguais com bytes diferentes. Não permitir bypass de duplicidade exata em fluxo normal.

RF126–136: hash, bloqueio, normalização, similaridade lexical e semântica, alerta, sensibilidade configurável, ordenação, consulta a documentos, confirmação humana, processamento local. Modelo semântico não determina redundância jurídica; resultados são escores, não probabilidades. Limiar inicial sugerido 75/100, a calibrar; 60 foi usado em simulação, não aprovado como padrão. Registrar confirmação do alerta como referência.

**APROVADO:** análise automática ordinária apenas no exercício atual; exceção Projetos de Lei para detectar legislação existente sobre mesmo assunto. RF137–141: escopo anual, configuração por tipo, pesquisa de PLs anteriores como referência, comparação com leis, distinguir projetos de leis. Excluir canceladas da análise automática como proposta. A pesquisa manual histórica não sofre essa restrição. PL anterior não equivale a lei vigente; distinguir explicitamente.

## 9. Acervo legislativo híbrido

**APROVADO:** consultar acervo local e site oficial. RF142–152: acervo local, cadastro manual, importação PDF/CSV/Excel, consulta portal, conectores por fornecedor, modos local/online/híbrido, deduplicação, origem, sincronização, avisos de falha, protocolação offline. Não importar protocolos antigos por esse mecanismo. Lei: número, ano, tipo normativo, ementa, publicação, situação (vigente/revogada/parcial/desconhecida), texto integral, PDF/link, fonte, última coleta. Identidade deve incluir jurisdição e tipo normativo. Não inferir vigência sem evidência. Preservar divergências de fontes e permitir consulta oficial. API oficial preferida; HTML, PDFs e automação de navegação como alternativas. Respeitar condições do portal e limites de acesso. Falha online não bloqueia protocolo; mostrar cobertura incompleta. Não enviar documentos inéditos a serviços externos. **PENDENTE:** identificar portal real, validar conector e política de atualização.

## 10. Backup e restauração

**APROVADO:** híbrido completo semanal + incremental diário, destino configurável, retenção sugerida diária 30 dias e mensal 12 meses, compressão, verificação, backup manual e antes de atualizações, recuperação assistida. RF153–166: completo semanal, incremental diário, frequência/retenção, destino, execução pendente ao abrir, compressão, integridade, manual, pré-atualização, restauração por data, cópia preventiva, limpeza, notificação, consistência banco/documentos.

Referência: destino em outro dispositivo físico; incluir banco, PDFs, versões, rascunhos, usuários, configurações, acervo e diário. Excluir cópias externas regeneráveis e índices reconstruíveis se documentado. Capturar snapshot consistente com API de backup SQLite e manifesto de arquivos imutáveis; não copiar banco ativo isoladamente ignorando WAL. Pausar alterações críticas durante snapshot ou usar geração consistente. Manifesto com hashes, versão, dependências e data. Limpeza preserva cadeias necessárias; restaurar em área temporária, validar, criar cópia preventiva, trocar dados com aplicativo fechado para escrita, reconciliar cópias externas. Backup no mesmo disco não protege contra falha física. RPO alvo 24h condicionado a backup bem-sucedido; RTO a definir. Testar restauração real, não apenas criação.

## 11. Consultas e relatórios

**REFERÊNCIA aprovada como base técnica:** pesquisa rápida (número, autor, palavras), avançada (filtros combináveis), documental (texto integral e OCR), semântica (significado). Histórico de todos exercícios registrados. Filtros: protocolo e número exatos/intervalo, ano, tipos, autores, período, situação, ementa, usuário, correções e assinaturas. Ordenação, paginação, abrir documento, filtros favoritos. Índice FTS5 e vetores locais; indexar versão vigente e separar consulta histórica. Reindexação recuperável; falha de índice não impede protocolo.

Relatórios: livro geral de protocolos, por tipo, por autor, produção mensal/anual, canceladas, reutilizações, correções, auditoria, resultado personalizado. Exportar PDF, XLSX e CSV; XLS legado não confirmado. PDF com identidade institucional, período, filtros, data, emissor, paginação. CSV UTF-8 e separador configurável como proposta; proteger exportação tabular contra interpretação de fórmulas. Definir contagem de coautorias (matéria única no total, presença por autor), critérios de inclusão de canceladas e ordenação do livro. Respeitar permissões. Não misturar rascunhos com registros oficiais.

## 12. Configurações gerais

Institucionais: nome, município/UF, CNPJ, logo, departamento, identidade; protocolo e formatação; selos; armazenamento; sensibilidade de pesquisa; acervo e portal; backup; usuários; atualizações. Individuais: tema claro/escuro/sistema, filtros favoritos, ordenação e visualização. Técnicas: diagnóstico, parâmetros internos, migração, integridade. Alterações de identidade e modelos não modificam retroativamente documentos. Guardar snapshots históricos. Validar mudança de diretório e migrar arquivos de modo recuperável. Pendente: campos obrigatórios, padrão de selo por tipo, política de mudança de pasta e atualização.

## 13. Requisitos não funcionais (metas propostas, não medidas)

Referência de qualidade ISO/IEC 25010:2023. Máquina de referência: Windows 11 x64, SSD, CPU 4 núcleos, RAM 8 GB. RNF001 inicialização até 5 s; RNF002 busca por número até 300 ms; RNF003 textual até 1 s; RNF004 semântica até 3 s; RNF005 protocolo PDF comum até 5 s; RNF006 autosave até 1 s; RNF007 exportação 10 mil registros até 15 s. Definir corpus, tamanho de PDF comum, percentil, cache frio/quente e condições de medição; OCR e validação online separados. Capacidade de referência: 100 mil matérias, 100 GB de acervo, PDF 200 MB, 20+ exercícios; não limites artificiais.

RNF008 offline essencial; 009 unicidade vigente; 010 recuperação de operações; 011 originais preservados; 012 integridade; 013 histórico; 014 recuperação de rascunhos; 015 falhas externas isoladas; 016 RPO 24h condicionado. RNF017 Argon2id; 018 autorização no núcleo; 019 auditoria; 020 proteção contra exclusão acidental; 021 português brasileiro; 022 Windows 11 x64; 023 escalas/resoluções; 024 interface responsiva durante tarefas longas; 025 atualizações sem perda; 026 migrações versionadas; 027 modularidade; 028 testes automatizados críticos; 029 logs técnicos; 030 proteção de dados pessoais conforme legislação aplicável. Referência adicional: teclado, contraste, mensagens claras, progresso e cancelamento seguro; não registrar senhas ou conteúdo sensível desnecessário em logs.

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

Cardinalidades: matéria 1:N versões; versão N:N autores/documentos; documento 1:N assinaturas; exercício 1:N autores/sequências; tipo 1:N sequências/versões; usuário N:N permissões; lei 1:N fontes. Unicidade geral e por tipo em atribuições ativas; tratar NULL do escopo geral explicitamente em índices SQLite. Unicidade de documento vigente via tabela/índice de vínculos ativos, não unicidade global que impediria reimportação cancelada. Versões históricas imutáveis; ponteiro vigente atualizado atomicamente. Não excluir autores/tipos vinculados. Pendente: DER físico, DDL, índices, migrações, regras de integridade e testes de concorrência.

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
| Distribuição | jpackage (runtime embutido) + instalador Windows; avaliar assinatura de código |

Python (pyHanko) foi avaliado e descartado como stack principal: grava o selo corretamente, mas seu validador não reconhece anotações em PDFs assinados (classifica como alteração não explicada). Avaliar licenças: DSS (LGPL 2.1), JavaFX (GPL com Classpath Exception), PDFBox e POI (Apache 2.0), sqlite-jdbc (Apache 2.0), modelos e fontes. Alternativa futura: PostgreSQL para serviço centralizado.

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
- O maior número atribuído só avança na confirmação. Reserva descartada que ainda era o maior número em uso volta a ser o próximo automático; se um número maior já foi confirmado, ela vira lacuna, reutilizável apenas manualmente.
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
- **Sem exclusão física** de tipos e autores nesta versão: o banco recusa a exclusão e o usuário desativa. Registro inativo continua no histórico e nas consultas, mas não pode ser usado em novos protocolos. Isso é mais restritivo que "impedir exclusão de registros vinculados"; **PENDENTE**: confirmar ou permitir excluir registros nunca usados.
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
- *PENDENTE:* recuperação de acesso se todas as senhas de gestor forem perdidas; chave digital de suporte (adiada pelo §7); se o login digitado em tentativa recusada deve continuar na auditoria (pode conter senha digitada por engano no campo de login); relatório de auditoria com filtros por período (§11).

**2026-12-16 — Bloqueio por senhas erradas (§7) — REFERÊNCIA, implementado a pedido do usuário:** 5 senhas erradas seguidas bloqueiam a conta por 15 minutos. Contam as senhas erradas ao entrar e ao confirmar operação sensível (correção, cancelamento, redefinição de senha, troca da própria senha). Durante o bloqueio a senha nem é conferida (nem a certa entra) e novas tentativas não prolongam o prazo. Senha certa zera a contagem; vencido o bloqueio, a contagem recomeça do zero. O bloqueio é temporário de propósito, para que ninguém consiga trancar de vez a conta do único administrador errando a senha. Administrador desbloqueia antes do prazo (a conta de suporte, só o suporte); redefinir a senha também desbloqueia. Bloqueio e desbloqueio ficam na auditoria. Login inexistente não tem contagem (não há conta a bloquear). Migração `V5__bloqueio_de_senha.sql`.

**2026-12-16 — Suporte isento do bloqueio (APROVADO pelo usuário):** a conta de suporte nunca é bloqueada por senhas erradas. As tentativas continuam contadas e registradas na auditoria (entrada recusada, senha de confirmação incorreta), mas não geram bloqueio. Quem recebe o papel de suporte deixa de estar bloqueado. Consequência conhecida: tentativas de adivinhar a senha do suporte não são interrompidas; o custo do Argon2id (cerca de 0,5 s por tentativa) as torna lentas, e senha forte nessa conta é essencial.

**2026-12-16 — Importação de PDF, rascunhos e duplicidade (§2 passos 1–3, §5, §6, §8) — REFERÊNCIA:**
- *Guarda interna:* cada PDF é copiado para `<pasta de dados>/documentos/ab/<sha256>.pdf`, endereçado pelo SHA-256 do conteúdo; o mesmo conteúdo é guardado uma vez e compartilhado por rascunhos e versões. A cópia vai primeiro para `documentos/tmp/` (calculando o hash), é gravada no disco (`fsync`), analisada e só então promovida por renomeação atômica, antes da transação que a registra no banco: falha deixa no máximo um arquivo sem referência, nunca referência sem arquivo. O arquivo analisado é a cópia, não o do usuário, que pode mudar durante a importação. Arquivos guardados ficam somente leitura; o banco proíbe alterar ou excluir o registro (`documentos`). Cópias temporárias que sobram de uma queda são apagadas na abertura. Limite de 100 MB por PDF, a confirmar com o uso real. Arquivos sem referência ainda não são removidos (a tratar com o backup, §10).
- *Análise (PDFBox 3.0.8):* confere o cabeçalho `%PDF-`, abre sem alterar, conta páginas e assinaturas e lê o nível DocMDP (P1/P2/P3) da assinatura certificadora. Recusa arquivo que não é PDF, danificado, sem páginas ou com senha de abertura; aceita PDF criptografado sem senha de abertura, marcado como protegido. **Contar assinaturas não é validá-las:** validação criptográfica e de alterações permitidas fica para o módulo do selo (DSS, §15). PDF assinado é sinalizado ao usuário e guardado intacto.
- *Rascunho:* criado na importação; guarda PDF, nome do arquivo, tipo, ementa e autores (pode ficar incompleto), responsável e datas; não consome número, sem expiração. Estados ABERTO → PROTOCOLADO ou DESCARTADO, ambos terminais (descartar não apaga, para histórico). Importar um PDF que já tem rascunho aberto retoma esse rascunho (no banco: no máximo um rascunho aberto por PDF). Visibilidade dos rascunhos: ver a entrada seguinte (APROVADO: só quem criou). Auditoria registra criação e descarte; o preenchimento não, por não ser ato oficial. Ainda não guarda selo nem posição por página (módulo do selo).
- *Protocolo a partir do rascunho:* transação 1 confere rascunho completo, tipo, autores e duplicidade e reserva os números; fora de transação, confere que o PDF guardado existe e não foi alterado (ponto em que o selo será gerado); transação 2 confirma os números, grava a versão 1 com o PDF original e encerra o rascunho. Se o rascunho mudar entre as etapas, o protocolo é recusado e a reserva descartada. O protocolo sem PDF continua existindo só para testes e será removido com o selo.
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
- *Modelos (APROVADO):* Institucional (moldura, "PROTOCOLO GERAL Nº", identificação, data e hora), Minimalista (filete lateral, duas linhas) e Compacto em linha (uma linha, só texto). Tamanho 75 × 15 mm (compacto 75 × 7 mm), cor azul-escura, fonte Helvetica; texto reduzido automaticamente se não couber. Conteúdo: os campos essenciais (protocolo geral e identificação) e a data e hora oficial. Ainda não implementados: instituição e demais campos opcionais, logo SVG, cores, fontes e transparência configuráveis (dependem das configurações institucionais, §12).
- *Posição:* grade 3 × 3 sobre a área visível da página (CropBox e rotação da página considerados), margem de 10 mm, rotação 0/90/180/270° e escala de 50% a 200%. Uma posição vale para todas as páginas e cada página pode ter ajuste próprio (RF050–057). Selo que não cabe na página é recusado com a página indicada. Padrão: Institucional no topo à direita, deitado, 100%; "memória da última posição" e padrão por tipo continuam pendentes (§4).
- *Comprovante (APROVADO, conteúdo conforme sugestão aceita):* PDF assinado ou protegido pelo autor nunca é alterado; recebe o comprovante. Como a validação de assinaturas (DSS) ainda não foi implementada, a compatibilidade com o selo não pode ser confirmada, então todo PDF assinado recebe comprovante por enquanto.
- *Prévia (RF111):* gerada a partir do rascunho com números "000" e a hora atual, num arquivo à parte, sobrescrito a cada prévia; não consome número.
- *Protocolo:* o PDF protocolado é gerado entre a reserva e a confirmação dos números; se a geração ou a conferência falhar, a reserva é descartada e o rascunho continua aberto.
- *Correção:* toda correção de matéria com PDF regenera o PDF protocolado a partir do original, nunca sobre o selo anterior; versões anteriores mantêm os seus arquivos. Implementados os dois campos que faltavam: modelo/aparência do selo e posição/escala/rotação, completando os 9 campos aprovados (§6). Trocar o PDF original por um assinado passa a entregar comprovante. A geração na correção ocorre dentro da transação, para que a versão nova só exista com o seu arquivo.
- *Duplicidade:* o PDF protocolado também passa a contar (§8): PDF com selo baixado do portal e reimportado é recusado.
- *Matérias da etapa anterior:* versões com PDF original e sem PDF protocolado são aceitas; uma correção (inclusive só de selo) gera o PDF protocolado.
- Migração `V8__selo.sql`. Verificado visualmente (páginas renderizadas) para os três modelos, selo em pé, escala, página girada e CropBox deslocado; nos testes automáticos, por amostragem de pixels.
- *Pendentes:* ~~cópia externa na pasta de fácil acesso~~ (implementada em seguida, ver abaixo); validação de assinaturas antes e depois (DSS) para permitir selo em PDF assinado compatível (P3, sem DocMDP); alerta de sobreposição do selo com o conteúdo da página; testes em visualizadores e impressão reais.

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
- *Pendentes:* logo SVG (§4, RF069–076); fuso institucional como configuração; cores, fontes e transparência do selo; campos obrigatórios.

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
- *Pendentes:* relatórios de correções, de reutilizações de número e de auditoria com filtros por período; filtro por usuário que protocolou; pesquisa no texto integral dos PDFs e OCR; pesquisa semântica; consulta de versões anteriores (a pesquisa olha a versão vigente); filtros favoritos; medição dos tempos de RNF002, RNF003 e RNF007 na máquina de referência.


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
