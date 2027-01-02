package sva.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import sva.Config;

/** Validação, gravação e extração de texto de currículos (.docx só com JDK; .pdf via PDFBox). */
public final class FileProcessor {
    private static final Logger LOG = Logger.getLogger(FileProcessor.class.getName());
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final String W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final long MAX_XML_BYTES = 30L * 1024 * 1024;

    private final Config cfg;

    public FileProcessor(Config cfg) {
        this.cfg = cfg;
    }

    public void validate(String filename, long size) {
        String ext = extension(filename);
        if (!cfg.allowedExtensions().contains(ext)) {
            throw ApiException.badRequest("Tipo de arquivo não permitido. Use: "
                    + String.join(", ", cfg.allowedExtensions().stream().sorted().toList()));
        }
        if (size > cfg.maxUploadBytes()) {
            throw ApiException.badRequest("Arquivo muito grande. Limite de " + cfg.maxUploadMb() + "MB.");
        }
        if (size == 0) {
            throw ApiException.badRequest("Arquivo vazio.");
        }
    }

    /** Confere se o conteúdo é mesmo do tipo que a extensão diz. */
    public void validateContent(String filename, byte[] content) {
        boolean ok = switch (extension(filename)) {
            case ".pdf" -> startsWith(content, "%PDF-");
            case ".docx" -> startsWith(content, "PK\u0003\u0004") && hasWordDocument(content);
            default -> false;
        };
        if (!ok) {
            throw ApiException.badRequest("O conteúdo do arquivo não corresponde a um PDF ou DOCX válido.");
        }
    }

    private static boolean startsWith(byte[] content, String magic) {
        byte[] m = magic.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        return content.length >= m.length && java.util.Arrays.equals(content, 0, m.length, m, 0, m.length);
    }

    private static boolean hasWordDocument(byte[] content) {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(content))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if ("word/document.xml".equals(entry.getName())) {
                    return true;
                }
            }
            return false;
        } catch (IOException | IllegalArgumentException e) {
            return false;
        }
    }

    public String save(byte[] content, int userId, String originalName) throws IOException {
        String name = "resume_" + userId + "_" + ZonedDateTime.now(ZoneOffset.UTC).format(STAMP) + "_"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 8) + extension(originalName);
        Path path = cfg.uploadDir().resolve("resumes").resolve(name);
        Files.createDirectories(path.getParent());
        Files.write(path, content);
        return path.toString();
    }

    public void delete(String path) {
        try {
            Files.deleteIfExists(Path.of(path));
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Não foi possível apagar " + path, e);
        }
    }

    /** Texto do currículo; vazio se o formato não for suportado ou a leitura falhar. */
    public String extractText(String filename, byte[] content) {
        try {
            String text = switch (extension(filename)) {
                case ".pdf" -> PdfText.extract(content);
                case ".docx" -> extractDocx(content);
                default -> "";
            };
            return text.replace("\u0000", "").strip();
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.SEVERE, "Erro ao extrair texto de " + filename, e);
            return "";
        }
    }

    private static String extractDocx(byte[] content) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(content))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if ("word/document.xml".equals(entry.getName())) {
                    return docxText(zip.readNBytes((int) MAX_XML_BYTES));
                }
            }
        }
        return "";
    }

    private static String docxText(byte[] xml) throws IOException {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setExpandEntityReferences(false);
            Document doc = f.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
            NodeList paragraphs = doc.getElementsByTagNameNS(W_NS, "p");
            List<String> lines = new ArrayList<>();
            for (int i = 0; i < paragraphs.getLength(); i++) {
                StringBuilder line = new StringBuilder();
                collect(paragraphs.item(i), line);
                lines.add(line.toString());
            }
            return String.join("\n", lines);
        } catch (Exception e) {
            throw new IOException("DOCX inválido", e);
        }
    }

    private static void collect(Node node, StringBuilder out) {
        for (Node c = node.getFirstChild(); c != null; c = c.getNextSibling()) {
            if (c.getNodeType() != Node.ELEMENT_NODE || !W_NS.equals(c.getNamespaceURI())) {
                continue;
            }
            switch (((Element) c).getLocalName()) {
                case "t" -> out.append(c.getTextContent());
                case "tab" -> out.append('\t');
                case "br", "cr" -> out.append('\n');
                case "r", "hyperlink", "smartTag", "ins", "sdt", "sdtContent" -> collect(c, out);
                default -> { }
            }
        }
    }

    public static String extension(String filename) {
        if (filename == null) {
            return "";
        }
        String name = filename.substring(Math.max(filename.lastIndexOf('/'), filename.lastIndexOf('\\')) + 1);
        int dot = name.lastIndexOf('.');
        return dot <= 0 ? "" : name.substring(dot).toLowerCase(Locale.ROOT);
    }

    /** Isola a única dependência de terceiros usada para texto (PDFBox 3.x). */
    static final class PdfText {
        static String extract(byte[] content) throws IOException {
            try (org.apache.pdfbox.pdmodel.PDDocument d = org.apache.pdfbox.Loader.loadPDF(content)) {
                return new org.apache.pdfbox.text.PDFTextStripper().getText(d);
            }
        }
    }
}
