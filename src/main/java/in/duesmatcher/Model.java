package in.duesmatcher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class Model {
    private Model() {}

    public enum PaymentStatus { MATCHED, REVIEW, UNMATCHED, IGNORED }

    /** A due together with the total of the payments matched to it. */
    public record Due(long id, String code, String payerName, String phone, String description,
                      BigDecimal amount, LocalDate dueDate, BigDecimal paid) {
        public BigDecimal outstanding() { return amount.subtract(paid).max(BigDecimal.ZERO); }
        public BigDecimal excess() { return paid.subtract(amount).max(BigDecimal.ZERO); }
        public String state() {
            if (outstanding().signum() == 0) return "PAID";
            return paid.signum() > 0 ? "PART_PAID" : "OPEN";
        }
    }

    public record Payment(long id, String upiRef, LocalDate paidOn, BigDecimal amount, String payerName,
                          String note, PaymentStatus status, Long dueId, String reason) {}

    public record ImportResult(int added, int skipped, List<String> messages) {}

    public record Reminder(long dueId, String payerName, BigDecimal outstanding, long daysOverdue,
                           String message, String whatsappLink) {}

    public record Summary(BigDecimal billed, BigDecimal collected, BigDecimal outstanding,
                          long needsReview, long unmatched) {}
}
