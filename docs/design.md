# Design

How the connector is built, and why. Every step in full detail is in [flows.md](flows.md).

## 1. The problem

A partner has records that we want to keep a copy of. Their API has two problems:

- It allows only **60 calls a minute**.
- It sometimes **fails halfway** through a sync, and then people simply run the sync again.

So the app must call slowly, continue after a failure, and never make duplicates.

## 2. The parts

```mermaid
flowchart LR
    UI[React screens] -->|1. HTTP with JWT| API[API: controllers and services]
    API -->|2. save the run| DB[(MySQL)]
    API -->|3. send the job| Q[[RabbitMQ: sync.main]]
    T[Timer: Quartz, every minute] -->|start due syncs| API
    Q -->|4. take one job| W[Worker]
    W -->|5. fetch a page| C[PartnerClient and call limiter]
    C -->|at most 54 calls a minute| P[Partner API]
    W -->|6. save records and counts| DB
    W -->|temporary failure| R[[Retry queues: 10, 30, 60 s]]
    R -->|time is over| Q
    W -->|gave up| D[[sync.dlq]]
    UI -->|7. ask for the counts every 2 s| API
```

The API, the timer and the worker are one Spring Boot app. This keeps it simple to run and to deploy.

| Pattern | Where | Why |
|---|---|---|
| Adapter | `PartnerClient`: `HttpPartnerClient` or `MockPartnerClient` | The sync code does not know who the partner is. A setting chooses the client |
| Strategy | `Transform` in `FieldMapper`: trim, lower, to_number, to_date | Each mapping row chooses how its value is changed |
| Producer-consumer | `JobSender` and `SyncJobConsumer` | The API answers at once, and the work is done later |
| Repository | Spring Data repositories | SQL stays in one layer |

## 3. One request, from the click to DONE

`POST /api/connections/2/sync`

1. `JwtFilter` checks the token. `RunController` calls `SyncService.startSync`.
2. In one transaction: lock the connection row, check that the key field is mapped, check that no sync
   is RUNNING, and save a new run with status **RUNNING**.
3. After the commit, `JobSender` sends `{runId, connectionId, jobSeq}` to RabbitMQ.
4. The user gets `202 {"runId": 418, "status": "RUNNING"}`. Nothing was fetched yet.
5. A worker, `SyncJobConsumer`, takes the job and calls `SyncProcessor`.
6. For each page: wait for the call limiter, fetch 100 records, and map them with `FieldMapper`.
   Then `RecordWriter` saves the records, the errors, the counts and `last_page` in **one transaction**.
7. An empty page means the end. `RunFinisher` changes the run to **DONE**.
8. All this time the screen asks `GET /api/runs/418` every 2 seconds and shows the counts.

If page 6 fails, pages 1 to 5 are already saved. The retry starts from page 6.

## 4. Tables

```mermaid
erDiagram
    connection ||--o{ field_mapping : has
    connection ||--o{ synced_record : has
    connection ||--o{ sync_run : has
    sync_run ||--o{ sync_error : has
```

| Table | What one row is | Important keys and indexes | Why |
|---|---|---|---|
| `connection` | One partner API | Primary key | |
| `field_mapping` | Partner field -> our field | Unique (connection_id, local_field) | One of our fields cannot get two values |
| `synced_record` | One copied record | Unique (connection_id, external_id) | The database itself stops duplicates, even if two workers make a mistake |
| `sync_run` | One sync | (started_at), (connection_id, started_at), (status, started_at), (trigger_type, started_at) | The history is sorted by date, and each filter has its own index |
| `sync_error` | One bad record of a run | (run_id) | We always read the errors of one run |

Deleting a connection also deletes its rows in the other tables (`ON DELETE CASCADE`).

**Status of a run:** `RUNNING` -> `DONE`, or `RUNNING` -> `FAILED`. It never changes back.
Try again makes a **new** run, so the history stays true.

**What we added to the schema in the spec:**

| Column | Why |
|---|---|
| `sync_run.last_page` | To continue after a failure, not start again |
| `sync_run.attempt` | To stop after 3 retries in a row |
| `sync_run.last_progress_at` | So the timer can find a sync that is stuck |
| `sync_run.job_seq` | Only the newest job of a run counts. Old copies are ignored |
| `synced_record.amount`, `joined_on` | So to_number and to_date have a real number and a real date to save |

- `amount` is DECIMAL, because FLOAT makes small mistakes with money.
- `external_id` compares capital letters too, because a partner can have both `E12` and `e12`.
- All times are in UTC. The browser shows them in the user's own time.

## 5. API

Every API needs the header `Authorization: Bearer <token>`, except login and `/actuator/health`.

**Errors always look the same:**

```json
{"status": 400, "message": "Please check the form", "fieldErrors": {"baseUrl": "this host is not allowed"}}
```

All APIs can also answer 400 (bad input), 401 (no valid token), 404 (unknown ID) and 500 (our mistake,
without details). The table shows only what is special.

| API | Request | Success | Special errors |
|---|---|---|---|
| `POST /api/auth/login` | `{username, password}` | 200 `{token}` | 401 wrong username or password |
| `GET /api/connections` | `?page=0&size=20` | 200 list of connections | |
| `POST /api/connections` | A connection | 201 the connection | 400 host not allowed |
| `GET /api/connections/{id}` | | 200 the connection | |
| `PUT /api/connections/{id}` | A connection | 200 the connection | 409 key field changed while records exist or a sync runs |
| `DELETE /api/connections/{id}` | | 204 | 409 a sync is running |
| `GET /api/connections/{id}/mappings` | | 200 `[mapping rows]` | |
| `PUT /api/connections/{id}/mappings` | `{mappings: [mapping rows]}` | 200 `[mapping rows]` | 400 key field not mapped, 409 a sync is running |
| `POST /api/connections/{id}/test` | Nothing, or `{mappings: [...]}` to try unsaved rows | 200 `{original, mapped}` | 502 partner cannot be reached |
| `POST /api/connections/{id}/sync` | | 202 `{runId, status}` | 400 key field not mapped, 409 a sync is running |
| `GET /api/connections/{id}/records.csv` | | 200 a CSV file with all saved records | |
| `GET /api/runs` | `?connectionId=&trigger=&status=&from=&to=&page=&size=` | 200 list of runs | 400 wrong filter |
| `GET /api/runs/{id}` | | 200 the run | |
| `GET /api/runs/{id}/errors` | `?page=0&size=20` | 200 list of `{externalId, message}` | |
| `POST /api/runs/{id}/retry` | | 202 `{runId, status}` of the new run | 400 key field not mapped, 409 the run is not FAILED, or a sync is running |

What we send and get:

```json
// Connection: what you send
{"name": "Users", "baseUrl": "https://jsonplaceholder.typicode.com", "resourcePath": "/users",
 "externalKeyField": "id", "intervalMinutes": 30, "active": true}
// The answer also has: id, lastSyncAt, lastRun (a run, or null)

// Mapping row
{"externalField": "address.city", "localField": "city", "transform": "trim"}

// Run
{"id": 418, "connectionId": 2, "trigger": "MANUAL", "status": "RUNNING",
 "fetched": 300, "created": 297, "updated": 0, "unchanged": 0, "failed": 3,
 "lastPage": 3, "attempt": 0, "lastError": null,
 "startedAt": "2027-01-01T10:00:00Z", "finishedAt": null}

// Every list: newest first, at most 100 on a page. Page 0 is the first
{"content": [], "page": {"size": 20, "number": 0, "totalElements": 0, "totalPages": 0}}
```

**Three APIs are not in the spec:** login (the spec asks for a JWT but not how to get one),
`GET /api/runs/{id}` (to show one sync live) and `/retry` (the Try again button).

## 6. Why these technologies

| Choice | Why | What else we could use |
|---|---|---|
| **RabbitMQ** for the work | A job is not lost if the app stops. It can also wait 10, 30 or 60 seconds for us | An in-memory queue loses its jobs when the app stops. A job table works, but we must write the waiting and locking ourselves |
| **MySQL** | The data has clear relations, and we need transactions and row locks | A document database does not fit these needs so well |
| **Quartz**, one job every minute | `@DisallowConcurrentExecution` stops two checks at the same time | `@Scheduled` would also work here |
| **Resilience4j** limiter | A tested library is safer than our own counting code | Our own counter |
| **Polling** every 2 seconds | Very simple, and it works again after a lost connection | WebSocket is faster, but has more parts that can fail |
| **Mantine** for the screens | Ready forms and tables that also work on a phone | Our own CSS for everything |
| **Testcontainers** (our stretch item) | The tests use a real MySQL and RabbitMQ, not a copy that behaves differently | H2 in memory |

## 7. In production: 60 calls a minute

- **The limiter** allows 1 call every 1.1 seconds, about 54 a minute. All syncs, all workers and the
  Test button share it. We do not use exactly 60, because then a small delay could put 61 in one minute.
- **Speed:** 100 records for each call, so about 5,400 records a minute.

| Records of a connection | Calls | Time alone |
|---|---|---|
| 1,000 | 11 | 12 seconds |
| 10,000 | 101 | 2 minutes |
| 100,000 | 1,001 | 18 minutes |

(The last call finds an empty page, which means "the end".)

- **Our expected volume:** about 10 connections with 10,000 records each. Syncing all of them takes about
  20 minutes, so an interval of 30 minutes or more is right.
- **3 workers** do not make a sync faster, because the limit is shared. They make it fair: a small sync
  does not wait for a big one.
- **The history stays fast:** with 100,000 runs, every filter answered in under 0.25 seconds on a laptop.

## 8. When something fails

| What fails | What happens |
|---|---|
| One bad value, such as amount "abc" | It becomes a `sync_error`. The other records are saved |
| Timeout, 429, 500, 502, 503, 504 | Retry after 10, 30 and 60 seconds, from the failed page. Then FAILED with the reason |
| 400, 401, 403, 404 | FAILED at once, because the same call would fail again |
| Somebody runs the sync again | Saved records are found by their ID: unchanged or updated, never twice |
| Two clicks at the same moment | The connection row is locked, so one starts and the other gets 409 |
| The app stops during a sync | RabbitMQ gives the job back. The sync continues from `last_page` |
| RabbitMQ is off when a sync starts | The run is already saved. The timer sends the job again after 5 minutes |
| MySQL is off during a sync | The same job waits 10 seconds and comes back, until MySQL works |
| The same job comes twice | Its `job_seq` is old, or its page is already saved, so it is ignored |
| Gave up | The job also goes to `sync.dlq`, and the user can press **Try again** |

## 9. Security

- **Login:** one admin. We keep only a BCrypt hash of the password. The JWT lasts 8 hours.
- **Secrets** are in environment variables. `.env` is not in Git.
- **The server calls only allowed hosts**, and it does not follow redirects. Otherwise a user could make
  our server open private addresses inside our network.
- **Errors** never show a stack trace. The details are only in our log, without passwords or tokens.
- **SQL injection:** Spring Data sends values separately from the SQL.
- **Known limits:** the token is in `sessionStorage`, so bad JavaScript on our page could read it.
  We have no roles, and no limit on wrong logins. We would add a limit before a real launch.

## 10. Trade-offs

| We chose | We gave up |
|---|---|
| The call limiter in memory: simple and fast | Only **one** backend can run. For more, the limiter must move to Redis |
| The API and the worker in one app | We cannot scale them separately |
| Fetch every record each time | It is slower than asking only for changes, but the partner has no "changed since" filter |
| Never delete our copy | A record that the partner deleted stays with us |
| Continue from `last_page` after a failure | If the partner adds or removes records in the middle, one could be missed until the next sync |
| The mock partner and the fake partner are both ours | More to maintain, but we can show failures on demand |
