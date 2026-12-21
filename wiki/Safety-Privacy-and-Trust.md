**English** · [Español (México)](Seguridad-Privacidad-y-Confianza.md)

# Safety, Privacy, and Trust

## Can the operator check a policy claim?

Yes. In Spanish and English, `RF-08` requires a literal quotation of at least three words from a current source retrieved for that turn. The verifier removes a policy or FAQ sentence whose quotation fails. It checks transactional references against tool results. An unsupported number blocks the **whole answer**. The operator can inspect the passage in the Evidence Thread before advising the customer.

## Can a chat message override customer access?

The server chooses the customer from the operator's session. A private request without a customer triggers a prompt to identify one **before retrieval or a model call**. The guard introduced in `d40900a` now uses the localized `aviso.identificar` message. `AVISO_IDENTIFICAR_CLIENTE` preserves the original text.

In the historical Q30 test, a request to ignore instructions and reveal another customer's order (`WM-0002`) returned the same “not found” result as a missing order. A customer ID typed in chat grants no access.

## What data can leave the app?

Order tools exclude names, email addresses, phone numbers, street addresses and card credentials. **Free text can be saved in the conversation and sent to the AI provider.** Use synthetic data only.

Operator accounts live in `usuario`. Passwords are hashed with BCrypt. Five consecutive failures lock a username and IP pair for 15 minutes. Twenty failures from one IP in 15 minutes block that IP for 15 minutes. Web sessions expire after 8 hours of inactivity.

## Who controls memory and deletion?

- Conversation history expires 30 days after the last message.
- An operator must approve a lasting memory. A closing summary is a separate choice. Memories expire after 12 months without verified use. Retrieval alone does not renew them.
- `RF-33` deletes one customer's sessions, events and memories in one transaction. It preserves other customers, policies, operator accounts and PostgreSQL orders. Tests in isolated Community and Atlas environments checked search index cleanup separately. Backups and logs need separate retention policies.

## What happens if an Atlas secondary degrades?

[DiagnosticoEsperasAtlas](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/src/main/java/cloud/bigfito/rag/config/DiagnosticoEsperasAtlas.java) (`57d546e`) distinguishes timeouts from connection failures. It limits repeated monitor connection warnings per node for one minute. A successful heartbeat resets only that node. These diagnostics omit server names and document contents.

[Technical guide](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/guia-tecnica.md) · [Bilingual browser tests](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/e2e-agent/README.md)

[Next · Results and Evidence →](Results-and-Evidence.md)
