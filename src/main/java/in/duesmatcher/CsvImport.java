package in.duesmatcher;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Reads a UTF-8 CSV with a header row. Header names are case-insensitive. */
final class CsvImport {
    private CsvImport() {}

    static List<CSVRecord> read(InputStream in, String... required) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        reader.mark(1);
        if (reader.read() != '\uFEFF') reader.reset(); // Excel adds a byte-order mark
        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true)
                .setIgnoreHeaderCase(true).setTrim(true).setIgnoreEmptyLines(true).build();
        try (CSVParser parser = format.parse(reader)) {
            Set<String> have = new HashSet<>();
            parser.getHeaderNames().forEach(h -> have.add(h.trim().toLowerCase(Locale.ROOT)));
            List<String> missing = Arrays.stream(required).filter(r -> !have.contains(r)).toList();
            if (!missing.isEmpty()) throw new IllegalArgumentException("Missing columns: " + String.join(", ", missing));
            return parser.getRecords();
        }
    }

    static String get(CSVRecord r, String column) {
        return r.isMapped(column) && r.isSet(column) ? r.get(column).trim() : "";
    }

    static BigDecimal amount(String raw) {
        BigDecimal value;
        try {
            value = new BigDecimal(raw.replace(",", "").replace("\u20B9", "").trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("'" + raw + "' is not an amount");
        }
        if (value.signum() <= 0 || value.compareTo(new BigDecimal("10000000")) > 0 || value.scale() > 2) {
            throw new IllegalArgumentException("amount must be above 0, at most 1 crore, with 2 decimals or fewer");
        }
        return value;
    }
}
