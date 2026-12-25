package in.duesmatcher;

import in.duesmatcher.Model.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:test;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class FlowTest {
    @Autowired DuesService service;
    @Autowired MockMvc mvc;

    @BeforeEach
    void load() throws Exception {
        service.reset();
        try (InputStream in = Files.newInputStream(Path.of("test-data/dues.csv"))) {
            assertEquals(11, service.importDues(in).added());
        }
    }

    private ImportResult statement() throws Exception {
        try (InputStream in = Files.newInputStream(Path.of("test-data/statement.csv"))) {
            return service.importStatement(in);
        }
    }

    private Map<String, Payment> byRef() {
        return service.payments().stream().collect(Collectors.toMap(Payment::upiRef, p -> p));
    }

    private Due due(String code) {
        return service.dues().stream().filter(d -> d.code().equals(code)).findFirst().orElseThrow();
    }

    @Test
    void sampleStatementGivesExpectedResults() throws Exception {
        ImportResult result = statement();
        assertEquals(8, result.added());
        assertEquals(4, result.skipped()); // failed, debit, duplicate, bad amount
        var p = byRef();
        for (String ref : new String[]{"TEST0001", "TEST0002", "TEST0004", "TEST0005"}) {
            assertEquals(PaymentStatus.MATCHED, p.get(ref).status(), ref);
        }
        for (String ref : new String[]{"TEST0003", "TEST0006", "TEST0007"}) {
            assertEquals(PaymentStatus.REVIEW, p.get(ref).status(), ref);
        }
        assertEquals(PaymentStatus.UNMATCHED, p.get("TEST0010").status());
        assertEquals("PAID", due("PG105-NOV").state());
        assertEquals("OPEN", due("PG105-DEC").state());
        assertEquals("PART_PAID", due("PG106-DEC").state());
        assertEquals(0, due("PG106-DEC").outstanding().compareTo(new java.math.BigDecimal("5000")));
        Summary s = service.summary();
        assertEquals(0, s.collected().compareTo(new java.math.BigDecimal("26500")));
        assertEquals(3, s.needsReview());
        assertEquals(1, s.unmatched());
    }

    @Test
    void importingTheSameFileTwiceChangesNothing() throws Exception {
        statement();
        Summary before = service.summary();
        assertEquals(0, statement().added());
        assertEquals(before, service.summary());
    }

    @Test
    void confirmUndoAndIgnore() throws Exception {
        statement();
        long id = byRef().get("TEST0007").id();
        service.confirm(id, due("PG108-DEC").id());
        assertEquals("PAID", due("PG108-DEC").state());
        assertThrows(IllegalStateException.class, () -> service.confirm(id, due("PG109-DEC").id()));
        service.undo(id);
        assertEquals("OPEN", due("PG108-DEC").state());
        statement(); // a later upload must not redo what was undone
        assertEquals(PaymentStatus.REVIEW, byRef().get("TEST0007").status());
        service.ignore(id);
        assertEquals(PaymentStatus.IGNORED, byRef().get("TEST0007").status());
    }

    @Test
    void remindersSkipPaidFutureAndWaitingDues() throws Exception {
        statement();
        var names = service.reminders(LocalDate.of(2026, 12, 25)).stream().map(Reminder::payerName).toList();
        assertFalse(names.contains("Rahul Sharma"), "paid");
        assertFalse(names.contains("Vikram Rao"), "not due yet");
        assertFalse(names.contains("Deepak Singh"), "payment waiting to be checked");
        assertFalse(names.contains("Amit Kumar"), "one Amit may have paid");
        assertTrue(names.contains("Anjali Gupta"), "her payment failed");
    }

    @Test
    void codeDoesNotMatchInsideALongerCode() {
        assertFalse(Matcher.mentionsCode("rent A10", "A-1"));
        assertTrue(Matcher.mentionsCode("rent a 1 thanks", "A-1"));
    }

    @Test
    void missingColumnsAreRejected() {
        var in = new ByteArrayInputStream("name,amount\nx,1".getBytes(StandardCharsets.UTF_8));
        assertThrows(IllegalArgumentException.class, () -> service.importStatement(in));
    }

    @Test
    void postWithoutAppHeaderIsBlocked() throws Exception {
        mvc.perform(post("/api/reset")).andExpect(status().isForbidden());
        mvc.perform(post("/api/reset").header("X-Dues-App", "1")).andExpect(status().isOk());
    }
}
