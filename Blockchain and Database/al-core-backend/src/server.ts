import express from "express";
import loanRoutes from "./routes/loanRoutes.js";
import documentAuditRoutes from "./routes/documentAuditRoutes.js";

const app = express();

const PORT = Number(process.env.PORT) || 3000;

// Middleware to allow Express to read JSON request bodies.
app.use(express.json());

// Loan API routes.
console.log("Registering loan routes at /api/loans");
app.use("/api/loans", loanRoutes);
app.use("/api/loans", documentAuditRoutes);

// Basic API health-check endpoint.
app.get("/api/health", (req, res) => {
    res.status(200).json({
        success: true,
        message: "AL-Core API is running.",
        timestamp: new Date().toISOString(),
    });
});

// Start the API server.
app.listen(PORT, () => {
    console.log(`AL-Core API running on http://localhost:${PORT}`);
});