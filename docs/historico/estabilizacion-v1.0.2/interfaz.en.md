# UI stabilization · v1.0.2

[Español (México)](interfaz.md) · **English (US)**

Chromium 159.0.8154.6, isolated local application. Functional checks passed 84/84 with no horizontal page overflow. We recorded 0 JS errors, 0 HTTP error responses (excluding the favicon), and 0 requests blocked by isolation.

We used independent sessions. Timings include Playwright interactions and navigation. Tables may scroll internally. The test excludes the paid model, the connection, and response evaluation. It uses the synthetic reference customer with orders and runs a full-text search for «devoluciones» in both catalogs.

| Width (px) | JS | Test case | Result | Overflow (px) | Time (ms) |
|---:|---|---|---|---:|---:|
| 1440 | Yes | Protected access | Pass | 0 | 401 |
| 1440 | Yes | Session and five filters | Pass | 0 | 852 |
| 1440 | Yes | Number validation and error color | Pass | 0 | 109 |
| 1440 | Yes | Identification with contact details collapsed | Pass | 0 | 325 |
| 1440 | Yes | Expand contact details | Pass | 0 | 45 |
| 1440 | Yes | Order count and list | Pass | 0 | 177 |
| 1440 | Yes | Order details | Pass | 0 | 188 |
| 1440 | Yes | History with a customer selected | Pass | 0 | 84 |
| 1440 | Yes | FAQs · list | Pass | 0 | 130 |
| 1440 | Yes | FAQs · full-text search | Pass | 0 | 266 |
| 1440 | Yes | FAQs · details | Pass | 0 | 148 |
| 1440 | Yes | FAQs · return with search criteria preserved | Pass | 0 | 164 |
| 1440 | Yes | Policies · list | Pass | 0 | 130 |
| 1440 | Yes | Policies · full-text search | Pass | 0 | 696 |
| 1440 | Yes | Policies · details | Pass | 0 | 147 |
| 1440 | Yes | Policies · return with search criteria preserved | Pass | 0 | 179 |
| 1440 | Yes | Keep customer selected | Pass | 0 | 174 |
| 1440 | Yes | Clear customer selection | Pass | 0 | 169 |
| 1440 | Yes | Orders with no customer selected | Pass | 0 | 62 |
| 1440 | Yes | Sign out | Pass | 0 | 142 |
| 1440 | Yes | Access blocked after sign-out | Pass | 0 | 72 |
| 1440 | No | Protected access | Pass | 0 | 88 |
| 1440 | No | Session and five filters | Pass | 0 | 426 |
| 1440 | No | Number validation and error color | Pass | 0 | 241 |
| 1440 | No | Identification with contact details collapsed | Pass | 0 | 177 |
| 1440 | No | Expand contact details | Pass | 0 | 44 |
| 1440 | No | Order count and list | Pass | 0 | 175 |
| 1440 | No | Order details | Pass | 0 | 165 |
| 1440 | No | History with a customer selected | Pass | 0 | 68 |
| 1440 | No | FAQs · list | Pass | 0 | 97 |
| 1440 | No | FAQs · full-text search | Pass | 0 | 240 |
| 1440 | No | FAQs · details | Pass | 0 | 140 |
| 1440 | No | FAQs · return with search criteria preserved | Pass | 0 | 128 |
| 1440 | No | Policies · list | Pass | 0 | 94 |
| 1440 | No | Policies · full-text search | Pass | 0 | 268 |
| 1440 | No | Policies · details | Pass | 0 | 138 |
| 1440 | No | Policies · return with search criteria preserved | Pass | 0 | 159 |
| 1440 | No | Keep customer selected | Pass | 0 | 123 |
| 1440 | No | Clear customer selection | Pass | 0 | 163 |
| 1440 | No | Orders with no customer selected | Pass | 0 | 60 |
| 1440 | No | Sign out | Pass | 0 | 117 |
| 1440 | No | Access blocked after sign-out | Pass | 0 | 41 |
| 320 | Yes | Protected access | Pass | 0 | 112 |
| 320 | Yes | Session and five filters | Pass | 0 | 401 |
| 320 | Yes | Number validation and error color | Pass | 0 | 136 |
| 320 | Yes | Identification with contact details collapsed | Pass | 0 | 194 |
| 320 | Yes | Expand contact details | Pass | 0 | 45 |
| 320 | Yes | Order count and list | Pass | 0 | 147 |
| 320 | Yes | Order details | Pass | 0 | 151 |
| 320 | Yes | History with a customer selected | Pass | 0 | 65 |
| 320 | Yes | FAQs · list | Pass | 0 | 103 |
| 320 | Yes | FAQs · full-text search | Pass | 0 | 237 |
| 320 | Yes | FAQs · details | Pass | 0 | 153 |
| 320 | Yes | FAQs · return with search criteria preserved | Pass | 0 | 129 |
| 320 | Yes | Policies · list | Pass | 0 | 87 |
| 320 | Yes | Policies · full-text search | Pass | 0 | 256 |
| 320 | Yes | Policies · details | Pass | 0 | 146 |
| 320 | Yes | Policies · return with search criteria preserved | Pass | 0 | 143 |
| 320 | Yes | Keep customer selected | Pass | 0 | 146 |
| 320 | Yes | Clear customer selection | Pass | 0 | 158 |
| 320 | Yes | Orders with no customer selected | Pass | 0 | 61 |
| 320 | Yes | Sign out | Pass | 0 | 151 |
| 320 | Yes | Access blocked after sign-out | Pass | 0 | 61 |
| 320 | No | Protected access | Pass | 0 | 87 |
| 320 | No | Session and five filters | Pass | 0 | 384 |
| 320 | No | Number validation and error color | Pass | 0 | 211 |
| 320 | No | Identification with contact details collapsed | Pass | 0 | 166 |
| 320 | No | Expand contact details | Pass | 0 | 40 |
| 320 | No | Order count and list | Pass | 0 | 136 |
| 320 | No | Order details | Pass | 0 | 124 |
| 320 | No | History with a customer selected | Pass | 0 | 66 |
| 320 | No | FAQs · list | Pass | 0 | 94 |
| 320 | No | FAQs · full-text search | Pass | 0 | 272 |
| 320 | No | FAQs · details | Pass | 0 | 133 |
| 320 | No | FAQs · return with search criteria preserved | Pass | 0 | 150 |
| 320 | No | Policies · list | Pass | 0 | 108 |
| 320 | No | Policies · full-text search | Pass | 0 | 255 |
| 320 | No | Policies · details | Pass | 0 | 142 |
| 320 | No | Policies · return with search criteria preserved | Pass | 0 | 164 |
| 320 | No | Keep customer selected | Pass | 0 | 125 |
| 320 | No | Clear customer selection | Pass | 0 | 145 |
| 320 | No | Orders with no customer selected | Pass | 0 | 64 |
| 320 | No | Sign out | Pass | 0 | 133 |
| 320 | No | Access blocked after sign-out | Pass | 0 | 38 |
