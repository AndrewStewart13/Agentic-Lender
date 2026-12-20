
import Stripe from "stripe";

let stripeClient: Stripe | null = null;

export function getStripe(): Stripe {
  if (stripeClient) {
    return stripeClient;
  }

  const secretKey = process.env.STRIPE_SECRET_KEY;

  if (!secretKey || !secretKey.startsWith("sk_test_")) {
    throw new Error(
      "A valid Stripe test secret key is missing from the environment."
    );
  }

  stripeClient = new Stripe(secretKey);

  return stripeClient;
}
