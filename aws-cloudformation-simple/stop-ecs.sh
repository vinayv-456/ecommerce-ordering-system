#!/bin/bash
# Stop all ECS services (set desired count to 0) and RDS instances to avoid charges when not in use.
# Run manually when done with the environment.
# To start again: run deploy-ecs.sh, then start RDS with ./start-rds.sh
#
# Usage:
#   ./stop-ecs.sh           # Stop ECS + RDS
#   ./stop-ecs.sh --ecs-only  # Stop ECS only (leave RDS running)
#   ./stop-ecs.sh --rds-only  # Stop RDS only

set -e

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

PROJECT_NAME="ecommerce"
REGION="${AWS_REGION:-us-east-1}"

# Parse args
STOP_ECS=true
STOP_RDS=true
for arg in "$@"; do
    case $arg in
        --ecs-only) STOP_RDS=false ;;
        --rds-only) STOP_ECS=false ;;
    esac
done

# All ECS services (same order as deploy-ecs.sh)
SERVICES=(
  "api-gateway"
  "cart-service"
  "payment-service"
  "order-service"
  "inventory-service"
  "auth-service"
  "config-server"
  "eureka-server"
)

# RDS instance IDs (from 03-simple-rds.yaml)
RDS_INSTANCES=(
  "${PROJECT_NAME}-auth-db"
  "${PROJECT_NAME}-inventory-db"
  "${PROJECT_NAME}-order-db"
  "${PROJECT_NAME}-payment-db"
)

echo -e "${YELLOW}================================${NC}"
echo -e "${YELLOW}Stopping Environment${NC}"
echo -e "${YELLOW}================================${NC}"

if [ "$STOP_ECS" = true ]; then
    echo ""
    echo -e "${YELLOW}Stopping ECS Services (desired count = 0)...${NC}"
    get_output() { aws cloudformation describe-stacks --stack-name "$1" --region "$REGION" --query "Stacks[0].Outputs[?OutputKey=='$2'].OutputValue" --output text 2>/dev/null; }

    CLUSTER=$(get_output "${PROJECT_NAME}-ecs" "ECSClusterName")
    if [ -z "$CLUSTER" ] || [ "$CLUSTER" == "None" ]; then
        echo -e "${YELLOW}  ECS stack (${PROJECT_NAME}-ecs) not found, skipping ECS${NC}"
    else
        echo "  Cluster: $CLUSTER"
        for svc in "${SERVICES[@]}"; do
            status=$(aws ecs describe-services --cluster "$CLUSTER" --services "$svc" --region "$REGION" --query 'services[0].status' --output text 2>/dev/null || echo "MISSING")
            if [ "$status" = "ACTIVE" ]; then
                aws ecs update-service --cluster "$CLUSTER" --service "$svc" --desired-count 0 --region "$REGION" --no-cli-pager >/dev/null
                echo -e "  ${GREEN}✓ $svc → desiredCount=0${NC}"
            else
                echo -e "  ${YELLOW}- $svc (not active, skipping)${NC}"
            fi
        done
    fi
fi

if [ "$STOP_RDS" = true ]; then
    echo ""
    echo -e "${YELLOW}Stopping RDS instances...${NC}"
    for instance in "${RDS_INSTANCES[@]}"; do
        status=$(aws rds describe-db-instances --db-instance-identifier "$instance" --region "$REGION" --query 'DBInstances[0].DBInstanceStatus' --output text 2>/dev/null || echo "NOT_FOUND")
        if [ "$status" = "NOT_FOUND" ]; then
            echo -e "  ${YELLOW}- $instance (not found, skipping)${NC}"
        elif [ "$status" = "available" ]; then
            aws rds stop-db-instance --db-instance-identifier "$instance" --region "$REGION" --no-cli-pager >/dev/null
            echo -e "  ${GREEN}✓ $instance → stopping${NC}"
        elif [ "$status" = "stopping" ] || [ "$status" = "stopped" ]; then
            echo -e "  ${YELLOW}- $instance (already $status)${NC}"
        else
            echo -e "  ${YELLOW}- $instance (status=$status, skipping)${NC}"
        fi
    done
fi

echo ""
echo -e "${GREEN}Done.${NC}"
if [ "$STOP_ECS" = true ]; then
    echo "ECS: Tasks will drain over the next few minutes."
fi
if [ "$STOP_RDS" = true ]; then
    echo "RDS: Instances will stop in 5-10 minutes."
fi
echo ""
echo "To start again:"
echo "  RDS:  ./start-rds.sh  (start RDS first, wait ~5 min)"
echo "  ECS:  ./deploy-ecs.sh"
