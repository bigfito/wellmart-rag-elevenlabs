# Data integrity and permissions

[Español (México)](datos.md) · **English (US)**

At revision `d4242f7`, we compared each file in `knowledge-base/fuentes/` with the PDF of the same name in `src/main/resources/` by extracting text with PDFium, applying Unicode NFC normalization, and removing spaces. All 60 pairs matched across all 102 pages. The five FAQ documents contain 87 questions across 37 pages. The 55 policies contain 227 sections across 65 pages.

The RF-47 check takes two snapshots of the same disposable instance. It compares SHA-256 hashes for each collection and table, including timestamp fields. For MongoDB, it uses Extended JSON and sorts by identifier. For PostgreSQL, it sorts rows as JSONB using the C collation, the Mexico City time zone, and a repeatable read transaction. It rejects comparisons across instances. It prints no customer data or credentials.

The permissions check compares declared privileges with effective grants. It makes no write attempts. It verifies that the test database is absent before and after the run without instrumenting RF-47 itself.

### RF-47 comparison on December 14, 2026

The two snapshots from the same containers are byte-for-byte identical. The hashes of the data, indexes, and validators we compared remained unchanged. The disposable database `wellmart_prueba` was absent both before and after the run.

| Check | Results before and after the run |
|---|---|
| MongoDB | Six collections and 318 documents. 87 FAQs (85 active), 227 sections (215 active), four operators, and zero sessions, events, or customer memory records. |
| MongoDB indexes | 14 explicitly defined regular indexes, six validators, and seven queryable search indexes in the READY state. |
| MongoDB roles | `wellmart_app`, `wellmart_alta`, and `wellmart_pruebas` match the assignments in script 07. |
| PostgreSQL | 5,773 rows in 12 tables, 30 valid indexes, and 50 rules with no violations. The reference date was 2026-12-14 in both snapshots. |
| PostgreSQL permissions | Transactions for `wellmart_copilot` are read-only by default. The role has SELECT on six views, no direct SELECT on the 12 tables, and no INSERT, UPDATE, DELETE, or TRUNCATE privileges on any of these 18 objects. |

Both control snapshots share the SHA-256 hash `4624d5721fcb1c968302af332a6ec3c67a6939e7a8178523a3eba07bd7641797`, which includes the pseudonymized instance identity. Use this hash to compare the two snapshots from this run. Expect a different overall hash in other containers.
