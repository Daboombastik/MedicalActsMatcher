package com.medicaltools.parser;

import com.medicaltools.common.model.Nomenclature;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// термины inclusion из ClaML CIM-10 FR (cim10frfm…_claml_….xml из архива ANS SMT):
//   <Class code="I10" kind="category">
//     <Rubric kind="preferred"><Label>Hypertension essentielle (primitive)</Label></Rubric>
//     <Rubric kind="inclusion"><Label>Hypertension (artérielle) (bénigne) …</Label></Rubric>
// Это формулировки, которыми код называют в жизни, — хранятся как синонимы записи.
// exclusion, note и т.п. не берём: они про другие коды. Ещё отсюда — названия трёхзначных категорий (categories)
public final class ClamlInclusions {

    // код без точки (как в базе) → inclusion этого класса; есть и классы без inclusion (пустой список)
    private final Map<String, List<String>> byCode;
    // трёхзначная категория (S00) → её название (preferred): заголовки групп кодов в вебе
    private final Map<String, String> categories;

    ClamlInclusions(Map<String, List<String>> byCode, Map<String, String> categories) {
        Map<String, List<String>> copy = new HashMap<>();
        byCode.forEach((code, terms) -> copy.put(code, List.copyOf(terms)));
        this.byCode = Map.copyOf(copy);
        this.categories = Map.copyOf(categories);
    }

    public Map<String, String> categories() {
        return categories;
    }

    // inclusion для кода из LIBCIM10MULTI. Пятизначных расширений ATIH (C169+0, I2510) в ClaML обычно нет —
    // тогда берём четырёхзначного родителя (C16.9). От трёхзначной категории не наследуем: её термины слишком
    // общие и могут противоречить уточнению (E11 "non insulinodépendant" у E1120 "insulinotraité").
    // Если класс у кода есть, но без inclusion, — ничего
    public List<String> forCode(String code) {
        List<String> own = byCode.get(code);
        if (own != null) return own;
        for (String key = code.substring(0, code.length() - 1); key.length() >= 4; key = key.substring(0, key.length() - 1)) {
            if (key.endsWith("+")) continue;
            List<String> terms = byCode.get(key);
            if (terms != null) return terms;
        }
        return List.of();
    }

    int size() {
        return byCode.size();
    }

    public static ClamlInclusions load(Path path) {
        try (InputStream in = Files.newInputStream(path)) {
            return parse(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read ClaML file " + path, e);
        } catch (XMLStreamException e) {
            throw new IllegalStateException("Invalid ClaML file " + path + ": " + e.getMessage(), e);
        }
    }

    static ClamlInclusions parse(InputStream in) throws XMLStreamException {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        // файл ссылается на внешний ClaML.dtd: не загружаем ни его, ни внешние сущности (XXE)
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        XMLStreamReader xml = factory.createXMLStreamReader(in);

        Map<String, List<String>> byCode = new HashMap<>();
        String code = null;            // текущий <Class kind="category">
        Map<String, String> categories = new HashMap<>();
        boolean inInclusion = false;   // внутри <Rubric kind="inclusion">
        boolean inCategoryName = false;  // внутри <Rubric kind="preferred"> трёхзначной категории
        int referenceDepth = 0;        // текст <Reference> (I10-I15 и т.п.) в термин не берём
        StringBuilder label = null;    // текст текущего <Label> внутри inclusion

        while (xml.hasNext()) {
            switch (xml.next()) {
                case XMLStreamReader.START_ELEMENT -> {
                    switch (xml.getLocalName()) {
                        case "Class" -> {
                            code = "category".equals(xml.getAttributeValue(null, "kind"))
                                    ? Nomenclature.normalize(xml.getAttributeValue(null, "code")) : null;
                            if (code != null) byCode.putIfAbsent(code, new ArrayList<>());
                        }
                        case "Rubric" -> {
                            String kind = xml.getAttributeValue(null, "kind");
                            inInclusion = code != null && "inclusion".equals(kind);
                            inCategoryName = code != null && code.length() == 3 && "preferred".equals(kind);
                        }
                        case "Label" -> { if (inInclusion || inCategoryName) label = new StringBuilder(); }
                        case "Reference" -> referenceDepth++;
                        case "Fragment" -> { if (label != null) label.append(' '); }
                        default -> { }
                    }
                }
                case XMLStreamReader.CHARACTERS, XMLStreamReader.CDATA -> {
                    if (label != null && referenceDepth == 0) label.append(xml.getText());
                }
                case XMLStreamReader.END_ELEMENT -> {
                    switch (xml.getLocalName()) {
                        case "Class" -> code = null;
                        case "Rubric" -> {
                            inInclusion = false;
                            inCategoryName = false;
                        }
                        case "Reference" -> referenceDepth--;
                        case "Label" -> {
                            if (label != null) {
                                String term = label.toString().replaceAll("\\s+", " ").strip();
                                if (inCategoryName) {
                                    if (!term.isEmpty()) categories.putIfAbsent(code, term);
                                } else {
                                    List<String> terms = byCode.get(code);
                                    if (!term.isEmpty() && !terms.contains(term)) terms.add(term);
                                }
                                label = null;
                            }
                        }
                        default -> { }
                    }
                }
                default -> { }
            }
        }
        xml.close();
        return new ClamlInclusions(byCode, categories);
    }
}
