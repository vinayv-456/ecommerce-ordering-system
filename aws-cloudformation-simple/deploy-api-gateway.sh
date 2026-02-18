#!/bin/bash
# Build api-gateway JAR, build/push Docker image to ECR, and roll out the new image on ECS.
# Run from repo root or from aws-cloudformation-simple/ (script detects and cd's as needed).
#
# Prereqs: AWS CLI configured, ECR repos and ECS stack already deployed (deploy-simple.sh + deploy-ecs.sh once).
#
# Usage: ./deploy-api-gateway.sh

set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
# If we're in aws-cloudformation-simple, project root is parent
if [ "$(basename "$SCRIPT_DIR")" = "aws-cloudformation-simple" ]; then
    PROJECT_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
else
    PROJECT_ROOT="$(cd "$SCRIPT_DIR" && pwd)"
fi

REGION="${AWS_REGION:-us-east-1}"
PROJECT_NAME="ecommerce"
CLUSTER="${PROJECT_NAME}-cluster"

echo "=== Build api-gateway JAR ==="
cd "$PROJECT_ROOT"
mvn package -pl api-gateway -am -DskipTests -q
echo ""

echo "=== Build and push api-gateway image to ECR ==="
cd "$SCRIPT_DIR"
./build-and-push.sh api-gateway
echo ""

echo "=== Force ECS to run new api-gateway image ==="
aws ecs update-service \
    --cluster "$CLUSTER" \
    --service api-gateway \
    --force-new-deployment \
    --region "$REGION" \
    --no-cli-pager \
    --query 'service.{serviceName:serviceName,desiredCount:desiredCount,runningCount:runningCount}' \
    --output table

echo ""
echo "Done. New tasks will start in 1–2 min. Check: aws ecs describe-services --cluster $CLUSTER --services api-gateway --region $REGION"
echo "Or run: ./debug-403.sh to test the ALB after tasks are healthy."
echo ""
