package com.bahrdar_university.incident_reporting_system.business.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Pure-JDK streaming OOXML (.xlsx) workbook writer supporting multiple worksheets,
 * styled headers, frozen header rows, auto-filters, column width sizing, and formula-injection protection.
 */
public final class XlsxWorkbookWriter {

    private static final int MIN_COL_WIDTH = 12;
    private static final int MAX_COL_WIDTH = 48;

    private final List<SheetData> sheets = new ArrayList<>();
    private final Set<String> usedNames = new HashSet<>();

    public SheetBuilder addSheet(String name) {
        String safeName = sanitizeSheetName(name);
        SheetData sheet = new SheetData(safeName);
        sheets.add(sheet);
        return new SheetBuilder(sheet);
    }

    public byte[] toByteArray() throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(32 * 1024);
        writeTo(baos);
        return baos.toByteArray();
    }

    public void writeTo(OutputStream out) throws IOException {
        if (sheets.isEmpty()) {
            addSheet("Sheet1").headers(List.of("Info")).row(List.of("No data"));
        }
        try (ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            writeEntry(zip, "[Content_Types].xml", buildContentTypes());
            writeEntry(zip, "_rels/.rels", buildRootRels());
            writeEntry(zip, "xl/workbook.xml", buildWorkbookXml());
            writeEntry(zip, "xl/_rels/workbook.xml.rels", buildWorkbookRels());
            writeEntry(zip, "xl/styles.xml", buildStylesXml());
            for (int i = 0; i < sheets.size(); i++) {
                writeEntry(zip, "xl/worksheets/sheet" + (i + 1) + ".xml", buildSheetXml(sheets.get(i)));
            }
        }
    }

    private String sanitizeSheetName(String raw) {
        String base = (raw == null || raw.isBlank() ? "Sheet" : raw.trim())
                .replaceAll("[\\\\/?*\\[\\]:]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (base.isEmpty()) {
            base = "Sheet";
        }
        if (base.length() > 31) {
            base = base.substring(0, 31).trim();
        }
        String candidate = base;
        int n = 2;
        while (!usedNames.add(candidate.toLowerCase(java.util.Locale.ROOT))) {
            String suffix = " " + n++;
            int max = Math.max(1, 31 - suffix.length());
            candidate = (base.length() > max ? base.substring(0, max) : base) + suffix;
        }
        return candidate;
    }

    private static void writeEntry(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private String buildContentTypes() {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        sb.append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">");
        sb.append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>");
        sb.append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>");
        sb.append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>");
        sb.append("<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>");
        for (int i = 0; i < sheets.size(); i++) {
            sb.append("<Override PartName=\"/xl/worksheets/sheet").append(i + 1)
                    .append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
        }
        sb.append("</Types>");
        return sb.toString();
    }

    private static String buildRootRels() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                + "</Relationships>";
    }

    private String buildWorkbookXml() {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        sb.append("<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" ");
        sb.append("xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">");
        sb.append("<sheets>");
        for (int i = 0; i < sheets.size(); i++) {
            sb.append("<sheet name=\"").append(escapeXml(sheets.get(i).name))
                    .append("\" sheetId=\"").append(i + 1)
                    .append("\" r:id=\"rId").append(i + 1).append("\"/>");
        }
        sb.append("</sheets></workbook>");
        return sb.toString();
    }

    private String buildWorkbookRels() {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        sb.append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
        for (int i = 0; i < sheets.size(); i++) {
            sb.append("<Relationship Id=\"rId").append(i + 1)
                    .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet")
                    .append(i + 1).append(".xml\"/>");
        }
        sb.append("<Relationship Id=\"rId").append(sheets.size() + 1)
                .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>");
        sb.append("</Relationships>");
        return sb.toString();
    }

    private static String buildStylesXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<fonts count=\"2\">"
                + "<font><sz val=\"11\"/><name val=\"Calibri\"/></font>"
                + "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font>"
                + "</fonts>"
                + "<fills count=\"3\">"
                + "<fill><patternFill patternType=\"none\"/></fill>"
                + "<fill><patternFill patternType=\"gray125\"/></fill>"
                + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF1E3A8A\"/><bgColor indexed=\"64\"/></patternFill></fill>"
                + "</fills>"
                + "<borders count=\"2\">"
                + "<border><left/><right/><top/><bottom/><diagonal/></border>"
                + "<border>"
                + "<left style=\"thin\"><color rgb=\"FFD1D5DB\"/></left>"
                + "<right style=\"thin\"><color rgb=\"FFD1D5DB\"/></right>"
                + "<top style=\"thin\"><color rgb=\"FFD1D5DB\"/></top>"
                + "<bottom style=\"thin\"><color rgb=\"FFD1D5DB\"/></bottom>"
                + "<diagonal/>"
                + "</border>"
                + "</borders>"
                + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
                + "<cellXfs count=\"2\">"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyBorder=\"1\" applyAlignment=\"1\"><alignment vertical=\"top\" wrapText=\"1\"/></xf>"
                + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment vertical=\"center\" wrapText=\"1\"/></xf>"
                + "</cellXfs>"
                + "</styleSheet>";
    }

    private static String buildSheetXml(SheetData sheet) {
        int cols = sheet.columnCount();
        int[] widths = sheet.computeWidths(cols);
        int totalRows = (sheet.headers.isEmpty() ? 0 : 1) + sheet.rows.size();

        StringBuilder sb = new StringBuilder(4096);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">");
        sb.append("<sheetViews><sheetView workbookViewId=\"0\">");
        if (!sheet.headers.isEmpty()) {
            sb.append("<pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/>");
        }
        sb.append("</sheetView></sheetViews>");

        if (cols > 0) {
            sb.append("<cols>");
            for (int c = 0; c < cols; c++) {
                sb.append("<col min=\"").append(c + 1).append("\" max=\"").append(c + 1)
                        .append("\" width=\"").append(widths[c]).append("\" customWidth=\"1\"/>");
            }
            sb.append("</cols>");
        }

        sb.append("<sheetData>");
        int rowIdx = 1;
        if (!sheet.headers.isEmpty()) {
            appendRow(sb, rowIdx++, sheet.headers, 1, false);
        }
        for (List<Object> row : sheet.rows) {
            appendRow(sb, rowIdx++, row, 0, true);
        }
        sb.append("</sheetData>");

        if (!sheet.headers.isEmpty() && cols > 0 && totalRows >= 1) {
            String ref = "A1:" + colRef(cols - 1) + totalRows;
            sb.append("<autoFilter ref=\"").append(ref).append("\"/>");
        }
        sb.append("</worksheet>");
        return sb.toString();
    }

    private static void appendRow(StringBuilder sb, int rowIndex, List<?> cells, int styleIdx, boolean sanitizeFormula) {
        sb.append("<row r=\"").append(rowIndex).append("\">");
        for (int c = 0; c < cells.size(); c++) {
            String cellRef = colRef(c) + rowIndex;
            Object val = cells.get(c);
            if (val instanceof Number num && !(val instanceof Double d && !Double.isFinite(d))) {
                sb.append("<c r=\"").append(cellRef).append("\" s=\"").append(styleIdx)
                        .append("\"><v>").append(num).append("</v></c>");
            } else {
                String text = val == null ? "" : String.valueOf(val);
                if (sanitizeFormula) {
                    text = sanitizeCellText(text);
                }
                sb.append("<c r=\"").append(cellRef).append("\" t=\"inlineStr\" s=\"").append(styleIdx)
                        .append("\"><is><t xml:space=\"preserve\">")
                        .append(escapeXml(text))
                        .append("</t></is></c>");
            }
        }
        sb.append("</row>");
    }

    private static String sanitizeCellText(String text) {
        if (text.isEmpty()) {
            return "";
        }
        char first = text.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            return "'" + text;
        }
        return text;
    }

    private static String colRef(int zeroBased) {
        StringBuilder sb = new StringBuilder();
        int n = zeroBased + 1;
        while (n > 0) {
            int rem = (n - 1) % 26;
            sb.append((char) ('A' + rem));
            n = (n - 1) / 26;
        }
        return sb.reverse().toString();
    }

    private static String escapeXml(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&apos;");
                default -> {
                    if (ch == 0x9 || ch == 0xA || ch == 0xD || (ch >= 0x20 && ch <= 0xD7FF)
                            || (ch >= 0xE000 && ch <= 0xFFFD)) {
                        sb.append(ch);
                    }
                }
            }
        }
        return sb.toString();
    }

    public static final class SheetBuilder {
        private final SheetData data;

        private SheetBuilder(SheetData data) {
            this.data = data;
        }

        public SheetBuilder headers(List<String> headers) {
            data.headers = new ArrayList<>(headers);
            return this;
        }

        public SheetBuilder row(List<Object> values) {
            data.rows.add(new ArrayList<>(values));
            return this;
        }
    }

    private static final class SheetData {
        private final String name;
        private List<String> headers = List.of();
        private final List<List<Object>> rows = new ArrayList<>();

        private SheetData(String name) {
            this.name = name;
        }

        private int columnCount() {
            int max = headers.size();
            for (List<Object> r : rows) {
                if (r.size() > max) {
                    max = r.size();
                }
            }
            return max;
        }

        private int[] computeWidths(int cols) {
            int[] widths = new int[cols];
            for (int c = 0; c < cols; c++) {
                int maxLen = c < headers.size() && headers.get(c) != null ? headers.get(c).length() : 0;
                for (List<Object> r : rows) {
                    if (c < r.size() && r.get(c) != null) {
                        String s = String.valueOf(r.get(c));
                        int lineLen = s.indexOf('\n') >= 0 ? s.indexOf('\n') : s.length();
                        if (lineLen > maxLen) {
                            maxLen = lineLen;
                        }
                    }
                }
                widths[c] = Math.min(MAX_COL_WIDTH, Math.max(MIN_COL_WIDTH, maxLen + 4));
            }
            return widths;
        }
    }
}
