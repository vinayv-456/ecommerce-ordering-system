/**
 * Production / cloud – API Gateway at ALB (or replace with custom domain).
 * Used by: ng build, ng build --configuration=production
 *
 * When the ALB URL changes (e.g. new CloudFormation stack), update apiUrl here only.
 */
export const environment = {
  production: true,
  apiUrl: 'http://ecommerce-alb-1394914532.us-east-1.elb.amazonaws.com',
};
