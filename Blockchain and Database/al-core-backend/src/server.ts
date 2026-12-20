import express from "express";
import loanRoutes from "./routes/loanRoutes.js";
import documentAuditRoutes from "./routes/documentAuditRoutes.js";
import borrowerRoutes from "./routes/borrowerRoutes.js";

const app = express();
const PORT = Number(process.env.PORT) || 3000;

app.use(express.json());

// Self-registration endpoint: verifies the Firebase token itself and grants
// only the borrower role. It must remain outside the role-based auth middleware.
app.use("/api/borrowers", borrowerRoutes);

console.log("Registering loan routes at /api/loans");
app.use("/api/loans", loanRoutes);
app.use("/api/loans", documentAuditRoutes);

app.get("/api/health", (_req, res) => {
  res.status(200).json({
    success: true,
    message: "AL-Core API is running.",
    timestamp: new Date().toISOString(),
  });
});

app.listen(PORT, () => {
  console.log(`AL-Core API running on http://localhost:${PORT}`);
});
