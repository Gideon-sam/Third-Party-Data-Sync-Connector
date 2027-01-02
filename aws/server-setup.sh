#!/bin/bash
# Runs once, when the server starts for the first time. The database is on RDS.
# create.sh fills in the three _HERE values
set -e
curl -fsSL https://get.docker.com | sh
git clone --depth 1 https://github.com/Gideon-sam/Third-Party-Data-Sync-Connector.git /opt/data-sync
cd /opt/data-sync
cat > .env <<ENV
MYSQL_DATABASE=data_sync
MYSQL_USER=data_sync
MYSQL_PASSWORD=DB_PASSWORD_HERE
MYSQL_ROOT_PASSWORD=not-used
RABBITMQ_USER=data_sync
RABBITMQ_PASSWORD=$(openssl rand -hex 16)
JWT_SECRET=$(openssl rand -hex 32)
ADMIN_USERNAME=admin
ENV
echo 'ADMIN_PASSWORD_HASH=ADMIN_HASH_HERE' >> .env
# The Salesforce secret comes from Parameter Store. The server's role may read only this one
docker run --rm --network host amazon/aws-cli ssm get-parameter --region ap-southeast-2 \
  --name /data-sync/salesforce --with-decryption --query Parameter.Value --output text >> .env
chmod 600 .env
cat > docker-compose.override.yml <<'YML'
services:
  # Not started here: RDS is used instead
  mysql: { profiles: ["local"] }
  rabbitmq: { restart: unless-stopped }
  fake-partner: { restart: unless-stopped }
  salesforce-bridge: { restart: unless-stopped }
  backend:
    restart: unless-stopped
    environment: { MYSQL_HOST: "DB_HOST_HERE" }
    depends_on: !override
      rabbitmq: { condition: service_healthy }
  frontend:
    restart: unless-stopped
    ports: ["80:80"]
YML
docker compose --profile salesforce up -d --build --wait
set -a; . <(grep '^MYSQL_PASSWORD=' .env); set +a
docker run --rm -e MYSQL_PWD="$MYSQL_PASSWORD" -v "$PWD/seed:/seed:ro" mysql:8.4 \
  sh -c 'mysql -h DB_HOST_HERE -u data_sync data_sync < /seed/seed.sql'
echo "DATA-SYNC IS READY"
