#!/bin/bash
# Creates the demo on AWS: load balancer -> server -> database.
# Run it from the aws folder, after "aws login":
#   DB_PASSWORD=... ADMIN_PASSWORD_HASH='...' bash create.sh
# It reads the Salesforce settings from the SF_ lines of ../.env
set -e
: "${DB_PASSWORD:?Set DB_PASSWORD first}"
: "${ADMIN_PASSWORD_HASH:?Set ADMIN_PASSWORD_HASH first}"

export AWS_DEFAULT_REGION=ap-southeast-2
export AWS_PAGER=""
export MSYS_NO_PATHCONV=1   # Git Bash on Windows must not change the "/" below

VPC=$(aws ec2 describe-vpcs --filters Name=is-default,Values=true --query 'Vpcs[0].VpcId' --output text)
SUBNETS=$(aws ec2 describe-subnets --filters Name=default-for-az,Values=true --query 'Subnets[].SubnetId' --output text)

# 1. Firewall rules: internet -> load balancer -> server -> database
ALB_SG=$(aws ec2 create-security-group --group-name data-sync-alb --description "Load balancer" --vpc-id $VPC --query GroupId --output text)
APP_SG=$(aws ec2 create-security-group --group-name data-sync-app --description "Server" --vpc-id $VPC --query GroupId --output text)
DB_SG=$(aws ec2 create-security-group --group-name data-sync-db --description "Database" --vpc-id $VPC --query GroupId --output text)
aws ec2 authorize-security-group-ingress --group-id $ALB_SG --protocol tcp --port 80 --cidr 0.0.0.0/0
aws ec2 authorize-security-group-ingress --group-id $APP_SG --protocol tcp --port 80 --source-group $ALB_SG
aws ec2 authorize-security-group-ingress --group-id $DB_SG --protocol tcp --port 3306 --source-group $APP_SG

# 2. Database: MySQL 8.4, private and encrypted
aws rds create-db-instance --db-instance-identifier data-sync-db \
  --engine mysql --engine-version 8.4 --db-instance-class db.t4g.micro \
  --allocated-storage 20 --storage-type gp3 --storage-encrypted \
  --db-name data_sync --master-username data_sync --master-user-password "$DB_PASSWORD" \
  --vpc-security-group-ids $DB_SG --no-publicly-accessible --backup-retention-period 1
aws rds wait db-instance-available --db-instance-identifier data-sync-db
DB_HOST=$(aws rds describe-db-instances --db-instance-identifier data-sync-db --query 'DBInstances[0].Endpoint.Address' --output text)

# 3. Salesforce secret: encrypted in Parameter Store. The server gets a role that may read only this one
aws ssm put-parameter --name /data-sync/salesforce --type SecureString --overwrite --value "$(grep '^SF_' ../.env)"
ACCOUNT=$(aws sts get-caller-identity --query Account --output text)
aws iam create-role --role-name data-sync-app --assume-role-policy-document \
  '{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Principal":{"Service":"ec2.amazonaws.com"},"Action":"sts:AssumeRole"}]}'
aws iam put-role-policy --role-name data-sync-app --policy-name read-salesforce-secret --policy-document \
  "{\"Version\":\"2012-10-17\",\"Statement\":[{\"Effect\":\"Allow\",\"Action\":\"ssm:GetParameter\",\"Resource\":\"arn:aws:ssm:$AWS_DEFAULT_REGION:$ACCOUNT:parameter/data-sync/salesforce\"}]}"
aws iam create-instance-profile --instance-profile-name data-sync-app
aws iam add-role-to-instance-profile --instance-profile-name data-sync-app --role-name data-sync-app
sleep 15   # AWS needs a moment before the server can use a new role

# 4. Server: Ubuntu 24.04. server-setup.sh installs and starts the app
IMAGE=$(aws ec2 describe-images --owners 099720109477 \
  --filters 'Name=name,Values=ubuntu/images/hvm-ssd-gp3/ubuntu-noble-24.04-amd64-server-*' \
  --query 'sort_by(Images,&CreationDate)[-1].ImageId' --output text)
SETUP=$(sed -e "s|DB_HOST_HERE|$DB_HOST|" -e "s|DB_PASSWORD_HERE|$DB_PASSWORD|" \
  -e "s|ADMIN_HASH_HERE|$ADMIN_PASSWORD_HASH|" server-setup.sh)
SERVER=$(aws ec2 run-instances --image-id $IMAGE --instance-type m7i-flex.large \
  --security-group-ids $APP_SG --user-data "$SETUP" --iam-instance-profile Name=data-sync-app \
  --metadata-options HttpTokens=required,HttpPutResponseHopLimit=1 \
  --block-device-mappings '[{"DeviceName":"/dev/sda1","Ebs":{"VolumeSize":20,"VolumeType":"gp3","Encrypted":true}}]' \
  --tag-specifications 'ResourceType=instance,Tags=[{Key=Name,Value=data-sync-app}]' \
  --query 'Instances[0].InstanceId' --output text)
aws ec2 wait instance-running --instance-ids $SERVER

# 5. Load balancer: one fixed address, and a health check every 10 seconds
TARGET=$(aws elbv2 create-target-group --name third-party-data-sync-growfin --protocol HTTP --port 80 --vpc-id $VPC \
  --health-check-path / --health-check-interval-seconds 10 --healthy-threshold-count 2 \
  --query 'TargetGroups[0].TargetGroupArn' --output text)
aws elbv2 register-targets --target-group-arn $TARGET --targets Id=$SERVER
ALB=$(aws elbv2 create-load-balancer --name third-party-data-sync-growfin --subnets $SUBNETS --security-groups $ALB_SG \
  --query 'LoadBalancers[0].LoadBalancerArn' --output text)
aws elbv2 create-listener --load-balancer-arn $ALB --protocol HTTP --port 80 \
  --default-actions Type=forward,TargetGroupArn=$TARGET

echo "Ready in about 5 minutes: http://$(aws elbv2 describe-load-balancers --load-balancer-arns $ALB --query 'LoadBalancers[0].DNSName' --output text)"
