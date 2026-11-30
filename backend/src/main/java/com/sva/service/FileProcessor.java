package com.sva.service;

import com.sva.config.SvaProperties;
import com.sva.web.ApiException;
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
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Validação, armazenamento e extração de texto de currículos (PDF/DOCX). */
@Service
public class FileProcessor {

    private static final Logger log = LoggerFactory.getLogger(FileProcessor.class);
    static final String RESUME_SUBDIR = "resumes";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final SvaProperties props;

    public FileProcessor(SvaProperties props) {
        this.props = props;
    }

    /** Valida extensão e tamanho antes de salvar (400 com mensagem em português). */
    public void validate(String filename, long size) {
        String ext = extension(filename);
        if (!props.allowedResumeExtensions().contains(ext)) {
            String allowed = String.join(", ", props.allowedResumeExtensions().stream().sorted().toList());
            throw ApiException.badRequest("Tipo de arquivo não permitido. Use: " + allowed);
        }
        if (size > props.maxUploadBytes()) {
            throw ApiException.badRequest("Arquivo muito grande. Limite de " + props.maxUploadSizeMb() + "MB.");
        }
        if (size == 0) {
            throw ApiException.badRequest("Arquivo vazio.");
        }
    }

    /** Salva em {@code UPLOAD_DIR/resumes} e devolve o caminho. O nome do arquivo é gerado pelo servidor. */
    public String save(byte[] content, int userId, String originalName) throws IOException {
        String stamp = ZonedDateTime.now(ZoneOffset.UTC).format(STAMP);
        String filename = "resume_" + userId + "_" + stamp + "_"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 8) + extension(originalName);
        Path path = props.uploadDir().resolve(RESUME_SUBDIR).resolve(filename);
        Files.createDirectories(path.getParent());
        Files.write(path, content);
        return path.toString();
    }

    public void delete(String path) {
        try {
            Files.deleteIfExists(Path.of(path));
        } catch (IOException e) {
            log.warn("Não foi possível apagar {}", path, e);
        }
    }

    /** Extrai o texto conforme a extensão. Falhas de leitura nunca derrubam o upload (devolve ""). */
    public String extractText(String filename, byte[] content) {
        String ext = extension(filename);
        try {
            if (".pdf".equals(ext)) {
                return clean(extractPdf(content));
            }
            if (".docx".equals(ext)) {
                return clean(extractDocx(content));
            }
        } catch (IOException | RuntimeException e) {
            log.error("Erro ao extrair texto de {}", filename, e);
        }
        return "";
    }

    // O PostgreSQL rejeita o caractere NUL (\u0000) em colunas de texto, e PDFs às vezes o contêm.
    private static String clean(String text) {
        return text.replace("\u0000", "").strip();
    }

    private static String extractPdf(byte[] content) throws IOException {
        try (PDDocument document = Loader.loadPDF(content)) {
            return new PDFTextStripper().getText(document);
        }
    }

    private static String extractDocx(byte[] content) throws IOException {
        List<String> parts = new ArrayList<>();
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(content))) {
            // getBodyElements preserva a ordem original de parágrafos e tabelas.
            for (IBodyElement element : document.getBodyElements()) {
                if (element instanceof XWPFParagraph paragraph) {
                    parts.add(paragraph.getText());
                } else if (element instanceof XWPFTable table) {
                    for (XWPFTableRow row : table.getRows()) {
                        List<String> cells = new ArrayList<>();
                        for (XWPFTableCell cell : row.getTableCells()) {
                            if (!cell.getText().isBlank()) {
                                cells.add(cell.getText());
                            }
                        }
                        parts.add(String.join(" ", cells));
                    }
                }
            }
        }
        return String.join("\n", parts);
    }

    static String extension(String filename) {
        if (filename == null) {
            return "";
        }
        String name = filename.substring(Math.max(filename.lastIndexOf('/'), filename.lastIndexOf('\\')) + 1);
        int dot = name.lastIndexOf('.');
        return dot <= 0 ? "" : name.substring(dot).toLowerCase(Locale.ROOT);
    }
}
