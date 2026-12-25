# Dues matcher

A small tool for someone who collects money by UPI (PG owner, clinic, shop, college office).
Upload who owes what and the payments received. It marks the clear matches, asks about the
doubtful ones, and drafts reminders for overdue dues. It never sends a message by itself.

**Status:** prototype for a job-application challenge. Not yet tried by a real user.

## Run
Needs JDK 17+ and Maven 3.9+, and internet for the first build.

    mvn test             # run the tests
    mvn spring-boot:run  # then open http://localhost:8080

Then upload `test-data/dues.csv` and `test-data/statement.csv`.
See `test-data/expected-results.md`.

## What has been checked
- Matching, CSV reading and the database logic were run against a real H2 database, using
  temporary stand-ins for the few Spring classes.
- The screen was viewed at phone width against a stand-in web server.
- **Not yet run:** the Spring Boot build, its web endpoints and `mvn test`, because the machine
  used to write this could not download Spring from Maven Central.

## Stack
Java 17, Spring Boot (web, JDBC), H2 database (SQL), Apache Commons CSV, plain HTML/CSS/JavaScript.

## File formats (UTF-8 CSV with a header row, dates as 2026-12-05)
- Dues: `code, payer_name, amount, due_date` required; `phone, description` optional.
- Payments: `date, amount, upi_ref` required; `payer_name, note, type, status` optional.
  `type` other than CREDIT and `status` other than SUCCESS are skipped. Leave them out only
  if the file holds nothing but successful money received.

Real bank and UPI app exports use different column names, so they need converting to this shape.
Adapting to the export your user really has is the first thing to change.

## Matching rules
| Situation | Result |
| --- | --- |
| Code in note, amount equal or less | Matched (less = part payment) |
| Code in note, amount more, or due already paid | Ask |
| Full name and exact amount, one person | Matched |
| Partial name, amount only, or several candidates | Ask |
| Nothing fits | Unmatched |

## API
`GET /api/summary | dues | payments | reminders?today=2026-12-25`
`POST /api/dues/import | payments/import` (multipart `file`)
`POST /api/payments/{id}/match?dueId= | ignore | undo`, `POST /api/reset`
Every POST needs the header `X-Dues-App: 1`.

## Limits
No login: it listens on this computer only. Data is stored unencrypted in `./data/`.
Use made-up or masked data in demos.
