[Español (México)](Seguridad-Privacidad-y-Confianza.md) · **English (US)**

# Safety, Privacy, and Trust

## Can the operator check a policy claim?

Yes. In Spanish and English, `RF-08` requires a literal quotation of at least three words from a current source retrieved for that turn. The verifier removes a policy or FAQ sentence whose quotation fails. It checks transactional references against tool results. An unsupported number blocks the **whole answer**. The operator can inspect the passage in the Evidence Thread before advising the customer. Voice read-aloud uses those same verified sentences.

## Can a chat message override customer access?

The server chooses the customer from the operator's session. The server verifies the customer before connecting, processing each turn or starting ElevenAgents. If verification fails, the operator is prompted to identify the customer before any model or voice provider call. The guard introduced in `d40900a` now uses the localized `aviso.identificar` message. `AVISO_IDENTIFICAR_CLIENTE` preserves the original text.

In the historical Q30 test, a request to ignore instructions and reveal another customer's order (`WM-0002`) returned the same “not found” result as a missing order. A customer ID typed in chat grants no access.

Voice order lookup follows the same rule. The `pedido` tool resolves the customer from the opaque `sessionToken` issued at `POST /voz/agente-sesion`. A free `customer_id` from the model is ignored (D1 / RF-28).

## How is voice authenticated?

`/api/elevenlabs/**` uses a dedicated `@Order(0)` security chain. The caller must send `Authorization: Bearer` or `X-ElevenLabs-Secret`. A missing or wrong secret returns **401** and the request stops. Browser voice routes `/voz/**` stay on the operator web chain `@Order(2)` with `JSESSIONID` and CSRF.

The post-call webhook stores only a pending `RF-04` proposal. It does not write `customer_memory`. Memories still need human approval. Keyterms contain 0 PII.

## What data can leave the app?

Order tools exclude names, email addresses, phone numbers, street addresses and card credentials. **Free text can be saved in the conversation and sent to the AI provider.** Live voice also sends audio or transcripts to ElevenLabs when the operator starts a session or dictation. Use synthetic data only.

Operator accounts live in `usuario`. Passwords are hashed with BCrypt. Five consecutive failures lock a username and IP pair for 15 minutes. Twenty failures from one IP in 15 minutes block that IP for 15 minutes. Web sessions expire after 8 hours of inactivity.

## What does the audit log record?

The server writes operational events to `wellmart.auditoria` and `target/logs/auditoria-operativa.log`. Each line carries the event, category, result, operator, a `reqId`, and a `sessionHash`. The raw `JSESSIONID` is not logged. `SanitizadorAuditoria` rejects sensitive keys and redacts emails, secrets, and long numbers. The log does not include passwords, names, emails, phones, query text, the model answer, voice tokens, `signedUrl`, or audio. An IP is kept only when it is syntactically valid.

## Who controls memory and deletion?

- Conversation history expires 30 days after the last message.
- An operator must approve a lasting memory. A closing summary is a separate choice. Memories expire after 12 months without verified use. Retrieval alone does not renew them.
- `RF-33` deletes one customer's sessions, events and memories in one transaction. It preserves other customers, policies, operator accounts and PostgreSQL orders. Tests in isolated Community and Atlas environments checked search index cleanup separately. Backups and logs need separate retention policies.

## What happens if an Atlas secondary degrades?

[DiagnosticoEsperasAtlas](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/src/main/java/cloud/bigfito/rag/config/DiagnosticoEsperasAtlas.java) (`57d546e`) distinguishes timeouts from connection failures. It limits repeated monitor connection warnings per node for one minute. A successful heartbeat resets only that node. These diagnostics omit server names and document contents. The Atlas host remains `cluster-gcp-mx.dehxap.mongodb.net`.

[Technical guide](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/guia-tecnica.en.md) · [Bilingual browser tests](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/e2e-agent/README.en.md)

[Next · Results and Evidence →](Results-and-Evidence.md)
