# Progress

Last updated: Jan 2, 2027

**Next step:** Phase 9, practice. Then the extras, if there is time.

## Phases

- [x] 0. Setup: Spring Boot, MySQL and RabbitMQ in Docker, Git
- [x] 1. Database and errors: tables, entities, repositories, `GlobalExceptionHandler`
- [x] 2. Login and settings: connection API, mapping API, JWT login
- [x] 3. Partner and mapping: `PartnerClient`, `PartnerRateLimiter`, `FieldMapper`, `/test`
- [x] 4. Core sync: `SyncService`, RabbitMQ, worker, `RecordWriter`, run APIs
- [x] 5. Failures: fake partner, retries, dead-letter queue, timer, Try again API
- [x] 6. React: login page and four screens
- [x] 7. Quality: seed data, coverage, PIT, Playwright
- [x] 8. Delivery: full Docker Compose, Jenkinsfile, environments, AWS plan, README, design.md
- [ ] 9. Practice: demo, live changes, panel questions

## Good to know

- Start everything on Windows: double-click `start-app.cmd`
- Start only MySQL and RabbitMQ: `docker compose up -d mysql rabbitmq` (Docker Desktop must be running)
- Start everything in Docker: see README.md (the app is then on port 3000)
- Backend port 8081, MySQL port 3307 (8080 and 3306 are used by other programs on this laptop)
- Start the fake partner: `node fake-partner/server.js` (port 9090, the controls are at the top of the file)
- Run the tests: `mvn test` in `backend/`. They start their own temporary MySQL
- Never edit `V1__create_tables.sql`. Add a `V2__...sql` file instead
- `.env` has the admin password as a BCrypt hash. Docker warns about its `$` signs, but it works

## Proven with the real app and the fake partner (Dec 31)

- 3 syncs at once, 7,500 records: at most 55 partner calls in a minute
- Partner failed at page 6, then the app was killed: the same run finished, no page saved twice
- Partner stayed down: 3 retries (10, 30, 60 seconds), then FAILED with the reason
- RabbitMQ off when the sync started: the timer sent the job later
- MySQL off in the middle of a sync: the sync waited and finished

## Ask the mentor

- Is it fine that `POST /api/auth/login` is public? The spec lists only `/actuator/health`
- Is one Quartz job every minute fine, or one Quartz job per connection saved in the database?

## Final checks (all must pass on Jan 3)

Main features
- [x] First sync of `/users`: 10 created. Second sync: 10 unchanged
- [x] After a mapping change, the next sync shows the records as updated
- [x] Login, all four screens and Try again work in the browser

When things break
- [x] Partner fails at page 6: the sync continues from page 6, no duplicates
- [x] Partner stays down: FAILED after 3 retries, with the reason
- [x] Two Sync now clicks at the same moment: one starts, the other gets 409
- [x] App killed during a sync: it continues after a restart
- [x] RabbitMQ down when a sync starts: the timer sends the job later (about 6 minutes)
- [x] One bad record: saved as an error, the others still sync
- [x] Never more than 60 partner calls in a minute

Quality
- [x] The seed script loads 100,000+ sync runs and 100,000+ synced records
- [x] History filters are fast with that data
- [x] All tests pass, 80%+ line coverage, 60%+ PIT score on the service layer
- [x] Every API has integration tests, failures included
- [x] Playwright (key flow and history filters) passes 3 times in a row, with no fixed sleeps
- [x] Everything runs from a fresh clone using only the README
