package in.duesmatcher;

import in.duesmatcher.Model.Due;
import in.duesmatcher.Model.Payment;
import in.duesmatcher.Model.PaymentStatus;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Decides which due a payment belongs to. Pure logic, no database.
 * Rule of thumb: match automatically only when there is one sensible answer,
 * otherwise ask a person. A wrong "paid" is worse than one more item to check.
 */
public final class Matcher {
    private Matcher() {}

    public record Decision(PaymentStatus status, Long dueId, String reason) {}

    private enum NameMatch { NONE, WEAK, STRONG }

    public static Decision decide(Payment p, List<Due> dues) {
        String note = p.note() == null ? "" : p.note();
        List<Due> byCode = dues.stream().filter(d -> mentionsCode(note, d.code())).toList();
        if (byCode.size() > 1) return review(null, "Note mentions more than one code");
        if (byCode.size() == 1) return decideByCode(p, byCode.get(0));

        List<Due> open = dues.stream().filter(d -> d.outstanding().signum() > 0).toList();
        List<Due> sameAmount = open.stream().filter(d -> d.outstanding().compareTo(p.amount()) == 0).toList();
        List<Due> strong = sameAmount.stream().filter(d -> compare(p.payerName(), d.payerName()) == NameMatch.STRONG).toList();

        if (!strong.isEmpty()) {
            if (strong.size() == 1) return matched(strong.get(0), "Full name and exact amount");
            Due oldest = strong.stream().min(Comparator.comparing(Due::dueDate).thenComparing(Due::id)).orElseThrow();
            boolean onePerson = oldest.phone() != null && !oldest.phone().isBlank()
                    && strong.stream().allMatch(d -> oldest.phone().equals(d.phone()));
            return onePerson
                    ? matched(oldest, "Same person owes this amount more than once; applied to the oldest")
                    : review(oldest, "Several people with this name owe this amount");
        }

        List<Due> weak = sameAmount.stream().filter(d -> compare(p.payerName(), d.payerName()) == NameMatch.WEAK).toList();
        if (weak.size() == 1) return review(weak.get(0), "Amount matches but the name only partly matches");
        if (weak.size() > 1) return review(null, "Amount and part of the name fit several dues");

        List<Due> nameOnly = open.stream().filter(d -> compare(p.payerName(), d.payerName()) == NameMatch.STRONG).toList();
        if (!nameOnly.isEmpty()) {
            return review(nameOnly.size() == 1 ? nameOnly.get(0) : null, "Name matches but the amount is different");
        }
        if (sameAmount.size() == 1) return review(sameAmount.get(0), "Only the amount matches; maybe paid by someone else");
        if (sameAmount.size() > 1) return review(null, "Only the amount matches, and several dues have it");
        return new Decision(PaymentStatus.UNMATCHED, null, "No due has this code, name or amount");
    }

    private static Decision decideByCode(Payment p, Due d) {
        if (d.outstanding().signum() == 0) return review(d, "Code belongs to a due that is already paid");
        int cmp = p.amount().compareTo(d.outstanding());
        if (cmp == 0) return matched(d, "Code in note and exact amount");
        if (cmp < 0) return matched(d, "Code in note; part payment");
        return review(d, "Code in note but the amount is more than what is owed");
    }

    /** True if the note contains the code, ignoring case and separators, without matching A1 inside A10. */
    static boolean mentionsCode(String note, String code) {
        String[] parts = Arrays.stream(code.split("[^A-Za-z0-9]+|(?<=[A-Za-z])(?=\\d)|(?<=\\d)(?=[A-Za-z])"))
                .filter(s -> !s.isEmpty()).map(Pattern::quote).toArray(String[]::new);
        if (parts.length == 0) return false;
        String regex = "(?<![A-Za-z0-9])" + String.join("[^A-Za-z0-9]*", parts) + "(?![A-Za-z0-9])";
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(note).find();
    }

    private static NameMatch compare(String a, String b) {
        Set<String> x = tokens(a), y = tokens(b);
        if (x.isEmpty() || y.isEmpty()) return NameMatch.NONE;
        Set<String> common = new HashSet<>(x);
        common.retainAll(y);
        if (x.equals(y) || common.stream().filter(t -> t.length() > 1).count() >= 2) return NameMatch.STRONG;
        return common.stream().anyMatch(t -> t.length() > 1) ? NameMatch.WEAK : NameMatch.NONE;
    }

    private static Set<String> tokens(String name) {
        if (name == null) return Set.of();
        Set<String> out = new HashSet<>();
        for (String t : name.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{M}]+")) {
            if (!t.isEmpty() && !Set.of("mr", "mrs", "ms", "shri", "smt", "dr").contains(t)) out.add(t);
        }
        return out;
    }

    private static Decision matched(Due d, String why) { return new Decision(PaymentStatus.MATCHED, d.id(), why); }

    private static Decision review(Due d, String why) {
        return new Decision(PaymentStatus.REVIEW, d == null ? null : d.id(), why);
    }
}
