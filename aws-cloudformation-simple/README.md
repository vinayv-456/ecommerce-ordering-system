# Super Simple AWS Deployment

> **Maximum simplicity, minimum cost!**

## 🎯 What's Different?

This version is **ultra-simplified**:

| Feature           | Simple Version   | Original Version              |
| ----------------- | ---------------- | ----------------------------- |
| **NAT Gateway**   | ❌ None          | ✅ 2 NAT Gateways             |
| **Subnets**       | 2 public only    | 6 (public, private, database) |
| **RDS Location**  | Public subnets   | Private subnets               |
| **Multi-AZ**      | Single AZ        | Multi-AZ                      |
| **Instance Size** | db.t3.small      | db.t3.medium                  |
| **Monthly Cost**  | **~$175**        | ~$680                         |
| **Savings**       | **74% cheaper!** | Full production               |

---

## 💰 Cost Breakdown

### Simple Version (This Folder)

| Component                        | Cost/Month |
| -------------------------------- | ---------- |
| RDS (4 x db.t3.small, Single AZ) | ~$120      |
| ECS Fargate                      | ~$40       |
| ALB                              | ~$25       |
| Other                            | ~$10       |
| **TOTAL**                        | **~$175**  |

### Original Version

| Component                        | Cost/Month |
| -------------------------------- | ---------- |
| RDS (4 x db.t3.medium, Multi-AZ) | ~$240      |
| ECS Fargate                      | ~$300      |
| ALB                              | ~$25       |
| NAT Gateway (2)                  | ~$65       |
| Other                            | ~$50       |
| **TOTAL**                        | **~$680**  |

**You save: $505/month (74% cheaper!)**

---

## ⚡ Deploy in 3 Steps

```bash
cd aws-cloudformation-simple

# 1. Set password and deploy infrastructure (VPC, Security, RDS, ECS cluster + ALB)
export DB_PASSWORD="YourPassword123!"
./deploy-simple.sh

# 2. Build and push Docker images to ECR
./build-and-push.sh

# 3. Deploy ECS services (task definitions + Fargate services)
./deploy-ecs.sh
```

**Time**: ~45–60 minutes total (RDS ~15 min, build/push ~15 min, ECS services ~10 min)

### Build and deploy only api-gateway (e.g. after CORS/config changes)

From the **repository root** (parent of `aws-cloudformation-simple`):

```bash
# 1. Build the Spring Boot JAR (from repo root; use mvn or your IDE)
mvn package -pl api-gateway -am -DskipTests

# 2. Build Docker image and push to ECR (run from aws-cloudformation-simple)
cd aws-cloudformation-simple
./build-and-push.sh api-gateway

# 3. Roll out the new image on ECS (picks up :latest from ECR)
aws ecs update-service --cluster ecommerce-cluster --service api-gateway --force-new-deployment --region us-east-1
```

**One-liner** from repo root (build JAR + push image + force new deployment):

```bash
cd aws-cloudformation-simple && ./deploy-api-gateway.sh
```

Allow 1–2 minutes for new tasks to become healthy; then test the ALB (e.g. `./debug-403.sh`).

---

## 📊 Architecture

```
Internet
   │
   ▼
┌─────────────────────────────────┐
│   Public Subnets (2 AZs)        │
│                                  │
│  ┌─────────┐  ┌─────────┐      │
│  │   ALB   │  │   ECS   │      │
│  │         │  │  Tasks  │      │
│  └─────────┘  └─────────┘      │
│                                  │
│  ┌─────────────────────────┐   │
│  │  RDS Databases (4)      │   │
│  │  - Auth                 │   │
│  │  - Inventory            │   │
│  │  - Order                │   │
│  │  - Payment              │   │
│  └─────────────────────────┘   │
│                                  │
└─────────────────────────────────┘

Everything in public subnets!
Security groups protect access.
```

---

## ⚠️ Security

### Is RDS in Public Subnet Safe?

**Security Group Rules:**

- ✅ RDS only accepts connections from ECS security group
- ✅ Internet CANNOT directly access RDS
- ✅ `PubliclyAccessible: false` (no public IP)
- ✅ Strong passwords required
- ✅ Encrypted storage

**Risk Level:**

- ✅ **Low Risk**: For development/staging
- ⚠️ **Medium Risk**: For production demos
- ❌ **High Risk**: For production with sensitive data

**Recommendation:**

- ✅ Perfect for: Dev, staging, learning, demos
- ❌ Avoid for: Production with PII, financial data

---

## 🚀 What Gets Created

### 4 CloudFormation Stacks

1. **ecommerce-vpc**
   - 1 VPC
   - 2 Public subnets (Multi-AZ)
   - 1 Internet Gateway
   - Service Discovery namespace (`ecommerce.local`)
   - NO NAT Gateway (saves $65/month)

2. **ecommerce-security**
   - ALB Security Group (allow 80, 443, 8761, 9411)
   - ECS Security Group (allow ALB + inter-service)
   - RDS Security Group (allow ONLY ECS)

3. **ecommerce-rds**
   - 4 MySQL databases (db.t3.micro for Free Tier)
   - In public subnets
   - Single AZ (not Multi-AZ)
   - Encrypted, 1-day backups

4. **ecommerce-ecs**
   - ECS cluster
   - Application Load Balancer + target group (API Gateway)
   - IAM roles (task execution, task role, service role for ALB)
   - CloudWatch log groups for each service

### After `deploy-ecs.sh`

- ECS Fargate services: eureka-server, config-server, auth-service, inventory-service, order-service, payment-service, **cart-service**, api-gateway
- API Gateway is attached to the ALB; use the ALB URL to access the app

### Cart-service: MongoDB + Redis in the same Fargate task (no DocumentDB/ElastiCache)

**Cart-service is deployed** on the same Fargate cluster with **MongoDB** and **Redis** running as **sidecar containers** in the **same task**. There are no separate DocumentDB or ElastiCache resources.

- **One ECS task** = 3 containers: `mongodb` (mongo:7), `redis` (redis:7-alpine), `cart-service` (your image).
- All three share the task network, so cart-service uses `localhost:27017` (MongoDB) and `localhost:6379` (Redis).
- **Start order:** MongoDB and Redis start first; cart-service has `dependsOn` so it starts after them.
- **Task size:** 2 vCPU, 4 GB memory (enough for dev/small load). Data in MongoDB/Redis is **ephemeral** (lost when the task stops or is replaced). For production persistence you’d add EFS for MongoDB data and/or managed Redis.

**To deploy:** Run `./build-and-push.sh` (includes cart-service) then `./deploy-ecs.sh`. If stack 04 was deployed before cart was added, update the stack so the new `SdCart` Service Discovery and `SdCartArn` output exist, then run `./deploy-ecs.sh` again.

---

## 🎯 When to Use This Version

### ✅ Use This If:

- Learning AWS/ECS
- Development environment
- Staging environment
- Demo/POC project
- Want to save money
- Don't need high availability

### ❌ Use Full Version If:

- Production with sensitive data
- Need 99.99% uptime (Multi-AZ)
- Compliance requirements (private subnets)
- High traffic production
- Need maximum security

---

## 🔧 Files Included

```
aws-cloudformation-simple/
├── stacks/
│   ├── 01-simple-vpc.yaml         (VPC, no NAT)
│   ├── 02-simple-security.yaml   (Security groups)
│   ├── 03-simple-rds.yaml        (RDS in public)
│   └── 04-ecs-cluster-alb.yaml   (ECS cluster, ALB, IAM)
├── deploy-simple.sh               (Deploy 4 stacks)
├── build-and-push.sh             (Build & push images to ECR)
├── deploy-ecs.sh                 (Register task defs & create ECS services)
├── check-status.sh               (Check stack & RDS status)
└── README.md                      (This file)
```

---

## 🎓 Learn More

Compare all versions:

- **Simple** (this folder): ~$175/month, dev/staging
- **CloudFormation** (aws-cloudformation): ~$680/month, full features
- **Terraform** (aws-deployment): ~$680/month, multi-cloud

See: `../DEPLOYMENT-COMPARISON.md`

---

## ✅ Summary

**Ultra-simplified deployment:**

- 🚀 Deploy in 3 steps: `deploy-simple.sh` → `build-and-push.sh` → `deploy-ecs.sh`
- 💰 Low cost (db.t3.micro Free Tier–friendly, no NAT)
- 📝 4 CloudFormation stacks + 2 scripts for images and ECS services
- ⚠️ Dev/staging only (not production)

**Perfect for learning and development!**

---

**Ready?** Run `./deploy-simple.sh`
