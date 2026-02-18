/**
 * Local dev server but calling the cloud API (ALB).
 * Use: ng serve --configuration=dev-cloud
 * Good for testing the UI against the deployed backend.
 */
export const environment = {
  production: false,
  apiUrl: 'http://ecommerce-alb-1394914532.us-east-1.elb.amazonaws.com',
};
