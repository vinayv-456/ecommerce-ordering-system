#!/bin/bash
# Build and push Docker images to ECR (simple deployment)
# Run from: aws-cloudformation-simple/ (project root = parent directory)
#
# Usage:
#   ./build-and-push.sh              # Build all services
#   ./build-and-push.sh api-gateway  # Build only api-gateway

set -e

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"

# Optional: build only specified service
SINGLE_SERVICE="${1:-}"

echo -e "${GREEN}================================${NC}"
echo -e "${GREEN}Building Docker Images${NC}"
[ -n "$SINGLE_SERVICE" ] && echo -e "${GREEN}(single: $SINGLE_SERVICE)${NC}"
echo -e "${GREEN}================================${NC}"
echo ""

PROJECT_NAME="ecommerce"
REGION="${AWS_REGION:-us-east-1}"
ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
ECR_REGISTRY="${ACCOUNT_ID}.dkr.ecr.${REGION}.amazonaws.com"

echo "AWS Account: $ACCOUNT_ID"
echo "ECR Registry: $ECR_REGISTRY"
echo "Region: $REGION"
echo "Project root: $PROJECT_ROOT"
echo ""

cd "$PROJECT_ROOT"

echo -e "${YELLOW}Logging in to ECR...${NC}"
aws ecr get-login-password --region "$REGION" | docker login --username AWS --password-stdin "$ECR_REGISTRY"

SERVICES="eureka-server config-server api-gateway auth-service inventory-service order-service payment-service cart-service frontend"

# If single service requested, filter to just that one
if [ -n "$SINGLE_SERVICE" ]; then
    SERVICES="$SINGLE_SERVICE"
fi

for SERVICE in $SERVICES; do
    aws ecr describe-repositories --repository-names "${PROJECT_NAME}/${SERVICE}" --region "$REGION" >/dev/null 2>&1 || \
    aws ecr create-repository --repository-name "${PROJECT_NAME}/${SERVICE}" --region "$REGION" >/dev/null
done

echo -e "${GREEN}✓ ECR repositories ready${NC}"
echo ""

for SERVICE in $SERVICES; do
    echo -e "${YELLOW}Building $SERVICE...${NC}"
    case $SERVICE in
        inventory-service) DOCKERFILE="./Inventory-service/Dockerfile" ;;
        *)                 DOCKERFILE="./$SERVICE/Dockerfile" ;;
    esac
    if [ -f "$DOCKERFILE" ]; then
        IMAGE_NAME="${ECR_REGISTRY}/${PROJECT_NAME}/${SERVICE}:latest"
        docker build -f "$DOCKERFILE" -t "$IMAGE_NAME" . --quiet
        docker push "$IMAGE_NAME" --quiet
        echo -e "${GREEN}✓ $SERVICE${NC}"
    else
        echo -e "${RED}✗ Dockerfile not found: $DOCKERFILE${NC}"
    fi
done

echo ""
echo -e "${GREEN}================================${NC}"
echo -e "${GREEN}All images built and pushed${NC}"
echo -e "${GREEN}================================${NC}"
echo ""
echo "Next: run ./deploy-ecs.sh (with DB_PASSWORD set) to create ECS services"
echo ""
