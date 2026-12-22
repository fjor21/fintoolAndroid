package com.example.domain.calc

import com.example.data.model.SpanishRegion
import kotlin.math.max
import kotlin.math.min

enum class TaxVerificationStatus {
    VERIFIED_OFFICIAL_SOURCE,
    REQUIRES_CONFIRMATION,
}

enum class ItpCalculationMode {
    /** Marginal progressive slices (e.g. Cataluña, Baleares, Aragón, Asturias, CyL, Extremadura, Cantabria Ley 5/2026). */
    MARGINAL_BRACKETS,

    /** Flat rate applied to the FULL taxable base depending on which threshold the price falls in (e.g. Comunitat Valenciana Ley 5/2025: 9% ≤ €1M, 11% total > €1M). */
    TOTAL_BASE_JUMP,
}

data class TaxBracket(
    val upToEur: Double?, // null means unbounded top bracket
    val ratePct: Double,
)

data class AjdThresholdRule(
    val minPriceInclusiveEur: Double,
    val ratePct: Double,
    val legalNoteEs: String,
    val legalNoteEn: String,
)

data class ReducedRateRule(
    val ratePct: Double,
    val maxPriceEur: Double? = null,
    val summaryEs: String,
    val summaryEn: String,
    val eligibilityEs: String,
    val eligibilityEn: String,
    /** If true, [ratePct] applies only up to [maxPriceEur] and excess pays general ITP brackets. */
    val marginalCapOnly: Boolean = false,
)

data class ReducedAjdRule(
    val ratePct: Double,
    val maxPriceEur: Double? = null,
    val labelEs: String,
    val labelEn: String,
    val eligibilityEs: String,
    val eligibilityEn: String,
    /** If true, [ratePct] applies only up to [maxPriceEur] and excess pays general AJD rate. */
    val marginalCapOnly: Boolean = false,
)

data class RegionalTaxRule(
    val region: SpanishRegion,
    val generalItpBrackets: List<TaxBracket>,
    val itpCalculationMode: ItpCalculationMode = ItpCalculationMode.MARGINAL_BRACKETS,
    val newBuildTaxName: String, // IVA, IGIC, or IPSI
    val newBuildTaxPct: Double,
    val ajdGeneralPct: Double,
    val ajdThresholdRules: List<AjdThresholdRule> = emptyList(),
    val ajdQuotaDiscountPct: Double = 0.0, // e.g. 50% Ceuta & Melilla
    val reducedResaleRule: ReducedRateRule? = null,
    /** Primary-residence reduced AJD distinct from youth-specific reduced AJD (e.g. CLM 0.75% vs 0.25%). */
    val primaryResidenceAjdRule: ReducedAjdRule? = null,
    val youthNewBuildAjdRule: ReducedAjdRule? = null,
    val legalCitation: String,
    val sourceName: String,
    val sourceUrl: String,
    val effectiveFromIso: String,
    val effectivePeriod: String,
    val lastVerifiedDateIso: String = "2026-12-22",
    val verificationStatus: TaxVerificationStatus,
    val noteEs: String,
    val noteEn: String,
) {
    /** Base/entry ITP percentage shown in dropdown summaries. */
    val baseItpPct: Double get() = generalItpBrackets.firstOrNull()?.ratePct ?: 0.0

    /** Effective general AJD rate for a given [propertyPriceEur] after threshold & quota discount. */
    fun effectiveAjdPctFor(propertyPriceEur: Double): Double {
        val thresholdRate = ajdThresholdRules
            .filter { propertyPriceEur >= it.minPriceInclusiveEur }
            .maxByOrNull { it.minPriceInclusiveEur }
            ?.ratePct
        val nominal = thresholdRate ?: ajdGeneralPct
        return nominal * (1.0 - ajdQuotaDiscountPct / 100.0)
    }

    /** Backwards-compatible general effective AJD percentage (at price = 0). */
    val effectiveAjdPct: Double get() = effectiveAjdPctFor(0.0)

    val isProgressiveItp: Boolean
        get() = generalItpBrackets.size > 1 && itpCalculationMode == ItpCalculationMode.MARGINAL_BRACKETS

    val hasTotalBaseJumpItp: Boolean
        get() = generalItpBrackets.size > 1 && itpCalculationMode == ItpCalculationMode.TOTAL_BASE_JUMP
}

/**
 * Date-aware, officially cited registry of Spanish property purchase tax rules (ITP/IVA/IGIC/IPSI/AJD).
 *
 * Last verification audit: 2026-12-22.
 *
 * Key statutory reforms tracked by [evaluationDateIso] (ISO `YYYY-MM-DD`):
 * - Comunitat Valenciana — Ley 5/2025, de 30 de mayo (DOGV 31/05/2025), effective 2026-06-01:
 *   General ITP 10% -> 9% (≤ €1,000,000) and 11% on the TOTAL base (> €1,000,000, non-marginal jump);
 *   General AJD 1.5% -> 1.4%. Prior rule (10% / 1.5%) kept for dates before 2026-06-01.
 * - Castilla-La Mancha — Ley 1/2026, de 26 de marzo (DOCM / BOE), amending Ley 8/2013 art. 18:
 *   First primary-home cap raised €180k -> €240k (mortgage >50%). Youth <36 ITP 3%, AJD 0.25%.
 *   Distinct general reduced AJD for primary home: 0.75% (≤ €240k).
 * - Cantabria — Ley de Cantabria 5/2026, de 28 de abril (BOC 30/04/2026, BOE n.º 117 14/05/2026),
 *   effective 2026-05-01: Primary-home ITP becomes marginal progressive (7% first €300k, 9% excess);
 *   reduced youth (<40 yrs) 4% first €300k, 9% excess. Reduced AJD capped at first €300k.
 * - Illes Balears — Decreto Legislativo 1/2014, de 6 de junio, art. 15 (BOE / BOIB / ATIB):
 *   General AJD 1.5%; deeds with real/declared value ≥ €1,000,000 pay 2.0% AJD.
 * - Navarra — DFL 129/1999 through 2026-12-31 (6% ITP, 0.5% AJD). Approved Ley Foral (17/12/2026, BON)
 *   effective 2027-01-01 (3% primary home within value caps, 2% depopulation) is NOT applied before 2027-01-01.
 * - Regions where official reduced-rate gazette details remain unconfirmed (País Vasco foral provinces,
 *   Melilla art. 57 bis text verification) remain marked [TaxVerificationStatus.REQUIRES_CONFIRMATION]
 *   and never auto-activate unverified reduced rates.
 */
object SpanishTaxRules {

    const val DEFAULT_EVALUATION_DATE_ISO = "2026-12-22"

    fun ruleFor(
        region: SpanishRegion,
        evaluationDateIso: String = DEFAULT_EVALUATION_DATE_ISO,
    ): RegionalTaxRule = when (region) {
        SpanishRegion.VALENCIA -> valenciaRule(evaluationDateIso)
        SpanishRegion.CANTABRIA -> cantabriaRule(evaluationDateIso)
        SpanishRegion.NAVARRA -> navarraRule(evaluationDateIso)
        else -> staticRules.getValue(region)
    }

    /**
     * Future scheduled Navarra rule (effective 2027-01-01) exposed for documentation and testing only.
     * Never applied automatically when `evaluationDateIso < "2027-01-01"`.
     */
    fun navarraScheduled2027Summary(): RegionalTaxRule = navarraRule("2027-01-01")

    private fun valenciaRule(dateIso: String): RegionalTaxRule {
        val postReform = dateIso >= "2026-06-01"
        return if (postReform) {
            RegionalTaxRule(
                region = SpanishRegion.VALENCIA,
                generalItpBrackets = listOf(
                    TaxBracket(1_000_000.0, 9.0),
                    TaxBracket(null, 11.0),
                ),
                itpCalculationMode = ItpCalculationMode.TOTAL_BASE_JUMP,
                newBuildTaxName = "IVA",
                newBuildTaxPct = 10.0,
                ajdGeneralPct = 1.4,
                reducedResaleRule = ReducedRateRule(
                    ratePct = 6.0,
                    maxPriceEur = 180_000.0,
                    summaryEs = "6% reducido jóvenes <35 años (≤180.000 €, confirmar renta)",
                    summaryEn = "6% reduced under 35 (≤€180,000, confirm income caps)",
                    eligibilityEs = "Ley 5/2025 (efectos 01/06/2026): primera vivienda habitual, <35 años, valor ≤180.000 € y límites de renta IRPF. Confirma elegibilidad exacta en ATV.",
                    eligibilityEn = "Ley 5/2025 (effective 2026-06-01): first primary home, under 35, value ≤€180,000, subject to IRPF income caps. Confirm exact eligibility on ATV.",
                ),
                legalCitation = "Ley 5/2025, de 30 de mayo (DOGV 31/05/2025), efectos 01/06/2026",
                sourceName = "Generalitat Valenciana / ATV (Ley 5/2025)",
                sourceUrl = "https://atv.gva.es",
                effectiveFromIso = "2026-06-01",
                effectivePeriod = "Desde 01/06/2026",
                verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
                noteEs = "Ley 5/2025 (desde 01/06/2026): ITP general baja al 9% hasta 1.000.000 €. Si supera 1.000.000 €, se aplica el 11% sobre el TOTAL (salto fiscal, no marginal). AJD general baja al 1,4%.",
                noteEn = "Ley 5/2025 (from 2026-06-01): general ITP drops to 9% up to €1,000,000. Above €1,000,000, 11% applies to the FULL taxable base (non-marginal jump). General AJD drops to 1.4%.",
            )
        } else {
            RegionalTaxRule(
                region = SpanishRegion.VALENCIA,
                generalItpBrackets = listOf(
                    TaxBracket(1_000_000.0, 10.0),
                    TaxBracket(null, 11.0),
                ),
                itpCalculationMode = ItpCalculationMode.TOTAL_BASE_JUMP,
                newBuildTaxName = "IVA",
                newBuildTaxPct = 10.0,
                ajdGeneralPct = 1.5,
                reducedResaleRule = ReducedRateRule(
                    ratePct = 8.0,
                    summaryEs = "8% reducido vivienda habitual (pre-01/06/2026)",
                    summaryEn = "8% reduced primary home (pre-2026-06-01)",
                    eligibilityEs = "Normativa anterior al 01/06/2026. Confirma requisitos exactos en ATV.",
                    eligibilityEn = "Rule prior to 2026-06-01. Confirm exact requirements on ATV.",
                ),
                legalCitation = "Régimen anterior a Ley 5/2025 (hasta 31/05/2026)",
                sourceName = "Generalitat Valenciana / ATV (pre-reforma)",
                sourceUrl = "https://atv.gva.es",
                effectiveFromIso = "2023-01-01",
                effectivePeriod = "Hasta 31/05/2026",
                verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
                noteEs = "Régimen histórico hasta el 31/05/2026: ITP general 10% (11% >1M €) y AJD general 1,5%.",
                noteEn = "Historical rule through 2026-05-31: general ITP 10% (11% >€1M) and general AJD 1.5%.",
            )
        }
    }

    private fun cantabriaRule(dateIso: String): RegionalTaxRule {
        val postReform = dateIso >= "2026-05-01"
        return if (postReform) {
            RegionalTaxRule(
                region = SpanishRegion.CANTABRIA,
                generalItpBrackets = listOf(TaxBracket(null, 9.0)),
                newBuildTaxName = "IVA",
                newBuildTaxPct = 10.0,
                ajdGeneralPct = 1.5,
                reducedResaleRule = ReducedRateRule(
                    ratePct = 7.0,
                    maxPriceEur = 300_000.0,
                    marginalCapOnly = true,
                    summaryEs = "7% vivienda habitual (primeros 300.000 €; exceso al 9%)",
                    summaryEn = "7% primary home (first €300,000; excess at 9%)",
                    eligibilityEs = "Ley 5/2026 (BOC 30/04/2026, BOE 14/05/2026): tarifa progresiva por tramos para vivienda habitual (7% hasta 300.000 €, 9% exceso). Jóvenes ≤40 años, familia numerosa/monoparental o discapacidad pueden acceder al 4% en los primeros 300.000 € (confirmar en ACAT).",
                    eligibilityEn = "Ley 5/2026 (BOC 2026-04-30, BOE 2026-05-14): marginal progressive primary-home rate (7% up to €300k, 9% excess). Under 40, large/single-parent families or disability may qualify for 4% on first €300k (confirm with ACAT).",
                ),
                primaryResidenceAjdRule = ReducedAjdRule(
                    ratePct = 1.0,
                    maxPriceEur = 300_000.0,
                    marginalCapOnly = true,
                    labelEs = "1% AJD vivienda habitual (primeros 300.000 €; exceso al 1,5%)",
                    labelEn = "1% primary-home AJD (first €300,000; excess at 1.5%)",
                    eligibilityEs = "Ley 5/2026: tipos reducidos de AJD limitados a los primeros 300.000 €; el exceso tributa al 1,5% general.",
                    eligibilityEn = "Ley 5/2026: reduced AJD capped at first €300,000; excess pays 1.5% general rate.",
                ),
                legalCitation = "Ley de Cantabria 5/2026, de 28 de abril (BOC 30/04/2026; BOE n.º 117, 14/05/2026)",
                sourceName = "Gobierno de Cantabria / BOE (Ley 5/2026)",
                sourceUrl = "https://www.boe.es",
                effectiveFromIso = "2026-05-01",
                effectivePeriod = "Desde 01/05/2026",
                verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
                noteEs = "Ley 5/2026 (desde 01/05/2026): ITP general 9% (no habitual). En vivienda habitual: 7% primeros 300.000 € + 9% exceso (sin error de salto). Jóvenes ampliado hasta 40 años (4% primeros 300k, confirmar condiciones).",
                noteEn = "Ley 5/2026 (from 2026-05-01): general ITP 9% (non-primary). Primary home: 7% first €300k + 9% excess (eliminates cliff effect). Youth cap raised to age 40 (4% first €300k, confirm eligibility).",
            )
        } else {
            RegionalTaxRule(
                region = SpanishRegion.CANTABRIA,
                generalItpBrackets = listOf(TaxBracket(null, 9.0)),
                newBuildTaxName = "IVA",
                newBuildTaxPct = 10.0,
                ajdGeneralPct = 1.5,
                reducedResaleRule = ReducedRateRule(
                    ratePct = 7.0,
                    maxPriceEur = 200_000.0,
                    marginalCapOnly = false,
                    summaryEs = "7% vivienda habitual (≤200.000 €, pre-01/05/2026)",
                    summaryEn = "7% primary home (≤€200,000, pre-2026-05-01)",
                    eligibilityEs = "Normativa anterior a Ley 5/2026 (límite 200.000 € con error de salto). Confirmar en Cantabria.",
                    eligibilityEn = "Pre-Ley 5/2026 rule (€200,000 cliff cap). Confirm with Cantabria tax office.",
                ),
                legalCitation = "Régimen anterior a Ley 5/2026 (hasta 30/04/2026)",
                sourceName = "Gobierno de Cantabria (pre-reforma)",
                sourceUrl = "https://www.cantabria.es",
                effectiveFromIso = "2024-01-01",
                effectivePeriod = "Hasta 30/04/2026",
                verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
                noteEs = "Antes del 01/05/2026: ITP general 9% y 7% vivienda habitual hasta 200.000 €.",
                noteEn = "Prior to 2026-05-01: general ITP 9% and 7% primary home up to €200,000.",
            )
        }
    }

    private fun navarraRule(dateIso: String): RegionalTaxRule {
        val is2027OrLater = dateIso >= "2027-01-01"
        return if (is2027OrLater) {
            RegionalTaxRule(
                region = SpanishRegion.NAVARRA,
                generalItpBrackets = listOf(TaxBracket(null, 6.0)),
                newBuildTaxName = "IVA",
                newBuildTaxPct = 10.0,
                ajdGeneralPct = 0.5,
                reducedResaleRule = ReducedRateRule(
                    ratePct = 3.0,
                    maxPriceEur = 350_000.0,
                    summaryEs = "3% vivienda habitual (desde 01/01/2027, topes 250k/350k €)",
                    summaryEn = "3% primary home (from 2027-01-01, caps €250k/€350k)",
                    eligibilityEs = "Ley Foral aprobada 17/12/2026 (efectos 01/01/2027): vivienda habitual en pleno dominio, no poseer >35% de otra vivienda, valor ≤350.000 € (zona tensionada) o ≤250.000 € (resto). 2% municipios despoblados. Pendiente de verificación final del texto BON.",
                    eligibilityEn = "Foral Law approved 2026-12-17 (effective 2027-01-01): full ownership primary home, ≤35% ownership of another home, value ≤€350k (tensioned) or ≤€250k (other). 2% depopulated towns. Confirm final BON text.",
                ),
                legalCitation = "Ley Foral de medidas tributarias 2027 (aprobada 17/12/2026, BON pendiente)",
                sourceName = "Hacienda Foral de Navarra (Reforma 2027) — confirmar BON",
                sourceUrl = "https://www.navarra.es",
                effectiveFromIso = "2027-01-01",
                effectivePeriod = "Desde 01/01/2027",
                verificationStatus = TaxVerificationStatus.REQUIRES_CONFIRMATION,
                noteEs = "Reforma aprobada para escrituras desde el 01/01/2027: 3% vivienda habitual (≤350k zona tensionada / ≤250k resto), 2% despoblación, 8%–15% grandes tenedores. No se aplica a operaciones de 2026.",
                noteEn = "Approved reform for deeds from 2027-01-01: 3% primary home (≤€350k tensioned / ≤€250k other), 2% depopulated, 8%–15% large holders. Does NOT apply to 2026 deeds.",
            )
        } else {
            RegionalTaxRule(
                region = SpanishRegion.NAVARRA,
                generalItpBrackets = listOf(TaxBracket(null, 6.0)),
                newBuildTaxName = "IVA",
                newBuildTaxPct = 10.0,
                ajdGeneralPct = 0.5,
                reducedResaleRule = null, // Do NOT apply 2027 rate in 2026; 5% only applies to >=2 children up to €180,304
                legalCitation = "Decreto Foral Legislativo 129/1999 (vigente hasta 31/12/2026)",
                sourceName = "Hacienda Foral de Navarra (DFL 129/1999)",
                sourceUrl = "https://www.navarra.es",
                effectiveFromIso = "1999-01-01",
                effectivePeriod = "Hasta 31/12/2026",
                verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
                noteEs = "Vigente hasta 31/12/2026: ITP general 6% (5% familias ≥2 hijos hasta 180.304 €; 4% despoblación), AJD 0,5%. A partir del 01/01/2027 entrará en vigor la reforma aprobada (3% vivienda habitual con topes de valor).",
                noteEn = "In force through 2026-12-31: general ITP 6% (5% families ≥2 children up to €180,304; 4% depopulation), AJD 0.5%. Approved reform (3% primary home within value caps) takes effect on 2027-01-01 and is NOT applied early.",
            )
        }
    }

    private val staticRules: Map<SpanishRegion, RegionalTaxRule> = listOf(
        RegionalTaxRule(
            region = SpanishRegion.MADRID,
            generalItpBrackets = listOf(TaxBracket(null, 6.0)),
            newBuildTaxName = "IVA",
            newBuildTaxPct = 10.0,
            ajdGeneralPct = 0.75,
            reducedResaleRule = null,
            legalCitation = "DL 1/2010 Comunidad de Madrid",
            sourceName = "Comunidad de Madrid",
            sourceUrl = "https://www.comunidad.madrid",
            effectiveFromIso = "2024-01-01",
            effectivePeriod = "2025–2026",
            verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
            noteEs = "ITP general 6% y AJD general 0,75%. No existe tipo joven generalizado del 4% (aplica principalmente a familias numerosas y municipios <2.500 hab.).",
            noteEn = "General ITP 6% and general AJD 0.75%. No blanket 4% youth rate (4% primarily targets large families and municipalities <2,500 residents).",
        ),
        RegionalTaxRule(
            region = SpanishRegion.CATALUNYA,
            generalItpBrackets = listOf(
                TaxBracket(600_000.0, 10.0),
                TaxBracket(900_000.0, 11.0),
                TaxBracket(1_500_000.0, 12.0),
                TaxBracket(null, 13.0),
            ),
            newBuildTaxName = "IVA",
            newBuildTaxPct = 10.0,
            ajdGeneralPct = 1.5,
            reducedResaleRule = ReducedRateRule(
                ratePct = 5.0,
                summaryEs = "5% reducido (vivienda habitual)",
                summaryEn = "5% reduced (primary residence)",
                eligibilityEs = "Menores de 32 años, familia numerosa/monoparental o discapacidad, cumpliendo límite de renta y vivienda habitual.",
                eligibilityEn = "Under 32, large/single-parent family, or qualifying disability, subject to income caps and primary-residence rules.",
            ),
            legalCitation = "ATC Cataluña (tarifa progresiva 2025–2026)",
            sourceName = "ATC Cataluña (atc.gencat.cat)",
            sourceUrl = "https://atc.gencat.cat",
            effectiveFromIso = "2025-06-27",
            effectivePeriod = "Mediados 2025–2026",
            verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
            noteEs = "Tarifa progresiva marginal por tramos (10%/11%/12%/13%) para particulares. Grandes tenedores pueden tener tipos incrementados.",
            noteEn = "Marginal progressive brackets (10%/11%/12%/13%) for individual buyers. Large property holders may face higher rates.",
        ),
        RegionalTaxRule(
            region = SpanishRegion.ANDALUCIA,
            generalItpBrackets = listOf(TaxBracket(null, 7.0)),
            newBuildTaxName = "IVA",
            newBuildTaxPct = 10.0,
            ajdGeneralPct = 1.2,
            reducedResaleRule = ReducedRateRule(
                ratePct = 3.5,
                summaryEs = "3,5% reducido (menores de 35 años)",
                summaryEn = "3.5% reduced (under 35)",
                eligibilityEs = "Menores de 35 años, familia numerosa o discapacidad para vivienda habitual dentro de los límites de valor vigentes.",
                eligibilityEn = "Under 35, large family, or qualifying disability for primary residence within statutory property value caps.",
            ),
            legalCitation = "Ley 5/2021 de Tributos Cedidos de Andalucía",
            sourceName = "Junta de Andalucía",
            sourceUrl = "https://www.juntadeandalucia.es",
            effectiveFromIso = "2022-01-01",
            effectivePeriod = "2025–2026",
            verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
            noteEs = "Tipo general ITP 7% y AJD 1,2%. Existen tipos reducidos (3,5%–6%) sujetos a límites de valor y uso habitual.",
            noteEn = "General ITP 7% and AJD 1.2%. Reduced rates (3.5%–6%) apply subject to property value caps and primary-residence use.",
        ),
        RegionalTaxRule(
            region = SpanishRegion.PAIS_VASCO,
            generalItpBrackets = listOf(TaxBracket(null, 4.0)),
            newBuildTaxName = "IVA",
            newBuildTaxPct = 10.0,
            ajdGeneralPct = 0.5,
            reducedResaleRule = null, // Do NOT auto-activate reduced rate without provincial (Álava/Bizkaia/Gipuzkoa) verification
            legalCitation = "Normas Forales Álava, Bizkaia y Gipuzkoa — confirmar territorio",
            sourceName = "Haciendas Forales — confirmar",
            sourceUrl = "https://www.euskadi.eus",
            effectiveFromIso = "2024-01-01",
            effectivePeriod = "2025–2026",
            verificationStatus = TaxVerificationStatus.REQUIRES_CONFIRMATION,
            noteEs = "Régimen foral: ITP general de referencia 4% y AJD 0,5%. Los tipos reducidos (p. ej. 2,5% vivienda habitual ≤120 m² o 1,5% rural en Álava) varían por territorio histórico y no se aplican automáticamente hasta confirmación.",
            noteEn = "Foral regime: indicative general ITP 4% and AJD 0.5%. Reduced rates (e.g. 2.5% primary home ≤120 m² or 1.5% rural Álava) vary by province and are not auto-applied without confirmation.",
        ),
        RegionalTaxRule(
            region = SpanishRegion.GALICIA,
            generalItpBrackets = listOf(TaxBracket(null, 8.0)),
            newBuildTaxName = "IVA",
            newBuildTaxPct = 10.0,
            ajdGeneralPct = 1.5,
            reducedResaleRule = ReducedRateRule(
                ratePct = 3.0,
                summaryEs = "3% reducido (menores de 36 años)",
                summaryEn = "3% reduced (under 36)",
                eligibilityEs = "Menores de 36 años, familia numerosa o discapacidad con límites de patrimonio y precio de vivienda habitual.",
                eligibilityEn = "Under 36, large family, or qualifying disability within statutory wealth and property price caps.",
            ),
            legalCitation = "DL 1/2011 Galicia / ATRIGA clave TPO TU1",
            sourceName = "ATRIGA Galicia (atriga.gal)",
            sourceUrl = "https://www.atriga.gal",
            effectiveFromIso = "2024-01-01",
            effectivePeriod = "2025–2026",
            verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
            noteEs = "Clave TPO TU1: tipo general 8%. AJD general 1,5% (1% o 0,5% en supuestos de vivienda habitual).",
            noteEn = "ATRIGA key TU1: general ITP 8%. General AJD 1.5% (1% or 0.5% for eligible primary residences).",
        ),
        RegionalTaxRule(
            region = SpanishRegion.CASTILLA_LEON,
            generalItpBrackets = listOf(
                TaxBracket(250_000.0, 8.0),
                TaxBracket(null, 10.0),
            ),
            newBuildTaxName = "IVA",
            newBuildTaxPct = 10.0,
            ajdGeneralPct = 1.5,
            reducedResaleRule = ReducedRateRule(
                ratePct = 4.0,
                summaryEs = "4% reducido (menores de 36 años)",
                summaryEn = "4% reduced (under 36)",
                eligibilityEs = "Menores de 36 años en primera vivienda habitual, familia numerosa, VPO o discapacidad ≥65%, con topes de renta.",
                eligibilityEn = "Under 36 buying first primary home, large family, VPO, or disability ≥65%, subject to income caps.",
            ),
            legalCitation = "DL 1/2013 Castilla y León",
            sourceName = "Junta de Castilla y León (tributos.jcyl.es)",
            sourceUrl = "https://tributos.jcyl.es",
            effectiveFromIso = "2024-01-01",
            effectivePeriod = "2025–2026",
            verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
            noteEs = "Escala progresiva marginal: 8% hasta 250.000 € y 10% sobre el exceso.",
            noteEn = "Marginal progressive brackets: 8% up to €250,000 and 10% on the excess.",
        ),
        RegionalTaxRule(
            region = SpanishRegion.CASTILLA_LA_MANCHA,
            generalItpBrackets = listOf(TaxBracket(null, 9.0)),
            newBuildTaxName = "IVA",
            newBuildTaxPct = 10.0,
            ajdGeneralPct = 1.5,
            reducedResaleRule = ReducedRateRule(
                ratePct = 3.0,
                maxPriceEur = 240_000.0,
                summaryEs = "3% jóvenes <36 años (primera vivienda ≤240.000 €)",
                summaryEn = "3% youth <36 (first home ≤€240,000)",
                eligibilityEs = "Ley 1/2026 (modif. Ley 8/2013 art. 18): primera vivienda habitual ≤240.000 €, menores de 36 años y financiación hipotecaria >50%. Otros colectivos (familias numerosas/monoparentales/discapacidad ≥65%): 5%; resto primera vivienda habitual: 6%.",
                eligibilityEn = "Ley 1/2026 (amending Ley 8/2013 art. 18): first primary home ≤€240,000, under 36, mortgage financing >50%. Protected groups: 5%; general first primary home: 6%.",
            ),
            primaryResidenceAjdRule = ReducedAjdRule(
                ratePct = 0.75,
                maxPriceEur = 240_000.0,
                labelEs = "0,75% AJD general reducido (primera vivienda habitual ≤240.000 €)",
                labelEn = "0.75% reduced general AJD (first primary home ≤€240,000)",
                eligibilityEs = "Ley 8/2013 art. 18 (modif. Ley 1/2026): primera vivienda habitual hasta 240.000 € (sin requisito de edad joven). Familias numerosas/monoparentales/discapacidad: 0,50%.",
                eligibilityEn = "Ley 8/2013 art. 18 (amended by Ley 1/2026): first primary home up to €240,000 (general reduced). Large/single-parent families/disability: 0.50%.",
            ),
            youthNewBuildAjdRule = ReducedAjdRule(
                ratePct = 0.25,
                maxPriceEur = 240_000.0,
                labelEs = "0,25% AJD jóvenes <36 años (primera vivienda ≤240.000 €)",
                labelEn = "0.25% youth <36 AJD (first primary home ≤€240,000)",
                eligibilityEs = "Ley 1/2026 (DOCM / BOE): menores de 36 años, primera vivienda habitual ≤240.000 € y préstamo hipotecario >50%.",
                eligibilityEn = "Ley 1/2026 (DOCM / BOE): under 36, first primary home ≤€240,000, mortgage >50%.",
            ),
            legalCitation = "Ley 1/2026, de 26 de marzo (modif. Ley 8/2013 art. 18, DOCM / BOE)",
            sourceName = "JCCM / BOE (Ley 1/2026)",
            sourceUrl = "https://www.boe.es",
            effectiveFromIso = "2026-03-27",
            effectivePeriod = "Desde 2026 (Ley 1/2026)",
            verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
            noteEs = "Ley 1/2026: ITP general 9% (joven <36: 3% si ≤240k € y >50% hipoteca). En obra nueva, AJD general 1,5%, AJD general reducido primera vivienda 0,75% (≤240k €) y AJD joven <36 del 0,25% (≤240k € y condiciones legales).",
            noteEn = "Ley 1/2026: general ITP 9% (youth <36: 3% if ≤€240k & >50% mortgage). New build: general AJD 1.5%, reduced primary-home AJD 0.75% (≤€240k), youth <36 AJD 0.25% (≤€240k & conditions).",
        ),
        RegionalTaxRule(
            region = SpanishRegion.CANARIAS,
            generalItpBrackets = listOf(TaxBracket(null, 6.5)),
            newBuildTaxName = "IGIC",
            newBuildTaxPct = 7.0,
            ajdGeneralPct = 1.0,
            reducedResaleRule = null, // Keep unconfirmed reduced rates disabled
            legalCitation = "Gobierno de Canarias — IGIC/ITP (confirmar reducidos)",
            sourceName = "Gobierno de Canarias",
            sourceUrl = "https://www.gobiernodecanarias.org",
            effectiveFromIso = "2024-01-01",
            effectivePeriod = "2025–2026",
            verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
            noteEs = "ITP general 6,5%. Obra nueva: IGIC 7% + AJD 1,0% en escrituras sujetas a IGIC (0,75% tipo general AJD). Tipos reducidos requieren verificación individual en ATC Canaria.",
            noteEn = "General ITP 6.5%. New build: IGIC 7% + 1.0% AJD on IGIC-subject deeds (0.75% general AJD). Reduced rates require individual confirmation with ATC Canaria.",
        ),
        RegionalTaxRule(
            region = SpanishRegion.BALEARES,
            generalItpBrackets = listOf(
                TaxBracket(400_000.0, 8.0),
                TaxBracket(600_000.0, 9.0),
                TaxBracket(1_000_000.0, 10.0),
                TaxBracket(2_000_000.0, 12.0),
                TaxBracket(null, 13.0),
            ),
            newBuildTaxName = "IVA",
            newBuildTaxPct = 10.0,
            ajdGeneralPct = 1.5,
            ajdThresholdRules = listOf(
                AjdThresholdRule(
                    minPriceInclusiveEur = 1_000_000.0,
                    ratePct = 2.0,
                    legalNoteEs = "DLeg 1/2014 art. 15: escrituras de inmuebles ≥1.000.000 € tributan al 2,0% de AJD.",
                    legalNoteEn = "DLeg 1/2014 art. 15: deeds for properties ≥€1,000,000 pay 2.0% AJD.",
                )
            ),
            reducedResaleRule = ReducedRateRule(
                ratePct = 4.0,
                summaryEs = "4% primera vivienda habitual",
                summaryEn = "4% first primary residence",
                eligibilityEs = "Primera vivienda habitual cumpliendo límites de valor por isla y renta. Existen tipos del 2% de ITP para colectivos protegidos/<36 años dentro de los topes ATIB.",
                eligibilityEn = "First primary residence subject to island value and income caps. Confirm exact ATIB eligibility (including 2% ITP reduced tier for qualifying buyers).",
            ),
            legalCitation = "Decreto Legislativo 1/2014, de 6 de junio, art. 15 (BOE / BOIB)",
            sourceName = "ATIB Illes Balears / BOE (DLeg 1/2014 art. 15)",
            sourceUrl = "https://www.boe.es",
            effectiveFromIso = "2024-01-01",
            effectivePeriod = "2025–2026",
            verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
            noteEs = "ITP progresivo marginal: 8%–13%. Obra nueva: AJD general 1,5% (<1.000.000 €) y 2,0% si el valor del inmueble es ≥1.000.000 € (DLeg 1/2014 art. 15, calculado automáticamente).",
            noteEn = "Marginal progressive ITP: 8%–13%. New build: general AJD 1.5% (<€1,000,000) and 2.0% for properties ≥€1,000,000 (DLeg 1/2014 art. 15, applied automatically).",
        ),
        RegionalTaxRule(
            region = SpanishRegion.ARAGON,
            generalItpBrackets = listOf(
                TaxBracket(400_000.0, 8.0),
                TaxBracket(450_000.0, 8.5),
                TaxBracket(500_000.0, 9.0),
                TaxBracket(750_000.0, 9.5),
                TaxBracket(null, 10.0),
            ),
            newBuildTaxName = "IVA",
            newBuildTaxPct = 10.0,
            ajdGeneralPct = 1.5,
            reducedResaleRule = null, // Aragón uses quota discount rather than a flat reduced rate
            legalCitation = "DL 1/2005 Aragón art. 121-1",
            sourceName = "Gobierno de Aragón (DL 1/2005 art. 121-1)",
            sourceUrl = "https://www.aragon.es",
            effectiveFromIso = "2024-01-01",
            effectivePeriod = "2025–2026",
            verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
            noteEs = "Escala progresiva marginal: 8% hasta 400k, 8,5% hasta 450k, 9% hasta 500k, 9,5% hasta 750k y 10% exceso. Bonificaciones en cuota joven/familia requieren confirmación individual.",
            noteEn = "Marginal progressive brackets: 8% ≤€400k, 8.5% ≤€450k, 9% ≤€500k, 9.5% ≤€750k, 10% excess. Youth/family quota bonuses require individual verification.",
        ),
        RegionalTaxRule(
            region = SpanishRegion.ASTURIAS,
            generalItpBrackets = listOf(
                TaxBracket(300_000.0, 8.0),
                TaxBracket(500_000.0, 9.0),
                TaxBracket(null, 10.0),
            ),
            newBuildTaxName = "IVA",
            newBuildTaxPct = 10.0,
            ajdGeneralPct = 1.2,
            reducedResaleRule = ReducedRateRule(
                ratePct = 4.0,
                summaryEs = "4% reducido (menores de 35 años)",
                summaryEn = "4% reduced (under 35)",
                eligibilityEs = "Menores de 35 años, familia numerosa/monoparental o zona rural en riesgo, hasta los límites de valor vigentes.",
                eligibilityEn = "Under 35, large/single-parent family, or rural risk zone, subject to property value caps.",
            ),
            legalCitation = "DL 2/2014 Principado de Asturias",
            sourceName = "Principado de Asturias (tributas.es)",
            sourceUrl = "https://www.tributas.es",
            effectiveFromIso = "2024-01-01",
            effectivePeriod = "2025–2026",
            verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
            noteEs = "Escala progresiva marginal: 8% hasta 300k, 9% entre 300k y 500k, y 10% exceso.",
            noteEn = "Marginal progressive brackets: 8% ≤€300k, 9% €300k–€500k, 10% excess.",
        ),
        RegionalTaxRule(
            region = SpanishRegion.MURCIA,
            generalItpBrackets = listOf(TaxBracket(null, 7.75)),
            newBuildTaxName = "IVA",
            newBuildTaxPct = 10.0,
            ajdGeneralPct = 1.5,
            reducedResaleRule = ReducedRateRule(
                ratePct = 3.0,
                summaryEs = "3% reducido (menores de 35 años)",
                summaryEn = "3% reduced (under 35)",
                eligibilityEs = "Menores de 35 años en primera vivienda habitual, familia numerosa o discapacidad, dentro de límites de valor/renta.",
                eligibilityEn = "Under 35 buying first primary home, large family, or qualifying disability within statutory caps.",
            ),
            legalCitation = "DL 1/2010 Región de Murcia",
            sourceName = "Agencia Tributaria Región de Murcia (tributos.carm.es)",
            sourceUrl = "https://tributos.carm.es",
            effectiveFromIso = "2024-01-01",
            effectivePeriod = "2025–2026",
            verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
            noteEs = "Tipo general TPO 7,75% y AJD general 1,5%.",
            noteEn = "General ITP (TPO) rate is 7.75% and general AJD is 1.5%.",
        ),
        RegionalTaxRule(
            region = SpanishRegion.EXTREMADURA,
            generalItpBrackets = listOf(
                TaxBracket(360_000.0, 8.0),
                TaxBracket(600_000.0, 10.0),
                TaxBracket(null, 11.0),
            ),
            newBuildTaxName = "IVA",
            newBuildTaxPct = 10.0,
            ajdGeneralPct = 1.5,
            reducedResaleRule = ReducedRateRule(
                ratePct = 7.0,
                summaryEs = "7% vivienda habitual (con límites)",
                summaryEn = "7% primary residence (capped)",
                eligibilityEs = "Vivienda habitual bajo límites máximos de valor y renta de la unidad familiar.",
                eligibilityEn = "Primary residence within maximum property value and household income limits.",
            ),
            legalCitation = "DL 1/2018 Junta de Extremadura",
            sourceName = "Junta de Extremadura (juntaex.es)",
            sourceUrl = "https://www.juntaex.es",
            effectiveFromIso = "2024-01-01",
            effectivePeriod = "2025–2026",
            verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
            noteEs = "Escala progresiva marginal: 8% hasta 360k, 10% entre 360k y 600k, y 11% exceso.",
            noteEn = "Marginal progressive brackets: 8% ≤€360k, 10% €360k–€600k, 11% excess.",
        ),
        RegionalTaxRule(
            region = SpanishRegion.LA_RIOJA,
            generalItpBrackets = listOf(TaxBracket(null, 7.0)),
            newBuildTaxName = "IVA",
            newBuildTaxPct = 10.0,
            ajdGeneralPct = 1.0,
            reducedResaleRule = ReducedRateRule(
                ratePct = 5.0,
                summaryEs = "5% reducido (menores de 36 años)",
                summaryEn = "5% reduced (under 36)",
                eligibilityEs = "Menores de 36 años, familia numerosa o discapacidad; tipos del 3% posibles en municipios rurales.",
                eligibilityEn = "Under 36, large family, or disability; 3% may apply in eligible rural municipalities.",
            ),
            legalCitation = "Ley 10/2017 La Rioja",
            sourceName = "Gobierno de La Rioja (larioja.org)",
            sourceUrl = "https://www.larioja.org",
            effectiveFromIso = "2024-01-01",
            effectivePeriod = "2025–2026",
            verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
            noteEs = "Tipo general ITP 7% y AJD general 1,0%.",
            noteEn = "General ITP 7% and general AJD 1.0%.",
        ),
        RegionalTaxRule(
            region = SpanishRegion.CEUTA,
            generalItpBrackets = listOf(TaxBracket(null, 6.0)),
            newBuildTaxName = "IPSI",
            newBuildTaxPct = 0.5,
            ajdGeneralPct = 0.5,
            ajdQuotaDiscountPct = 50.0,
            reducedResaleRule = null,
            legalCitation = "RDL 1/1993 art. 57 bis LITPyAJD",
            sourceName = "AEAT (art. 57 bis LITPyAJD)",
            sourceUrl = "https://sede.agenciatributaria.gob.es",
            effectiveFromIso = "2020-01-01",
            effectivePeriod = "2025–2026",
            verificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
            noteEs = "ITP nominal 6% con bonificación estatal del 50% en cuota (3% efectivo). Obra nueva: IPSI 0,5% + AJD 0,25% efectivo.",
            noteEn = "Nominal 6% ITP with 50% statutory bonus (3% effective). New build: 0.5% IPSI + 0.25% effective AJD.",
        ),
        RegionalTaxRule(
            region = SpanishRegion.MELILLA,
            generalItpBrackets = listOf(TaxBracket(null, 6.0)),
            newBuildTaxName = "IPSI",
            newBuildTaxPct = 4.0,
            ajdGeneralPct = 0.5,
            ajdQuotaDiscountPct = 50.0,
            reducedResaleRule = null,
            legalCitation = "RDL 1/1993 art. 57 bis / normativa IPSI Melilla — confirmar texto BOE",
            sourceName = "AEAT / Ciudad Autónoma de Melilla — confirmar",
            sourceUrl = "https://www.melilla.es",
            effectiveFromIso = "2020-01-01",
            effectivePeriod = "2025–2026",
            verificationStatus = TaxVerificationStatus.REQUIRES_CONFIRMATION,
            noteEs = "Pendiente de confirmación directa del texto oficial vigente: ITP nominal 6% con bonificación estatal del 50% (3% efectivo), IPSI 4% obra nueva (0,5% VPO) y AJD 0,25% efectivo.",
            noteEn = "Pending direct official gazette text confirmation: nominal 6% ITP with 50% bonus (3% effective), 4% IPSI new build (0.5% VPO), and 0.25% effective AJD.",
        ),
    ).associateBy { it.region }

    /**
     * Computes ITP according to the region's [ItpCalculationMode]:
     * - [ItpCalculationMode.MARGINAL_BRACKETS]: progressive slice calculation.
     * - [ItpCalculationMode.TOTAL_BASE_JUMP]: flat rate applied to FULL taxable base based on threshold.
     */
    fun computeItpTax(
        taxableBaseEur: Double,
        rule: RegionalTaxRule,
    ): Double {
        val base = max(0.0, taxableBaseEur)
        if (base == 0.0 || rule.generalItpBrackets.isEmpty()) return 0.0
        return when (rule.itpCalculationMode) {
            ItpCalculationMode.MARGINAL_BRACKETS -> computeBracketTax(base, rule.generalItpBrackets)
            ItpCalculationMode.TOTAL_BASE_JUMP -> {
                val matching = rule.generalItpBrackets.firstOrNull { bracket ->
                    bracket.upToEur == null || base <= bracket.upToEur
                } ?: rule.generalItpBrackets.last()
                base * (matching.ratePct / 100.0)
            }
        }
    }

    /**
     * Marginal progressive tax calculation across ordered [brackets].
     * Example: €700k with [(600k, 10%), (900k, 11%), (null, 13%)] -> €60k + €11k = €71k.
     */
    fun computeBracketTax(
        taxableBaseEur: Double,
        brackets: List<TaxBracket>,
    ): Double {
        val base = max(0.0, taxableBaseEur)
        if (base == 0.0 || brackets.isEmpty()) return 0.0
        var lowerBound = 0.0
        var totalTax = 0.0
        for (bracket in brackets) {
            if (base <= lowerBound) break
            val upperBound = bracket.upToEur ?: Double.POSITIVE_INFINITY
            val slice = min(base, upperBound) - lowerBound
            if (slice > 0.0) {
                totalTax += slice * (bracket.ratePct / 100.0)
            }
            lowerBound = upperBound
        }
        return totalTax
    }

    /** Statutory 50% quota bonus for Ceuta & Melilla resale ITP. */
    fun resaleQuotaDiscountPct(region: SpanishRegion): Double = when (region) {
        SpanishRegion.CEUTA, SpanishRegion.MELILLA -> 50.0
        else -> 0.0
    }
}
