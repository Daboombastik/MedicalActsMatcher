package com.medicaltools.parser;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import com.medicaltools.common.model.NomenclatureEntry;

import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

public class XlsNomenclatureParser implements Parser<NomenclatureEntry> {

    private static final String regex = "^[A-Z]{4}\\d{3}$";
    private static final Pattern pattern = Pattern.compile(regex);

    @Override
    public List<NomenclatureEntry> parse(String path) {
        List<NomenclatureEntry> entries = new ArrayList<>();
        try (
            Workbook workbook = WorkbookFactory.create(
                new File(Path.of(path).toAbsolutePath().toString())
            )
        ) {
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter dataFormatter = new DataFormatter();
            for (Row row : sheet) {
                var cellCode = row.getCell(4);
                if (cellCode == null) {
                    continue;
                }
                var code = dataFormatter.formatCellValue(cellCode);
                if (!pattern.matcher(code).matches()) {
                    continue;
                }
                var cellName = row.getCell(6);
                var name =
                    cellName != null
                        ? new DataFormatter().formatCellValue(cellName)
                        : "Unknown";
                NomenclatureEntry entry = new NomenclatureEntry(code, name, null);
                entries.add(entry);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read nomenclature file " + path, e);
        }
        return entries;
    }
}
