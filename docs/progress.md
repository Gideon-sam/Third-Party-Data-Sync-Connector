# Progress

Last updated: Dec 29, 2026

**Next step:** Phase 4, step 1: the RabbitMQ queues and `SyncService`.

## Phases

- [x] 0. Setup: Spring Boot, MySQL and RabbitMQ in Docker, Git
- [x] 1. Database and errors: tables, entities, repositories, `GlobalExceptionHandler`
- [x] 2. Login and settings: connection API, mapping API, JWT login
- [x] 3. Partner and mapping: `PartnerClient`, `PartnerRateLimiter`, `FieldMapper`, `/test`
- [ ] 4. Core sync: `SyncService`, RabbitMQ, worker, `RecordWriter`, run APIs
- [ ] 5. Failures: fake partner, retries, dead-letter queue, timer, Try again API
- [ ] 6. React: login page and four screens
- [ ] 7. Quality: seed data, coverage, PIT, Playwright
- [ ] 8. Delivery: full Docker Compose, Jenkinsfile, environments, AWS plan, README, design.md
- [ ] 9. Practice: demo, live changes, panel questions

## Good to know

- Start MySQL and RabbitMQ: `docker compose up -d` (Docker Desktop must be running)
- Backend port 8081, MySQL port 3307 (8080 and 3306 are used by other programs on this laptop)
- Run the tests: `mvn test` in `backend/`. They start their own temporary MySQL
- Never edit `V1__create_tables.sql`. Add a `V2__...sql` file instead
- `.env` has the admin password as a BCrypt hash. Its `$` signs confuse Docker Compose, so in
  Phase 8 give it to the backend container with `env_file` and `format: raw`

## Still to prove

- The connection row lock with two real threads (Phase 4, with `SyncService`)
- 3 workers together stay under 60 partner calls a minute (Phase 4)
- Two workers with the same job never save the same page twice (Phase 4)

## Ask the mentor

- Is it fine that `POST /api/auth/login` is public? The spec lists only `/actuator/health`
- Is one Quartz job every minute fine, or one Quartz job per connection saved in the database?

## Final checks (all must pass on Jan 3)

Main features
- [ ] First sync of `/users`: 10 created. Second sync: 10 unchanged
- [ ] After a mapping change, the next sync shows the records as updated
- [ ] Login, all four screens and Try again work in the browser

When things break
- [ ] Partner fails at page 6: the sync continues from page 6, no duplicates
- [ ] Partner stays down: FAILED after 3 retries, with the reason
- [ ] Two Sync now clicks at the same moment: one starts, the other gets 409
- [ ] App killed during a sync: it continues after a restart
- [ ] RabbitMQ down when a sync starts: the timer sends the job later
- [ ] One bad record: saved as an error, the others still sync
- [ ] Never more than 60 partner calls in a minute

Quality
- [ ] The seed script loads 100,000+ sync runs and 100,000+ synced records
- [ ] History filters are fast with that data
- [ ] All tests pass, 80%+ line coverage, 60%+ PIT score on the service layer
- [ ] Every API has integration tests, failures included
- [ ] Playwright (key flow and history filters) passes 3 times in a row, with no fixed sleeps
- [ ] Everything runs from a fresh clone using only the README
