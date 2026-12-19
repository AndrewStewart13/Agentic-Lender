
import { z } from "zod";

// Matches the loan types currently supported by your backend.
export const LoanTypeSchema = z.enum([
  "Mortgage",
  "HELOC",
]);

// Matches the statuses used by your existing loan registry.
export const LoanStatusSchema = z.enum([
  "Pending",
  "Approved",
  "Active",
  "Repaid",
  "Defaulted",
  "Cancelled",
]);

// Schema for POST /api/loans
export const CreateLoanSchema = z.object({
  loanId: z
    .string()
    .trim()
    .min(1, "Loan ID is required.")
    .max(100),

  borrowerUid: z
      .string()
      .trim()
      .min(1, "Borrower UID is required.")
      .max(128),

  loanType: LoanTypeSchema,

  // Stored as a string because the existing service converts
  // this value to BigInt. The value represents cents.
  principalAmount: z
    .string()
    .regex(/^[1-9]\d*$/, "Principal amount must be a positive integer string."),

  // APR in basis points. 10000 = 100%.
  aprBps: z
    .number()
    .int()
    .min(0)
    .max(10000),

  termMonths: z
    .number()
    .int()
    .positive()
    .max(600),
}).strict();

// Schema for a future loan status update endpoint.
export const UpdateLoanStatusSchema = z.object({
  status: LoanStatusSchema,
}).strict();

// Schema for PATCH /api/loans/:loanId/assign-broker
export const AssignBrokerSchema = z.object({
  brokerUid: z
    .string()
    .trim()
    .min(1, "Broker UID is required.")
    .max(128),
}).strict();

export type AssignBrokerInput = z.infer<
  typeof AssignBrokerSchema
>;

// Schema for listing loans.
export const ListLoansQuerySchema = z.object({
  status: LoanStatusSchema.optional(),

  limit: z
    .string()
    .regex(/^\d+$/)
    .transform(Number)
    .pipe(z.number().int().min(1).max(100))
    .optional(),

  borrowerUid: z
    .string()
    .trim()
    .min(1)
    .max(128)
    .optional(),
}).strict();

// Export TypeScript types inferred from the schemas.
export type CreateLoanInput = z.infer<typeof CreateLoanSchema>;
export type UpdateLoanStatusInput = z.infer<
  typeof UpdateLoanStatusSchema
>;
export type ListLoansQuery = z.infer<
  typeof ListLoansQuerySchema
>;
