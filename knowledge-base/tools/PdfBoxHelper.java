import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Pattern;
import java.util.zip.CRC32;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.text.PDFTextStripper;

/**
 * Herramienta determinista basada en Apache PDFBox 3.0.4 para:
 * 1) render: generar archivos PDF de una sola columna con fuente Unicode incrustada,
 *    sin ligaduras, sin división silábica, sin metadatos locales y verificando que
 *    ninguna línea visual envuelta comience con una etiqueta seguida de ':' ni con
 *    'Sección ' seguida de número.
 * 2) extract: extraer el texto exacto tal como lo devuelve PDFTextStripper y los
 *    metadatos del documento PDF para el script de verificación.
 */
public class PdfBoxHelper {

    private static final float PAGE_WIDTH = PDRectangle.A4.getWidth();
    private static final float PAGE_HEIGHT = PDRectangle.A4.getHeight();
    private static final float MARGIN_X = 48.0f;
    private static final float MARGIN_TOP = 48.0f;
    private static final float MARGIN_BOTTOM = 48.0f;
    private static final float MAX_TEXT_WIDTH = PAGE_WIDTH - (2.0f * MARGIN_X);
    private static final float FONT_SIZE = 10.0f;
    private static final float LINE_HEIGHT = 13.8f;
    private static final float BLOCK_GAP = 7.0f;

    private static final Pattern FORBIDDEN_CONTINUATION = Pattern.compile(
        "^(?:"
        + "ID de política|Nombre|Tipo|Categoría|Subcategoría|Mercado|Idioma|Canal|"
        + "Tipo de cliente|Origen de la compra|Categoría de producto|Vigente desde|"
        + "Vigente hasta|Última verificación|Versión|Sustituye a|Fuente|Tipo de fuente|"
        + "Nivel de autoridad|Sensible al tiempo|Requiere escalamiento|"
        + "Políticas relacionadas|Estado|"
        + "ID|Intención|Ámbito|Producto|Pregunta|Preguntas alternativas|Respuesta|"
        + "Detalles|Pasos|Elegibilidad|Exclusiones|Vigencia|Requisitos|Funcionamiento|"
        + "Procedimiento|Restricciones|Excepciones|Condiciones|Palabras clave|"
        + "Preguntas frecuentes"
        + ")\\s*:|^Secci[oó]n\\s+\\d",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("Uso: PdfBoxHelper <render-batch|extract-batch> <manifest-file>");
            System.exit(2);
        }
        String mode = args[0];
        Path manifestPath = Path.of(args[1]);
        List<String> lines = Files.readAllLines(manifestPath, StandardCharsets.UTF_8);

        if ("render-batch".equals(mode)) {
            File fontFile = resolveUnicodeFont();
            for (String entry : lines) {
                if (entry.isBlank()) continue;
                String[] parts = entry.split("\t", 3);
                Path srcPath = Path.of(parts[0]);
                Path outPdfPath = Path.of(parts[1]);
                String cleanTitle = parts[2];
                renderPdf(srcPath, outPdfPath, cleanTitle, fontFile);
            }
        } else if ("extract-batch".equals(mode)) {
            for (String entry : lines) {
                if (entry.isBlank()) continue;
                String[] parts = entry.split("\t", 3);
                Path pdfPath = Path.of(parts[0]);
                Path outTxtPath = Path.of(parts[1]);
                Path outMetaPath = Path.of(parts[2]);
                extractPdf(pdfPath, outTxtPath, outMetaPath);
            }
        } else {
            throw new IllegalArgumentException("Modo desconocido: " + mode);
        }
    }

    private static File resolveUnicodeFont() throws IOException {
        // Solo tipografías de licencia libre con soporte completo de español.
        String[] candidates = new String[] {
            "C:\\Windows\\Fonts\\LiberationSans-Regular.ttf",
            "C:\\Windows\\Fonts\\NotoSans-Regular.ttf",
            "C:\\Windows\\Fonts\\DejaVuSans.ttf",
            "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf",
            "/usr/share/fonts/truetype/noto/NotoSans-Regular.ttf",
            "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
        };
        for (String c : candidates) {
            File f = new File(c);
            if (f.isFile()) {
                return f;
            }
        }
        throw new IOException("No se encontró una fuente TTF Unicode de licencia libre (Liberation Sans, Noto Sans o DejaVu Sans).");
    }

    private static class VisualLine {
        final String text;
        final float extraSpaceBefore;

        VisualLine(String text, float extraSpaceBefore) {
            this.text = text;
            this.extraSpaceBefore = extraSpaceBefore;
        }
    }

    private static void renderPdf(Path srcPath, Path outPdfPath, String cleanTitle, File fontFile)
            throws IOException {
        List<String> rawLines = Files.readAllLines(srcPath, StandardCharsets.UTF_8);
        Files.createDirectories(outPdfPath.getParent());

        try (PDDocument doc = new PDDocument()) {
            // Metadatos limpios y deterministas: sin rutas locales ni nombres de usuario.
            PDDocumentInformation info = new PDDocumentInformation();
            info.setTitle(cleanTitle);
            info.setCreator("Wellmart ROC Corpus Generator");
            info.setProducer("Apache PDFBox 3.0.4");
            Calendar fixedCal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
            fixedCal.clear();
            fixedCal.set(2026, Calendar.DECEMBER, 10, 0, 0, 0);
            info.setCreationDate(fixedCal);
            info.setModificationDate(fixedCal);
            doc.setDocumentInformation(info);
            CRC32 crc = new CRC32();
            crc.update(Files.readAllBytes(srcPath));
            doc.setDocumentId(crc.getValue());

            PDType0Font font = PDType0Font.load(doc, fontFile);
            List<VisualLine> visualLines = layoutVisualLines(rawLines, font, srcPath.toString());

            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            PDPageContentStream cs = new PDPageContentStream(doc, page);
            float y = PAGE_HEIGHT - MARGIN_TOP - FONT_SIZE;

            for (int i = 0; i < visualLines.size(); i++) {
                VisualLine vl = visualLines.get(i);
                if (i > 0) {
                    y -= (LINE_HEIGHT + vl.extraSpaceBefore);
                }
                if (y < MARGIN_BOTTOM) {
                    cs.close();
                    page = new PDPage(PDRectangle.A4);
                    doc.addPage(page);
                    cs = new PDPageContentStream(doc, page);
                    y = PAGE_HEIGHT - MARGIN_TOP - FONT_SIZE;
                }
                cs.beginText();
                cs.setFont(font, FONT_SIZE);
                cs.newLineAtOffset(MARGIN_X, y);
                cs.showText(vl.text);
                cs.endText();
            }
            cs.close();
            doc.save(outPdfPath.toFile());
        }
    }

    private static List<VisualLine> layoutVisualLines(List<String> rawLines, PDFont font, String origin)
            throws IOException {
        List<VisualLine> out = new ArrayList<>();
        boolean pendingGap = false;

        for (int lineIdx = 0; lineIdx < rawLines.size(); lineIdx++) {
            String raw = rawLines.get(lineIdx).stripTrailing();
            if (!raw.isEmpty() && raw.charAt(0) == '\uFEFF') {
                raw = raw.substring(1);
            }
            if (raw.isBlank()) {
                if (!out.isEmpty()) {
                    pendingGap = true;
                }
                continue;
            }

            List<String> wrapped = wrapParagraph(raw, font, MAX_TEXT_WIDTH);
            // Evitar que cualquier línea de continuación (índice >= 1) empiece con etiqueta: o Sección N
            for (int w = 1; w < wrapped.size(); w++) {
                if (FORBIDDEN_CONTINUATION.matcher(wrapped.get(w)).find()) {
                    String prev = wrapped.get(w - 1);
                    int lastSpace = prev.lastIndexOf(' ');
                    if (lastSpace > 0) {
                        String movedWord = prev.substring(lastSpace + 1);
                        wrapped.set(w - 1, prev.substring(0, lastSpace));
                        String rest = movedWord + " " + String.join(" ", wrapped.subList(w, wrapped.size()));
                        List<String> rewrapped = wrapParagraph(rest, font, MAX_TEXT_WIDTH);
                        while (wrapped.size() > w) {
                            wrapped.remove(wrapped.size() - 1);
                        }
                        wrapped.addAll(rewrapped);
                    }
                    if (FORBIDDEN_CONTINUATION.matcher(wrapped.get(w)).find()) {
                        throw new IOException("Línea envuelta prohibida en " + origin
                            + " (línea " + (lineIdx + 1) + "): " + wrapped.get(w));
                    }
                }
            }

            for (int w = 0; w < wrapped.size(); w++) {
                float gap = (w == 0 && pendingGap) ? BLOCK_GAP : 0.0f;
                out.add(new VisualLine(wrapped.get(w), gap));
            }
            pendingGap = false;
        }
        return out;
    }

    private static List<String> wrapParagraph(String text, PDFont font, float maxWidth)
            throws IOException {
        List<String> lines = new ArrayList<>();
        if (measureWidth(text, font) <= maxWidth) {
            lines.add(text);
            return lines;
        }
        String[] words = text.split(" ");
        StringBuilder current = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) continue;
            if (current.length() == 0) {
                current.append(word);
            } else {
                String candidate = current + " " + word;
                if (measureWidth(candidate, font) <= maxWidth) {
                    current.append(' ').append(word);
                } else {
                    lines.add(current.toString());
                    current.setLength(0);
                    current.append(word);
                }
            }
        }
        if (current.length() > 0) {
            lines.add(current.toString());
        }
        return lines;
    }

    private static float measureWidth(String s, PDFont font) throws IOException {
        return (font.getStringWidth(s) / 1000.0f) * FONT_SIZE;
    }

    private static void extractPdf(Path pdfPath, Path outTxtPath, Path outMetaPath) throws IOException {
        try (PDDocument doc = Loader.loadPDF(pdfPath.toFile())) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            stripper.setLineSeparator("\n");
            String text = stripper.getText(doc);
            Files.writeString(outTxtPath, text, StandardCharsets.UTF_8);

            PDDocumentInformation info = doc.getDocumentInformation();
            Set<String> fontNames = new LinkedHashSet<>();
            boolean allEmbedded = true;
            for (PDPage page : doc.getPages()) {
                PDResources res = page.getResources();
                if (res != null) {
                    for (COSName fn : res.getFontNames()) {
                        PDFont f = res.getFont(fn);
                        if (f != null) {
                            fontNames.add(nullToEmpty(f.getName()));
                            if (!f.isEmbedded()) {
                                allEmbedded = false;
                            }
                        }
                    }
                }
            }
            StringBuilder meta = new StringBuilder();
            meta.append("Pages=").append(doc.getNumberOfPages()).append('\n');
            meta.append("Title=").append(nullToEmpty(info.getTitle())).append('\n');
            meta.append("Author=").append(nullToEmpty(info.getAuthor())).append('\n');
            meta.append("Subject=").append(nullToEmpty(info.getSubject())).append('\n');
            meta.append("Keywords=").append(nullToEmpty(info.getKeywords())).append('\n');
            meta.append("Creator=").append(nullToEmpty(info.getCreator())).append('\n');
            meta.append("Producer=").append(nullToEmpty(info.getProducer())).append('\n');
            meta.append("Fonts=").append(String.join(",", fontNames)).append('\n');
            meta.append("AllEmbedded=").append(allEmbedded).append('\n');
            Files.writeString(outMetaPath, meta.toString(), StandardCharsets.UTF_8);
        }
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s.replace("\r", " ").replace("\n", " ");
    }
}
