#!/bin/bash
# Create CloudWatch log groups for ECS services (if not already created by stack 04)
# Run from: aws-cloudformation-simple/

set -e

PROJECT_NAME="ecommerce"
REGION="${AWS_REGION:-us-east-1}"

LOG_GROUPS="
/ecs/${PROJECT_NAME}-eureka-server
/ecs/${PROJECT_NAME}-config-server
/ecs/${PROJECT_NAME}-api-gateway
/ecs/${PROJECT_NAME}-auth-service
/ecs/${PROJECT_NAME}-inventory-service
/ecs/${PROJECT_NAME}-order-service
/ecs/${PROJECT_NAME}-payment-service
/ecs/${PROJECT_NAME}-cart-service
/ecs/${PROJECT_NAME}-frontend
"

echo "Creating CloudWatch log groups in region: $REGION"
for name in $LOG_GROUPS; do
    aws logs create-log-group --log-group-name "$name" --region "$REGION" 2>/dev/null && echo "Created: $name" || echo "Exists or created: $name"
    aws logs put-retention-policy --log-group-name "$name" --retention-in-days 7 --region "$REGION" 2>/dev/null || true
done
echo "Done. View logs in CloudWatch Console → Log groups (filter by /ecs/ecommerce)."
