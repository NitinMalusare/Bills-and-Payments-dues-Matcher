package in.duesmatcher;

import in.duesmatcher.Model.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api")
public class ApiController {
    private final DuesService service;

    public ApiController(DuesService service) { this.service = service; }

    @GetMapping("/summary") public Summary summary() { return service.summary(); }

    @GetMapping("/dues") public List<Map<String, Object>> dues() {
        return service.dues().stream().map(d -> Map.<String, Object>of(
                "id", d.id(), "code", d.code(), "payerName", d.payerName(), "amount", d.amount(),
                "dueDate", d.dueDate(), "paid", d.paid(), "outstanding", d.outstanding(),
                "excess", d.excess(), "state", d.state())).toList();
    }

    @GetMapping("/payments") public List<Payment> payments() { return service.payments(); }

    @GetMapping("/reminders")
    public List<Reminder> reminders(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate today) {
        return service.reminders(today != null ? today : LocalDate.now(ZoneId.of("Asia/Kolkata")));
    }

    @PostMapping("/dues/import")
    public ImportResult importDues(@RequestParam("file") MultipartFile file) throws IOException {
        try (InputStream in = file.getInputStream()) { return service.importDues(in); }
    }

    @PostMapping("/payments/import")
    public ImportResult importStatement(@RequestParam("file") MultipartFile file) throws IOException {
        try (InputStream in = file.getInputStream()) { return service.importStatement(in); }
    }

    @PostMapping("/payments/{id}/match")
    public Payment match(@PathVariable long id, @RequestParam long dueId) { return service.confirm(id, dueId); }

    @PostMapping("/payments/{id}/ignore") public Payment ignore(@PathVariable long id) { return service.ignore(id); }

    @PostMapping("/payments/{id}/undo") public Payment undo(@PathVariable long id) { return service.undo(id); }

    @PostMapping("/reset") public void reset() { service.reset(); }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> badRequest(Exception e) { return Map.of("error", e.getMessage()); }

    @ExceptionHandler(NoSuchElementException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> notFound(Exception e) { return Map.of("error", e.getMessage()); }

    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> conflict(Exception e) { return Map.of("error", e.getMessage()); }
}
