#!/bin/bash
# Quick debug for 503 on /api/auth/* - check ECS services, logs, and why gateway returns 503
# Run from aws-cloudformation-simple/ with AWS CLI configured.

PROJECT_NAME="${PROJECT_NAME:-ecommerce}"
REGION="${AWS_REGION:-us-east-1}"
CLUSTER="${PROJECT_NAME}-cluster"
LOG_AUTH="/ecs/${PROJECT_NAME}-auth-service"
LOG_GW="/ecs/${PROJECT_NAME}-api-gateway"

export MSYS_NO_PATHCONV=1

echo "=== ECS service counts (eureka, config, api-gateway, auth-service) ==="
aws ecs describe-services --cluster "$CLUSTER" --services eureka-server config-server api-gateway auth-service \
  --region "$REGION" \
  --query "services[*].[serviceName,runningCount,desiredCount]" --output table 2>/dev/null || true

echo ""
echo "=== Log groups (confirm names) ==="
aws logs describe-log-groups --log-group-name-prefix "/ecs/${PROJECT_NAME}" --region "$REGION" \
  --query "logGroups[*].logGroupName" --output text 2>/dev/null || true

echo ""
echo "=== Auth-service: last 35 lines ==="
STREAM=$(aws logs describe-log-streams --log-group-name "$LOG_AUTH" --order-by LastEventTime --descending --max-items 1 \
  --region "$REGION" --query "logStreams[0].logStreamName" --output text 2>/dev/null)
if [ -z "$STREAM" ] || [ "$STREAM" == "None" ]; then
  echo "No log streams in $LOG_AUTH (create log group with create-log-groups.sh if missing)"
else
  echo "Stream: $STREAM"
  aws logs get-log-events --log-group-name "$LOG_AUTH" --log-stream-name "$STREAM" --limit 35 --region "$REGION" \
    --query "events[*].message" --output text 2>/dev/null | tr '\t' '\n' | tail -35
fi

echo ""
echo "=== API Gateway: last 25 lines (shows why 503 - e.g. no instances for auth-service) ==="
STREAM_GW=$(aws logs describe-log-streams --log-group-name "$LOG_GW" --order-by LastEventTime --descending --max-items 1 \
  --region "$REGION" --query "logStreams[0].logStreamName" --output text 2>/dev/null)
if [ -z "$STREAM_GW" ] || [ "$STREAM_GW" == "None" ]; then
  echo "No log streams in $LOG_GW"
else
  echo "Stream: $STREAM_GW"
  aws logs get-log-events --log-group-name "$LOG_GW" --log-stream-name "$STREAM_GW" --limit 25 --region "$REGION" \
    --query "events[*].message" --output text 2>/dev/null | tr '\t' '\n' | tail -25
fi

echo ""
echo "=== If 503: check RDS SG allows ECS SG on 3306; DB_PASSWORD matches RDS; auth-service registered in Eureka ==="
