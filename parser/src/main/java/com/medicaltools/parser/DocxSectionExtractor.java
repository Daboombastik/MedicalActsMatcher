package com.medicaltools.parser;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

public class DocxSectionExtractor {

    // матчит EVOLUTION, EVOLUTION DANS LE SERVICE, EVOLUTION EN HOSPITALISATION и т.п.
    private static final Pattern SECTION_START = Pattern.compile(
            "^EVOLUTION.*", Pattern.CASE_INSENSITIVE
    );

    // любой другой заголовок в верхнем регистре — сигнал конца секции
    private static final Pattern SECTION_END = Pattern.compile(
            "^[A-ZÀÂÉÈÊËÎÏÔÙÛÜÇ\\s]{4,}$"
    );

    public static Optional<String> extractEvolutionSection(Path file) throws IOException {
        try (FileInputStream fis = new FileInputStream(file.toFile());
             XWPFDocument doc = new XWPFDocument(fis)) {

            List<XWPFParagraph> paragraphs = doc.getParagraphs();
            StringBuilder section = new StringBuilder();
            boolean inSection = false;

            for (XWPFParagraph paragraph : paragraphs) {
                String text = paragraph.getText().strip();
                if (text.isEmpty()) continue;

                if (SECTION_START.matcher(text).matches()) {
                    inSection = true;
                    continue; // сам заголовок не включаем
                }

                if (inSection) {
                    // следующий заголовок верхнего регистра — конец секции
                    if (SECTION_END.matcher(text).matches()) {
                        break;
                    }
                    section.append(text).append(" ");
                }
            }

            String result = section.toString().strip();
            return result.isEmpty() ? Optional.empty() : Optional.of(result);
        }
    }
}
