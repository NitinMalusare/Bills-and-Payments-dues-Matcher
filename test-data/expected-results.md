# Expected results for dev-testing

All names, phone numbers and references are made up. Load `dues.csv`, then `statement.csv`.
Upload summary: 8 added, 4 skipped.

| Ref | Case | Expected |
| --- | --- | --- |
| TEST0001 | Code in note, exact amount | Matched to PG101-DEC |
| TEST0002 | No note, full name and amount | Matched to PG102-DEC |
| TEST0003 | "AMIT" could be two tenants | To check, no suggestion |
| TEST0004 | Same person owes two months | Matched to the older one, PG105-NOV |
| TEST0005 | Half the rent, code in note | Matched; PG106-DEC part paid, 5,000 left |
| TEST0006 | Paid more than owed | To check, suggests PG107-DEC |
| TEST0007 | Paid by a relative | To check, suggests PG108-DEC |
| Row 9 | Failed payment | Skipped |
| Row 10 | Money going out | Skipped |
| TEST0010 | Stranger | No match |
| Row 12 | Same reference twice | Skipped |
| TEST0011 | Amount is "abc" | Skipped with a message |

Totals: billed 81,000; received 26,500; still owed 54,500; to check 4.

Reminders as on 25 Dec 2026: Sneha Reddy (December), Mohammed Irfan, Anjali Gupta.
(PG110-DEC is not due yet. Dues that may already be paid are held back.)

## Try by hand
1. Confirm TEST0007 for PG108-DEC: it shows Paid.
2. Undo it, then upload `statement.csv` again: it stays in "Check these" and no totals double.
3. Upload `dues.csv` again: all 11 rows are skipped.
4. Press "Clear all data" and start over.
