package in.duesmatcher;

import in.duesmatcher.Model.*;
import org.apache.commons.csv.CSVRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Supplier;

@Service
public class DuesService {
    private final JdbcTemplate db;
    private final TransactionTemplate tx;

    public DuesService(JdbcTemplate db, TransactionTemplate tx) {
        this.db = db;
        this.tx = tx;
    }

    /** One writer at a time, so two uploads cannot both apply money to the same due. */
    private synchronized <T> T write(Supplier<T> work) {
        return tx.execute(status -> work.get());
    }

    private static final RowMapper<Due> DUE = (rs, i) -> new Due(rs.getLong("id"), rs.getString("code"),
            rs.getString("payer_name"), rs.getString("phone"), rs.getString("description"),
            rs.getBigDecimal("amount"), rs.getDate("due_date").toLocalDate(), rs.getBigDecimal("paid"));

    private static final RowMapper<Payment> PAYMENT = (rs, i) -> new Payment(rs.getLong("id"), rs.getString("upi_ref"),
            rs.getDate("paid_on").toLocalDate(), rs.getBigDecimal("amount"), rs.getString("payer_name"),
            rs.getString("note"), PaymentStatus.valueOf(rs.getString("status")),
            rs.getObject("due_id", Long.class), rs.getString("reason"));

    public List<Due> dues() {
        return db.query("""
                SELECT d.*, COALESCE((SELECT SUM(p.amount) FROM payments p
                                      WHERE p.due_id = d.id AND p.status = 'MATCHED'), 0) AS paid
                FROM dues d ORDER BY d.due_date, d.id""", DUE);
    }

    public List<Payment> payments() {
        return db.query("SELECT * FROM payments ORDER BY paid_on, id", PAYMENT);
    }

    public ImportResult importDues(InputStream in) throws IOException {
        List<CSVRecord> rows = CsvImport.read(in, "code", "payer_name", "amount", "due_date");
        return write(() -> {
            int added = 0;
            List<String> messages = new ArrayList<>();
            for (CSVRecord r : rows) {
                String line = "Row " + (r.getRecordNumber() + 1) + ": ";
                try {
                    String code = required(r, "code", 40).toUpperCase(Locale.ROOT);
                    if (!code.matches("[A-Z0-9][A-Z0-9 _-]{2,}")) {
                        throw new IllegalArgumentException("code needs 3+ letters, digits, spaces, - or _");
                    }
                    if (db.queryForObject("SELECT COUNT(*) FROM dues WHERE code = ?", Integer.class, code) > 0) {
                        messages.add(line + "code " + code + " already exists, skipped");
                        continue;
                    }
                    String phone = CsvImport.get(r, "phone").replaceAll("[^0-9]", "");
                    db.update("INSERT INTO dues(code, payer_name, phone, description, amount, due_date) VALUES (?,?,?,?,?,?)",
                            code, required(r, "payer_name", 120), cut(phone, 20), cut(CsvImport.get(r, "description"), 200),
                            CsvImport.amount(CsvImport.get(r, "amount")), date(CsvImport.get(r, "due_date")));
                    added++;
                } catch (IllegalArgumentException e) {
                    messages.add(line + e.getMessage());
                }
            }
            rematch();
            return new ImportResult(added, rows.size() - added, messages);
        });
    }

    public ImportResult importStatement(InputStream in) throws IOException {
        List<CSVRecord> rows = CsvImport.read(in, "date", "amount", "upi_ref");
        return write(() -> {
            int added = 0;
            List<String> messages = new ArrayList<>();
            for (CSVRecord r : rows) {
                String line = "Row " + (r.getRecordNumber() + 1) + ": ";
                try {
                    String type = CsvImport.get(r, "type"), status = CsvImport.get(r, "status");
                    if (!type.isEmpty() && !type.equalsIgnoreCase("CREDIT")) {
                        messages.add(line + "not money received (" + type + "), skipped");
                        continue;
                    }
                    if (!status.isEmpty() && !status.equalsIgnoreCase("SUCCESS")) {
                        messages.add(line + "payment status is " + status + ", skipped");
                        continue;
                    }
                    String ref = required(r, "upi_ref", 60);
                    if (db.queryForObject("SELECT COUNT(*) FROM payments WHERE upi_ref = ?", Integer.class, ref) > 0) {
                        messages.add(line + "reference " + ref + " already imported, skipped");
                        continue;
                    }
                    db.update("INSERT INTO payments(upi_ref, paid_on, amount, payer_name, note, status) VALUES (?,?,?,?,?,?)",
                            ref, date(CsvImport.get(r, "date")), CsvImport.amount(CsvImport.get(r, "amount")),
                            cut(CsvImport.get(r, "payer_name"), 120), cut(CsvImport.get(r, "note"), 300),
                            PaymentStatus.UNMATCHED.name());
                    added++;
                } catch (IllegalArgumentException e) {
                    messages.add(line + e.getMessage());
                }
            }
            rematch();
            return new ImportResult(added, rows.size() - added, messages);
        });
    }

    /** Re-checks everything a person has not decided (undone payments are held). Payments that quote a code go first. */
    private void rematch() {
        List<Payment> pending = new ArrayList<>(db.query(
                "SELECT * FROM payments WHERE status IN ('UNMATCHED', 'REVIEW') AND held = FALSE ORDER BY paid_on, id", PAYMENT));
        List<Due> all = dues();
        pending.sort(Comparator.comparing((Payment p) ->
                all.stream().noneMatch(d -> Matcher.mentionsCode(Objects.toString(p.note(), ""), d.code()))));
        for (Payment p : pending) {
            Matcher.Decision d = Matcher.decide(p, dues());
            update(p.id(), d.status(), d.dueId(), d.reason());
        }
    }

    public Payment confirm(long paymentId, long dueId) {
        return write(() -> {
            Payment p = payment(paymentId);
            if (p.status() == PaymentStatus.MATCHED) throw new IllegalStateException("Already matched. Undo it first.");
            if (db.queryForObject("SELECT COUNT(*) FROM dues WHERE id = ?", Integer.class, dueId) == 0) {
                throw new NoSuchElementException("No due with id " + dueId);
            }
            update(paymentId, PaymentStatus.MATCHED, dueId, "Confirmed by you");
            return payment(paymentId);
        });
    }

    public Payment ignore(long paymentId) {
        return write(() -> {
            if (payment(paymentId).status() == PaymentStatus.MATCHED) {
                throw new IllegalStateException("Already matched. Undo it first.");
            }
            update(paymentId, PaymentStatus.IGNORED, null, "Marked as not for any due");
            return payment(paymentId);
        });
    }

    /** Undo. The payment then waits for a person and is never auto-matched again. */
    public Payment undo(long paymentId) {
        return write(() -> {
            payment(paymentId);
            update(paymentId, PaymentStatus.REVIEW, null, "Undone by you; choose a due");
            db.update("UPDATE payments SET held = TRUE WHERE id = ?", paymentId);
            return payment(paymentId);
        });
    }

    public List<Reminder> reminders(LocalDate today) {
        DateTimeFormatter shown = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
        // Do not chase someone whose money may already be waiting in the review list.
        // If the due is not known yet, hold every due that owes exactly that amount.
        List<Payment> waiting = payments().stream().filter(p -> p.status() == PaymentStatus.REVIEW).toList();
        return dues().stream()
                .filter(d -> d.outstanding().signum() > 0 && d.dueDate().isBefore(today))
                .filter(d -> waiting.stream().noneMatch(p -> p.dueId() != null
                        ? p.dueId() == d.id() : p.amount().compareTo(d.outstanding()) == 0))
                .map(d -> {
                    String what = d.description() == null || d.description().isBlank() ? "your payment" : d.description();
                    String message = "Hello " + d.payerName() + ", a gentle reminder: Rs " + d.outstanding().toPlainString()
                            + " for " + what + " was due on " + shown.format(d.dueDate())
                            + ". Please add the code " + d.code() + " in the UPI note. If you have already paid, "
                            + "please share the UPI reference number. Thank you.";
                    return new Reminder(d.id(), d.payerName(), d.outstanding(),
                            ChronoUnit.DAYS.between(d.dueDate(), today), message, link(d.phone(), message));
                }).toList();
    }

    private static String link(String phone, String message) {
        if (phone == null || phone.length() < 10) return null;
        String number = phone.length() == 10 ? "91" + phone : phone;
        return "https://wa.me/" + number + "?text="
                + URLEncoder.encode(message, StandardCharsets.UTF_8).replace("+", "%20");
    }

    public Summary summary() {
        List<Due> dues = dues();
        List<Payment> payments = payments();
        return new Summary(
                dues.stream().map(Due::amount).reduce(BigDecimal.ZERO, BigDecimal::add),
                dues.stream().map(Due::paid).reduce(BigDecimal.ZERO, BigDecimal::add),
                dues.stream().map(Due::outstanding).reduce(BigDecimal.ZERO, BigDecimal::add),
                payments.stream().filter(p -> p.status() == PaymentStatus.REVIEW).count(),
                payments.stream().filter(p -> p.status() == PaymentStatus.UNMATCHED).count());
    }

    public void reset() {
        write(() -> {
            db.update("DELETE FROM payments");
            db.update("DELETE FROM dues");
            return null;
        });
    }

    private Payment payment(long id) {
        List<Payment> found = db.query("SELECT * FROM payments WHERE id = ?", PAYMENT, id);
        if (found.isEmpty()) throw new NoSuchElementException("No payment with id " + id);
        return found.get(0);
    }

    private void update(long id, PaymentStatus status, Long dueId, String reason) {
        db.update("UPDATE payments SET status = ?, due_id = ?, reason = ? WHERE id = ?", status.name(), dueId, reason, id);
    }

    private static String required(CSVRecord r, String column, int max) {
        String value = CsvImport.get(r, column);
        if (value.isEmpty()) throw new IllegalArgumentException(column + " is empty");
        if (value.length() > max) throw new IllegalArgumentException(column + " is too long");
        return value;
    }

    private static String cut(String s, int max) { return s.length() > max ? s.substring(0, max) : s; }

    private static LocalDate date(String raw) {
        try {
            return LocalDate.parse(raw);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("date '" + raw + "' must look like 2026-12-05");
        }
    }
}
