package com.medicaltools.parser;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

// LIBCIM10MULTI.TXT (CIM-10 FR à usage PMSI, архив ANS SMT): ISO-8859-1, CRLF, 6 полей через "|":
//   код (без точки, дополнен пробелами) | тип MCO | профиль | тип SMR | краткий libellé | полный libellé
//   I251  |0|OOO|0|CARDIOPATHIE ARTERIOSCLEREUSE|Cardiopathie artérioscléreuse
public class Cim10Parser implements Parser<NomenclatureEntry> {

    // тип MCO 3 — родительская рубрика (I25, E11), кодировать ею нельзя: в кандидаты не берём
    static final String PARENT_CATEGORY_TYPE = "3";

    @Override
    public List<NomenclatureEntry> parse(String path) {
        List<String> lines;
        try {
            lines = Files.readAllLines(Path.of(path), StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read nomenclature file " + path, e);
        }

        List<NomenclatureEntry> entries = new ArrayList<>();
        for (String line : lines) {
            String[] fields = line.split("\\|", -1);
            if (fields.length < 6) continue;

            String raw = fields[0];
            if (!Nomenclature.CIM10.isCode(raw)) continue;
            if (fields[1].strip().equals(PARENT_CATEGORY_TYPE)) continue;

            // полный libellé лучше для эмбеддингов; краткий (заглавными, с сокращениями) — только если полного нет
            String name = fields[5].strip();
            if (name.isEmpty()) name = fields[4].strip();

            entries.add(new NomenclatureEntry(Nomenclature.CIM10, Nomenclature.normalize(raw), name, null));
        }
        return entries;
    }
}
