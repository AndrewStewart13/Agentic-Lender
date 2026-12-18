
import type {
  Request,
  Response,
  NextFunction,
} from "express";
import type { ZodType } from "zod";

export function validateBody(schema: ZodType) {
  return (
    req: Request,
    res: Response,
    next: NextFunction
  ) => {
    const result = schema.safeParse(req.body);

    if (!result.success) {
      return res.status(400).json({
        success: false,
        message: "Request body validation failed.",
        errors: result.error.issues.map((issue) => ({
          field: issue.path.join("."),
          message: issue.message,
        })),
      });
    }

    // Use the parsed and validated data downstream.
    res.locals.validatedBody = result.data;

    next();
  };
}

export function validateQuery(schema: ZodType) {
  return (
    req: Request,
    res: Response,
    next: NextFunction
  ) => {
    const result = schema.safeParse(req.query);

    if (!result.success) {
      return res.status(400).json({
        success: false,
        message: "Query parameter validation failed.",
        errors: result.error.issues.map((issue) => ({
          field: issue.path.join("."),
          message: issue.message,
        })),
      });
    }

    // Express 5 query parameters are exposed through a getter,
    // so keep the parsed result in res.locals.
    res.locals.validatedQuery = result.data;

    next();
  };
}
