package com.example.data.ai

import kotlinx.coroutines.delay

enum class ProjectionHorizon(val labelEs: String, val multiplierDays: Int) {
    DAILY("Diaria (24h)", 1),
    BIWEEKLY("Quincenal (15d)", 15),
    MONTHLY("Mensual (30d)", 30),
    QUARTERLY("Trimestral (90d)", 90)
}

data class ScenarioForecast(
    val scenarioName: String,
    val projectedGrossSales: Double,
    val projectedPayouts: Double,
    val projectedOpCostsAndPayroll: Double,
    val projectedNetProfit: Double,
    val cashFlowHealthLabel: String
)

data class FinancialProjectionReport(
    val horizon: ProjectionHorizon,
    val isSamplePlaceholder: Boolean,
    val noticeBanner: String,
    val scenarios: List<ScenarioForecast>,
    val varianceAlert: String,
    val executiveSummary: String
)

/**
 * Single AI interface for Prueba2's AI-Based Financial Projections Module.
 * Can be backed by Firebase AI Logic (`Firebase.ai`) when Firebase is enabled.
 */
interface AiProjectionRepository {
    suspend fun generateFinancialProjection(
        horizon: ProjectionHorizon,
        historicalGrossSales: Double,
        historicalPayouts: Double,
        payrollAndOpCosts: Double,
        activeDrawsCount: Int,
        activeBoothsCount: Int
    ): FinancialProjectionReport
}

/**
 * Placeholder sample implementation used when Firebase AI Logic is not enabled.
 * Clearly labels every generated forecast as sample data and notifies the user that
 * live Gemini AI projections require enabling Firebase.
 */
class PlaceholderAiProjectionRepository : AiProjectionRepository {
    override suspend fun generateFinancialProjection(
        horizon: ProjectionHorizon,
        historicalGrossSales: Double,
        historicalPayouts: Double,
        payrollAndOpCosts: Double,
        activeDrawsCount: Int,
        activeBoothsCount: Int
    ): FinancialProjectionReport {
        delay(350)
        val dailyBase = if (historicalGrossSales > 100.0) historicalGrossSales else 1850.0
        val payoutRatio = if (historicalGrossSales > 0.0) {
            (historicalPayouts / historicalGrossSales).coerceIn(0.35, 0.72)
        } else 0.56
        val dailyOpCost = if (payrollAndOpCosts > 50.0) payrollAndOpCosts else 310.0

        val periodBaseGross = dailyBase * horizon.multiplierDays
        val periodBaseCosts = dailyOpCost * horizon.multiplierDays

        fun buildScenario(name: String, growth: Double, payoutAdj: Double, health: String): ScenarioForecast {
            val gross = periodBaseGross * growth
            val payouts = gross * (payoutRatio + payoutAdj).coerceIn(0.30, 0.78)
            val costs = periodBaseCosts * (0.95 + (growth - 1.0) * 0.25)
            val net = gross - payouts - costs
            return ScenarioForecast(
                scenarioName = name,
                projectedGrossSales = gross,
                projectedPayouts = payouts,
                projectedOpCostsAndPayroll = costs,
                projectedNetProfit = net,
                cashFlowHealthLabel = health
            )
        }

        val optimistic = buildScenario("Optimista (+18%)", 1.18, -0.04, "Liquidez Sobresaliente")
        val baseline = buildScenario("Escenario Base", 1.00, 0.00, "Flujo Estable")
        val conservative = buildScenario("Conservador (-14%)", 0.86, 0.06, "Atención a Topes")

        val variancePct = if (historicalGrossSales > 0.0) {
            ((historicalGrossSales - dailyBase) / dailyBase) * 100.0
        } else 4.2

        return FinancialProjectionReport(
            horizon = horizon,
            isSamplePlaceholder = true,
            noticeBanner = "Datos de muestra (IA local): Las proyecciones en vivo con Gemini requieren habilitar Firebase AI Logic.",
            scenarios = listOf(optimistic, baseline, conservative),
            varianceAlert = "Alerta de Varianza [Muestra]: Ratio de pago estimado ${(payoutRatio * 100).toInt()}% en $activeDrawsCount sorteos y $activeBoothsCount puestos (desviación ${"%.1f".format(variancePct)}%).",
            executiveSummary = "[Proyección de Muestra — ${horizon.labelEs}] Con una base operativa de $activeBoothsCount puestos activos, el escenario base estima utilidad neta de C$ ${"%.2f".format(baseline.projectedNetProfit)}. Se recomienda monitorear números en zona Ámbar/Roja en la matriz óptica 00–99 y preservar el fondo Capital Banca."
        )
    }
}
