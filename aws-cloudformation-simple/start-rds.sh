#!/bin/bash
# Start all RDS instances (after stop-ecs.sh --rds-only or full stop).
# Wait 5-10 min for instances to become available before running deploy-ecs.sh.

set -e

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

PROJECT_NAME="ecommerce"
REGION="${AWS_REGION:-us-east-1}"

RDS_INSTANCES=(
  "${PROJECT_NAME}-auth-db"
  "${PROJECT_NAME}-inventory-db"
  "${PROJECT_NAME}-order-db"
  "${PROJECT_NAME}-payment-db"
)

echo -e "${YELLOW}================================${NC}"
echo -e "${YELLOW}Starting RDS Instances${NC}"
echo -e "${YELLOW}================================${NC}"
echo ""

for instance in "${RDS_INSTANCES[@]}"; do
    status=$(aws rds describe-db-instances --db-instance-identifier "$instance" --region "$REGION" --query 'DBInstances[0].DBInstanceStatus' --output text 2>/dev/null || echo "NOT_FOUND")
    if [ "$status" = "NOT_FOUND" ]; then
        echo -e "  ${YELLOW}- $instance (not found, skipping)${NC}"
    elif [ "$status" = "stopped" ]; then
        aws rds start-db-instance --db-instance-identifier "$instance" --region "$REGION" --no-cli-pager >/dev/null
        echo -e "  ${GREEN}✓ $instance → starting${NC}"
    elif [ "$status" = "starting" ] || [ "$status" = "available" ]; then
        echo -e "  ${YELLOW}- $instance (already $status)${NC}"
    else
        echo -e "  ${YELLOW}- $instance (status=$status, skipping)${NC}"
    fi
done

echo ""
echo -e "${GREEN}Done. Wait 5-10 minutes for RDS to become available.${NC}"
echo "Then run: ./deploy-ecs.sh"
