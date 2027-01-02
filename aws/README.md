# The demo on AWS

```
Browser -> Load balancer (ALB) -> Server (EC2) -> Database (RDS MySQL)
                                   |- frontend (Nginx)
                                   |- backend (Spring Boot)
                                   |- RabbitMQ
                                   |- fake partner
                                   |- Salesforce bridge -> Salesforce
```

| File | What it does |
|---|---|
| `create.sh` | Creates the firewall rules, the database, the server and the load balancer |
| `server-setup.sh` | Runs on the server at its first start: installs Docker, gets the code, starts the app, loads the seed data |

| Part | Who can reach it |
|---|---|
| Load balancer | Everyone, on port 80 |
| Server | Only the load balancer. There is no SSH |
| Database | Only the server |

The Java code is the same as on the laptop. Only `MYSQL_HOST` is different.

## Create it

```
aws login
cd aws
DB_PASSWORD=... ADMIN_PASSWORD_HASH='...' bash create.sh
```

No password is in Git. The Salesforce secret is encrypted in Parameter Store, and the server has a role
that may read only that one. The database password and the admin hash are in the setup text of the
server, so people who can open our AWS account can read them. For production they belong in Secrets Manager.

## Delete it

In the AWS console, in this order: load balancer, target group, server, database, the three
`data-sync` security groups, the role `data-sync-app`, and the parameter `/data-sync/salesforce`.

## What is simpler than production

One server, HTTP without a certificate, and RabbitMQ on the same server.
The production design is in [docs/deployment.md](../docs/deployment.md).
