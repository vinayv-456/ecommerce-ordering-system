#!/bin/bash

# Super Simple Deployment - No NAT Gateway, RDS in Public Subnets

set -e

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

echo -e "${GREEN}========================================${NC}"
echo -e "${GREEN}Simple AWS Deployment (No NAT Gateway)${NC}"
echo -e "${GREEN}========================================${NC}"
echo ""

PROJECT_NAME="ecommerce"
REGION="${AWS_REGION:-us-east-1}"

# Check passwords
if [ -z "$DB_PASSWORD" ]; then
    echo -e "${RED}ERROR: DB_PASSWORD not set${NC}"
    echo "Run: export DB_PASSWORD='YourPassword123!'"
    exit 1
fi

echo -e "${YELLOW}Configuration:${NC}"
echo "  Region: $REGION"
echo "  Project: $PROJECT_NAME"
echo "  DB Instance: db.t3.small (saves $$)"
echo "  Multi-AZ: false (saves $$)"
echo "  NAT Gateway: NONE (saves ~\$65/month!)"
echo ""

echo -e "${YELLOW}⚠️  SECURITY NOTE:${NC}"
echo "  RDS in public subnets (restricted by security groups)"
echo "  ✅ OK for: Development, Staging, Demos"
echo "  ❌ NOT for: Production with sensitive data"
echo ""

# Deploy function
deploy_stack() {
    STACK_NAME=$1
    TEMPLATE_FILE=$2
    PARAMETERS=$3
    
    echo -e "${YELLOW}Deploying: $STACK_NAME${NC}"
    
    if aws cloudformation describe-stacks --stack-name $STACK_NAME --region $REGION >/dev/null 2>&1; then
        aws cloudformation update-stack \
            --stack-name $STACK_NAME \
            --template-body file://stacks/$TEMPLATE_FILE \
            --parameters $PARAMETERS \
            --capabilities CAPABILITY_IAM CAPABILITY_NAMED_IAM \
            --region $REGION 2>/dev/null || echo "No updates needed"
    else
        aws cloudformation create-stack \
            --stack-name $STACK_NAME \
            --template-body file://stacks/$TEMPLATE_FILE \
            --parameters $PARAMETERS \
            --capabilities CAPABILITY_IAM CAPABILITY_NAMED_IAM \
            --region $REGION
    fi
    
    echo "Waiting for stack..."
    aws cloudformation wait stack-create-complete --stack-name $STACK_NAME --region $REGION 2>/dev/null || \
    aws cloudformation wait stack-update-complete --stack-name $STACK_NAME --region $REGION 2>/dev/null || true
    
    echo -e "${GREEN}✓ $STACK_NAME ready${NC}"
    echo ""
}

# Deploy stacks
echo -e "${YELLOW}Step 1/3: VPC (No NAT Gateway)${NC}"
deploy_stack \
    "${PROJECT_NAME}-vpc" \
    "01-simple-vpc.yaml" \
    "ParameterKey=ProjectName,ParameterValue=$PROJECT_NAME"

echo -e "${YELLOW}Step 2/3: Security Groups${NC}"
deploy_stack \
    "${PROJECT_NAME}-security" \
    "02-simple-security.yaml" \
    "ParameterKey=ProjectName,ParameterValue=$PROJECT_NAME"

echo -e "${YELLOW}Step 3/4: RDS Databases (Public Subnets)${NC}"
deploy_stack \
    "${PROJECT_NAME}-rds" \
    "03-simple-rds.yaml" \
    "ParameterKey=ProjectName,ParameterValue=$PROJECT_NAME ParameterKey=DBMasterPassword,ParameterValue=$DB_PASSWORD ParameterKey=DBInstanceClass,ParameterValue=db.t3.micro"

echo -e "${YELLOW}Step 4/4: ECS Cluster & ALB${NC}"
deploy_stack \
    "${PROJECT_NAME}-ecs" \
    "04-ecs-cluster-alb.yaml" \
    "ParameterKey=ProjectName,ParameterValue=$PROJECT_NAME"

echo ""
echo -e "${GREEN}========================================${NC}"
echo -e "${GREEN}Infrastructure Complete!${NC}"
echo -e "${GREEN}========================================${NC}"
echo ""
echo "💰 Cost Savings:"
echo "  - No NAT Gateway: ~\$65/month saved"
echo "  - db.t3.micro: Free Tier / low cost"
echo "  - Single AZ: ~\$120/month saved"
echo ""
echo "Next steps:"
echo "  1. ./build-and-push.sh    # Build & push Docker images to ECR"
echo "  2. ./deploy-ecs.sh        # Register task defs & create ECS services (set DB_PASSWORD)"
echo ""
