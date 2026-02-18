#!/bin/bash

# Check deployment status

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

echo -e "${GREEN}================================${NC}"
echo -e "${GREEN}Deployment Status Check${NC}"
echo -e "${GREEN}================================${NC}"
echo ""

# Check CloudFormation stacks
echo -e "${YELLOW}CloudFormation Stacks:${NC}"
aws cloudformation list-stacks \
  --stack-status-filter CREATE_COMPLETE CREATE_IN_PROGRESS ROLLBACK_COMPLETE \
  --query 'StackSummaries[?starts_with(StackName, `ecommerce`)].[StackName,StackStatus]' \
  --output table

echo ""

# Check RDS instances
echo -e "${YELLOW}RDS Databases:${NC}"
aws rds describe-db-instances \
  --query 'DBInstances[?starts_with(DBInstanceIdentifier, `ecommerce`)].[DBInstanceIdentifier,DBInstanceStatus,DBInstanceClass,AllocatedStorage]' \
  --output table

echo ""

# Get RDS endpoints if available
echo -e "${YELLOW}RDS Endpoints:${NC}"
aws cloudformation describe-stacks --stack-name ecommerce-rds \
  --query 'Stacks[0].Outputs[*].[OutputKey,OutputValue]' \
  --output table 2>/dev/null || echo "Stack not ready yet"

echo ""
