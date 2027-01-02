# How every flow works

## Rules that must always be true

1. Lock the connection row first, then check for a running sync.
2. Save the run and commit first, then send the job.
3. Never call the partner inside a database transaction.
4. Save a page's records, errors, counts and `last_page` in one transaction.
5. Match records by `connection_id` + `external_id`.
6. Compare mapped values, not the partner's original JSON.
7. `attempt` = failures in a row. A saved page sets it back to 0.
8. ACK last. Before the ACK, wait until RabbitMQ confirms any retry or dead-letter message.
9. Set `last_sync_at` when a run ends, DONE or FAILED.
10. A run changes only once: RUNNING -> DONE, or RUNNING -> FAILED.
11. fetched = created + updated + unchanged + failed.
12. Every job carries a number, `job_seq`. Only the newest job of a run counts.

## Tables

- `connection`: id, name, base_url, resource_path, external_key_field,
  interval_minutes, active, last_sync_at
- `field_mapping`: id, connection_id, external_field, local_field, transform.
  Unique (connection_id, local_field)
- `synced_record`: id, connection_id, external_id, name, email, city, company,
  amount DECIMAL(19,4), joined_on DATE, updated_at.
  Unique (connection_id, external_id). `external_id` uses collation utf8mb4_bin
- `sync_run`: id, connection_id, trigger_type (MANUAL, SCHEDULED),
  status (RUNNING, DONE, FAILED), fetched, created, updated, unchanged, failed,
  last_error, started_at, finished_at, last_page, attempt, last_progress_at, job_seq.
  Indexes: (started_at), (connection_id, started_at), (status, started_at),
  (trigger_type, started_at)
- `sync_error`: id, run_id, external_id (can be null), message. Index (run_id)

Local fields that can be mapped: external_id, name, email, city, company, amount, joined_on.
Transforms: none, trim, lower, to_number (only to amount), to_date (only to joined_on).
Amount must use to_number and joined_on must use to_date.
All times are saved in UTC.

## Login

An extra feature: the spec asks for a JWT on every API, but not how to get one.

- One admin user. No sign-up, no refresh token.
- `ADMIN_USERNAME`, `ADMIN_PASSWORD_HASH` (BCrypt) and `JWT_SECRET` come from environment variables.
- `POST /api/auth/login` with {username, password} returns {token}. The token lasts 8 hours.
- Wrong username or password -> 401 with the same message for both.
- React sends the token with every call. A 401 on any other API sends the user to the login page.
- Login must be public. The spec lists only `/actuator/health`, so confirm this with the mentor.

## Flow A: start a sync

Method: `SyncService.startSync(connectionId, triggerType)`. The button, the timer and Try again all use it.

In one transaction (use `TransactionTemplate`, so the commit is finished before the job is sent):
1. Lock the connection row with SELECT ... FOR UPDATE. This must be the FIRST query
   in the transaction, otherwise MySQL may show old data in step 3.
   Not found -> `ConnectionNotFoundException` (404)
2. The key field must be mapped to external_id. If not -> `InvalidMappingException` (400)
3. If a RUNNING run exists for this connection -> `SyncAlreadyRunningException` (409)
4. Save the run: RUNNING, all counts 0, last_page 0, attempt 0, job_seq 1, last_progress_at now

After the commit:
5. Send the job {runId, connectionId, jobSeq} to `sync.main`.
   If RabbitMQ is down, log it and continue. The timer will resend it.
   `JobSender` also asks `AlertMailer` for a mail: in the background, at most one every 30 minutes,
   sent with SendGrid, and only if `MAIL_TO` is filled in. If the mail fails, it is only logged.
6. Return the run ID. The controller replies 202 {"runId": 418, "status": "RUNNING"}

A connection with active = false can still be synced by hand. Only the timer ignores it.

## Flow B: the worker does the job

`SyncJobConsumer.receive(job)`:
1. Read the run. If it does not exist, is not RUNNING, or the job's jobSeq is not
   the run's job_seq (an old copy), return (this ACKs the job)
2. If RabbitMQ says the message was redelivered, the worker before stopped in the middle.
   Treat it as a temporary failure (Flow C)
3. Call `SyncProcessor.process(run)`

`SyncProcessor.process(run)`:
1. Read the connection and its mappings
2. page = last_page + 1
3. `PartnerClient.fetchPage(connection, page)`, outside any transaction
4. If the page is empty: `RunFinisher.markDone` (DONE, finished_at, last_sync_at), return
5. `FieldMapper.map` each record. A bad value, a missing ID or a value that is too long
   becomes a sync_error for that record only. The others continue
6. `RecordWriter.savePage`, in one transaction:
   - first lock the run row and check: still RUNNING, same job_seq as our job, and
     page = last_page + 1. If not, another worker has this run: stop and save nothing
   - read existing records for all external IDs of the page with one query
   - not there -> insert (created); different -> update (updated); same -> nothing (unchanged)
   - compare numbers with compareTo, so 5 and 5.00 are the same
   - the same ID twice on one page: compare the second with the first
   - save sync_errors, add the counts, set last_page, attempt = 0, last_progress_at = now
7. page + 1, go to step 3

- Stop only when a page is EMPTY, not when it is short.
- More than `sync.max-pages` pages, or a page exactly the same as the one before it
  -> FAILED with a clear reason.
- A new run starts from page 1. Only a retry of the same run continues from last_page.
- A local field with no mapping is saved as empty.
- `savePage` is in its own class, because @Transactional does not work
  when a method calls another method in the same class.
- Use Spring's automatic ACK: normal return = ACK, exception = the job comes back.
- Three workers (`concurrency: 3`), each taking one job at a time (`prefetch: 1`), so
  3 connections can sync together. This is for fairness, not speed: they share the call limit.

## Flow C: something fails

`SyncRetryHandler.handle(run, error)`:

Temporary: timeout, connection dropped, 429, 500, 502, 503, 504, database error while saving a page.
Permanent: 400, 401, 403, 404, an answer that is not a list, any unexpected error in our code.

Temporary:
1. attempt + 1, job_seq + 1, last_progress_at = now
2. attempt > 3 -> give up
3. Send the job to `sync.retry.10s` (attempt 1), `sync.retry.30s` (2) or `sync.retry.60s` (3).
   If a 429 has Retry-After and asks for more time, use a longer queue, at most 60s
4. `JobSender` waits for RabbitMQ's confirm, then return (this ACKs the old job)

Permanent, or give up:
1. Mark the run FAILED: last_error, finished_at, last_sync_at
2. Send the job to `sync.dlq`, wait for the confirm, then return

If RabbitMQ does not confirm: throw the exception, so there is no ACK. The old job comes back,
but its jobSeq is now old, so it is ignored. The timer then sends a new job.

If MySQL is down and the run cannot be read or updated:
send the same job (same jobSeq) to `sync.retry.10s` without counting it.

Each retry queue has a TTL. Its dead-letter exchange is "" (the default exchange)
and its dead-letter routing key is `sync.main`. All queues are durable, messages are persistent.
Messages in `sync.dlq` are only for checking. They expire after 7 days.

## Flow D: the timer, every minute

One Quartz job, `SyncTimerJob`, for all connections (set up in `QuartzConfig`). Quartz keeps
its trigger in memory, because the interval and last_sync_at are already in our tables.
`@DisallowConcurrentExecution`: a slow check never overlaps the next one.

With a try/catch around each connection and each run:
1. Active connections with a mapped key field, not RUNNING, that never synced or where
   last_sync_at + interval has passed -> `startSync(id, SCHEDULED)`. Skip if already running
2. RUNNING runs with no progress for 5 minutes -> job_seq + 1, last_progress_at = now,
   then send a job with the new number

The timer only resends. It never marks a run FAILED.

## Flow E: test connection

`PreviewService`: fetch page 1, take the first record, map it.
The request body may hold mappings that are not saved yet, so the editor can preview them.
No body -> use the saved mappings.
Return {original, mapped}. `mapped` also holds the list of errors. Save nothing.
Mappings in the body must follow the same rules as saved ones, otherwise 400.
It must work before any mapping exists. No records -> 200 with an empty sample.
Partner cannot be reached -> 502.

## Flow F: Try again

`POST /api/runs/{id}/retry`. The button is shown on FAILED runs in Sync history.
1. Run not found -> 404. Run is not FAILED -> 409
2. Call `startSync(connectionId, MANUAL)`. Its 400 and 409 rules apply here too
3. Reply 202 with the NEW run ID

The old run stays FAILED (rule 10). The new run starts from page 1, and records
that were already saved are counted as unchanged, or updated if they changed.

## PartnerClient

- Interface `PartnerClient` with `HttpPartnerClient` and `MockPartnerClient`,
  chosen by the setting `partner.client=http|mock`
- URL: base_url + resource_path + `?_page=1&_limit=100`
  (works for JSONPlaceholder and for our fake partner)
- Timeout 10 seconds. Do not follow redirects
- Only hosts on the allowed list in the config.
- `PartnerRateLimiter`: uses Resilience4j to allow 1 call every 1.1 seconds
  (about 54 a minute). There is only one, it is thread-safe,
  and /test and all 3 workers share it
- Throws `TemporaryPartnerException` or `PermanentPartnerException`

## Fake partner

JSONPlaceholder has only 10 users and cannot fail on demand, so we run our own partner.
It is one small Node.js file, in its own Docker container, on port 9090.

- `GET /customers?_page=1&_limit=100`: 5,000 records made by a loop, no database.
  An empty list after the last page
- More than 60 calls in a minute -> 429 with Retry-After
- A few records are bad on purpose, such as amount "abc"
- Control URLs switch problems on and off: fail at a chosen page a chosen number of times,
  slow replies, changed records, and reset
- It counts the calls it receives, to prove we stay under 60 a minute

Which one to use: JSONPlaceholder for the first simple sync, the fake partner for failures
and the demo, `MockPartnerClient` for fast tests without a network.

## Salesforce bridge (optional extra)

A small server on port 9091. It makes Salesforce look like a normal partner, so the sync code does not change.
On the laptop it is a normal Node program. In Docker and on AWS it is a container of its own.

1. Our app asks for `/accounts?_page=2&_limit=100`.
2. The bridge asks Salesforce for accounts with `LIMIT 100 OFFSET 100`, and sends its token.
3. If Salesforce says 401 (no token, or too old), the bridge logs in and asks once more.
4. It returns only the list of accounts.

- It has no login of its own. On the laptop it listens only on `127.0.0.1`, and in Docker its port is not open to the outside.
- Salesforce allows an offset up to 2,000, so it is for small accounts lists.

## API

Every API needs a JWT except `/actuator/health` and `POST /api/auth/login`.

| API | Success | Special errors |
|---|---|---|
| POST /api/auth/login | 200 {token} | 401 |
| GET, POST /api/connections | 200, 201 | |
| GET, PUT, DELETE /api/connections/{id} | 200, 200, 204 | 409, see below |
| GET, PUT /api/connections/{id}/mappings | 200 | PUT: 400, 409 while a sync is running |
| POST /api/connections/{id}/test | 200 | 502 |
| POST /api/connections/{id}/sync | 202 | 400, 409 |
| GET /api/connections/{id}/records.csv | 200, a CSV file with all saved records | |
| GET /api/runs | 200 | 400 for a bad filter |
| GET /api/runs/{id} | 200 | |
| GET /api/runs/{id}/errors | 200 | |
| POST /api/runs/{id}/retry | 202 | 400, 409 |

- Bad input -> 400 with field errors. Unknown ID -> 404. No valid token -> 401
- Export CSV: a text that starts with = + - or @ gets a ' in front, so Excel does not run it as a formula
- ALL lists are in pages (connections, runs and run errors), newest first, at most 100 per page
- GET /api/connections also returns the last run (status and counts) for the dashboard
- /api/runs filters: connectionId, trigger, status, from, to.
  `from` and `to` are UTC dates, and `to` includes that whole day
- DELETE takes the connection lock first. 409 while a sync is running.
  Otherwise delete its records, runs, errors and mappings too
- 409 if the key field is changed after records exist, or while a sync is running
- Connection checks: name not empty, http or https URL, host on the allowed list,
  resource path starts with /, interval at least 5
- Mapping checks: each local field once, exactly one mapping to external_id, and it uses the key field.
  PUT takes the connection lock first, so one sync never uses two sets of mappings
- Errors always look like {"status":400,"message":"...","fieldErrors":{"baseUrl":"..."}}.
  Never a stack trace

## Screens

Login, Dashboard (with a popup form to add or edit a connection), Mapping editor,
Sync now (live progress as a timeline, and the bad records), Sync history (with Try again).
Every screen has loading, error and empty states, works on phone and desktop,
and calls the backend through one API file.
The Dashboard loads its list again every 3 seconds, so running syncs show live.
While a sync runs, the Sync now screen asks for GET /api/runs/{id} every 2 seconds.
The run also has `lastPage` and `attempt`, so the screen can show "Retry 1 of 3".

## Settings (in application.yml)

page size 100, time between calls 1.1s, partner timeout 10s, max retries 3,
max pages 1000 (100,000 records, about 18 minutes alone, about 55 when 3 syncs share the limit),
workers 3, prefetch 1, timer 1 minute, stuck after 5 minutes.
RabbitMQ `consumer_timeout` = 2 hours, because the default of about 30 minutes
is too short for a very long sync.
