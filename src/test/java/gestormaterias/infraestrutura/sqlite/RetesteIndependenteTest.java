package gestormaterias.infraestrutura.sqlite;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.awt.image.BufferedImage;
import gestormaterias.aplicacao.documentos.SobreposicaoAConfirmar;
import gestormaterias.aplicacao.materias.ServicoDeMaterias;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.numeracao.Escopo;
import gestormaterias.dominio.selo.*;
import gestormaterias.infraestrutura.pdf.GeradorDeSeloPdfBox;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RetesteIndependenteTest {
 @TempDir Path pasta;
 final GeradorDeSeloPdfBox g=new GeradorDeSeloPdfBox();
 final ConteudoDoSelo c=new ConteudoDoSelo(List.of("Câmara Municipal","Teste independente"),"001/2026","PL 001/2026","22/12/2026 10:00");
 static void marcar(PDDocument d,PDPage p,float x,float y,float r,float verde,float b) throws Exception {
   try(var cs=new PDPageContentStream(d,p,PDPageContentStream.AppendMode.APPEND,true,true)){
     cs.setNonStrokingColor(r,verde,b);cs.addRect(x-4,y-4,8,8);cs.fill();
   }
 }
 static long vermelhos(BufferedImage img){
   long count=0;for(int y=0;y<img.getHeight();y++)for(int x=0;x<img.getWidth();x++){
     int px=img.getRGB(x,y);if(((px>>16)&255)>200 && ((px>>8)&255)<80 && (px&255)<80)count++;
   }return count;
 }
 @Test void matrizVisual24Paginas() throws Exception {
   for(var modelo:ModeloDeSelo.values()){
     var cfg=ConfiguracaoDoSelo.PADRAO.comModelo(modelo);
     Path blank=pasta.resolve(modelo+"blank.pdf"), seed=pasta.resolve(modelo+"seed.pdf"), orig=pasta.resolve(modelo+"original.pdf"), selado=pasta.resolve(modelo+"selado.pdf");
     try(var d=new PDDocument()){
       for(int k=0;k<4;k++)for(int j=0;j<2;j++){
         var p=new PDPage(PDRectangle.A4);p.setCropBox(new PDRectangle(30,40,500,700));p.setRotation(k*90);d.addPage(p);
         cfg=cfg.comAjuste(k*2+j+1,PosicaoDoSelo.livre(20,20,k*90,80+k*10));
       }d.save(blank.toFile());
     }
     g.selar(blank,seed,cfg,c);
     try(var d=Loader.loadPDF(blank.toFile());var s=Loader.loadPDF(seed.toFile())){
       for(int i=0;i<8;i++){
         var p=d.getPage(i);var rect=s.getPage(i).getAnnotations().getFirst().getRectangle();
         float x=(rect.getLowerLeftX()+rect.getUpperRightX())/2,y=(rect.getLowerLeftY()+rect.getUpperRightY())/2;
         if(i%2==1){x=280;y=390;assertFalse(rect.contains(x,y));}
         marcar(d,p,x,y,1,0,0);
       }d.save(orig.toFile());
     }
     assertEquals(List.of(1,3,5,7),g.paginasSobrepostas(orig,cfg,c),modelo.toString());
     g.selar(orig,selado,cfg,c);
     try(var a=Loader.loadPDF(orig.toFile());var b=Loader.loadPDF(selado.toFile())){
       var ra=new PDFRenderer(a);var rb=new PDFRenderer(b);
       for(int i=0;i<8;i++){
         long before=vermelhos(ra.renderImageWithDPI(i,144)),after=vermelhos(rb.renderImageWithDPI(i,144));
         assertTrue(before>100);
         if(i%2==0)assertEquals(0,after,modelo+" página "+(i+1));
         else assertEquals(before,after,modelo+" página "+(i+1));
       }
     }
     System.out.println(modelo+": quatro colisões e quatro áreas livres, conferidas no PDF renderizado.");
   }
 }
 @Test void fluxoRealSemPdfEReposicionamento() throws Exception {
   var a=Ambiente.abrir(pasta.resolve("dados").resolve("protocolo.db"),()->Instant.parse("2026-12-22T13:00:00Z"));
   var t=a.s.tipos().cadastrar(a.adm,"Projeto de Lei","PL",null);
   var autor=a.s.autores().cadastrar(a.adm,2026,"Autor fictício",NaturezaAutor.PESSOA);
   assertThrows(NoSuchMethodException.class,()->ServicoDeMaterias.class.getMethod("protocolar",Sessao.class,String.class,String.class,List.class));
   for(String id:new String[]{null,"","inexistente"})assertThrows(ErroDeDominio.class,()->a.s.materias().protocolar(a.adm,id));
   assertEquals(0,a.s.numeracao().consultar(a.adm,Escopo.geral(2026)).maiorAtribuido());
   assertEquals(0,a.s.numeracao().consultar(a.adm,Escopo.materia(2026,t.id())).maiorAtribuido());
   Path orig=pasta.resolve("original.pdf");
   try(var d=new PDDocument()){
     var p=new PDPage(PDRectangle.A4);d.addPage(p);marcar(d,p,450,800,1,0,0);d.save(orig.toFile());
   }
   byte[] original=Files.readAllBytes(orig);
   var r=a.s.rascunhos().importar(a.adm,orig).rascunho();
   a.s.rascunhos().salvar(a.adm,r.id(),t.id(),"Dispõe sobre teste independente de protocolo",List.of(autor.id()));
   assertEquals(List.of(1),a.s.rascunhos().previa(a.adm,r.id()).sobreposicao().paginas());
   assertThrows(SobreposicaoAConfirmar.class,()->a.s.materias().protocolar(a.adm,r.id()));
   assertEquals(0,a.s.numeracao().consultar(a.adm,Escopo.geral(2026)).maiorAtribuido());
   assertEquals(0,a.s.numeracao().consultar(a.adm,Escopo.materia(2026,t.id())).maiorAtribuido());
   assertTrue(a.s.materias().listar(a.adm,2026).isEmpty());
   a.s.rascunhos().definirSelo(a.adm,r.id(),ConfiguracaoDoSelo.PADRAO.comPadrao(new PosicaoDoSelo(9,0,100)));
   assertNull(a.s.rascunhos().previa(a.adm,r.id()).sobreposicao());
   var v=a.s.materias().protocolar(a.adm,r.id()).vigente();
   assertEquals("001/2026",v.protocoloGeral());
   assertEquals(1,a.s.numeracao().consultar(a.adm,Escopo.materia(2026,t.id())).maiorAtribuido());
   assertArrayEquals(original,Files.readAllBytes(a.s.rascunhos().caminhoDoPdf(a.adm,v.documentoOriginal())));
   var out=a.s.rascunhos().caminhoDoPdf(a.adm,v.documentoProtocolado());
   assertArrayEquals(original,Arrays.copyOf(Files.readAllBytes(out),original.length));
   try(var x=Loader.loadPDF(orig.toFile());var y=Loader.loadPDF(out.toFile())){
     assertEquals(vermelhos(new PDFRenderer(x).renderImage(0)),vermelhos(new PDFRenderer(y).renderImage(0)));
   }
 }
}
