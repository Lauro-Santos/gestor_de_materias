package poc;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import eu.europa.esig.dss.diagnostic.DiagnosticData;
import eu.europa.esig.dss.diagnostic.SignatureWrapper;
import eu.europa.esig.dss.model.DSSDocument;
import eu.europa.esig.dss.model.FileDocument;
import eu.europa.esig.dss.simplereport.SimpleReport;
import eu.europa.esig.dss.spi.DSSUtils;
import eu.europa.esig.dss.spi.validation.CommonCertificateVerifier;
import eu.europa.esig.dss.spi.x509.CommonTrustedCertificateSource;
import eu.europa.esig.dss.validation.SignedDocumentValidator;
import eu.europa.esig.dss.validation.reports.Reports;

/** Valida com DSS (Comissão Europeia) e devolve um resumo JSON por assinatura. */
public class Validador {

    public static String validar(File pdf, File raiz) {
        DSSDocument doc = new FileDocument(pdf);
        SignedDocumentValidator v = SignedDocumentValidator.fromDocument(doc);
        CommonCertificateVerifier cv = new CommonCertificateVerifier();
        CommonTrustedCertificateSource ts = new CommonTrustedCertificateSource();
        if (raiz != null) {
            ts.addCertificate(DSSUtils.loadCertificate(raiz));
            cv.setTrustedCertSources(ts);
        }
        cv.setCrlSource(null);
        cv.setOcspSource(null);
        cv.setAIASource(null);
        v.setCertificateVerifier(cv);

        Reports reports = v.validateDocument();
        DiagnosticData dd = reports.getDiagnosticData();
        SimpleReport sr = reports.getSimpleReport();

        List<String> itens = new ArrayList<>();
        for (SignatureWrapper s : dd.getSignatures()) {
            String id = s.getId();
            StringBuilder b = new StringBuilder("{");
            campo(b, "campo", String.join(",", s.getSignatureFieldNames()));
            campo(b, "indicacao", String.valueOf(sr.getIndication(id)));
            campo(b, "subindicacao", String.valueOf(sr.getSubIndication(id)));
            campo(b, "integridade_ok", String.valueOf(s.isSignatureIntact() && s.isSignatureValid()));
            campo(b, "docmdp", String.valueOf(s.getDocMDPPermissions()));
            campo(b, "alteracoes_anotacao", mods(s.getPdfAnnotationChanges()));
            campo(b, "alteracoes_assinatura_ou_formulario", mods(s.getPdfSignatureOrFormFillChanges()));
            campo(b, "alteracoes_indefinidas", mods(s.getPdfUndefinedChanges()));
            campo(b, "paginas_com_sobreposicao_de_anotacao", String.valueOf(s.getPdfAnnotationsOverlapConcernedPages()));
            campo(b, "paginas_com_diferenca_visual", String.valueOf(s.getPdfVisualDifferenceConcernedPages()));
            campo(b, "erros", msgs(sr.getAdESValidationErrors(id)));
            campo(b, "avisos", msgs(sr.getAdESValidationWarnings(id)));
            b.setLength(b.length() - 1);
            itens.add(b.append("}").toString());
        }
        return "[" + String.join(",\n", itens) + "]";
    }

    private static String mods(List<eu.europa.esig.dss.diagnostic.jaxb.XmlObjectModification> l) {
        List<String> out = new ArrayList<>();
        for (var m : l) out.add(m.getAction() + " " + m.getType() + " " + m.getValue());
        return String.join("; ", out);
    }

    private static String msgs(List<eu.europa.esig.dss.jaxb.object.Message> l) {
        List<String> out = new ArrayList<>();
        for (var m : l) out.add(m.getValue());
        return String.join("; ", out);
    }

    private static void campo(StringBuilder b, String k, String v) {
        b.append('"').append(k).append("\":\"")
                .append(v.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " "))
                .append("\",");
    }
}
