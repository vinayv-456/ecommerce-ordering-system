#!/bin/bash
# Debug 403 on /api/auth/register - trace where 403 comes from
# Run from aws-cloudformation-simple/ with AWS CLI configured.
# Use: MSYS_NO_PATHCONV=1 ./debug-403.sh  (on Windows Git Bash)

set -e
export MSYS_NO_PATHCONV=1 2>/dev/null || true

PROJECT_NAME="${PROJECT_NAME:-ecommerce}"
REGION="${AWS_REGION:-us-east-1}"
CLUSTER="${PROJECT_NAME}-cluster"
ALB_DNS=$(aws cloudformation describe-stacks --stack-name ${PROJECT_NAME}-ecs --region "$REGION" \
  --query "Stacks[0].Outputs[?OutputKey=='ALBDnsName'].OutputValue" --output text 2>/dev/null || echo "")

echo "=== 403 Debug: /api/auth/register ==="
echo ""

if [ -n "$ALB_DNS" ] && [ "$ALB_DNS" != "None" ]; then
  echo "1a. curl WITHOUT Origin (often 200; CORS not applied):"
  HTTP_CODE=$(curl -s -o /tmp/debug-403-response.json -w "%{http_code}" -X POST \
    "http://${ALB_DNS}/api/auth/register" \
    -H "Content-Type: application/json" \
    -d '{"email":"debug-test@example.com","password":"Test123!","role":"USER"}' 2>/dev/null || echo "000")
  echo "    HTTP $HTTP_CODE"
  if [ -f /tmp/debug-403-response.json ]; then
    echo "    Body: $(cat /tmp/debug-403-response.json | head -1)"
    rm -f /tmp/debug-403-response.json
  fi
  echo ""

  echo "1b. curl WITH Origin (simulates browser/Postman - if 403 here, CORS is the cause):"
  HTTP_CODE_ORIGIN=$(curl -s -o /tmp/debug-403-response2.json -w "%{http_code}" -X POST \
    "http://${ALB_DNS}/api/auth/register" \
    -H "Content-Type: application/json" \
    -H "Origin: http://${ALB_DNS}" \
    -d '{"email":"debug-cors@example.com","password":"Test123!","role":"USER"}' 2>/dev/null || echo "000")
  echo "    HTTP $HTTP_CODE_ORIGIN"
  if [ -f /tmp/debug-403-response2.json ]; then
    echo "    Body: $(cat /tmp/debug-403-response2.json | head -1)"
    rm -f /tmp/debug-403-response2.json
  fi
  echo "    If 1a=200 and 1b=403 -> fix CORS in api-gateway (CorsConfig / allowed-origin-patterns)."
  echo ""
fi

echo "2. ECS service status (auth-service, api-gateway):"
aws ecs describe-services --cluster "$CLUSTER" --services auth-service api-gateway \
  --region "$REGION" --query "services[*].[serviceName,runningCount,desiredCount]" --output table 2>/dev/null || true
echo ""

echo "3. Auth-service logs (last 20 lines):"
STREAM=$(aws logs describe-log-streams --log-group-name "/ecs/${PROJECT_NAME}-auth-service" \
  --order-by LastEventTime --descending --max-items 1 --region "$REGION" \
  --query "logStreams[0].logStreamName" --output text 2>/dev/null)
if [ -n "$STREAM" ] && [ "$STREAM" != "None" ]; then
  aws logs get-log-events --log-group-name "/ecs/${PROJECT_NAME}-auth-service" \
    --log-stream-name "$STREAM" --limit 20 --region "$REGION" \
    --query "events[*].message" --output text 2>/dev/null | tr '\t' '\n' | tail -20
else
  echo "   No log streams found (logs can take 1-5 min to appear after deploy; run this script again)."
fi
echo ""

echo "4. API Gateway logs (last 15 lines):"
STREAM_GW=$(aws logs describe-log-streams --log-group-name "/ecs/${PROJECT_NAME}-api-gateway" \
  --order-by LastEventTime --descending --max-items 1 --region "$REGION" \
  --query "logStreams[0].logStreamName" --output text 2>/dev/null)
if [ -n "$STREAM_GW" ] && [ "$STREAM_GW" != "None" ]; then
  aws logs get-log-events --log-group-name "/ecs/${PROJECT_NAME}-api-gateway" \
    --log-stream-name "$STREAM_GW" --limit 15 --region "$REGION" \
    --query "events[*].message" --output text 2>/dev/null | tr '\t' '\n' | tail -15
else
  echo "   No log streams found"
fi
echo ""

echo "=== CloudWatch logs slow / not showing? ==="
echo "- New ECS tasks: logs often appear 1-5 minutes after task start."
echo "- Tail live: aws logs tail /ecs/${PROJECT_NAME}-api-gateway --follow --region $REGION"
echo "- Then in another terminal hit the ALB URL and watch for Route [auth-service] lines."
echo "- Or: AWS Console -> CloudWatch -> Log groups -> /ecs/${PROJECT_NAME}-api-gateway -> Latest stream."
echo ""

echo "=== Common 403 causes ==="
echo "- CORS: If 1b=403 and 1a=200, the gateway rejects the Origin. Deploy api-gateway with CorsConfig (allowed ALB/localhost/*)."
echo "- Postman Web sends Origin; use Postman Desktop or curl without Origin to test."
echo "- Auth: /api/auth/register is permitAll; if 403 with no Origin, check auth-service SecurityConfig."
echo "- Body: {\"email\":\"x@y.com\",\"password\":\"Pass123!\",\"role\":\"USER\"} (no username)."
echo ""
