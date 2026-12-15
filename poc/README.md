# Prova de conceito: selo em PDF assinado

Objetivo (documento mestre, §4 e §16): verificar se o selo de protocolo pode ser aplicado a PDFs assinados sem invalidar as assinaturas, e comparar Python (pyHanko) com Java (PDFBox + DSS) para decidir a stack.

Este código é descartável. Não faz parte do aplicativo.

## Estrutura

```
poc/
  python/gerar_amostras.py   PKI de teste e PDFs assinados sintéticos (S0–S7)
  python/selo.py             selo em Python (pyHanko, anotação /Stamp incremental)
  python/validar.py          validação com pyHanko (integridade, DocMDP, análise de diferenças)
  python/executar.py         matriz completa: selar nas duas linguagens, validar com as duas, renderizar
  java/                      selo em Java (PDFBox 3) e validação com DSS 6 (Comissão Europeia)
  RELATORIO.md               resultados e conclusões
  amostras/  saida/  reais/  gerados ou privados; fora do Git
```

`reais/` recebe os PDFs assinados de verdade (Gov.br, ICP-Brasil). Eles contêm nome e CPF e nunca são versionados.

## Como executar

Requer Python 3.12+ e Java 21 com Gradle.

```bash
python3 -m venv poc/.venv && poc/.venv/bin/pip install -r poc/requirements.txt
```

```bash
cd poc/java && gradle -q installDist && cd ../..
```

```bash
cd poc && .venv/bin/python python/gerar_amostras.py amostras
```

```bash
cd poc && .venv/bin/python -W ignore python/executar.py amostras saida amostras/pki/raiz.pem
```

Para amostras reais, sem raiz de teste (a confiança da cadeia fica indeterminada):

```bash
cd poc && .venv/bin/python -W ignore python/executar.py reais saida-reais
```

## Especificação do selo (igual nas duas linguagens)

- anotação `/Stamp` vetorial com aparência própria (`/AP /N`), flags Print + Locked;
- 75 × 15 mm, canto superior direito visual, margem de 10 mm, em todas as páginas;
- página 2 com o selo girado 90° na margem direita (teste de rotação);
- posição calculada em coordenadas visuais, considerando `/CropBox` e `/Rotate`;
- gravação incremental: o arquivo original permanece intacto como prefixo.
