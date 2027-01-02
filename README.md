# Third-Party Data Sync Connector

[![CI](https://github.com/Gideon-sam/Third-Party-Data-Sync-Connector/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Gideon-sam/Third-Party-Data-Sync-Connector/actions/workflows/ci.yml)

Keeps a local copy of a partner's data. You add a connection to a partner's REST API and choose
which of its fields go to our fields. The app then copies the records, on a schedule or when you
press **Sync now**: it adds new records, updates changed ones, and keeps a history of every sync.

Java 17, Spring Boot, MySQL, RabbitMQ, React and TypeScript.

## Run everything

You need only [Docker](https://www.docker.com/) and Git.

**1. Get the code and make your settings file**

```
git clone https://github.com/Gideon-sam/Third-Party-Data-Sync-Connector.git
cd Third-Party-Data-Sync-Connector
cp .env.example .env
```

**2. Make a hash of your admin password.** Choose your own password in place of `mypassword`:

```
docker run --rm httpd:2.4-alpine htpasswd -nbBC 10 admin mypassword
```

It prints `admin:$2y$10$...`. The hash is the part **after** `admin:`.

**3. Open `.env` and replace every `change-me` value**

| Setting | Value |
|---|---|
| `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD`, `RABBITMQ_PASSWORD` | Any passwords, letters and numbers |
| `JWT_SECRET` | At least 32 random letters and numbers |
| `ADMIN_PASSWORD_HASH` | The hash from step 2, without quotes |

**4. Start the app, then load the seed data**

```
docker compose up -d --build --wait
docker compose exec mysql sh seed/seed.sh
```

The first start takes a few minutes. The seed script adds 10 connections, 100,000 records and
100,000 sync runs. You can run it again at any time: it only replaces its own data.

Docker may warn that a variable "is not set". Ignore it: it is confused by the `$` signs in the hash.

**5. Open http://localhost:3000** and log in as `admin` with your password.

## Try it

1. **Add connection**, with these values:

   | Field | JSONPlaceholder (10 users) | Fake partner (5,000 customers) |
   |---|---|---|
   | Base URL | `https://jsonplaceholder.typicode.com` | `http://fake-partner:9090` |
   | Path | `/users` | `/customers` |
   | Key field | `id` | `id` |

2. **Mapping:** the key field is already there. Add rows such as `name` to `name`, or
   `address.city` to `city`. Press **Preview**, then **Save**.
3. **Sync now:** watch the counts until it ends. Sync again: every record is now "unchanged".

### Break the partner on purpose

Open one of these in a browser, then press **Sync now** on a fake partner connection:

| Link | What happens |
|---|---|
| http://localhost:9090/control/fail?page=6&times=1 | Page 6 fails once. The sync waits 10 seconds and continues |
| http://localhost:9090/control/fail?page=1&times=9 | It fails after 3 retries (about 2 minutes). **Try again** appears |
| http://localhost:9090/control/change | The amounts change, so the next sync has updates if `total` is mapped |
| http://localhost:9090/control/stats | How many calls the partner got |
| http://localhost:9090/control/reset | Back to normal |

## Stop

```
docker compose down       (keeps the data)
docker compose down -v    (deletes the data too)
```

## Run it for development

Needs Java 17, Maven and Node 24. Run `npm install` in `frontend` once.

**On Windows,** double-click `start-app.cmd`. It starts everything, each server in its own window.

**By hand,** use one terminal for each of the last three:

```
docker compose up -d mysql rabbitmq
cd backend       then   mvn spring-boot:run
cd fake-partner  then   node server.js
cd frontend      then   npm install   and   npm run dev
```

Open http://localhost:5173. Here the fake partner's Base URL is `http://localhost:9090`.
If the full app is running in Docker, stop it first: both use ports 8081 and 9090.

### Salesforce (optional)

[salesforce-bridge](salesforce-bridge/server.js) lets the app read Salesforce accounts like any other partner.
In Salesforce, make an External Client App with the client
credentials flow. Put its address, ID and secret in the `SF_` lines of `.env`, then run:

```
node --env-file=.env salesforce-bridge/server.js
```

In Docker, start it with `docker compose --profile salesforce up -d` instead.

Add a connection: Base URL `http://localhost:9091`, Path `/accounts`, Key field `Id`.
In Docker and on AWS the Base URL is `http://salesforce-bridge:9091`.
[sample-accounts.csv](salesforce-bridge/sample-accounts.csv) has 247 made-up companies for Salesforce's Data Import Wizard.

## Tests

Docker must be running: the tests start their own temporary MySQL and RabbitMQ.

| What | Folder | Command | Must reach |
|---|---|---|---|
| Backend tests and coverage | `backend` | `mvn verify` | 80% of lines |
| Mutation check | `backend` | `mvn test-compile pitest:mutationCoverage` | 60% |
| E2E tests | `e2e` | See below | All pass |

The E2E tests need the full app running with the seed data:

```
cd e2e
npm install
npx playwright install chromium
```

Then give them your admin password and run them:

```
export E2E_PASSWORD=mypassword        (Linux, Mac, Git Bash)
$env:E2E_PASSWORD = "mypassword"      (Windows PowerShell)
npm test
```

The JaCoCo coverage report is `backend/target/site/jacoco/index.html`.

## CI on GitHub

Every push runs [ci.yml](.github/workflows/ci.yml). See the **Actions** tab. If one checkpoint fails, the next ones do not start.

| Checkpoint | What it does |
|---|---|
| 1. Backend | All tests, JaCoCo coverage (80% or more), SonarQube scan |
| 2. Mutation check | PIT, 60% or more |
| 3. Frontend | Lint, type check and build |
| 4. Full app | Starts everything in Docker with the seed data, and runs the E2E tests 3 times |
| 5. Images | Only on `main`: publishes the backend and frontend images to GitHub |

Checkpoints 1 to 3 run at the same time. The reports are at the bottom of each run page.
The SonarQube scan needs a repository secret named `SONAR_TOKEN`. Without it, only that step is skipped.

## Environments

`SPRING_PROFILES_ACTIVE` chooses the settings: `dev` (the default), `staging` or `prod`.
Staging and production use encrypted connections to MySQL and RabbitMQ, and the app does not start
if a host is missing. Passwords always come from environment variables, never from the code.

## Jenkins

The [Jenkinsfile](Jenkinsfile) builds the backend and frontend, and runs all tests and the mutation check.
It needs the plugins Pipeline, JUnit and Credentials Binding, and two credentials: `data-sync-env` (a secret file, your `.env`) and
`data-sync-e2e-password` (a secret text, your admin password).

## More

- [Architecture diagram](docs/architecture.png), and the [editable file](docs/architecture.excalidraw) for excalidraw.com
- [Design](docs/design.md): the parts, the tables, the API and why it is built this way
- [Every flow in detail](docs/flows.md)
- [The demo on AWS](aws/README.md)
- [Speed tests: k6 and JMeter](load-test/README.md)
- [Monitoring with Datadog](docs/monitoring.md)
- [AWS deployment plan](docs/deployment.md)
