package gestormaterias.infraestrutura.pdf;

import eu.europa.esig.dss.diagnostic.DiagnosticData;
import eu.europa.esig.dss.diagnostic.SignatureWrapper;
import eu.europa.esig.dss.diagnostic.TimestampWrapper;
import eu.europa.esig.dss.enumerations.CertificationPermission;
import eu.europa.esig.dss.model.FileDocument;
import eu.europa.esig.dss.spi.validation.CommonCertificateVerifier;
import eu.europa.esig.dss.validation.SignedDocumentValidator;
import gestormaterias.aplicacao.portas.ValidadorDeAssinaturas;
import gestormaterias.dominio.selo.AvaliacaoDoSelo;
import eu.europa.esig.dss.diagnostic.jaxb.XmlObjectModification;
import java.math.BigInteger;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;

/**
 * Validação com o DSS (Comissão Europeia), como na prova de conceito (poc/RELATORIO.md).
 *
 * <p>Sem acesso à rede: não busca listas de revogação, OCSP nem certificados intermediários. A
 * decisão usa só o que não depende de confiança na cadeia: integridade criptográfica de cada
 * assinatura e carimbo do tempo, abrangência do intervalo assinado e a classificação das
 * alterações feitas depois de cada assinatura.
 *
 * <p>REFERÊNCIA — o selo é aceito somente se, depois dele:
 * <ul>
 *   <li>o PDF tem as mesmas assinaturas e carimbos do tempo, todos íntegros (e já estavam
 *       íntegros antes);
 *   <li>o selo só acrescenta criação de anotação: nenhuma alteração indefinida, de formulário,
 *       de assinatura ou de extensão que o PDF recebido já não tivesse (e o recebido não pode ter
 *       alteração indefinida depois de assinado);
 *   <li>nenhuma assinatura certificadora proíbe anotações (DocMDP P1 ou P2);
 *   <li>não há diferença visual nem de páginas na revisão assinada, e o selo não fica sobre
 *       outra anotação (como a marca visível de uma assinatura).
 * </ul>
 * Qualquer falha do validador é tratada como resultado inconclusivo, isto é, recusa (§4).
 */
public final class ValidadorDss implements ValidadorDeAssinaturas {

    @Override
    public AvaliacaoDoSelo avaliar(Path original, Path selado) {
        try {
            DiagnosticData antes = validar(original);
            DiagnosticData depois = validar(selado);
            return avaliar(antes, depois);
        } catch (RuntimeException | LinkageError e) {
            return AvaliacaoDoSelo.recusado("não foi possível validar as assinaturas (" + e.getClass().getSimpleName()
                    + (e.getMessage() == null ? "" : ": " + abreviar(e.getMessage())) + ")");
        }
    }

    private static AvaliacaoDoSelo avaliar(DiagnosticData antes, DiagnosticData depois) {
        List<SignatureWrapper> sAntes = antes.getSignatures();
        List<SignatureWrapper> sDepois = depois.getSignatures();
        if (sAntes.isEmpty()) {
            return AvaliacaoDoSelo.recusado("o validador não encontrou a assinatura do PDF");
        }
        Map<String, SignatureWrapper> porId = new HashMap<>();
        for (SignatureWrapper s : sAntes) {
            if (!integra(s)) {
                return AvaliacaoDoSelo.recusado("a assinatura " + campo(s)
                        + " não confere já no PDF recebido (alterado depois de assinado ou assinatura inválida)");
            }
            if (!s.getPdfUndefinedChanges().isEmpty()) {
                return AvaliacaoDoSelo.recusado("o PDF recebido já tem alterações não explicadas depois da assinatura "
                        + campo(s));
            }
            porId.put(s.getId(), s);
        }
        for (TimestampWrapper t : antes.getTimestampList()) {
            if (!integro(t)) {
                return AvaliacaoDoSelo.recusado("um carimbo do tempo não confere já no PDF recebido");
            }
        }
        if (sDepois.size() != sAntes.size() || depois.getTimestampList().size() != antes.getTimestampList().size()) {
            return AvaliacaoDoSelo.recusado("o número de assinaturas mudou depois do selo");
        }
        TreeSet<Integer> sobrepostas = new TreeSet<>();
        for (SignatureWrapper s : sDepois) {
            String c = campo(s);
            if (!integra(s)) {
                return AvaliacaoDoSelo.recusado("a assinatura " + c + " deixaria de conferir com o selo");
            }
            CertificationPermission p = s.getDocMDPPermissions();
            if (p == CertificationPermission.NO_CHANGE_PERMITTED) {
                return AvaliacaoDoSelo.recusado("a assinatura " + c + " certifica o documento sem permitir alterações (DocMDP P1)");
            }
            if (p == CertificationPermission.MINIMAL_CHANGES_PERMITTED) {
                return AvaliacaoDoSelo.recusado("a assinatura " + c + " certifica o documento sem permitir anotações (DocMDP P2)");
            }
            SignatureWrapper b = porId.get(s.getId());
            if (b == null) {
                return AvaliacaoDoSelo.recusado("a assinatura " + c + " não foi reconhecida depois do selo");
            }
            // Só conta o que o selo acrescentou: a segunda assinatura de um PDF, por exemplo, já é
            // uma alteração posterior à primeira no arquivo recebido.
            if (!novas(b.getPdfUndefinedChanges(), s.getPdfUndefinedChanges()).isEmpty()
                    || !novas(b.getPdfSignatureOrFormFillChanges(), s.getPdfSignatureOrFormFillChanges()).isEmpty()
                    || !novas(b.getPdfExtensionChanges(), s.getPdfExtensionChanges()).isEmpty()) {
                return AvaliacaoDoSelo.recusado("o validador classificou o selo como alteração não permitida após a assinatura " + c);
            }
            Set<Integer> visuais = novasPaginas(b.getPdfVisualDifferenceConcernedPages(), s.getPdfVisualDifferenceConcernedPages());
            visuais.addAll(novasPaginas(b.getPdfPageDifferenceConcernedPages(), s.getPdfPageDifferenceConcernedPages()));
            if (!visuais.isEmpty()) {
                return AvaliacaoDoSelo.recusado("o validador encontrou diferença no conteúdo assinado (páginas "
                        + visuais.toString().replaceAll("[\\[\\]]", "") + ")");
            }
            sobrepostas.addAll(novasPaginas(b.getPdfAnnotationsOverlapConcernedPages(), s.getPdfAnnotationsOverlapConcernedPages()));
        }
        for (TimestampWrapper t : depois.getTimestampList()) {
            if (!integro(t)) {
                return AvaliacaoDoSelo.recusado("um carimbo do tempo deixaria de conferir com o selo");
            }
        }
        if (!sobrepostas.isEmpty()) {
            return AvaliacaoDoSelo.sobreposto(List.copyOf(sobrepostas));
        }
        return AvaliacaoDoSelo.aceito();
    }

    private static DiagnosticData validar(Path pdf) {
        SignedDocumentValidator v = SignedDocumentValidator.fromDocument(new FileDocument(pdf.toFile()));
        CommonCertificateVerifier cv = new CommonCertificateVerifier();
        cv.setCrlSource(null);
        cv.setOcspSource(null);
        cv.setAIASource(null);
        v.setCertificateVerifier(cv);
        return v.validateDocument().getDiagnosticData();
    }

    private static boolean integra(SignatureWrapper s) {
        return s.isSignatureIntact() && s.isSignatureValid() && s.isSignatureByteRangeValid();
    }

    private static boolean integro(TimestampWrapper t) {
        return t.isSignatureIntact() && t.isSignatureValid() && t.isMessageImprintDataFound()
                && t.isMessageImprintDataIntact();
    }

    private static String campo(SignatureWrapper s) {
        List<String> nomes = s.getSignatureFieldNames();
        return nomes == null || nomes.isEmpty() ? "do documento" : "\"" + String.join(", ", nomes) + "\"";
    }

    private static Set<String> novas(List<XmlObjectModification> antes, List<XmlObjectModification> depois) {
        Set<String> r = new TreeSet<>();
        depois.forEach(m -> r.add(descrever(m)));
        antes.forEach(m -> r.remove(descrever(m)));
        return r;
    }

    private static String descrever(XmlObjectModification m) {
        return m.getAction() + " " + m.getType() + " " + m.getValue();
    }

    private static Set<Integer> novasPaginas(List<BigInteger> antes, List<BigInteger> depois) {
        Set<Integer> r = new TreeSet<>();
        depois.forEach(n -> r.add(n.intValue()));
        antes.forEach(n -> r.remove(n.intValue()));
        return r;
    }

    private static String abreviar(String s) {
        return s.length() > 160 ? s.substring(0, 160) + "…" : s;
    }
}
