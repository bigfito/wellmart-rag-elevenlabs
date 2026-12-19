# 7A assignments to paste into new chats

**English** · [Español (México)](PROMPTS.es.md)

The coordinator runs P01–P04 and provides the ID, URL, browser profile, and model usage limits before distributing assignments. Replace the fields in brackets. Each assignment covers a full block. If fewer than three testers are available, reassign the same blocks in the order specified in PLAN.md, line 40. Run at most three assignments concurrently.

Use the java-developer skill for each block. Start a new chat, keep token use low, and respond promptly. Use the following root and supply the run ID, assigned URL, browser profile, and usage limit. The original Spanish prompts preserve the exact parameters and paths. Line references apply to the pre-translation files at d77cf20.

`E:\02 - programming\16 - mongodb-cluster`

## A · General conversation and sources

1. Read AGENTS.md, PLAN.md lines 50–58 and 81–102, and CASOS.md lines 14–29 in docs/pruebas-7a. Run only A01–A10 in order, without an identified customer, using the authorized live model. Leave services and code unchanged.
2. Check all three issues, exact citations on each turn, and RF-66 scrolling. Keep A01–A05 in the same conversation. Record blockers accurately.
3. Write only under target/pruebas-7a/[ID]/A/ as specified in README.md lines 13–26 in the same directory as the test plan. Report totals, the first failure, and sanitized evidence. Do not change Git or disclose secrets.

**Original prompt (Spanish)**

```markdown
Usa la skill java-developer. Prioriza ahorrar tokens, responde pronto y trabaja en un chat nuevo.
Raíz E:\02 - programming\16 - mongodb-cluster. Corrida [ID], [URL], perfil [A], límite de uso [LÍMITE].
1. Lee docs/pruebas-7a/AGENTS.md, PLAN.md líneas 50–58 y 81–102 y CASOS.md líneas 14–29 de esa carpeta. Ejecuta solo A01–A10 en orden, sin cliente, con el modelo real autorizado. No cambies servicios ni código.
2. Verifica las tres incidencias, citas exactas por turno y desplazamiento de RF-66. Conserva la conversación A01–A05. Registra bloqueos, sin simular éxitos.
3. Escribe solo en target/pruebas-7a/[ID]/A/ según docs/pruebas-7a/README.md líneas 13–26. Entrega totales, primer fallo y evidencias saneadas. Sin Git mutante ni secretos.
```

## B · Customer identification, orders, and customer memory

1. Read AGENTS.md, PLAN.md lines 50–58 and 81–102, and CASOS.md lines 31–46 in docs/pruebas-7a. Run only B01–B10 in order with Ana Solís in the authorized copy, using the live model and the reserved alternate customer.
2. Compare WM-0016 against the order details and policy. Verify isolation, dismissal, and one-time approval. If initial memory affects the trial, mark the affected cases blocked without deleting data. Report any exposure immediately.
3. Write only under target/pruebas-7a/[ID]/B/ as specified in README.md lines 13–26. Report totals, the first failure, and sanitized evidence. Leave code, Git, services, and credentials unchanged.

**Original prompt (Spanish)**

```markdown
Usa la skill java-developer. Prioriza ahorrar tokens, responde pronto y trabaja en un chat nuevo.
Raíz E:\02 - programming\16 - mongodb-cluster. Corrida [ID], [URL], perfil [B], cliente alternativo [RESERVADO], límite [LÍMITE].
1. Lee docs/pruebas-7a/AGENTS.md, PLAN.md líneas 50–58 y 81–102 y CASOS.md líneas 31–46 de esa carpeta. Ejecuta solo B01–B10 en orden, con Ana Solís en la copia autorizada y el modelo real.
2. Contrasta WM-0016 con el detalle y la política. Comprueba aislamiento, descarte y aprobación única. Si la memoria inicial contamina el ensayo, bloquea esos casos sin borrar datos. Avisa de inmediato si hay exposición.
3. Escribe solo en target/pruebas-7a/[ID]/B/ según docs/pruebas-7a/README.md líneas 13–26. Entrega totales, primer fallo y evidencia saneada. Sin alterar código, Git, servicios o credenciales.
```

## C · Catalogs and mobile devices

1. Read AGENTS.md, PLAN.md lines 50–58 and 81–102, and CASOS.md lines 48–60 in docs/pruebas-7a. Run only C01–C07. Use the actual catalogs, Bruno, and the records reserved for boundary tests.
2. Check all three modes, section anchors, 100-character names, and operation without JavaScript. Mark anything you cannot verify as blocked.
3. Write only under target/pruebas-7a/[ID]/C/ as specified in README.md lines 13–26. Report totals, the first failure, and sanitized evidence. Leave code, Git, services, and credentials unchanged.

**Original prompt (Spanish)**

```markdown
Usa la skill java-developer. Prioriza ahorrar tokens, responde pronto y trabaja en un chat nuevo.
Raíz E:\02 - programming\16 - mongodb-cluster. Corrida [ID], [URL], perfil [C], límite [LÍMITE].
1. Lee docs/pruebas-7a/AGENTS.md, PLAN.md líneas 50–58 y 81–102 y CASOS.md líneas 48–60 de esa carpeta. Ejecuta solo C01–C07. Usa los catálogos reales, Bruno y las fichas límite reservadas.
2. Comprueba los tres modos, las anclas de sección, nombres de 100 caracteres y el flujo sin JS. Registra como bloqueado lo que no puedas comprobar.
3. Escribe solo en target/pruebas-7a/[ID]/C/ según docs/pruebas-7a/README.md líneas 13–26. Entrega totales, primer fallo y evidencia saneada. Sin alterar código, Git, servicios o credenciales.
```

## S · Optional assignment if the coordinator reuses a subagent

1. Read AGENTS.md, PLAN.md lines 50–58 and 81–102, and CASOS.md lines 62–73 in docs/pruebas-7a. Use the isolated URL and assigned profiles. Run S01–S06 only after A, B, and C release their resources.
2. Coordinate the outage and recovery with the owner of the dedicated copy. The owner operates the service. If isolation or restricted access is missing, do not improvise credentials or modify the shared database. Keep sanitized evidence.
3. Update only target/pruebas-7a/[ID]/S/ as specified in README.md lines 13–26. Report totals, the first failure, outstanding items, and the final state of the copy. Leave Git and code unchanged.

**Original prompt (Spanish)**

```markdown
Usa la skill java-developer. Prioriza ahorrar tokens, responde pronto y trabaja en un chat nuevo.
Raíz E:\02 - programming\16 - mongodb-cluster. Corrida [ID], [URL AISLADA], perfiles [ASIGNADOS], límite [LÍMITE].
1. Lee docs/pruebas-7a/AGENTS.md, PLAN.md líneas 50–58 y 81–102 y CASOS.md líneas 62–73 de esa carpeta. Ejecuta S01–S06 solo después de la liberación de A, B y C.
2. Coordina la interrupción y restauración con el responsable de la copia exclusiva. Él maneja el servicio. Si faltan aislamiento o acceso restringido, no improvises credenciales ni alteres la base compartida. Conserva evidencia saneada.
3. Actualiza solo target/pruebas-7a/[ID]/S/ según docs/pruebas-7a/README.md líneas 13–26. Reporta totales, primer fallo, pendientes y estado final de la copia. Sin cambios de Git ni código.
```
