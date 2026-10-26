package com.medicaltools.parser;

import com.medicaltools.common.model.NomenclatureEntry;

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;

public final class CsvExporter {

    private CsvExporter() {}

    public static void export(List<NomenclatureEntry> entries, String outputPath) throws IOException {
        try (PrintWriter writer = new PrintWriter(new FileWriter(outputPath, StandardCharsets.UTF_8))) {
            writer.print('﻿'); // BOM — чтобы Excel корректно распознал UTF-8
            writer.println("Code;Nom");
            entries.stream()
                .sorted(Comparator.comparing(NomenclatureEntry::code))
                .forEach(e -> writer.println(e.code() + ";" + csvEscape(e.name())));
        }
    }

    // оборачиваем в кавычки и удваиваем внутренние кавычки —
    // в названиях актов сплошь и рядом встречаются запятые
    static String csvEscape(String field) {
        return "\"" + field.replace("\"", "\"\"") + "\"";
    }
}
