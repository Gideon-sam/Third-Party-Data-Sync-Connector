#!/bin/sh
# Loads the seed data. Run it from the project folder:
#   docker compose exec mysql sh /seed/seed.sh
MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE" < /seed/seed.sql
