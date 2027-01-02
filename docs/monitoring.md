# Monitoring with Datadog (optional)

```
Laptop:  Spring Boot -> backend/logs/app.log (JSON) -> Datadog agent -> Datadog
AWS:     RDS -> CloudWatch -> Datadog
```

The app works the same without Datadog. There is no Datadog code in our Java classes.

## Stack traces

| File | What it does |
|---|---|
| `application.yml` | Writes each log line as JSON, so a stack trace is one entry and not 200 |
| `docker/datadog-logs.yaml` | Tells the agent which file to read |
| `docker-compose.yml` | Runs the agent, only with `--profile datadog` |

1. Put `DD_API_KEY` and `DD_SITE` in `.env`.
2. Start the app with `start-app.cmd`. It turns the log file on.
3. Start the agent: `docker compose --profile datadog up -d datadog`

**To see a stack trace:** run `docker compose stop mysql` and refresh the dashboard. After 30 seconds
the user gets "Something went wrong, try again". In Datadog, open Logs and search
`service:data-sync status:error`. Then run `docker compose start mysql`.

## RDS

Datadog reads the RDS numbers from CloudWatch, so nothing is installed on the database.

1. In Datadog: Integrations > Amazon Web Services > Add AWS account, region `ap-southeast-2`.
2. It opens CloudFormation in AWS, which creates a role that lets Datadog read.
3. Open the ready-made dashboard "AWS RDS".

| Number | Why we watch it |
|---|---|
| CPU | The database is too slow or too small |
| Connections | The backend does not give connections back |
| Free storage | A full disk stops every sync |
