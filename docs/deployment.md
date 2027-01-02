# AWS deployment plan

This is the plan for production. A smaller demo runs on AWS now: see [aws/README.md](../aws/README.md).

## The services

```mermaid
flowchart LR
    U[Browser] --> CF[CloudFront]
    CF -->|React files| S3[S3]
    CF -->|/api| ALB[Load balancer]
    ALB --> ECS[ECS Fargate: backend, 1 task]
    ECS --> RDS[(RDS MySQL)]
    ECS <--> MQ[Amazon MQ: RabbitMQ]
    ECS -->|through a NAT gateway| P[Partner API]
```

| Service | What it does for us | Why |
|---|---|---|
| S3 + CloudFront | Sends the React files to the browser, with HTTPS | No server to look after |
| Application Load Balancer | Sends `/api` calls to the backend and checks `/actuator/health` | It stops sending calls to a broken backend |
| ECS Fargate | Runs our backend Docker image | The same image as on the laptop, and no servers to manage |
| ECR | Stores the Docker images, one tag for each Git commit | We can go back to any old version |
| RDS MySQL, Multi-AZ | The database, with daily backups | If one data centre fails, it switches to another |
| Amazon MQ for RabbitMQ | The job queue | It is real RabbitMQ, so our code does not change |
| Secrets Manager | Passwords, JWT secret, admin hash | Nothing secret in Git or in the image |
| CloudWatch | Logs and alarms | We learn about problems before the users do |

The database, the queue and the backend are in private subnets. Only the load balancer accepts calls
from outside. Each security group allows only the part that needs it: for example, only the backend
can open the database.

## Why only one backend task

The call limiter and the timer live in the memory of the backend. With two tasks, each would make
54 calls a minute, so the partner would get 108 and refuse us. One task is enough: the partner's limit
is what slows a sync, not our CPU. If the task stops, ECS starts a new one, and running syncs continue
from their last saved page.

**To grow later:** keep the limiter in Redis, so all tasks share it. Then more tasks are safe:
the connection lock already stops two syncs of the same connection.

## Steps

**Once**

1. Create the network, security groups, RDS, Amazon MQ, ECR, S3, CloudFront and the load balancer,
   first for staging, then for production.
2. In Amazon MQ, set `consumer_timeout` to 2 hours, as in `docker/rabbitmq.conf`.
3. Put the secrets in Secrets Manager.
4. Create the ECS service with 1 task and these settings: `SPRING_PROFILES_ACTIVE` (`staging` or `prod`),
   `MYSQL_HOST`, `RABBITMQ_HOST`, `PARTNER_ALLOWED_HOSTS`. Use minimum healthy 0% and maximum 100%:
   the old task stops before the new one starts, so two limiters never run together.

**For every release**

1. Jenkins runs the whole pipeline. If anything fails, stop here.
2. Build the backend image and push it to ECR with the Git commit as its tag.
3. Take a database snapshot.
4. Update the ECS service in **staging**. Flyway changes the tables when the app starts.
5. Upload the React files to S3 and clear the CloudFront cache.
6. Check staging: health is UP, login works, one sync ends as DONE.
7. Do steps 3 to 6 for **production**.

The API is off for about a minute during a release. Running syncs are not lost:
RabbitMQ gives the job back and the sync continues from the last saved page.

## How to roll back

| What is broken | What we do |
|---|---|
| The new task does not start, or its health check fails | The ECS deployment circuit breaker goes back to the last good version by itself |
| The backend has a bug | Point the ECS service to the previous task definition (the old image tag) |
| The screens have a bug | Upload the React files of the previous version and clear the CloudFront cache |
| A table change is wrong | Add a new Flyway file that corrects it. Never edit an old one |
| Data is damaged | Restore the snapshot to a new database, check it, then change `MYSQL_HOST` |

To keep rollback safe, a release only **adds** tables or columns. An old column is removed one release
later, so the old version of the app still works with the new tables.

## Alarms

- The backend is not healthy
- There are messages in `sync.dlq` (a sync has failed)
- `sync.main` is growing (the workers cannot keep up)
- The database disk is almost full
