"""Gera a PKI de teste e os PDFs assinados sintéticos da prova de conceito.

Uso: python gerar_amostras.py <pasta_saida>

Os certificados são de TESTE e não têm valor jurídico. Nenhum dado real é usado.
"""

from __future__ import annotations

import datetime as dt
import io
import sys
from pathlib import Path

from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from cryptography.x509.oid import ExtendedKeyUsageOID, NameOID
from pypdf import PdfReader, PdfWriter
from pypdf.generic import ArrayObject, FloatObject, NameObject
from reportlab.lib.pagesizes import A4, landscape, letter
from reportlab.pdfgen import canvas

from pyhanko.pdf_utils.incremental_writer import IncrementalPdfFileWriter
from pyhanko.sign import fields, signers
from pyhanko.sign.fields import MDPPerm

AGORA = dt.datetime.now(dt.timezone.utc)


# --------------------------------------------------------------------- PKI


def _nome(cn: str) -> x509.Name:
    return x509.Name(
        [
            x509.NameAttribute(NameOID.COUNTRY_NAME, "BR"),
            x509.NameAttribute(NameOID.ORGANIZATION_NAME, "PoC Protocolo TESTE"),
            x509.NameAttribute(NameOID.COMMON_NAME, cn),
        ]
    )


def _chave():
    return rsa.generate_private_key(public_exponent=65537, key_size=2048)


def gerar_pki(pasta: Path) -> dict[str, tuple[Path, Path]]:
    pasta.mkdir(parents=True, exist_ok=True)
    raiz_chave = _chave()
    raiz = (
        x509.CertificateBuilder()
        .subject_name(_nome("AC Raiz TESTE"))
        .issuer_name(_nome("AC Raiz TESTE"))
        .public_key(raiz_chave.public_key())
        .serial_number(x509.random_serial_number())
        .not_valid_before(AGORA - dt.timedelta(days=1))
        .not_valid_after(AGORA + dt.timedelta(days=3650))
        .add_extension(x509.BasicConstraints(ca=True, path_length=None), critical=True)
        .add_extension(
            x509.KeyUsage(
                digital_signature=False, content_commitment=False, key_encipherment=False,
                data_encipherment=False, key_agreement=False, key_cert_sign=True,
                crl_sign=True, encipher_only=False, decipher_only=False,
            ),
            critical=True,
        )
        .add_extension(x509.SubjectKeyIdentifier.from_public_key(raiz_chave.public_key()), False)
        .sign(raiz_chave, hashes.SHA256())
    )
    (pasta / "raiz.pem").write_bytes(raiz.public_bytes(serialization.Encoding.PEM))

    saida = {}
    for apelido, cn in [("autor1", "Vereador Teste Um"), ("autor2", "Vereadora Teste Dois")]:
        chave = _chave()
        cert = (
            x509.CertificateBuilder()
            .subject_name(_nome(cn))
            .issuer_name(raiz.subject)
            .public_key(chave.public_key())
            .serial_number(x509.random_serial_number())
            .not_valid_before(AGORA - dt.timedelta(days=1))
            .not_valid_after(AGORA + dt.timedelta(days=730))
            .add_extension(x509.BasicConstraints(ca=False, path_length=None), critical=True)
            .add_extension(
                x509.KeyUsage(
                    digital_signature=True, content_commitment=True, key_encipherment=False,
                    data_encipherment=False, key_agreement=False, key_cert_sign=False,
                    crl_sign=False, encipher_only=False, decipher_only=False,
                ),
                critical=True,
            )
            .add_extension(
                x509.AuthorityKeyIdentifier.from_issuer_public_key(raiz_chave.public_key()), False
            )
            .add_extension(x509.ExtendedKeyUsage([ExtendedKeyUsageOID.EMAIL_PROTECTION]), False)
            .sign(raiz_chave, hashes.SHA256())
        )
        chave_pem = pasta / f"{apelido}.key.pem"
        cert_pem = pasta / f"{apelido}.cert.pem"
        chave_pem.write_bytes(
            chave.private_bytes(
                serialization.Encoding.PEM,
                serialization.PrivateFormat.PKCS8,
                serialization.NoEncryption(),
            )
        )
        cert_pem.write_bytes(cert.public_bytes(serialization.Encoding.PEM))
        saida[apelido] = (chave_pem, cert_pem)
    return saida


# --------------------------------------------------------------------- PDF base


def pdf_base() -> bytes:
    """Cinco páginas com tamanhos, orientação, rotação e CropBox diferentes."""
    buf = io.BytesIO()
    c = canvas.Canvas(buf)
    paginas = [
        (A4, "Página 1 - A4 retrato"),
        (landscape(A4), "Página 2 - A4 paisagem"),
        (letter, "Página 3 - Carta"),
        (A4, "Página 4 - A4 com /Rotate 90"),
        (A4, "Página 5 - A4 com CropBox deslocada"),
    ]
    for tamanho, titulo in paginas:
        c.setPageSize(tamanho)
        w, h = tamanho
        c.setFont("Helvetica-Bold", 16)
        c.drawString(72, h - 72, "PROJETO DE LEI - DOCUMENTO DE TESTE")
        c.setFont("Helvetica", 11)
        c.drawString(72, h - 96, titulo)
        texto = c.beginText(72, h - 130)
        for i in range(25):
            texto.textLine(f"Linha {i + 1:02d} de conteúdo fictício para verificar sobreposição do selo.")
        c.drawText(texto)
        c.rect(36, 36, w - 72, h - 72)
        c.showPage()
    c.save()

    leitor = PdfReader(io.BytesIO(buf.getvalue()))
    escritor = PdfWriter()
    for pagina in leitor.pages:
        escritor.add_page(pagina)
    escritor.pages[3].rotate(90)
    p5 = escritor.pages[4]
    p5[NameObject("/CropBox")] = ArrayObject(
        [FloatObject(30), FloatObject(40), FloatObject(560), FloatObject(800)]
    )
    out = io.BytesIO()
    escritor.write(out)
    return out.getvalue()


# --------------------------------------------------------------------- assinatura


def _assinar(
    dados: bytes,
    signer: signers.SimpleSigner,
    campo: str,
    certificar: bool = False,
    mdp: MDPPerm = MDPPerm.FILL_FORMS,
    visivel: bool = False,
) -> bytes:
    w = IncrementalPdfFileWriter(io.BytesIO(dados))
    spec = None
    if visivel:
        spec = fields.SigFieldSpec(campo, on_page=0, box=(360, 40, 560, 100))
    meta = signers.PdfSignatureMetadata(
        field_name=campo,
        certify=certificar,
        docmdp_permissions=mdp,
        reason="Autoria do documento (TESTE)",
        location="Câmara Municipal de Teste",
    )
    out = io.BytesIO()
    signers.sign_pdf(w, meta, signer=signer, new_field_spec=spec, output=out)
    return out.getvalue()


def gerar_amostras(pasta: Path) -> list[Path]:
    pki = gerar_pki(pasta / "pki")
    s1 = signers.SimpleSigner.load(*map(str, pki["autor1"]), ca_chain_files=(str(pasta / "pki/raiz.pem"),))
    s2 = signers.SimpleSigner.load(*map(str, pki["autor2"]), ca_chain_files=(str(pasta / "pki/raiz.pem"),))
    base = pdf_base()

    casos: dict[str, bytes] = {
        "S0_sem_assinatura": base,
        "S1_aprovacao_sem_docmdp": _assinar(base, s1, "Assinatura1"),
        "S2_certificacao_P1": _assinar(base, s1, "Assinatura1", True, MDPPerm.NO_CHANGES),
        "S3_certificacao_P2": _assinar(base, s1, "Assinatura1", True, MDPPerm.FILL_FORMS),
        "S4_certificacao_P3": _assinar(base, s1, "Assinatura1", True, MDPPerm.ANNOTATE),
        "S5_duas_aprovacoes": _assinar(_assinar(base, s1, "Assinatura1"), s2, "Assinatura2"),
        "S6_certificacao_P2_mais_aprovacao": _assinar(
            _assinar(base, s1, "Assinatura1", True, MDPPerm.FILL_FORMS), s2, "Assinatura2"
        ),
        "S7_aprovacao_visivel": _assinar(base, s1, "Assinatura1", visivel=True),
    }
    pasta.mkdir(parents=True, exist_ok=True)
    caminhos = []
    for nome, dados in casos.items():
        p = pasta / f"{nome}.pdf"
        p.write_bytes(dados)
        caminhos.append(p)
    return caminhos


if __name__ == "__main__":
    destino = Path(sys.argv[1] if len(sys.argv) > 1 else "amostras")
    for p in gerar_amostras(destino):
        print(p)
