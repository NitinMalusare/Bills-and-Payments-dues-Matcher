# Bills and Payments Challenge: Nitin Malusare

**Dues matcher:** who has paid, who has not, and which payments need a second look.

**Live demo:** https://bills-and-payments-dues-matcher-5.onrender.com/
(free hosting, so the first load can take about a minute)

## The problem, in my words

When many people owe you money every month, knowing who has actually paid is harder than
it sounds. Some pay only half. Some pay in cash, others by UPI or card. After a month or two
the notebook or Excel sheet no longer gives a quick, clear answer.

I picked rent collection because two of the three people I spoke to described it, and it
comes back every month.

## Questions I asked (and the answers), and questions I'd still ask

| Person | What do you do? | What goes wrong? | How do you manage it now? |
| --- | --- | --- | --- |
| A friend (not family) | Owns a property with 50 rooms | Keeping track of monthly rent is confusing | Notebook |
| A PG owner (not family) | Rents rooms to students | Some pay half; cash, UPI and card are mixed; unclear after 1-2 months | Excel sheet |
| A family member | Rents out vehicles | Charges by the hour, so each amount has to be worked out | Calculator and WhatsApp |

Questions I'd still ask:

- How many tenants pay by UPI, card and cash?
- What happened the last time the rent got confusing, and was any money lost?
- How long does checking take each month?
- Do relatives pay for tenants? Do payments arrive with a useful note?
- Can your bank or UPI app export a list of payments? What does it look like?
- Would you use this? What would stop you?

## Assumptions I made

- The person can prepare two CSV files: who owes what, and payments received.
- Every payment has a unique reference. For cash, one can be typed in by hand.
- A wrong "paid" is worse than one extra question, so unclear payments are never auto-matched.
- Reminders are only drafted. A person decides whether to send them.
- One person uses the app at a time, with made-up data.
- Hourly vehicle charges are a different problem and are out of scope.

## What I built and how to run it

A web app built with Java 17, Spring Boot, an H2 (SQL) database and a plain HTML, CSS and
JavaScript screen. It is packaged with Docker and hosted on Render.

1. Upload who owes what, then the payments received.
2. Clear matches are marked paid, including part payments that quote a code.
3. Unclear payments appear under **Check these** to confirm or reject.
4. Overdue dues get a ready-to-send reminder.

| Situation | Result |
| --- | --- |
| Code in the note, amount equal or less | Matched (less means part paid) |
| Code in the note, amount more, or already paid | Asks you |
| Full name and exact amount, one person | Matched |
| Partial name, amount only, or several possible people | Asks you |
| Nothing fits | Unmatched |

To run it you need JDK 17+ and Maven 3.9+:

```
mvn test
mvn spring-boot:run
```

Open http://localhost:8080, upload `test-data/dues.csv` in box 1, then
`test-data/statement.csv` in box 2.

With Docker:

```
docker build -t dues-matcher .
docker run -p 127.0.0.1:8080:8080 dues-matcher
```

### Output samples

![Upload result and totals](Output%20Samples/img.png)
![Dues list](Output%20Samples/img_1.png)
![Reminders and matched payments](Output%20Samples/img_2.png)

## How I checked it works

- `mvn test`: 7 tests passed, 0 failures, on my Mac (25 December 2026).
- I uploaded the test files on my computer and on the hosted site.
- The screen showed what `test-data/expected-results.md` predicts:

| On screen | Result |
| --- | --- |
| Payments added / rows skipped | 8 / 4 |
| Billed | Rs 81,000 |
| Received | Rs 26,500 |
| Still owed | Rs 54,500 |
| To check | 4 |

The test data includes a failed payment, money going out, a repeated reference, an invalid
amount, a part payment, a relative paying and two tenants named Amit.

**Not checked:** the people I spoke to have not tried it, and it has not been used with a
real bank or UPI export.

## How I used AI tools

I used Claude to write the code, the test data, the first analysis of payment problems and
the first draft of this README. I ran the tests on my machine, uploaded the test files,
pushed the code to GitHub and deployed it on Render.

Hosting took several tries: the app first listened only on `localhost`, so Render could not
reach it. The version deployed here does not include the password protection, so it has no login.

## What I'd do next with more time

- Ask my friend and the PG owner to try it, and change it based on what they do.
- Add a button to record cash and card payments.
- Read the export format their bank or UPI app actually gives.
- Add a login and a permanent database before using any real data.
- Support rent reminders in Hindi and Marathi.

## Limits

- **No login.** Anyone who can reach the app can see, upload or clear data.
- The free host can lose uploaded data when it sleeps or restarts.
