# Plan 001 — MVP de incidentes: diseño técnico

Implementa `spec.md` de esta misma carpeta. Toda decisión aquí se somete a `docs/constitution.md`.

## 0. Cumplimiento de la constitución
| Principio | Cómo lo cumple este plan |
|---|---|
| 1. Simplicidad del stack | Solo los componentes que hoy lista AGENTS.md: Angular, Spring Boot, FastAPI, PostgreSQL+pgvector, Groq y sentence-transformers para los embeddings. Sin colas, sin caché externa, sin proveedores adicionales. |
| 2. Spec antes que código | Cada módulo, endpoint y test de este plan referencia el RF que implementa (sección 7). |
| 3. Separación lógica/interfaz | Controladores REST y routers FastAPI solo validan entrada y serializan salida; reglas de negocio en servicios de dominio, RAG en el servicio Python. |
| 4. Tests obligatorios | Sección 6: todo RF tiene al menos un test automatizado, con la IA simulada (RNF-9). |
| 5. Persistencia controlada | Un único historial de migraciones Flyway, incluida la extensión `vector` y la tabla de embeddings. |
| 6. Idioma | Identificadores, tablas y campos en inglés; documentación, mensajes de usuario y respuestas de la IA en español. |

## 1. Estructura de módulos

### 1.1 Frontend Angular (`frontend/`) — RF-1, RF-2, RF-6…RF-16
Solo presentación: ningún cálculo de estado ni regla de negocio; habilita o deshabilita acciones según lo que devuelve el backend. Tampoco cuenta, filtra ni ordena la lista recibida: indicadores, filtros y orden los resuelve el backend (RF-8, RF-15).
- `core/` — interceptor que añade el usuario activo a cada petición, manejo de errores, guardas de ruta según el rol del usuario activo (RF-1), servicio de configuración.
- `user-switcher/` — selector del usuario activo a partir de la lista que devuelve el backend (RF-1).
- `technicians/` — alta de técnico con selector de área (RF-2).
- `incidents/list/` — listado paginado con paginador, filtros que se envían al backend como parámetros de consulta (vista, prioridad, estado, pendientes, sin asignar, por revisar, abiertos, búsqueda) y aviso de lista vacía (RF-8). Pestañas Activos (por defecto), Finalizados y Todos (decisión D20). Los filtros se reflejan en la URL para que el Panel pueda abrir el listado ya filtrado. Indicadores de volumen recibidos del backend (RF-15).
- `incidents/detail/` — detalle, acciones de iniciar, analizar, resolver y cerrar sin solución y, solo para el supervisor y solo con la solución pendiente de revisión, los botones "Aprobar e indexar" y "Rechazar" (RF-9, RF-10, RF-11, RF-12, RF-13, RF-14).
- `incidents/create/` — formulario de registro con aviso de no escribir contraseñas (RF-3, RNF-4). Si el incidente queda pendiente, muestra el aviso específico de información insuficiente o el genérico, según el motivo que devuelve el backend; el texto lo compone la interfaz a partir del código, sin decidir nada.
- `incidents/classification/` — corrección manual y reintento de clasificación; si el reintento deja el incidente pendiente, avisa del motivo que devuelve el backend (RF-4, RF-6).
- `incidents/assignment/` — asignación y reasignación con lista de técnicos del área (RF-7).
- `dashboard/` — Panel del supervisor, ruta de entrada de ese rol y primera opción de su menú: indicadores de acción con enlace al listado filtrado, lista "Requiere atención", carga por técnico y distribución por prioridad con barras hechas en CSS; estados de carga, vacío y error con reintento (RF-16). La guarda de ruta lo reserva al supervisor (RF-1).
- `shared/` — catálogos recibidos del backend (RF-5), componentes de estado y prioridad, tarjeta de indicador (`app-stat-card`) reutilizada por Incidentes y Panel.

### 1.2 Backend Spring Boot (`backend/`) — dueño de las reglas de negocio
Capas por módulo: `controller` (entrada/salida REST) → `dto` (contratos de petición/respuesta) → `service` (reglas de negocio, casos de uso) → `model` (entidades, enums, máquina de estados) → `repository` (persistencia). No todos los módulos usan las cinco capas: un módulo sin persistencia ni reglas propias (p. ej. `catalog`) solo tiene `model`, `controller` y `dto` (decisión D14).
- `users` — lista de usuarios para el selector, resolución del usuario activo a partir de la cabecera `X-User-Id`, comprobación de rol antes de cada caso de uso, alta de técnicos con área obligatoria y consulta de técnicos por área (RF-1, RF-2, RF-7). Sin framework de seguridad: es una comprobación de dominio, no autenticación.
- `catalog` — enums de tipo, prioridad y área en `model`; controlador y DTO de `GET /api/catalogs` en `controller`/`dto`; fuente de verdad de los catálogos (RF-5).
- `incidents.model` — entidad `Incident`, `IncidentStateMachine` con las transiciones de la sección 4, reglas de pertenencia de área, longitud mínima de solución (RF-3, RF-6, RF-7, RF-10, RF-12, RF-14).
- `incidents.service` — casos de uso: registrar, reclasificar, corregir, asignar, listar paginado y filtrado, iniciar, analizar, resolver, cerrar, aprobar o rechazar la solución (RF-3, RF-4, RF-6…RF-14).
- `incidents.service` (indicadores) — `IncidentKpiService` calcula los indicadores de volumen según el rol del usuario activo (RF-15) y `IncidentSummaryService` el resumen del Panel: conteos de acción, alertas con su motivo y horas de espera, carga por técnico y distribución por prioridad (RF-16). Los conteos se hacen con consultas de agregación en `incidents.repository`, no cargando la tabla en memoria; la hora de referencia sale de un `Clock` inyectado para poder fijarla en los tests.
- `incidents.model` (umbrales) — `WaitThresholds` con las horas por prioridad, leídas de `application.properties` (`incidents.wait-thresholds.high=4h`, `medium=24h`, `low=72h`) mediante `@ConfigurationProperties` (RF-16).
- `incidents.controller` — controladores REST (sección 3.1).
- `incidents.dto` — contratos de petición y respuesta de esos controladores (sección 3.1).
- `incidents.repository` — persistencia de `Incident` e `IncidentEvent` sobre PostgreSQL; consultas paginadas con `Pageable` de Spring Data y filtros combinables mediante `Specification` (ambos ya incluidos en Spring Data JPA, sin dependencias nuevas), y consultas de conteo agrupado para RF-15 y RF-16.
- `ai` — cliente HTTP del servicio Python con sus tiempos límite; traduce fallos a un resultado de dominio, nunca lanza al controlador (RF-4, RF-11, RF-13, RNF-1, RNF-2, RNF-8).
- `audit` — registro de eventos de cada acción (RNF-6).
- `shared` — errores de negocio, respuesta de error homogénea, configuración.

### 1.3 Servicio de IA FastAPI (`Python/`) — dueño de embeddings y RAG
Capas por responsabilidad, análogas a las del backend (decisión D15): `api` → `schemas` → `services` → `repositories` / `clients`. Un módulo solo existe cuando la tarea que lo necesita lo crea.
- `api/` — routers `classifications`, `analyses`, `embeddings`, `health` (equivalen a los controladores): validan el cuerpo y delegan.
- `schemas/` — modelos Pydantic de petición y respuesta, incluido el `Catalog` recibido (equivalen a los DTO).
- `services/classification_service.py` — construcción del prompt y validación contra el catálogo recibido; si Groq indica que no hay información suficiente, lo trata como error 422 sin exigir valores de catálogo (RF-4).
- `services/retrieval_service.py` — embedding de la consulta, búsqueda de los 3 vecinos más cercanos con umbral, exclusión del propio incidente y de los no indexados (RF-11, RF-13).
- `services/recommendation_service.py` — prompt RAG con casos similares, recomendación general si no hay casos, validación de que haya al menos un paso con texto (RF-11).
- `services/prompting.py` — delimitación del texto de usuario como dato, no como instrucción (RNF-5).
- `clients/groq_client.py` y `clients/embedder.py` — clientes de lo externo; el embedder carga una sola vez al arrancar el modelo `paraphrase-multilingual-MiniLM-L12-v2` de sentence-transformers y lo reutiliza en cada petición.
- `repositories/embedding_repository.py` — única pieza que escribe y consulta `incident_embeddings`; `db/` aloja la conexión a PostgreSQL que usa. Ambos se crean con T-26.
- `core/` — configuración, claves por variable de entorno (RNF-3), errores tipados.

### 1.4 Migraciones (`backend/src/main/resources/db/migration`) — RF-2, RF-3, RF-13
Un único historial Flyway, ejecutado por Spring Boot al arrancar. `V1__initial_schema.sql` crea la extensión `vector` y las cuatro tablas con sus restricciones e índices; los datos de ejemplo y los cambios posteriores van en migraciones siguientes. El servicio Python no crea ni altera esquema (principio 5).

Las enmiendas RF-8 (paginación), RF-15 y RF-16 **no cambian el esquema**: usan columnas que ya existen (`status`, `priority`, `classification_status`, `assigned_to`, `indexed`, `created_at`, `assigned_at`, `closed_at`). Solo se añadiría una migración con un índice sobre `created_at` si el orden del listado se volviera lento con datos reales.

La enmienda de revisión de soluciones (RF-13, decisión D23) **sí cambia el esquema**: la migración `V4__solution_review.sql` añade la columna `knowledge_status` a `incidents`, convierte los incidentes ya resueltos (los indexados pasan a `INDEXED` y el resto de resueltos a `PENDING_REVIEW`), añade las restricciones de la sección 2 y amplía la lista de acciones de `incident_events` si esa columna tiene restricción.

## 2. Modelo de datos y relaciones

### users — RF-1, RF-2
`id` PK · `username` VARCHAR(50) único · `full_name` VARCHAR(120) · `role` (SUPERVISOR, TECHNICIAN) · `area` (nulo para supervisores) · `created_at`. Sin contraseña: el MVP no autentica (RF-1).
Restricción: `role = 'TECHNICIAN'` exige `area NOT NULL`; `role = 'SUPERVISOR'` exige `area NULL` (RF-2).

### incidents — RF-3…RF-14
`id` PK · `title` VARCHAR(150) · `description` TEXT · `status` (REGISTERED, ASSIGNED, IN_PROGRESS, RESOLVED, CLOSED_WITHOUT_SOLUTION) · `classification_status` (PENDING, AI_CLASSIFIED, MANUALLY_CORRECTED) · `type` (BUG, PERFORMANCE, ACCESS, HARDWARE, NETWORK, CONFIGURATION) · `priority` (HIGH, MEDIUM, LOW) · `area` (INFRASTRUCTURE, APPLICATIONS, DATABASE, SECURITY, USER_SUPPORT) · `created_by` FK users · `assigned_to` FK users nulo · `solution` TEXT nulo · `closure_reason` (DUPLICATE, NOT_REPRODUCIBLE, DISCARDED) nulo · `indexed` BOOLEAN (se conserva, siempre coherente con `knowledge_status`) · `knowledge_status` (PENDING_REVIEW, INDEXED, REJECTED; nulo mientras el incidente no esté Resuelto) · `analysis_started_at` nulo · `created_at`, `assigned_at`, `started_at`, `closed_at` · `version` para bloqueo optimista.

Restricciones que hacen cumplir la spec en la propia base de datos:
- `classification_status = 'PENDING'` ⇒ `type`, `priority` y `area` nulos; en caso contrario, los tres no nulos (RF-4, RF-8).
- `status IN ('ASSIGNED','IN_PROGRESS')` ⇒ `assigned_to` no nulo; `status = 'REGISTERED'` ⇒ `assigned_to` nulo (RF-7, RF-6).
- `status = 'RESOLVED'` ⇒ `solution` no nula con al menos 30 caracteres y `closed_at` no nulo (RF-12).
- `status = 'CLOSED_WITHOUT_SOLUTION'` ⇒ `closure_reason` no nulo y `closed_at` no nulo (RF-14).
- `status = 'RESOLVED'` ⇒ `knowledge_status` no nulo; en cualquier otro estado, nulo (RF-13).
- `indexed = true` ⇔ `knowledge_status = 'INDEXED'` (RF-13).

Índices: `status`, `priority`, `area`, `assigned_to`, `classification_status`, `knowledge_status` (RF-8, RF-13).

### incident_events — RNF-6
`id` PK · `incident_id` FK incidents · `action` (CREATED, AI_CLASSIFIED, CLASSIFICATION_FAILED, CLASSIFICATION_RETRIED, MANUALLY_CLASSIFIED, ASSIGNED, REASSIGNED, UNASSIGNED_BY_AREA_CHANGE, STARTED, ANALYSIS_REQUESTED, ANALYSIS_FAILED, RESOLVED, CLOSED_WITHOUT_SOLUTION, INDEXED, INDEXING_FAILED, SOLUTION_REJECTED) · `performed_by` FK users nulo cuando actúa el sistema · `performed_at` · `detail` JSONB nulo.

### incident_embeddings — RF-11, RF-13
`incident_id` PK y FK a incidents en cascada · `embedding` vector(384) · `model_name` · `indexed_at`. Índice HNSW con distancia coseno. Solo el servicio Python lee y escribe esta tabla.

### Relaciones
- `users` 1—N `incidents` por `created_by` (RF-3) y 1—N por `assigned_to` (RF-7).
- `incidents` 1—N `incident_events` (RNF-6).
- `incidents` 1—0..1 `incident_embeddings`: solo los resueltos e indexados tienen fila (RF-13).
- No hay tabla de catálogos: son enums en el backend (decisión D4).

## 3. Contratos

### 3.1 API REST Spring Boot ↔ Angular
| Método y ruta | RF |
|---|---|
| `GET /api/users` (lista para el selector de usuario activo) | RF-1 |
| `POST /api/technicians` | RF-2 |
| `GET /api/technicians?area=` | RF-7 |
| `GET /api/catalogs` | RF-5 |
| `POST /api/incidents` | RF-3, RF-4 |
| `GET /api/incidents?page=&size=&priority=&status=&classification=&unassigned=&pendingReview=&open=&q=&view=` (paginado) | RF-8 |
| `GET /api/incidents/kpis` (indicadores de volumen según el rol) | RF-15 |
| `GET /api/incidents/summary` (resumen del Panel, solo supervisor) | RF-16 |
| `GET /api/incidents/{id}` | RF-9 |
| `POST /api/incidents/{id}/classification/retry` | RF-4 |
| `PATCH /api/incidents/{id}/classification` | RF-6 |
| `PUT /api/incidents/{id}/assignment` | RF-7 |
| `POST /api/incidents/{id}/start` | RF-10 |
| `POST /api/incidents/{id}/analysis` | RF-11 |
| `POST /api/incidents/{id}/resolution` | RF-12 |
| `POST /api/incidents/{id}/closure` | RF-14 |
| `POST /api/incidents/{id}/solution/approval` (aprobar e indexar, solo supervisor) | RF-13 |
| `POST /api/incidents/{id}/solution/rejection` (rechazar, solo supervisor) | RF-13 |

Toda petición que actúe sobre incidentes lleva la cabecera `X-User-Id` con el usuario activo (RF-1).

Errores homogéneos: `{ "errorCode": "...", "message": "<en español>" }`. 400 si falta o no existe el usuario activo, 403 cuando el rol no permite la acción o el incidente no es del técnico (RF-1, RF-9, RF-16), 409 para transición inválida o conflicto de versión (RF-7, RF-10, RF-12), 422 para validación (RF-3, RF-12, RF-14) y para parámetros de listado inválidos, como `size` fuera de 1…100 o una página negativa (RF-8).

**Listado paginado — RF-8.** `page` empieza en 0 (por defecto 0) y `size` vale 20 por defecto, con máximo 100. El orden por defecto es `created_at` descendente y, en caso de empate, `id` descendente, para que la paginación sea estable; la única excepción es la del técnico en la vista Activos (ver más abajo). `classification=PENDING` filtra los pendientes, `unassigned=true` los Registrados ya clasificados, `pendingReview=true` los Resueltos con la solución pendiente de revisión (sustituye al antiguo `unindexed`, decisión D23), `open=true` los que no están Resueltos ni Cerrados (la misma regla de "abierto" que usan los indicadores) y `q` busca sin distinguir mayúsculas en el título o el código. La respuesta conserva los campos actuales y añade los de paginación:
```json
{ "incidents": [ { "id": 42, "code": "INC-0042", "...": "..." } ],
  "empty": false, "message": null,
  "page": 0, "size": 20, "totalElements": 57, "totalPages": 3 }
```
Una página fuera de rango devuelve `incidents: []`, `empty: true` y los totales reales. No se expone el `Page` de Spring tal cual: el DTO es propio para no atar el contrato al framework.

**Motivo del pendiente en el registro — RF-3, RF-4.** La respuesta de `POST /api/incidents` añade `pendingReason`: `null` si el incidente quedó clasificado, `INSUFFICIENT_INFORMATION` si la IA contestó 422 con ese código, y `AI_FAILED` para cualquier otro fallo (plazo agotado, 503, respuesta inválida). Solo viaja en esa respuesta y en la del reintento: no se guarda ni cambia el esquema, y el detalle (`GET /api/incidents/{id}`) y el listado no lo incluyen. La interfaz traduce el código al texto en español ("La descripción no tiene detalle suficiente para clasificarlo" o el aviso genérico de pendiente).

*Enmienda — motivo en el reintento (RF-4).* `POST /api/incidents/{id}/classification/retry` devuelve el detalle del incidente con un campo adicional `pendingReason`, con los mismos valores y reglas que en el registro: `null` si quedó clasificado, `INSUFFICIENT_INFORMATION` si la IA contestó 422 con ese código y `AI_FAILED` para cualquier otro fallo. El resto de la respuesta no cambia, así que el reintento sigue siendo un 200 con el incidente pendiente; la interfaz usa `pendingReason` para avisar al supervisor en lugar de no mostrar nada.

**Vistas del listado — RF-8.** `view` admite `ACTIVE` (Registrado, Asignado, En progreso), `FINISHED` (Resuelto, Cerrado sin solución) y `ALL`. Si falta, la API no filtra por vista (equivale a `ALL`), y un valor distinto devuelve 422. Se combina con los demás filtros antes de paginar; una combinación contradictoria (`view=ACTIVE&status=RESOLVED`) devuelve una lista vacía. `open=true` se conserva porque lo usa el indicador "Alta prioridad" del Panel.

La interfaz pide `view=ACTIVE` cuando no se indica otra. Si la URL trae filtros sin `view`, elige la vista que contiene sus resultados: `FINISHED` para `pendingReview=true` o `status` `RESOLVED` o `CLOSED_WITHOUT_SOLUTION`, y `ACTIVE` en el resto. Así los enlaces del Panel abren la pestaña correcta. En la URL de la pantalla se omite `view` cuando coincide con la que se deduciría, pero a la API se envía siempre.

**Orden del técnico — RF-8.** Cuando el usuario activo es técnico y `view=ACTIVE`, el orden es prioridad (`HIGH`, `MEDIUM`, `LOW`, y al final sin prioridad), después `created_at` ascendente y después `id` ascendente. La prioridad se guarda como texto, así que el orden se expresa de forma explícita (`CASE`) y no alfabética.

**Revisión de la solución — RF-13.** Al resolver, el incidente queda con `knowledge_status = PENDING_REVIEW` y el backend **no** llama al servicio de IA. `POST .../solution/approval` (solo supervisor) pide la indexación al servicio de IA: si responde bien pasa a `INDEXED`, pone `indexed = true` y registra el evento `INDEXED` con el supervisor; si la IA falla, sigue en `PENDING_REVIEW`, registra `INDEXING_FAILED` y devuelve el incidente sin cambios para poder aprobar de nuevo (la operación es idempotente). `POST .../solution/rejection` (solo supervisor) pasa a `REJECTED` y registra `SOLUTION_REJECTED`. Ambas devuelven 403 a un técnico y 409 si el incidente no está Resuelto o su solución ya no está pendiente de revisión. El detalle del incidente incluye `knowledgeStatus`; el listado no.

**Indicadores de volumen — RF-15.** `GET /api/incidents/kpis` responde según el rol del usuario activo:
```json
supervisor { "role": "SUPERVISOR",
             "open": 12, "openLast7Days": 3, "inProgress": 5, "inProgressHighPriority": 2,
             "resolvedThisMonth": 8, "pendingClassification": 1 }
técnico    { "role": "TECHNICIAN", "toStart": 2, "inProgress": 3, "resolvedThisMonth": 4 }
```
"Resueltos este mes" usa `closed_at` con `status = RESOLVED` y el mes en curso según el reloj del servidor.

**Resumen del Panel — RF-16.** `GET /api/incidents/summary`, 403 para técnicos:
```json
{ "generatedAt": "2026-11-24T10:15:00Z",
  "actionCounts": { "unassigned": 4, "highPriorityOpen": 2, "pendingClassification": 1, "pendingReview": 1 },
  "attention": { "total": 7, "items": [
      { "id": 42, "code": "INC-0042", "title": "Reporte no carga", "priority": "HIGH",
        "reason": "UNASSIGNED", "waitingHours": 5 },
      { "id": 44, "code": "INC-0044", "title": "Impresora", "priority": null,
        "reason": "PENDING_CLASSIFICATION", "waitingHours": 1 } ] },
  "technicianLoad": [ { "technicianId": 7, "fullName": "Marta Ruiz", "area": "APPLICATIONS", "activeIncidents": 2 } ],
  "priorityDistribution": { "HIGH": 2, "MEDIUM": 5, "LOW": 3 } }
```
`reason` es `PENDING_CLASSIFICATION`, `UNASSIGNED` o `NOT_STARTED`; `items` tiene como máximo 5 elementos, ya ordenados por el backend, y `total` cuenta todas las alertas. Los textos visibles ("Sin asignar · 5 h") los compone la interfaz a partir de `reason` y `waitingHours`, igual que hoy traduce los enums de estado.

### 3.2 Contrato Spring Boot → FastAPI
Spring Boot es siempre el cliente; **FastAPI nunca llama al backend**, así que no hay dependencia circular ni devolución asíncrona de la clasificación. Todas las respuestas de error usan `{"error_code": "...", "detail": "..."}`.

**a) `POST /ai/v1/classifications` — RF-4, RNF-1, RNF-5**
```json
petición  { "incident_id": 42, "title": "...", "description": "...",
            "catalog": { "types": ["BUG", "..."], "priorities": ["HIGH", "..."], "areas": ["APPLICATIONS", "..."] } }
200       { "type": "BUG", "priority": "HIGH", "area": "APPLICATIONS", "model": "...", "elapsed_ms": 1840 }
422       { "error_code": "INVALID_CLASSIFICATION", "detail": "valor fuera de catálogo" }
503       { "error_code": "AI_UNAVAILABLE", "detail": "..." }
```
Tiempo límite del cliente: 10 s (RNF-1). Cualquier 4xx, 5xx o agotamiento del plazo ⇒ el incidente queda `PENDING` (RF-3).

*Enmienda — información insuficiente (RF-3, RF-4).* Groq responde un JSON con `sufficient_information` (booleano) además de `type`, `priority` y `area`. Si es `false`, los tres valores pueden venir nulos y Python **no** los valida contra el catálogo; contesta:
```json
422       { "error_code": "INSUFFICIENT_INFORMATION", "detail": "el texto no permite clasificar el incidente" }
```
Si falta `sufficient_information` o no es booleano, la respuesta no es válida (`INVALID_CLASSIFICATION`). Si es `true`, se valida como hasta ahora: los tres valores deben ser del catálogo. El prompt pide expresamente responder `false` ante texto sin sentido en lugar de inventar valores.

**b) `POST /ai/v1/analyses` — RF-11, RNF-2, RNF-5**
```json
petición  { "incident_id": 42, "title": "...", "description": "...", "type": "BUG",
            "priority": "HIGH", "area": "APPLICATIONS", "top_k": 3, "min_score": 0.75 }
200       { "grounded": true,
            "steps": ["Revisar ...", "Comprobar ..."],
            "references": [ { "incident_id": 7, "title": "...", "score": 0.83 } ],
            "model": "...", "elapsed_ms": 9120 }
200       { "grounded": false, "steps": ["..."], "references": [], "model": "...", "elapsed_ms": 4100 }
422       { "error_code": "INVALID_RECOMMENDATION", "detail": "sin pasos con texto" }
503       { "error_code": "AI_UNAVAILABLE", "detail": "..." }
```
Tiempo límite: 30 s (RNF-2). `grounded: false` es el caso "sin similares" (RF-11), no un error. La búsqueda excluye el propio incidente, los no resueltos y los no indexados (RF-13).

El servicio Python genera el embedding del incidente actual, lo usa para buscar en pgvector y envía a Groq **el texto** de los casos recuperados con sus soluciones. Los vectores nunca salen del servicio Python ni llegan al modelo de lenguaje.

**c) `POST /ai/v1/embeddings` — RF-13**
```json
petición  { "incident_id": 42, "title": "...", "description": "...", "solution": "...", "type": "BUG", "area": "APPLICATIONS" }
200       { "indexed": true, "model": "...", "dimensions": 384 }
503       { "error_code": "AI_UNAVAILABLE", "detail": "..." }
```
Idempotente: reescribe la fila si ya existe, así aprobar de nuevo tras un fallo es seguro. Spring Boot solo llama a este endpoint cuando el supervisor aprueba la solución; si falla, el incidente sigue Resuelto y pendiente de revisión (RF-13, RNF-8).

**d) `GET /ai/v1/health`** — comprobación de arranque.

### 3.3 Reglas transversales del contrato
- JSON UTF-8; todos los textos para el usuario en español (RNF-7).
- Cabecera `X-Request-Id` propagada desde el backend para correlacionar trazas (RNF-6).
- Cabecera `X-Service-Token` con clave compartida por variable de entorno; la clave de Groq vive solo en el servicio Python (RNF-3).
- El servicio Python jamás recibe datos de cuentas de usuario (RNF-4) y delimita el texto recibido como dato (RNF-5).

## 4. Máquina de estados (RF-3, RF-6, RF-7, RF-10, RF-12, RF-13, RF-14)
```
REGISTERED --asignar(técnico del área, incidente clasificado)--> ASSIGNED
ASSIGNED --iniciar(técnico asignado)--> IN_PROGRESS
ASSIGNED|IN_PROGRESS --reasignar(supervisor)--> ASSIGNED
ASSIGNED|IN_PROGRESS --cambio de área que excluye al técnico--> REGISTERED (sin técnico)
IN_PROGRESS --resolver(solución >= 30 caracteres)--> RESOLVED (solución PENDING_REVIEW, sin indexar)
ASSIGNED|IN_PROGRESS --cerrar sin solución(motivo)--> CLOSED_WITHOUT_SOLUTION
RESOLVED y CLOSED_WITHOUT_SOLUTION son finales.
solución de RESOLVED: PENDING_REVIEW --aprobar(supervisor, indexación correcta)--> INDEXED
solución de RESOLVED: PENDING_REVIEW --rechazar(supervisor)--> REJECTED
INDEXED y REJECTED son finales (RF-13).
```
Toda transición pasa por `IncidentStateMachine`; los controladores no deciden (principio 3). La revisión de la solución es un estado propio (`knowledge_status`), no un estado del incidente, y sus transiciones las valida la misma máquina.

## 5. Decisiones técnicas justificadas

| # | Decisión | Por qué | Alternativa descartada |
|---|---|---|---|
| D1 | Clasificación **síncrona** en el alta, con plazo de 10 s en el cliente HTTP de Spring Boot (RF-3, RNF-1) | El supervisor ve el resultado en la misma pantalla y no hace falta infraestructura adicional | Clasificación en segundo plano con cola o hilos: exige componentes fuera del stack (principio 1) y complica los tests |
| D2 | El servicio Python es el **único dueño** de `incident_embeddings`; el backend nunca consulta vectores (RF-11, RF-13) | Lo exige AGENTS.md y mantiene el RAG en un solo sitio (principio 3) | Búsqueda vectorial con SQL nativo desde Spring Boot: duplicaría la lógica de similitud en dos servicios |
| D3 | **Un solo historial de migraciones** Flyway desde Spring Boot, incluida `CREATE EXTENSION vector` y la tabla de embeddings (principio 5) | Un único orden de cambios sobre un único esquema, reproducible al arrancar | Alembic en el servicio Python: dos historiales sobre la misma base, con riesgo de orden incompatible |
| D4 | Catálogos como **enums en el backend**, expuestos por `GET /api/catalogs` y enviados en cada petición de clasificación (RF-5) | Una sola fuente de verdad; el servicio Python valida contra lo que recibe, sin duplicar listas | Tablas de catálogo en base de datos (innecesario: son fijos) y listas duplicadas en Python (divergencia silenciosa) |
| D5 | Embeddings con **sentence-transformers** y el modelo `paraphrase-multilingual-MiniLM-L12-v2` (384 dimensiones) dentro de FastAPI (RF-13) | Groq no ofrece embeddings; el modelo es multilingüe, entiende bien el español de los incidentes, corre en CPU y no añade proveedor de pago ni saca más texto fuera | API de embeddings externa: proveedor nuevo, coste por uso y más datos a terceros. Modelos solo en inglés (`all-MiniLM-L6-v2`): más ligeros, pero encuentran bastantes menos casos con texto en español |
| D6 | **Angular** como frontend separado, con Spring Boot sirviendo solo la API (aprobado explícitamente por el usuario) | Es la tecnología elegida para la interfaz; deja la separación interfaz/lógica muy marcada (principio 3) | Plantillas Thymeleaf en el propio backend: un solo despliegue y sin stack nuevo, pero descartada por decisión del usuario |
| D7 | **Sin autenticación**: el usuario activo se elige en el frontend y viaja en la cabecera `X-User-Id`; el backend resuelve ese usuario y aplica las reglas de rol y de área como reglas de dominio (RF-1) | Decisión explícita del usuario para el MVP: mantiene intactas todas las reglas de rol sin implementar seguridad, y deja el sistema listo para añadir autenticación real después sin tocar los casos de uso | Sesión con cookie y Spring Security, y JWT: ambas descartadas por el usuario por tratarse de un MVP; añadían gestión de credenciales, caducidad y renovación sin aportar nada a lo que se quiere demostrar |
| D8 | **Bloqueo optimista** con columna `version` en incidents (casos límite de concurrencia) | Resuelve la doble asignación y la resolución tardía del técnico anterior devolviendo 409, sin bloquear filas | Bloqueo pesimista: contención innecesaria para un volumen bajo |
| D9 | Marca `analysis_started_at` con caducidad igual al plazo de análisis para impedir análisis simultáneos (RF-11) | Sobrevive a reinicios y no depende de memoria del proceso | Candado en memoria: se pierde al reiniciar y falla si algún día hay más de una instancia |
| D10 | Respuestas de Groq en **JSON estructurado**, validadas en Python antes de contestar (RF-4, RF-11) | Permite rechazar valores fuera de catálogo y recomendaciones vacías antes de que lleguen al usuario | Interpretar texto libre: no verificable y frágil ante cambios del modelo |
| D11 | Fallos de IA traducidos a **resultados de dominio**, nunca a excepciones que suban al controlador (RNF-8) | Garantiza que un incidente o una solución nunca se pierdan por un fallo externo | Propagar la excepción: convertiría un fallo de Groq en un error 500 y en pérdida de datos del formulario |
| D12 | Tests de integración contra la **instalación local de PostgreSQL+pgvector**, en una base de datos separada de la de desarrollo (por ejemplo `ti_incidentes_test`), con la conexión por variables de entorno y limpieza de datos en cada prueba (principio 4) | Es el único modo de probar de verdad las restricciones, las migraciones y la búsqueda vectorial, y no añade ninguna dependencia nueva al entorno del desarrollador | Base en memoria H2: no soporta pgvector ni los tipos usados. Docker o Testcontainers: descartados porque el MVP no debe depender de contenedores, y Testcontainers sería además una librería nueva |
| D13 | El servicio Python **no llama nunca** al backend (sección 3.2) | Evita dependencia circular y deja un solo sentido de comunicación, más fácil de simular en tests | Devolución asíncrona de la clasificación desde Python hacia Spring Boot, como se planteó en la idea inicial: obliga a exponer un endpoint de retorno y a gestionar reintentos |
| D14 | Paquetes del backend Spring Boot organizados por módulo con capas **`controller` / `dto` / `service` / `model` / `repository`** (sección 1.2), en vez de las capas `web` (controlador+DTO) y `domain` (entidades+enums) que fijaba la versión anterior de este plan | Decisión explícita del usuario tras revisar la implementación de T-03: separa controlador y DTO en paquetes propios y nombra en inglés la capa de entidades (`model`) y la de persistencia (`repository`), siguiendo la convención habitual de Spring Boot | Capas `web`/`domain` de la versión anterior de este plan: agrupaban controlador y DTO en un mismo paquete y usaban `domain` para entidades y máquina de estados; se descartan por decisión explícita del usuario, no por un defecto técnico |
| D15 | Servicio Python organizado en capas **`api` / `schemas` / `services` / `repositories` / `clients` / `core` / `db`** (sección 1.3), en vez de `api` / `domain` / `infrastructure` | Decisión explícita del usuario: es la estructura más reconocible en FastAPI y paralela a la del backend (D14), de modo que ambos servicios se explican con el mismo vocabulario | `domain`/`infrastructure` (estilo hexagonal): exigía mover los puertos al dominio para ser coherente y era más difícil de justificar para este tamaño de servicio |
| D16 | **Indicadores y resumen del Panel calculados en el backend** con consultas de agregación (RF-15, RF-16), que sustituyen a `buildKpis` y `buildTechnicianKpis` del frontend | Hoy los KPI se cuentan en el navegador sobre la lista recibida: es lógica de negocio en la interfaz (principio 3), "Resueltos este mes" sale mal porque el listado no trae la fecha de resolución, depende del reloj del navegador y dejaría de cuadrar en cuanto el listado se pagine | Mantener el cálculo en Angular: más rápido de escribir, pero incorrecto con paginación y contrario a AGENTS.md |
| D17 | **Paginación por desplazamiento** (`page`/`size`) con `Pageable` y filtros combinables con `Specification`, ambos de Spring Data JPA, y todos los filtros aplicados en el servidor (RF-8) | Ya está en el stack (principio 1), es lo que entiende el paginador de la interfaz y con el volumen del MVP no hay problemas de rendimiento. Filtrar en el servidor es obligatorio: filtrar en el navegador solo buscaría dentro de la página visible | Paginación por cursor: más robusta ante altas concurrentes, pero innecesaria para este volumen. Mantener el filtro por estado y la búsqueda en el navegador: daría resultados incompletos |
| D18 | Barras del Panel hechas **solo con CSS**, sin librería de gráficos (RF-16) | AGENTS.md exige confirmar cualquier dependencia nueva; dos distribuciones simples no la justifican | Chart.js, ngx-charts u otra librería: dependencia nueva para dos gráficos de barras |
| D19 | **Umbrales de espera en configuración** (`@ConfigurationProperties`) y reloj inyectado (`Clock`) (RF-16) | Se ajustan sin recompilar y los tests fijan la hora para comprobar "N horas" de forma determinista | Constantes en el código: cambiar un umbral exigiría desplegar. Columna o tabla de SLA: cambio de esquema para tres números |
| D20 | **Vistas del listado como parámetro `view`** resuelto en el backend, con `ACTIVE` por defecto solo en la interfaz (RF-8) | Los estados que forman cada vista se deciden en un único sitio, la paginación y los totales salen bien y la API sigue siendo compatible con quien no envía `view` | Filtrar en Angular: solo afectaría a la página visible. Permitir varios valores en `status`: deja en la interfaz la regla de qué es "finalizado" |
| D21 | **Orden del técnico** por prioridad y antigüedad calculado en la consulta, solo en la vista Activos (RF-8) | Lo urgente y antiguo queda primero sin cambiar el esquema ni el listado del supervisor | Ordenar en Angular: solo ordenaría la página visible. Columna numérica de prioridad: exigiría una migración |
| D22 | **La IA puede declarar información insuficiente** mediante `sufficient_information` en el JSON de Groq, y el servicio Python lo traduce al error 422 `INSUFFICIENT_INFORMATION`; el backend lo trata como cualquier clasificación rechazada (incidente pendiente) y solo añade el motivo en la respuesta del registro y en la del reintento de clasificación (RF-3, RF-4) | Hoy el modelo está obligado a elegir valores del catálogo, así que ante texto sin sentido ("qqqq") inventa una clasificación válida que nadie revisa. Reutiliza el camino de "pendiente" que ya existe y no cambia el esquema ni añade dependencias | Longitud mínima o detección de texto sin sentido con expresiones regulares en el backend: no detecta cadenas largas sin significado y falla con acentos, siglas e idiomas (la longitud mínima y máxima se trata aparte, duda abierta de la spec). Guardar el motivo en base de datos: exigiría migración para un dato que solo se muestra una vez |
| D23 | **Revisión del supervisor antes de indexar**: al resolver, la solución queda en `knowledge_status = PENDING_REVIEW` y solo entra al histórico (índice vectorial) cuando el supervisor la aprueba; también puede rechazarla (RF-13, RF-16) | Lo que escribe el técnico viaja luego a Groq como contexto de otros incidentes: sin revisión, una solución errónea o malintencionada contaminaría las recomendaciones. Con tres estados el supervisor puede rechazar, el Panel cuenta solo lo pendiente y un fallo de indexación se resuelve volviendo a aprobar | Seguir indexando al resolver: sin control de calidad. Reutilizar solo `indexed`: no permite rechazar, así que las soluciones descartadas se acumularían para siempre en la lista de revisión, y mezcla "sin revisar" con "falló la indexación". Un estado propio para el fallo de indexación: innecesario, ya queda en la auditoría |

## 6. Estrategia de test

**Backend — `./mvnw test`**
1. Dominio, sin infraestructura: todas las transiciones válidas e inválidas de la máquina de estados (RF-3, RF-7, RF-10, RF-12, RF-14); pertenencia de área en la asignación (RF-7); longitud mínima de solución (RF-12); reglas de corrección manual y retirada de asignación por cambio de área (RF-6).
2. Servicios con **cliente de IA simulado** (RNF-9): plazo agotado ⇒ incidente pendiente (RF-3, RNF-1); `INSUFFICIENT_INFORMATION` ⇒ pendiente con `pendingReason` correspondiente y cualquier otro fallo ⇒ `AI_FAILED`, sin perder el incidente (RF-3, RF-4); clasificación fuera de catálogo ⇒ pendiente (RF-4); reintento exitoso ⇒ clasificado con `pendingReason` nulo; reintento con `INSUFFICIENT_INFORMATION` ⇒ sigue pendiente con ese motivo y cualquier otro fallo ⇒ `AI_FAILED` (RF-4); resolver ⇒ solución `PENDING_REVIEW` sin llamar a la IA; aprobar ⇒ `INDEXED` e `indexed = true`; aprobar con la IA caída ⇒ sigue `PENDING_REVIEW`, el incidente sigue Resuelto y se puede aprobar de nuevo; rechazar ⇒ `REJECTED` (RF-13, RNF-8); segundo análisis rechazado mientras hay uno en curso (RF-11).
3. Web con MockMvc, sobre el usuario activo de la cabecera: petición sin `X-User-Id` ⇒ 400 (RF-1); matriz de rol y endpoint (RF-1); técnico que abre un incidente ajeno ⇒ 403 (RF-9); supervisor que intenta analizar ⇒ 403 (RF-11); asignación a técnico de otra área ⇒ 409 con motivo (RF-7); técnico que aprueba o rechaza una solución ⇒ 403 y aprobar o rechazar una solución ya decidida ⇒ 409 (RF-13).
4. Persistencia contra PostgreSQL real: migraciones aplicadas, restricciones que rechazan estados imposibles (RF-4, RF-7, RF-12, RF-14), filtros del listado por rol y prioridad y exclusión de pendientes (RF-8), conflicto de versión en asignación concurrente (casos límite); migración V4 con los incidentes resueltos ya existentes y restricciones de `knowledge_status` (RF-13).
5. Contrato del cliente de IA contra un servidor HTTP simulado: 200, 422, 503 y plazo agotado para los tres endpoints de la sección 3.2.
6. Listado paginado contra PostgreSQL real (RF-8): tamaño por defecto y máximo, orden estable, totales correctos, página fuera de rango vacía, `size` inválido ⇒ 422, cada filtro y su combinación, y el técnico que pagina solo sus incidentes. Además: cada valor de `view` y su combinación con otros filtros, `view` inválido ⇒ 422, y el orden del técnico en Activos (prioridad y antigüedad, también entre páginas) sin alterar el del supervisor ni el de las otras vistas.
7. Indicadores y Panel con `Clock` fijo (RF-15, RF-16): cada conteo con incidentes sembrados, "Resueltos este mes" por fecha de resolución (incluido el creado el mes anterior), indicadores del técnico limitados a los suyos, umbrales por prioridad (justo por debajo y por encima), orden y límite de 5 de "Requiere atención" con su total, técnico con carga 0, pendientes fuera de la distribución por prioridad y técnico que pide el resumen ⇒ 403.

**Servicio de IA — `pytest`**
1. Validación de catálogo y parseo de la respuesta de Groq, con cliente de Groq simulado (RF-4). `sufficient_information: false` ⇒ 422 `INSUFFICIENT_INFORMATION` aunque los valores vengan nulos o fuera de catálogo; campo ausente o no booleano ⇒ `INVALID_CLASSIFICATION`.
2. Validación de la recomendación: sin pasos con texto ⇒ 422 (RF-11).
3. Construcción del prompt: el texto de usuario aparece delimitado y con la instrucción de no obedecer lo que contenga (RNF-5); no se incluye ningún dato de cuenta (RNF-4).
4. Recuperación contra PostgreSQL+pgvector con datos sembrados y embeddings deterministas simulados: devuelve como mucho 3 casos, descarta los que no superan el umbral, excluye el propio incidente, los no resueltos y los no indexados (RF-11, RF-13).
5. API con el cliente de pruebas de FastAPI: forma exacta de las respuestas y de los errores de los tres endpoints; `/embeddings` aplicado dos veces deja una sola fila (RF-13).
6. Las soluciones históricas recuperadas viajan al prompt de la recomendación delimitadas como datos, con la instrucción de no obedecerlas (RNF-5, RF-13).

**Frontend Angular — pruebas unitarias del propio framework**
Guardas de ruta por rol (RF-1), filtro de prioridad (RF-8) y visibilidad de acciones según estado y rol, incluida la ausencia de "Analizar con IA" para el supervisor (RF-9, RF-11). Además: el paginador y los filtros generan los parámetros de consulta correctos y leen los de la URL (RF-8); los indicadores pintan lo recibido sin recalcular (RF-15); el Panel muestra sus estados de carga, vacío ("Todo al día") y error, y cada indicador de acción navega al listado con su filtro (RF-16); la guarda impide al técnico entrar al Panel (RF-1, RF-16). El diálogo de registro muestra el aviso de información insuficiente, el genérico de pendiente o la clasificación según `pendingReason` (RF-3). El detalle hace lo mismo tras reintentar la clasificación: aviso específico, aviso genérico o ninguno si quedó clasificado (RF-4). Sobre las vistas (RF-8): Activos por defecto, cambio de pestaña (vuelve a la primera página y quita un estado ajeno), opciones de estado de cada pestaña, "Limpiar filtros" vuelve a Activos y "Soluciones por revisar" abre Finalizados. Además: los botones "Aprobar e indexar" y "Rechazar" solo los ve el supervisor y solo con la solución pendiente de revisión, y aparece un aviso cuando la aprobación falla (RF-13).

**Manual, en la demostración (criterios de la sección 8 de la spec)**
Flujo completo de punta a punta y los tres caminos de error de la IA. Además, un guion aparte, ejecutado a mano y nunca en la suite, que llama a Groq de verdad para comprobar que sigue respondiendo en el formato esperado (RNF-9).

Regla de cierre: ninguna tarea se da por terminada con `./mvnw test` o `pytest` en rojo (principio 4).

## 7. Matriz de cobertura RF → diseño
| RF | Módulos | Contrato | Tests |
|---|---|---|---|
| RF-1 Usuario activo y roles | `users`, `core/` y `user-switcher/` Angular | `GET /api/users`, cabecera `X-User-Id` | Backend 3, Angular |
| RF-2 Alta de técnicos | `users`, `technicians/` | `POST /api/technicians` | Backend 1, 4 |
| RF-3 Registro síncrono | `incidents.service`, `ai` | `POST /api/incidents` → `/ai/v1/classifications` | Backend 1, 2, 5 |
| RF-4 Clasificación con IA | `ai`, `services/classification_service.py` | `/ai/v1/classifications` | Backend 2, 5; IA 1 |
| RF-5 Catálogos | `catalog`, `shared/` | `GET /api/catalogs` | Backend 1; IA 1 |
| RF-6 Corrección manual | `incidents.model`, `incidents/classification/` | `PATCH .../classification` | Backend 1, 4 |
| RF-7 Asignación y reasignación | `incidents.model`, `users`, `incidents/assignment/` | `PUT .../assignment`, `GET /api/technicians?area=` | Backend 1, 3, 4 |
| RF-8 Listado, filtrado y paginación | `incidents.service`, `incidents.repository`, `incidents/list/` | `GET /api/incidents?page=&size=&…` | Backend 4, 6; Angular |
| RF-9 Detalle | `incidents.controller`, `incidents/detail/` | `GET /api/incidents/{id}` | Backend 3; Angular |
| RF-10 Inicio del trabajo | `incidents.model` | `POST .../start` | Backend 1 |
| RF-11 Analizar con IA | `ai`, `services/retrieval_service.py`, `services/recommendation_service.py` | `/ai/v1/analyses` | Backend 2, 3, 5; IA 2, 4, 5 |
| RF-12 Resolución | `incidents.model` | `POST .../resolution` | Backend 1, 4 |
| RF-13 Histórico y revisión de soluciones | `incidents.service`, `ai`, `repositories/embedding_repository.py`, `incidents/detail/` | `/ai/v1/embeddings`, `POST .../solution/approval`, `POST .../solution/rejection` | Backend 2, 3, 4, 5; IA 4, 5, 6; Angular |
| RF-14 Cierre sin solución | `incidents.model` | `POST .../closure` | Backend 1, 4 |
| RF-15 Indicadores de volumen | `IncidentKpiService`, `incidents.repository`, `incidents/list/` | `GET /api/incidents/kpis` | Backend 7; Angular |
| RF-16 Panel del supervisor | `IncidentSummaryService`, `WaitThresholds`, `users`, `dashboard/` | `GET /api/incidents/summary` | Backend 3, 7; Angular |

## 8. Orden de implementación sugerido
1. Migraciones y modelo de datos (RF-2, RF-3, RF-13) · 2. Usuarios, selector de usuario activo y reglas de rol (RF-1) · 3. Alta de técnicos y catálogos (RF-2, RF-5) · 4. Registro con IA simulada y máquina de estados (RF-3, RF-6, RF-7, RF-10, RF-12, RF-14) · 5. Servicio Python de clasificación (RF-4) · 6. Indexación y recuperación (RF-13, RF-11) · 7. Frontend Angular (RF-8, RF-9 y el resto de pantallas) · 8. Enmiendas: paginación y filtros en el servidor (RF-8), indicadores en el backend (RF-15) y Panel del supervisor (RF-16), primero el backend y después la interfaz · 9. Enmienda de vistas del listado y orden del técnico (RF-8), primero el backend · 10. Enmienda de revisión de soluciones (RF-13), primero migración y backend · 11. Demostración de punta a punta.

## 9. Riesgos y pendientes
- **Deuda consciente:** sin autenticación, cualquiera que llegue a la API puede actuar como otro usuario cambiando la cabecera `X-User-Id`. Es aceptable para un MVP local de demostración, pero añadir autenticación real es el primer paso antes de exponer el sistema a usuarios reales.
- **Requisito previo del entorno:** la instalación local de PostgreSQL debe tener la extensión `pgvector` disponible y habilitada, y una base de datos de test creada aparte de la de desarrollo. Sin eso fallan las migraciones y todas las pruebas de búsqueda vectorial.
- El umbral de parecido (0,75 propuesto) se calibra con datos reales; hasta entonces puede dar demasiados o ningún caso similar (duda abierta de la spec).
- La dimensión 384 queda atada a `paraphrase-multilingual-MiniLM-L12-v2`: cambiar de modelo obliga a una migración y a reindexar todo el histórico (principio 5).
- El modelo se descarga la primera vez que arranca el servicio (unos 470 MB) y esa primera ejecución tarda notablemente más. Conviene fijar la versión del modelo y de sentence-transformers para que todos usen el mismo y los vectores sean comparables.
- Con el histórico vacío, las primeras demostraciones darán siempre recomendación general; conviene resolver varios incidentes antes de enseñar el RAG.
- Las dudas menores de la sección 9 de la spec siguen abiertas, salvo el orden y la paginación del listado, ya resueltos, y no bloquean este plan.
- **Cambio de contrato del listado:** al paginar, `GET /api/incidents` deja de devolver todos los incidentes. El frontend debe actualizarse a la vez (T-52); entre tanto solo vería la primera página. Las pruebas existentes del listado (T-11, T-12) deben seguir pasando con la página por defecto.
- **Código que desaparece del frontend:** `buildKpis`, `buildTechnicianKpis` y `filterIncidents` de `incident.util.ts` se sustituyen por los datos del backend (D16, D17).
- **Calidad de la descripción:** declarar "información insuficiente" depende del criterio del modelo, que puede equivocarse en ambos sentidos (clasificar ruido o rechazar un texto breve pero válido); por eso el supervisor siempre puede clasificar a mano o reintentar. La longitud mínima y máxima de título y descripción no forman parte de esta enmienda y siguen abiertas en la spec.
- Los umbrales de espera de RF-16 (4 h, 24 h, 72 h) son una propuesta inicial; se ajustan por configuración tras ver datos reales.
- Paginación por desplazamiento: si se crean incidentes mientras alguien recorre las páginas, uno puede repetirse o saltarse entre páginas. Aceptado para el MVP (caso límite de la spec).
- **Cambio de contrato por la revisión de soluciones:** `index/retry` y el filtro `unindexed` desaparecen y `actionCounts.unindexed` pasa a `pendingReview`; backend y frontend deben actualizarse a la vez (T-68, T-70, T-72, T-73). Los tests de T-32 y T-33 se reescriben.
- **Soluciones ya indexadas:** la migración V4 las deja como `INDEXED` (se asumen aprobadas) y las resueltas sin indexar como `PENDING_REVIEW`.
- **La revisión no elimina el riesgo de inyección:** el supervisor aprueba lo que lee, y un texto malicioso puede parecer razonable; por eso las soluciones recuperadas siguen enviándose delimitadas como datos (RNF-5, T-71).
- **Cola de revisión larga:** si los técnicos resuelven más de lo que el supervisor revisa, el histórico crece despacio y la recomendación será general más a menudo; el Panel muestra lo pendiente para evitarlo.
- AGENTS.md ya recoge Angular, el modelo local de embeddings y la ausencia de autenticación, así que el stack de este plan es el aprobado (principio 1).
