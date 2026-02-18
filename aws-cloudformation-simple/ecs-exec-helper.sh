#!/bin/bash
# ECS Exec helper - open a shell in a running task or run a one-off command.
# Requires: ECS Exec enabled (stack 04 updated, deploy-ecs.sh run with --enable-execute-command).
# Your IAM user/role needs: ecs:ExecuteCommand, ssm:StartSession (and resource for the task).
#
# Usage:
#   ./ecs-exec-helper.sh                    # list service names
#   ./ecs-exec-helper.sh api-gateway        # interactive shell in api-gateway task
#   ./ecs-exec-helper.sh auth-service "wget -qO- http://auth-service.ecommerce.local:8082/actuator/health"

set -e
PROJECT_NAME="${PROJECT_NAME:-ecommerce}"
REGION="${AWS_REGION:-us-east-1}"
CLUSTER="${PROJECT_NAME}-cluster"

SERVICE="${1:-}"
CMD="${2:-}"

if [ -z "$SERVICE" ]; then
    echo "Usage: $0 <service-name> [command]"
    echo "  service-name: e.g. api-gateway, auth-service, eureka-server, config-server"
    echo "  command: optional; if omitted, starts interactive /bin/sh"
    echo ""
    echo "Examples:"
    echo "  $0 api-gateway"
    echo "  $0 auth-service \"wget -qO- http://auth-service.ecommerce.local:8082/actuator/health\""
    echo "  $0 api-gateway \"wget -qO- http://auth-service.ecommerce.local:8082/actuator/health\""
    exit 0
fi

TASK_ARN=$(aws ecs list-tasks --cluster "$CLUSTER" --service-name "$SERVICE" --desired-status RUNNING --region "$REGION" --query "taskArns[0]" --output text 2>/dev/null)
if [ -z "$TASK_ARN" ] || [ "$TASK_ARN" = "None" ]; then
    echo "No running task found for service: $SERVICE"
    exit 1
fi
TASK_ID="${TASK_ARN##*/}"

CONTAINER="$SERVICE"
if [ "$SERVICE" = "eureka-server" ]; then
    CONTAINER="eureka-server"
elif [ "$SERVICE" = "config-server" ]; then
    CONTAINER="config-server"
fi

if [ -n "$CMD" ]; then
    echo "Running in $SERVICE (task $TASK_ID): $CMD"
    aws ecs execute-command --cluster "$CLUSTER" --task "$TASK_ID" --container "$CONTAINER" --command "$CMD" --no-interactive --region "$REGION"
else
    echo "Opening shell in $SERVICE (task $TASK_ID). Type 'exit' to leave."
    aws ecs execute-command --cluster "$CLUSTER" --task "$TASK_ID" --container "$CONTAINER" --interactive --command "/bin/sh" --region "$REGION"
fi
