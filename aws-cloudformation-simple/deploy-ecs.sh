#!/bin/bash
# Deploy ECS services (task definitions + services)
# Run after: deploy-simple.sh, build-and-push.sh, and stack 04 (ECS + ALB) deployed.
#
# Requires: DB_PASSWORD (same as used in deploy-simple.sh for RDS)
# Optional: JWT_SECRET (defaults to a dev value)
#
# Config/env we set for each service (no need to edit config-repo):
#   - SPRING_DATASOURCE_URL   → from RDS CloudFormation outputs (per service)
#   - SPRING_DATASOURCE_USERNAME → admin (matches RDS MasterUsername)
#   - SPRING_DATASOURCE_PASSWORD → from your DB_PASSWORD env var
#   - JWT_SECRET              → from your JWT_SECRET env var (auth-service)
#   - CONFIG_SERVER_URL       → http://config-server.ecommerce.local:8888
#   - EUREKA_SERVER_URL       → http://eureka-server.ecommerce.local:8761/eureka/
# Spring Boot reads these env vars and overrides config-repo; config-repo is not updated for ECS.

set -e

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

PROJECT_NAME="ecommerce"
REGION="${AWS_REGION:-us-east-1}"

if [ -z "$DB_PASSWORD" ]; then
    echo -e "${RED}ERROR: DB_PASSWORD not set${NC}"
    echo "Run: export DB_PASSWORD='YourPassword123!'"
    exit 1
fi

JWT_SECRET="${JWT_SECRET:-dev-jwt-secret-change-in-production}"
ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
IMAGE_PREFIX="${ACCOUNT_ID}.dkr.ecr.${REGION}.amazonaws.com/${PROJECT_NAME}"
EXEC_ROLE="arn:aws:iam::${ACCOUNT_ID}:role/${PROJECT_NAME}-ecs-task-execution-role"
TASK_ROLE="arn:aws:iam::${ACCOUNT_ID}:role/${PROJECT_NAME}-ecs-task-role"

echo -e "${GREEN}================================${NC}"
echo -e "${GREEN}ECS Services Deployment${NC}"
echo -e "${GREEN}================================${NC}"
echo ""

# Get CloudFormation outputs
get_output() { aws cloudformation describe-stacks --stack-name "$1" --region "$REGION" --query "Stacks[0].Outputs[?OutputKey=='$2'].OutputValue" --output text; }

VPC_ID=$(get_output "${PROJECT_NAME}-vpc" "VPCId")
CLUSTER=$(get_output "${PROJECT_NAME}-ecs" "ECSClusterName")
SUBNET1=$(get_output "${PROJECT_NAME}-vpc" "PublicSubnet1Id")
SUBNET2=$(get_output "${PROJECT_NAME}-vpc" "PublicSubnet2Id")
ECS_SG=$(get_output "${PROJECT_NAME}-security" "ECSTasksSecurityGroupId")
TG_ARN=$(get_output "${PROJECT_NAME}-ecs" "ApiGatewayTargetGroupArn")
SVC_ROLE_ARN=$(get_output "${PROJECT_NAME}-ecs" "ECSServiceRoleArn")
SD_EUREKA=$(get_output "${PROJECT_NAME}-ecs" "SdEurekaArn")
SD_CONFIG=$(get_output "${PROJECT_NAME}-ecs" "SdConfigArn")
SD_AUTH=$(get_output "${PROJECT_NAME}-ecs" "SdAuthArn")
SD_INVENTORY=$(get_output "${PROJECT_NAME}-ecs" "SdInventoryArn")
SD_ORDER=$(get_output "${PROJECT_NAME}-ecs" "SdOrderArn")
SD_PAYMENT=$(get_output "${PROJECT_NAME}-ecs" "SdPaymentArn")
SD_APIGW=$(get_output "${PROJECT_NAME}-ecs" "SdApiGatewayArn")
SD_CART=$(get_output "${PROJECT_NAME}-ecs" "SdCartArn")
RDS_AUTH=$(get_output "${PROJECT_NAME}-rds" "AuthDBEndpoint")
RDS_INV=$(get_output "${PROJECT_NAME}-rds" "InventoryDBEndpoint")
RDS_ORDER=$(get_output "${PROJECT_NAME}-rds" "OrderDBEndpoint")
RDS_PAYMENT=$(get_output "${PROJECT_NAME}-rds" "PaymentDBEndpoint")

if [ -z "$CLUSTER" ] || [ "$CLUSTER" == "None" ]; then
    echo -e "${RED}ERROR: ECS stack (${PROJECT_NAME}-ecs) not found or missing outputs. Deploy stack 04 first.${NC}"
    exit 1
fi

echo "Cluster: $CLUSTER"
echo "Subnets: $SUBNET1, $SUBNET2"
echo ""

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
TASK_DEF_FILE=".task-def-$$.json"

# On Windows AWS CLI needs file://C:/path (two slashes after file:). On Unix use file:///path.
file_arg_for_aws() {
    local path=$1
    if [[ "$OSTYPE" == "msys" ]] || [[ "$OSTYPE" == "cygwin" ]]; then
        # Git Bash path /c/Users/... -> file://C:/Users/... (no third slash)
        echo "file://$(echo "$path" | sed 's|^/\([a-zA-Z]\)/|\1:/|' | sed 's|\\|/|g')"
    else
        echo "file://$path"
    fi
}

register_task() {
    local family=$1
    local json=$2
    local full_path="${SCRIPT_DIR}/${TASK_DEF_FILE}"
    echo "$json" > "$full_path"
    local file_arg
    file_arg=$(file_arg_for_aws "$full_path")
    aws ecs register-task-definition --cli-input-json "$file_arg" --region "$REGION" --no-cli-pager >/dev/null
    rm -f "$full_path"
    echo -e "${GREEN}✓ Registered $family${NC}"
}

# Wait until a service has at least 1 RUNNING task (like docker-compose depends_on)
# Usage: wait_for_service <service-name> [max-wait-seconds]
wait_for_service() {
    local name=$1
    local max_wait=${2:-300}
    local waited=0
    echo -e "${YELLOW}Waiting for $name to have a running task (max ${max_wait}s)...${NC}"
    while [ $waited -lt "$max_wait" ]; do
        local running
        running=$(aws ecs describe-services --cluster "$CLUSTER" --services "$name" --region "$REGION" \
            --query 'services[0].runningCount' --output text 2>/dev/null || echo "0")
        if [ "$running" != "None" ] && [ "$running" != "" ] && [ "$running" -ge 1 ] 2>/dev/null; then
            echo -e "${GREEN}✓ $name is running (runningCount=$running)${NC}"
            return 0
        fi
        sleep 15
        waited=$((waited + 15))
    done
    echo -e "${RED}Warning: $name did not have a running task within ${max_wait}s; continuing anyway${NC}"
    return 1
}

create_or_update_service() {
    local name=$1
    local family=$2
    local desired=$3
    local use_lb=$4       # "yes" to attach to ALB (api-gateway only)
    local registry_arn=$5  # optional Service Discovery registry ARN
    echo -e "${YELLOW}Service: $name${NC}"
    do_create() {
        local extra_args=""
        if [ "$use_lb" = "yes" ]; then
            extra_args="--load-balancers targetGroupArn=$TG_ARN,containerName=api-gateway,containerPort=8080"
        fi
        if [ -n "$registry_arn" ]; then
            extra_args="$extra_args --service-registries registryArn=$registry_arn"
        fi
        aws ecs create-service \
            --cluster "$CLUSTER" \
            --service-name "$name" \
            --task-definition "$family" \
            --desired-count "$desired" \
            --launch-type FARGATE \
            --network-configuration "awsvpcConfiguration={subnets=[$SUBNET1,$SUBNET2],securityGroups=[$ECS_SG],assignPublicIp=ENABLED}" \
            --enable-execute-command \
            --region "$REGION" \
            $extra_args \
            --no-cli-pager
        echo -e "${GREEN}✓ Created $name${NC}"
    }
    status=$(aws ecs describe-services --cluster "$CLUSTER" --services "$name" --region "$REGION" --query 'services[0].status' --output text 2>/dev/null || echo "MISSING")
    if [ "$status" = "ACTIVE" ]; then
        if aws ecs update-service --cluster "$CLUSTER" --service "$name" --task-definition "$family" --desired-count "$desired" --enable-execute-command --region "$REGION" --no-cli-pager 2>/dev/null; then
            echo -e "${GREEN}✓ Updated $name${NC}"
        else
            echo -e "${YELLOW}Service not ACTIVE or update failed; deleting and recreating $name...${NC}"
            aws ecs delete-service --cluster "$CLUSTER" --service "$name" --region "$REGION" --force --no-cli-pager >/dev/null 2>&1
            aws ecs wait services-inactive --cluster "$CLUSTER" --services "$name" --region "$REGION" 2>/dev/null || sleep 30
            do_create
        fi
    else
        if [ "$status" != "MISSING" ] && [ "$status" != "None" ]; then
            echo -e "${YELLOW}Service $name exists but status=$status; deleting before create...${NC}"
            aws ecs delete-service --cluster "$CLUSTER" --service "$name" --region "$REGION" --force --no-cli-pager >/dev/null 2>&1
            aws ecs wait services-inactive --cluster "$CLUSTER" --services "$name" --region "$REGION" 2>/dev/null || sleep 30
        fi
        do_create
    fi
}

# Escape for JSON
escape_json() { echo "$1" | sed 's/\\/\\\\/g; s/"/\\"/g'; }
DB_ESC=$(escape_json "$DB_PASSWORD")
JWT_ESC=$(escape_json "$JWT_SECRET")

# --- Task definitions (simple: env vars for DB and JWT) ---

register_task "ecommerce-eureka-server" "{
  \"family\": \"ecommerce-eureka-server\",
  \"networkMode\": \"awsvpc\",
  \"requiresCompatibilities\": [\"FARGATE\"],
  \"cpu\": \"512\",
  \"memory\": \"1024\",
  \"executionRoleArn\": \"$EXEC_ROLE\",
  \"taskRoleArn\": \"$TASK_ROLE\",
  \"containerDefinitions\": [{
    \"name\": \"eureka-server\",
    \"image\": \"${IMAGE_PREFIX}/eureka-server:latest\",
    \"essential\": true,
    \"portMappings\": [{\"containerPort\": 8761, \"protocol\": \"tcp\"}],
    \"environment\": [
      {\"name\": \"SPRING_PROFILES_ACTIVE\", \"value\": \"native\"},
      {\"name\": \"EUREKA_CLIENT_REGISTER_WITH_EUREKA\", \"value\": \"false\"},
      {\"name\": \"EUREKA_CLIENT_FETCH_REGISTRY\", \"value\": \"false\"}
    ],
    \"logConfiguration\": {
      \"logDriver\": \"awslogs\",
      \"options\": {
        \"awslogs-group\": \"/ecs/${PROJECT_NAME}-eureka-server\",
        \"awslogs-region\": \"$REGION\",
        \"awslogs-stream-prefix\": \"ecs\"
      }
    },
    \"healthCheck\": {
      \"command\": [\"CMD-SHELL\", \"wget --no-verbose --tries=1 --spider http://localhost:8761/actuator/health || exit 1\"],
      \"interval\": 30,
      \"timeout\": 5,
      \"retries\": 3,
      \"startPeriod\": 60
    }
  }]
}"

register_task "ecommerce-config-server" "{
  \"family\": \"ecommerce-config-server\",
  \"networkMode\": \"awsvpc\",
  \"requiresCompatibilities\": [\"FARGATE\"],
  \"cpu\": \"512\",
  \"memory\": \"1024\",
  \"executionRoleArn\": \"$EXEC_ROLE\",
  \"taskRoleArn\": \"$TASK_ROLE\",
  \"containerDefinitions\": [{
    \"name\": \"config-server\",
    \"image\": \"${IMAGE_PREFIX}/config-server:latest\",
    \"essential\": true,
    \"portMappings\": [{\"containerPort\": 8888, \"protocol\": \"tcp\"}],
    \"environment\": [
      {\"name\": \"SPRING_PROFILES_ACTIVE\", \"value\": \"native\"},
      {\"name\": \"EUREKA_SERVER_URL\", \"value\": \"http://eureka-server.ecommerce.local:8761/eureka/\"},
      {\"name\": \"SPRING_CLOUD_CONFIG_SERVER_NATIVE_SEARCH_LOCATIONS\", \"value\": \"file:/app/config-repo\"}
    ],
    \"logConfiguration\": {
      \"logDriver\": \"awslogs\",
      \"options\": {
        \"awslogs-group\": \"/ecs/${PROJECT_NAME}-config-server\",
        \"awslogs-region\": \"$REGION\",
        \"awslogs-stream-prefix\": \"ecs\"
      }
    },
    \"healthCheck\": {
      \"command\": [\"CMD-SHELL\", \"wget --no-verbose --tries=1 --spider http://localhost:8888/actuator/health || exit 1\"],
      \"interval\": 30,
      \"timeout\": 5,
      \"retries\": 3,
      \"startPeriod\": 60
    }
  }]
}"

register_task "ecommerce-auth-service" "{
  \"family\": \"ecommerce-auth-service\",
  \"networkMode\": \"awsvpc\",
  \"requiresCompatibilities\": [\"FARGATE\"],
  \"cpu\": \"1024\",
  \"memory\": \"2048\",
  \"executionRoleArn\": \"$EXEC_ROLE\",
  \"taskRoleArn\": \"$TASK_ROLE\",
  \"containerDefinitions\": [{
    \"name\": \"auth-service\",
    \"image\": \"${IMAGE_PREFIX}/auth-service:latest\",
    \"essential\": true,
    \"portMappings\": [{\"containerPort\": 8082, \"protocol\": \"tcp\"}],
    \"environment\": [
      {\"name\": \"SPRING_PROFILES_ACTIVE\", \"value\": \"native\"},
      {\"name\": \"CONFIG_SERVER_URL\", \"value\": \"http://config-server.ecommerce.local:8888\"},
      {\"name\": \"EUREKA_SERVER_URL\", \"value\": \"http://eureka-server.ecommerce.local:8761/eureka/\"},
      {\"name\": \"SPRING_DATASOURCE_URL\", \"value\": \"jdbc:mysql://${RDS_AUTH}:3306/auth_service_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC\"},
      {\"name\": \"SPRING_DATASOURCE_USERNAME\", \"value\": \"admin\"},
      {\"name\": \"SPRING_DATASOURCE_PASSWORD\", \"value\": \"$DB_ESC\"},
      {\"name\": \"JWT_SECRET\", \"value\": \"$JWT_ESC\"},
      {\"name\": \"MANAGEMENT_ZIPKIN_TRACING_ENDPOINT\", \"value\": \"http://zipkin.ecommerce.local:9411/api/v2/spans\"},
      {\"name\": \"MANAGEMENT_TRACING_SAMPLING_PROBABILITY\", \"value\": \"1.0\"},
      {\"name\": \"EUREKA_INSTANCE_HOSTNAME\", \"value\": \"auth-service.ecommerce.local\"},
      {\"name\": \"EUREKA_INSTANCE_PREFER_IP_ADDRESS\", \"value\": \"false\"},
      {\"name\": \"EUREKA_INSTANCE_NON_SECURE_PORT\", \"value\": \"8082\"}
    ],
    \"logConfiguration\": {
      \"logDriver\": \"awslogs\",
      \"options\": {
        \"awslogs-group\": \"/ecs/${PROJECT_NAME}-auth-service\",
        \"awslogs-region\": \"$REGION\",
        \"awslogs-stream-prefix\": \"ecs\"
      }
    },
    \"healthCheck\": {
      \"command\": [\"CMD-SHELL\", \"wget --no-verbose --tries=1 --spider http://localhost:8082/actuator/health || exit 1\"],
      \"interval\": 30,
      \"timeout\": 5,
      \"retries\": 3,
      \"startPeriod\": 90
    }
  }]
}"

register_task "ecommerce-inventory-service" "{
  \"family\": \"ecommerce-inventory-service\",
  \"networkMode\": \"awsvpc\",
  \"requiresCompatibilities\": [\"FARGATE\"],
  \"cpu\": \"1024\",
  \"memory\": \"2048\",
  \"executionRoleArn\": \"$EXEC_ROLE\",
  \"taskRoleArn\": \"$TASK_ROLE\",
  \"containerDefinitions\": [{
    \"name\": \"inventory-service\",
    \"image\": \"${IMAGE_PREFIX}/inventory-service:latest\",
    \"essential\": true,
    \"portMappings\": [{\"containerPort\": 8083, \"protocol\": \"tcp\"}],
    \"environment\": [
      {\"name\": \"SPRING_PROFILES_ACTIVE\", \"value\": \"native\"},
      {\"name\": \"CONFIG_SERVER_URL\", \"value\": \"http://config-server.ecommerce.local:8888\"},
      {\"name\": \"EUREKA_SERVER_URL\", \"value\": \"http://eureka-server.ecommerce.local:8761/eureka/\"},
      {\"name\": \"SPRING_DATASOURCE_URL\", \"value\": \"jdbc:mysql://${RDS_INV}:3306/inventory_service_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC\"},
      {\"name\": \"SPRING_DATASOURCE_USERNAME\", \"value\": \"admin\"},
      {\"name\": \"SPRING_DATASOURCE_PASSWORD\", \"value\": \"$DB_ESC\"},
      {\"name\": \"JWT_SECRET\", \"value\": \"$JWT_ESC\"},
      {\"name\": \"MANAGEMENT_ZIPKIN_TRACING_ENDPOINT\", \"value\": \"http://zipkin.ecommerce.local:9411/api/v2/spans\"},
      {\"name\": \"EUREKA_INSTANCE_HOSTNAME\", \"value\": \"inventory-service.ecommerce.local\"},
      {\"name\": \"EUREKA_INSTANCE_PREFER_IP_ADDRESS\", \"value\": \"false\"},
      {\"name\": \"EUREKA_INSTANCE_NON_SECURE_PORT\", \"value\": \"8083\"}
    ],
    \"logConfiguration\": {
      \"logDriver\": \"awslogs\",
      \"options\": {
        \"awslogs-group\": \"/ecs/${PROJECT_NAME}-inventory-service\",
        \"awslogs-region\": \"$REGION\",
        \"awslogs-stream-prefix\": \"ecs\"
      }
    },
    \"healthCheck\": {
      \"command\": [\"CMD-SHELL\", \"wget --no-verbose --tries=1 --spider http://localhost:8083/actuator/health || exit 1\"],
      \"interval\": 30,
      \"timeout\": 5,
      \"retries\": 3,
      \"startPeriod\": 90
    }
  }]
}"

register_task "ecommerce-order-service" "{
  \"family\": \"ecommerce-order-service\",
  \"networkMode\": \"awsvpc\",
  \"requiresCompatibilities\": [\"FARGATE\"],
  \"cpu\": \"1024\",
  \"memory\": \"2048\",
  \"executionRoleArn\": \"$EXEC_ROLE\",
  \"taskRoleArn\": \"$TASK_ROLE\",
  \"containerDefinitions\": [{
    \"name\": \"order-service\",
    \"image\": \"${IMAGE_PREFIX}/order-service:latest\",
    \"essential\": true,
    \"portMappings\": [{\"containerPort\": 8082, \"protocol\": \"tcp\"}],
    \"environment\": [
      {\"name\": \"SPRING_PROFILES_ACTIVE\", \"value\": \"native\"},
      {\"name\": \"CONFIG_SERVER_URL\", \"value\": \"http://config-server.ecommerce.local:8888\"},
      {\"name\": \"EUREKA_SERVER_URL\", \"value\": \"http://eureka-server.ecommerce.local:8761/eureka/\"},
      {\"name\": \"SPRING_DATASOURCE_URL\", \"value\": \"jdbc:mysql://${RDS_ORDER}:3306/order_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC\"},
      {\"name\": \"SPRING_DATASOURCE_USERNAME\", \"value\": \"admin\"},
      {\"name\": \"SPRING_DATASOURCE_PASSWORD\", \"value\": \"$DB_ESC\"},
      {\"name\": \"JWT_SECRET\", \"value\": \"$JWT_ESC\"},
      {\"name\": \"MANAGEMENT_ZIPKIN_TRACING_ENDPOINT\", \"value\": \"http://zipkin.ecommerce.local:9411/api/v2/spans\"},
      {\"name\": \"EUREKA_INSTANCE_HOSTNAME\", \"value\": \"order-service.ecommerce.local\"},
      {\"name\": \"EUREKA_INSTANCE_PREFER_IP_ADDRESS\", \"value\": \"false\"},
      {\"name\": \"EUREKA_INSTANCE_NON_SECURE_PORT\", \"value\": \"8082\"}
    ],
    \"logConfiguration\": {
      \"logDriver\": \"awslogs\",
      \"options\": {
        \"awslogs-group\": \"/ecs/${PROJECT_NAME}-order-service\",
        \"awslogs-region\": \"$REGION\",
        \"awslogs-stream-prefix\": \"ecs\"
      }
    },
    \"healthCheck\": {
      \"command\": [\"CMD-SHELL\", \"wget --no-verbose --tries=1 --spider http://localhost:8082/actuator/health || exit 1\"],
      \"interval\": 30,
      \"timeout\": 5,
      \"retries\": 3,
      \"startPeriod\": 90
    }
  }]
}"

register_task "ecommerce-payment-service" "{
  \"family\": \"ecommerce-payment-service\",
  \"networkMode\": \"awsvpc\",
  \"requiresCompatibilities\": [\"FARGATE\"],
  \"cpu\": \"1024\",
  \"memory\": \"2048\",
  \"executionRoleArn\": \"$EXEC_ROLE\",
  \"taskRoleArn\": \"$TASK_ROLE\",
  \"containerDefinitions\": [{
    \"name\": \"payment-service\",
    \"image\": \"${IMAGE_PREFIX}/payment-service:latest\",
    \"essential\": true,
    \"portMappings\": [{\"containerPort\": 8085, \"protocol\": \"tcp\"}],
    \"environment\": [
      {\"name\": \"SPRING_PROFILES_ACTIVE\", \"value\": \"native\"},
      {\"name\": \"CONFIG_SERVER_URL\", \"value\": \"http://config-server.ecommerce.local:8888\"},
      {\"name\": \"EUREKA_SERVER_URL\", \"value\": \"http://eureka-server.ecommerce.local:8761/eureka/\"},
      {\"name\": \"SPRING_DATASOURCE_URL\", \"value\": \"jdbc:mysql://${RDS_PAYMENT}:3306/payment_service_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC\"},
      {\"name\": \"SPRING_DATASOURCE_USERNAME\", \"value\": \"admin\"},
      {\"name\": \"SPRING_DATASOURCE_PASSWORD\", \"value\": \"$DB_ESC\"},
      {\"name\": \"JWT_SECRET\", \"value\": \"$JWT_ESC\"},
      {\"name\": \"MANAGEMENT_ZIPKIN_TRACING_ENDPOINT\", \"value\": \"http://zipkin.ecommerce.local:9411/api/v2/spans\"},
      {\"name\": \"EUREKA_INSTANCE_HOSTNAME\", \"value\": \"payment-service.ecommerce.local\"},
      {\"name\": \"EUREKA_INSTANCE_PREFER_IP_ADDRESS\", \"value\": \"false\"},
      {\"name\": \"EUREKA_INSTANCE_NON_SECURE_PORT\", \"value\": \"8085\"}
    ],
    \"logConfiguration\": {
      \"logDriver\": \"awslogs\",
      \"options\": {
        \"awslogs-group\": \"/ecs/${PROJECT_NAME}-payment-service\",
        \"awslogs-region\": \"$REGION\",
        \"awslogs-stream-prefix\": \"ecs\"
      }
    },
    \"healthCheck\": {
      \"command\": [\"CMD-SHELL\", \"wget --no-verbose --tries=1 --spider http://localhost:8085/actuator/health || exit 1\"],
      \"interval\": 30,
      \"timeout\": 5,
      \"retries\": 3,
      \"startPeriod\": 90
    }
  }]
}"

register_task "ecommerce-api-gateway" "{
  \"family\": \"ecommerce-api-gateway\",
  \"networkMode\": \"awsvpc\",
  \"requiresCompatibilities\": [\"FARGATE\"],
  \"cpu\": \"1024\",
  \"memory\": \"2048\",
  \"executionRoleArn\": \"$EXEC_ROLE\",
  \"taskRoleArn\": \"$TASK_ROLE\",
  \"containerDefinitions\": [{
    \"name\": \"api-gateway\",
    \"image\": \"${IMAGE_PREFIX}/api-gateway:latest\",
    \"essential\": true,
    \"portMappings\": [{\"containerPort\": 8080, \"protocol\": \"tcp\"}],
    \"environment\": [
      {\"name\": \"SPRING_PROFILES_ACTIVE\", \"value\": \"native\"},
      {\"name\": \"CONFIG_SERVER_URL\", \"value\": \"http://config-server.ecommerce.local:8888\"},
      {\"name\": \"EUREKA_SERVER_URL\", \"value\": \"http://eureka-server.ecommerce.local:8761/eureka/\"},
      {\"name\": \"MANAGEMENT_ZIPKIN_TRACING_ENDPOINT\", \"value\": \"http://zipkin.ecommerce.local:9411/api/v2/spans\"},
      {\"name\": \"EUREKA_INSTANCE_HOSTNAME\", \"value\": \"api-gateway.ecommerce.local\"},
      {\"name\": \"EUREKA_INSTANCE_PREFER_IP_ADDRESS\", \"value\": \"false\"},
      {\"name\": \"EUREKA_INSTANCE_NON_SECURE_PORT\", \"value\": \"8080\"}
    ],
    \"logConfiguration\": {
      \"logDriver\": \"awslogs\",
      \"options\": {
        \"awslogs-group\": \"/ecs/${PROJECT_NAME}-api-gateway\",
        \"awslogs-region\": \"$REGION\",
        \"awslogs-stream-prefix\": \"ecs\"
      }
    },
    \"healthCheck\": {
      \"command\": [\"CMD-SHELL\", \"wget --no-verbose --tries=1 --spider http://localhost:8080/actuator/health || exit 1\"],
      \"interval\": 30,
      \"timeout\": 5,
      \"retries\": 3,
      \"startPeriod\": 90
    }
  }]
}"

# Cart-service: same Fargate task with MongoDB + Redis as sidecars (share localhost)
register_task "ecommerce-cart-service" "{
  \"family\": \"ecommerce-cart-service\",
  \"networkMode\": \"awsvpc\",
  \"requiresCompatibilities\": [\"FARGATE\"],
  \"cpu\": \"2048\",
  \"memory\": \"4096\",
  \"executionRoleArn\": \"$EXEC_ROLE\",
  \"taskRoleArn\": \"$TASK_ROLE\",
  \"containerDefinitions\": [
    {
      \"name\": \"mongodb\",
      \"image\": \"mongo:7\",
      \"essential\": true,
      \"portMappings\": [{\"containerPort\": 27017, \"protocol\": \"tcp\"}],
      \"logConfiguration\": {
        \"logDriver\": \"awslogs\",
        \"options\": {
          \"awslogs-group\": \"/ecs/${PROJECT_NAME}-cart-service\",
          \"awslogs-region\": \"$REGION\",
          \"awslogs-stream-prefix\": \"ecs\"
        }
      }
    },
    {
      \"name\": \"redis\",
      \"image\": \"redis:7-alpine\",
      \"essential\": true,
      \"command\": [\"redis-server\", \"--requirepass\", \"password\"],
      \"portMappings\": [{\"containerPort\": 6379, \"protocol\": \"tcp\"}],
      \"logConfiguration\": {
        \"logDriver\": \"awslogs\",
        \"options\": {
          \"awslogs-group\": \"/ecs/${PROJECT_NAME}-cart-service\",
          \"awslogs-region\": \"$REGION\",
          \"awslogs-stream-prefix\": \"ecs\"
        }
      }
    },
    {
      \"name\": \"cart-service\",
      \"image\": \"${IMAGE_PREFIX}/cart-service:latest\",
      \"essential\": true,
      \"dependsOn\": [
        {\"containerName\": \"mongodb\", \"condition\": \"START\"},
        {\"containerName\": \"redis\", \"condition\": \"START\"}
      ],
      \"portMappings\": [{\"containerPort\": 8086, \"protocol\": \"tcp\"}],
      \"environment\": [
        {\"name\": \"SPRING_PROFILES_ACTIVE\", \"value\": \"native\"},
        {\"name\": \"CONFIG_SERVER_URL\", \"value\": \"http://config-server.ecommerce.local:8888\"},
        {\"name\": \"EUREKA_SERVER_URL\", \"value\": \"http://eureka-server.ecommerce.local:8761/eureka/\"},
        {\"name\": \"SPRING_DATA_MONGODB_URI\", \"value\": \"mongodb://localhost:27017/cart_service_db\"},
        {\"name\": \"REDIS_HOST\", \"value\": \"localhost\"},
        {\"name\": \"REDIS_PORT\", \"value\": \"6379\"},
        {\"name\": \"REDIS_PASSWORD\", \"value\": \"password\"},
        {\"name\": \"JWT_SECRET\", \"value\": \"$JWT_ESC\"},
        {\"name\": \"INVENTORY_SERVICE_URL\", \"value\": \"http://inventory-service.ecommerce.local:8083\"},
        {\"name\": \"MANAGEMENT_ZIPKIN_TRACING_ENDPOINT\", \"value\": \"http://zipkin.ecommerce.local:9411/api/v2/spans\"},
        {\"name\": \"EUREKA_INSTANCE_HOSTNAME\", \"value\": \"cart-service.ecommerce.local\"},
        {\"name\": \"EUREKA_INSTANCE_PREFER_IP_ADDRESS\", \"value\": \"false\"},
        {\"name\": \"EUREKA_INSTANCE_NON_SECURE_PORT\", \"value\": \"8086\"}
      ],
      \"logConfiguration\": {
        \"logDriver\": \"awslogs\",
        \"options\": {
          \"awslogs-group\": \"/ecs/${PROJECT_NAME}-cart-service\",
          \"awslogs-region\": \"$REGION\",
          \"awslogs-stream-prefix\": \"ecs\"
        }
      },
      \"healthCheck\": {
        \"command\": [\"CMD-SHELL\", \"wget --no-verbose --tries=1 --spider http://localhost:8086/actuator/health || exit 1\"],
        \"interval\": 30,
        \"timeout\": 5,
        \"retries\": 3,
        \"startPeriod\": 120
      }
    }
  ]
}"

echo ""
echo -e "${YELLOW}Creating/updating ECS services...${NC}"
echo ""

# Tier 1: Foundation (like docker-compose depends_on - start these first)
create_or_update_service "eureka-server"       "ecommerce-eureka-server"       1 "no"  "$SD_EUREKA"
create_or_update_service "config-server"       "ecommerce-config-server"       1 "no"  "$SD_CONFIG"
wait_for_service "eureka-server" 300
wait_for_service "config-server" 300

# Tier 2: Services that depend on Eureka + Config Server
create_or_update_service "auth-service"        "ecommerce-auth-service"        1 "no"  "$SD_AUTH"
create_or_update_service "inventory-service"   "ecommerce-inventory-service"   1 "no"  "$SD_INVENTORY"
create_or_update_service "order-service"      "ecommerce-order-service"       1 "no"  "$SD_ORDER"
create_or_update_service "payment-service"     "ecommerce-payment-service"     1 "no"  "$SD_PAYMENT"
create_or_update_service "api-gateway"         "ecommerce-api-gateway"         1 "yes" "$SD_APIGW"
create_or_update_service "cart-service"       "ecommerce-cart-service"        1 "no"  "$SD_CART"

echo ""
echo -e "${GREEN}================================${NC}"
echo -e "${GREEN}ECS deployment complete${NC}"
echo -e "${GREEN}================================${NC}"
ALB_DNS=$(get_output "${PROJECT_NAME}-ecs" "ALBDnsName")
echo ""
echo "ALB URL: http://${ALB_DNS}"
echo "Allow a few minutes for tasks to become healthy, then open the URL above."
echo ""
