# Relatório da prova de conceito: selo em PDF assinado

Data: 2026-12-15. Estado: **parcial** — amostras sintéticas concluídas; primeira amostra real Gov.br testada automaticamente; faltam ITI, Adobe, visualizadores, impressão e demais amostras reais.

## O que foi testado

Oito amostras sintéticas, cada uma com cinco páginas (A4 retrato, A4 paisagem, Carta, A4 com `/Rotate 90`, A4 com `/CropBox` deslocada), assinadas com certificados de **teste**:

| Amostra | Cenário |
|---|---|
| S0 | sem assinatura |
| S1 | assinatura de aprovação, sem DocMDP |
| S2 | certificação P1 (nenhuma alteração permitida) |
| S3 | certificação P2 (só preenchimento de formulário) |
| S4 | certificação P3 (anotações permitidas) |
| S5 | duas assinaturas de aprovação |
| S6 | certificação P2 + assinatura de aprovação |
| S7 | assinatura de aprovação com campo visível |

Cada amostra recebeu o selo em Python (pyHanko) e em Java (PDFBox), e cada saída foi validada pelos dois validadores (pyHanko e DSS). Tabela completa: `saida/resultados.md` (gerada por `python/executar.py`).

## Resultados

| Verificação | Python (pyHanko) | Java (PDFBox) |
|---|---|---|
| Selo aplicado nas 8 amostras | sim | sim |
| Original preservado byte a byte | 8/8 | 8/8 |
| Selo visível em modo impressão | 40/40 páginas | 40/40 páginas |
| Posição correta com rotação de página, CropBox e selo girado | sim | sim |
| Integridade criptográfica de todas as assinaturas após o selo | preservada | preservada |

Classificação da alteração pelo **DSS**, igual para as duas implementações:

| Cenário | Resultado DSS | Esperado pela especificação |
|---|---|---|
| S1, S5, S7 (sem DocMDP) | só criação de anotação; nenhuma alteração indefinida | aceitável |
| S4 (P3) | só criação de anotação; DocMDP respeitado | aceitável |
| S2 (P1), S3 (P2) | **viola DocMDP** (aviso) | bloquear |
| S6 (P2 + aprovação) | viola DocMDP da certificação | bloquear |

O DSS indica `INDETERMINATE` em todas as assinaturas, antes e depois do selo, porque os certificados de teste não têm lista de revogação. Isso é efeito da PKI de teste, não do selo.

## Achados

1. **O selo como anotação incremental é viável tecnicamente nas duas linguagens.** Nenhuma assinatura teve a integridade quebrada, e o resultado visual é idêntico.
2. **P1 e P2 são detectados como violação**, como previa o documento mestre. Para esses casos continua necessário o plano B (pendente: comprovante separado ou outro fluxo).
3. **O validador do pyHanko não serve para esta decisão.** Ele avisa que não foi projetado para DocMDP P3 e classifica qualquer anotação nova como `OTHER` (alteração não explicada), inclusive em assinaturas sem DocMDP. O pyHanko grava bem o selo, mas o aplicativo precisaria de outro validador, ou de uma regra própria de análise de diferenças, que seria uma evidência mais fraca por ser escrita por nós.
4. **O DSS classifica corretamente** criação de anotação, alterações indefinidas, violação de DocMDP e diferença visual. Isso atende ao requisito de "verificar todas as assinaturas antes/depois" (RF092–096).
5. **PDFBox gerou um arquivo malformado na primeira tentativa:** ao passar um conjunto explícito de objetos para `saveIncremental`, a tabela xref saiu com objeto duplicado, e o pyHanko recusou o arquivo. Corrigido usando o rastreamento automático do PDFBox 3. Lição para o aplicativo: toda saída deve ser relida e validada por um analisador independente antes de ser arquivada.

## Amostra real R1 (Gov.br)

Documento administrativo de 1 página, gerado no Google Docs e assinado pelo Gov.br. O arquivo contém dados pessoais e fica fora do Git (`poc/reais/`).

Características da assinatura: uma assinatura de aprovação (`/Sig`), `adbe.pkcs7.detached`, **sem DocMDP**, emitida por "AC Final do Governo Federal do Brasil v1" e sem marca visual na página.

| Verificação | Python | Java |
|---|---|---|
| Original preservado byte a byte | sim | sim |
| Selo visível na impressão, sem cobrir o conteúdo | sim | sim |
| Assinatura íntegra após o selo (pyHanko e DSS) | sim | sim |
| DSS: alterações detectadas | só criação de anotação | só criação de anotação |
| DSS: alterações indefinidas ou diferença visual | nenhuma | nenhuma |

O DSS indica `INDETERMINATE / NO_CERTIFICATE_CHAIN_FOUND` **antes e depois** do selo, porque a raiz do Gov.br não foi carregada no validador. Os avisos "atributo signing-certificate ausente" e "tamanho de chave desconhecido" também já existem no original: são características da assinatura Gov.br (formato PKCS#7, não PAdES baseline), não efeito do selo.

Ainda falta o veredito do validar.iti.gov.br e do Adobe sobre os arquivos selados.

## Amostra real R2 (plataforma de assinatura com ICP-Brasil)

Documento de 3 páginas gerado no Word e processado por uma plataforma de assinatura eletrônica. O texto da página de "protocolo de ações" afirma que o documento foi assinado com certificado ICP-Brasil, e há um código de verificação no site da plataforma.

**O PDF não contém assinatura digital embutida.** Não há `/ByteRange`, campo de assinatura nem `/AcroForm`; pyHanko e DSS confirmam zero assinaturas. É uma via visual: a assinatura criptográfica fica guardada na plataforma (provavelmente como arquivo CAdES `.p7s` separado ou como um PDF original assinado, que não é este).

O selo foi aplicado normalmente nas 3 páginas, nas duas linguagens, como no caso S0 (sem assinatura).

Consequências para o aplicativo:

- a detecção de assinatura deve se basear na estrutura do PDF, nunca no texto. Um documento que *diz* estar assinado pode não ter assinatura nenhuma, e o sistema deve informar isso claramente (ex.: "nenhuma assinatura digital embutida; o documento menciona assinatura externa");
- o sistema não consegue validar assinaturas guardadas em plataformas externas. Registrar o código de verificação informado pode ser útil, mas a validação continua sendo manual (**PENDENTE**: decidir se vale um campo para isso);
- se a Câmara receber arquivos `.p7s` (CAdES destacado), será preciso decidir como tratá-los. O PDF dentro deles pode ser selado, mas a assinatura `.p7s` deixa de corresponder ao PDF selado (**PENDENTE**).

A prova ainda precisa de uma amostra ICP-Brasil **embutida no PDF** (PAdES), como a gerada por Adobe, Assinador SERPRO ou pelo token/A1 do próprio usuário.

## Conclusão preliminar sobre a stack

Com as amostras sintéticas, **Java tem vantagem**: numa única linguagem cobre gravação do selo (PDFBox) e validação que entende anotações e DocMDP (DSS). Em Python, a gravação funciona, mas a validação exigiria o DSS (Java) ou uma regra própria.

Esta conclusão **ainda não é definitiva**. Depende de como o validador do ITI e o Adobe tratam as anotações em assinaturas reais do Gov.br e da ICP-Brasil.

## Pendente

- [x] Amostra real Gov.br com 1 assinatura (R1).
- [ ] Gov.br com 2 assinaturas e PDF assinado como os vereadores assinam hoje.
- [ ] ICP-Brasil embutida (PAdES): **adiada por decisão do usuário em 2026-12-15**; retomar antes da homologação.
- [ ] validar.iti.gov.br com as saídas das amostras reais (feito pelo usuário).
- [ ] Adobe Acrobat Reader: painel de assinaturas.
- [ ] Edge, Chrome e impressão física ou "Imprimir para PDF".
- [ ] Não testado ainda: assinaturas com carimbo do tempo e dados de validação de longo prazo (PAdES-LT/LTA), PDF/A, PDFs criptografados, PDFs grandes (desempenho).
- [ ] Rodar o DSS com as raízes ICP-Brasil para que a indicação de confiança seja conclusiva nas amostras reais.

## Verificação manual

O pacote `pacote_verificacao_manual.zip` contém as amostras originais, as saídas seladas das duas linguagens e `CHECKLIST.csv` para anotar os resultados. Os certificados de teste aparecerão como **não confiáveis** no Adobe e no ITI; nessas amostras o que importa é se o leitor diz que o documento foi **alterado de forma não permitida** e se o selo aparece e imprime.
