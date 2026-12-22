package com.example.ui.i18n

object SpanishStrings : FinanToolStrings {
    override val ok = "OK"
    override val cancel = "Cancelar"
    override val save = "Guardar"
    override val add = "Añadir"
    override val create = "Crear"
    override val delete = "Eliminar"
    override val deposit = "Aportar"
    override val perMonthShort = "/mes"
    override val monthsShort = "meses"
    override val yearsShort = "años"
    override val spain = "España"
    override val languageLabel = "Idioma"

    override val navHome = "Inicio"
    override val navMortgage = "Hipoteca"
    override val navSavings = "Ahorro"
    override val navExpenses = "Gastos"
    override val navAi = "IA"

    override val authHeadline = "Controla tu dinero y tu hipoteca en España."
    override val authSubtitle = "Registra tus ingresos y gastos, planifica tus metas de ahorro, calcula ITP/IVA en las 17 comunidades autónomas y recibe ayuda con IA."
    override val authFeat1Title = "Calculadora Hipotecaria (17 CCAA)"
    override val authFeat1Sub = "ITP, IVA, IGIC, AJD, notaría, registro y esfuerzo 35%."
    override val authFeat2Title = "Ahorro y Presupuestos"
    override val authFeat2Sub = "Fondo de emergencia, metas compuestas y límites mensuales."
    override val authFeat3Title = "Asistente Financiero con Gemini"
    override val authFeat3Sub = "Comparativas hipotecarias y consejos adaptados a ti."
    override val authContinueGoogle = "Continuar con Google"
    override val authCheckingSession = "Comprobando sesión…"
    override val authSigningIn = "Iniciando sesión…"
    override val authFooterSecurity = "Sincronización privada protegida por cuenta con Firebase"

    override val homeGreetingPrefix = "Hola"
    override val homeFallbackName = "bienvenido"
    override val homePlanSuffix = "plan"
    override val homePlansChip = "Planes"
    override val homeAvailableSavings = "Ahorro disponible"
    override val homeSavedBadgeSuffix = "ahorrado"
    override val homeIncomeHint = "Toca Perfil o Gastos para indicar tus ingresos mensuales."
    override val homeMonthlyIncome = "Ingresos mensuales"
    override val homeMonthlyExpenses = "Gastos mensuales"
    override val quickLog = "Registrar"
    override val quickMortgage = "Hipoteca"
    override val quickGoals = "Metas"
    override val quickAskAi = "Preguntar IA"
    override val quickAiPrompt = "Analiza mi flujo de caja de este mes y dime una mejora concreta."
    override val homeEfTitle = "Fondo de Emergencia"
    override val homeEfTargetPrefix = "Objetivo:"
    override val homeEfTargetSuffix = "meses de gastos"
    override val homeEfSavedSuffix = "ahorrado"
    override val homeEfGoalPrefix = "Meta"
    override val homeEfAddExpenses = "Añade gastos para calcular"
    override val homeSpotlightBadge = "HIPOTECA ESPAÑA"
    override val homeSpotlightTitle = "Calcula el coste real de compra"
    override val homeSpotlightSub = "Compara ITP, IVA, AJD, notaría y regla del 35% del Banco de España."
    override val homeGoalsTitle = "Metas de Ahorro"
    override val homeManage = "Gestionar"
    override val homeNoGoalsTitle = "Sin metas de ahorro aún"
    override val homeNoGoalsSub = "Crea una meta para la entrada del piso o tu fondo de emergencia."
    override val homeCreateGoal = "Crear meta"
    override val homeRecentTitle = "Actividad Reciente"
    override val homeSeeAll = "Ver todo"
    override val homeNoEntriesTitle = "Sin movimientos este mes"
    override val homeNoEntriesSub = "Registra tu nómina o gastos diarios para ver analíticas y presupuestos."
    override val homeAddTransaction = "Añadir movimiento"
    override val homeOf = "de"

    override val mortTitle = "Hipoteca en España"
    override val mortSubtitle = "Sistema francés · ITP/IVA/IGIC/AJD · Regla del 35%"
    override val mortEstMonthly = "Cuota mensual estimada"
    override val mortLoan = "Préstamo"
    override val mortLtv = "LTV"
    override val mortCashNeeded = "Efectivo nec."
    override val mortDti = "Esfuerzo"
    override val mortLtvWarning = "LTV superior al 80%: la mayoría de bancos en España exigen ≥20% de entrada salvo aval público."
    override val mortParamsTitle = "Datos de la hipoteca"
    override val mortPropertyPrice = "Precio vivienda (€)"
    override val mortDownPayment = "Entrada aportada (€)"
    override val mortInterestTin = "Interés TIN (%)"
    override val mortDurationPrefix = "Plazo:"
    override val mortRateType = "Tipo de interés"
    override val mortCondition = "Estado de la vivienda"
    override val mortRegionLabel = "Comunidad Autónoma"
    override val mortYoungBuyerTitle = "ITP reducido comprador joven (est.)"
    override val mortYoungBuyerSub: (Double) -> String = { rate -> "Aplica tipo orientativo ($rate%) sujeto a límites de edad e ingresos." }
    override val mortAffordTitle = "Capacidad de pago"
    override val mortNetIncome = "Ingresos netos (€/mes)"
    override val mortExistingDebt = "Otras deudas (€/mes)"
    override val mortCostsTitle: (String) -> String = { region -> "Gastos de compra ($region)" }
    override val mortNotary = "Notaría (estimación)"
    override val mortRegistry = "Registro de la Propiedad (est.)"
    override val mortGestoria = "Gestoría"
    override val mortValuation = "Tasación (estimación)"
    override val mortTotalTaxesFees = "Total impuestos y gastos"
    override val mortTotalCash = "Total efectivo necesario"
    override val mortTotalInterest: (Int) -> String = { yrs -> "Total intereses en $yrs años" }
    override val mortMaxAffordable = "Precio máximo asumible (35% DTI)"
    override val mortEstimateNote = "Estimación orientativa. Los tipos exactos de ITP/AJD, bonificaciones, aranceles y condiciones dependen de tu CCAA y de la oferta FEIN del banco."
    override val mortAmortTitle = "Amortización acumulada"
    override val mortPrincipal = "Capital"
    override val mortInterest = "Intereses"
    override val mortSaveScenario = "Guardar escenario"
    override val mortAiCompare = "Comparar IA"
    override val mortSavedTitle: (Int) -> String = { count -> "Escenarios guardados ($count)" }
    override val mortNoScenariosTitle = "Compara ofertas cara a cara"
    override val mortNoScenariosSub = "Guarda dos o más escenarios (ej. Fija 3,0% vs Mixta 2,6% o Madrid vs Andalucía) para comparar el coste total."
    override val mortSaveDialogTitle = "Guardar escenario hipotecario"
    override val mortScenarioLabel = "Nombre del escenario"
    override val mortScenarioHint = "ej., Fija 3,1% Madrid"
    override val mortMonthlyCol = "Cuota"
    override val mortDefaultLabel = "Mi vivienda en España"

    override val savTitle = "Planificador de Ahorro"
    override val savSubtitle = "Metas, fondo de emergencia y proyecciones"
    override val savNewGoal = "Nueva meta"
    override val savTotalSaved = "Total ahorrado en metas"
    override val savMonthlyPace = "Aportación mensual"
    override val savActiveGoals = "Metas activas"
    override val savEfTitle = "Colchón de Emergencia"
    override val savEfShortfall: (String) -> String = { amt -> "Crea una meta de tipo «Fondo de emergencia». Falta: $amt." }
    override val savEfFullyFunded: (String) -> String = { amt -> "¡Objetivo de $amt completado!" }
    override val savEfNeedExpenses: (Int) -> String = { mo -> "Registra tus gastos mensuales para calcular tu colchón de $mo meses." }
    override val savProjectionsTitle = "Proyecciones de metas"
    override val savNoGoalsTitle = "Empieza tu primera meta"
    override val savNoGoalsSub = "Planifica la entrada de tu piso, tu fondo de emergencia o inversión a largo plazo."
    override val savAddFirstGoal = "Crear primera meta"
    override val savOnTrack = "En objetivo"
    override val savNeedsMore: (String) -> String = { extra -> "Falta +$extra/mes" }
    override val savOver50Yrs = ">50 años a este ritmo"
    override val savGoalReached = "¡Meta alcanzada!"
    override val savMonthsToTarget: (Int) -> String = { mo -> "$mo meses para lograrlo" }
    override val savProjected: (String) -> String = { amt -> "Proyectado ($amt)" }
    override val savInterestEarned: (String) -> String = { amt -> "Interés (+$amt)" }
    override val savNewGoalDialogTitle = "Nueva Meta de Ahorro"
    override val savGoalName = "Nombre de la meta"
    override val savGoalNameHint = "ej., Entrada piso Madrid"
    override val savTarget = "Objetivo (€)"
    override val savSaved = "Ahorrado (€)"
    override val savMonthly = "Mensual (€)"
    override val savApy = "TIN/TAE (%)"
    override val savHorizonMonths = "Plazo (meses)"
    override val savDepositTitle: (String) -> String = { name -> "Aportar a $name" }
    override val savDepositAmount = "Importe (€)"
    override val savApyHorizonLine: (String, Double, Long) -> String = { type, apy, months -> "$type · $apy% anual · plazo $months meses" }

    override val expTitle = "Gastos y Presupuestos"
    override val expSubtitle = "Ingresos, analíticas y límites por categoría"
    override val expSpent = "Gastado"
    override val expIncome = "Ingresos"
    override val expExpenses = "Gastos"
    override val expNet = "Balance"
    override val expTopPrefix = "Mayor:"
    override val expBudgetsTitle = "Presupuestos Mensuales"
    override val expSetLimit = "Fijar límite"
    override val expNoBudgetsTitle: (String) -> String = { month -> "Sin límites en $month" }
    override val expNoBudgetsSub = "Toca para fijar topes en Supermercado, Restaurantes, Vivienda u Ocio."
    override val expTransactionsTitle = "Movimientos"
    override val expFilterAll = "Todos"
    override val expFilterIncome = "Ingresos"
    override val expFilterExpense = "Gastos"
    override val expNoEntriesTitle = "Sin movimientos"
    override val expNoEntriesSub: (String) -> String = { month -> "Añade tu nómina, alquiler, compra en Mercadona o suscripciones en $month." }
    override val expAddEntry = "Nuevo movimiento"
    override val expDescription = "Concepto"
    override val expAmount = "Importe (€)"
    override val expNoteOptional = "Nota (opcional)"
    override val expCategory = "Categoría"
    override val expBudgetDialogTitle = "Fijar límite mensual"
    override val expMonthlyLimit = "Límite mensual (€)"

    override val aiSubtitle = "Asistente de finanzas e hipotecas en España"
    override val aiClear = "Borrar conversación"
    override val aiEmptyTitle = "Pregunta sobre tus finanzas"
    override val aiEmptySub = "Puedo analizar tu mes actual, tus metas de ahorro y tus escenarios hipotecarios guardados."
    override val aiAnalyzing = "Analizando tus datos…"
    override val aiInputHint = "Pregunta sobre gastos, impuestos o hipotecas…"
    override val aiSuggestedPrompts = listOf(
        "Compara hipoteca fija vs variable en España ahora",
        "Revisa mi presupuesto mensual y busca 200 € de ahorro",
        "Explica ITP vs IVA + AJD al comprar en Madrid vs Cataluña",
        "¿Cuánto tardaré en completar mi fondo de emergencia de 6 meses?",
    )

    override val plansTitle = "FinanTool Premium"
    override val plansSubtitle = "Una sola suscripción (mensual o anual) con las mismas funciones Premium y verificación segura en servidor."
    override val plansBillingNotice = "Los precios mostrados proceden directamente de Google Play cuando la tienda y el backend están disponibles."
    override val plansCurrent = "Plan actual"
    override val plansPendingBtn = "No disponible en este entorno"
    override val planFreeName = "Gratis"
    override val planFreePeriod = "Para siempre"
    override val planFreeFeatures = listOf(
        "Panel financiero, ingresos, gastos y presupuestos",
        "Calculadora hipotecaria e impuestos de España",
        "Metas de ahorro y fondo de emergencia",
        "5 consultas diarias al Asistente IA",
    )
    override val planPremiumName = "FinanTool Premium"
    override val planPremiumPeriod = "al mes"
    override val planPremiumBadge = "RECOMENDADO"
    override val planPremiumFeatures = listOf(
        "50 consultas diarias al Asistente IA",
        "Todas las calculadoras, presupuestos y metas",
        "Sincronización segura entre dispositivos Android",
        "Mismo acceso en plan mensual y plan anual",
    )
    override val planKitName = "Kit Comprador (heredado)"
    override val planKitPeriod = "acceso heredado"
    override val planKitBadge = "HEREDADO"
    override val planKitFeatures = listOf(
        "Tus datos y acceso heredado se conservan intactos",
    )
    override val planBundleName = "Premium + Kit (heredado)"
    override val billingMonthlyLabel = "Mensual"
    override val billingAnnualLabel = "Anual"
    override val billingSaveBadge: (Int) -> String = { pct -> "Ahorra $pct%" }
    override val billingPriceUnavailable = "Precio disponible en Google Play"
    override val billingSubscribeCta = "Suscribirse con Google Play"
    override val billingProcessingCta = "Procesando…"
    override val billingCurrentPlanCta = "Plan activo"
    override val billingRestoreCta = "Restaurar compras"
    override val billingManageCta = "Gestionar suscripción en Google Play"
    override val billingRefreshCta = "Actualizar estado"
    override val billingBackendUnconfigured = "Backend no configurado todavía (FINANTOOL_API_BASE_URL vacío). Las compras y la verificación de suscripciones permanecen desactivadas hasta conectar staging."
    override val billingAutoRenewDisclosure = "La suscripción se renueva automáticamente salvo que la canceles desde Google Play al menos 24 h antes del final del periodo actual. FinanTool no realiza cobros fuera de Google Play ni cancela suscripciones directamente desde la app."
    override val billingSameFeaturesNote = "Los planes mensual y anual desbloquean exactamente las mismas funciones Premium."
    override val billingAiQuotaLine: (Int) -> String = { limit -> "Cuota IA: $limit consultas/día" }
    override val billingLegacyNote = "Tu plan heredado se mantiene intacto y no se elimina ningún dato."
    override val billingStatusActive = "Activa"
    override val billingStatusGrace = "Periodo de gracia"
    override val billingStatusCanceled = "Cancelada (vigente)"
    override val billingStatusPending = "Pago pendiente"
    override val billingStatusIncomplete = "Pago incompleto"
    override val billingStatusOnHold = "En espera de pago"
    override val billingStatusPaused = "En pausa"
    override val billingStatusExpired = "Expirada"
    override val billingStatusRevoked = "Revocada"
    override val billingStatusFree = "Plan Gratis"
    override val billingExpiryLabel: (String) -> String = { date -> "Vigente hasta: $date" }
    override val billingCancelAtPeriodEndNote = "Renovación automática desactivada. Mantendrás Premium hasta el final del periodo."
    override val billingRetryVerifyCta = "Reintentar verificación"
    override val billingFbSuccess = "Suscripción verificada por el servidor. Ya tienes acceso Premium."
    override val billingFbPending = "Tu pago está pendiente de confirmación en Google Play. Premium se activará automáticamente cuando el servidor lo verifique."
    override val billingFbCanceled = "Compra cancelada. No se ha realizado ningún cargo."
    override val billingFbRestoreSuccess = "Suscripción restaurada y verificada correctamente."
    override val billingFbRestoreEmpty = "No se encontraron suscripciones activas para esta cuenta."
    override val billingFbPlayUnavailable = "Google Play Billing no está disponible en este dispositivo o sesión."
    override val billingFbProductUnavailable = "El producto finantool_premium aún no está disponible en Google Play."
    override val billingFbAlreadyOwned = "Ya tienes esta suscripción activa. Pulsa «Restaurar compras» para sincronizar."
    override val billingFbInvalidPurchase = "Los datos de la compra no son válidos. Actualiza el estado o inténtalo de nuevo."
    override val billingFbAccountMismatch = "Esta compra no corresponde a la cuenta autenticada actual."
    override val billingFbTokenOtherAccount = "Esta compra ya está vinculada a otra cuenta de FinanTool."
    override val billingFbUnauthorized = "Tu sesión ha caducado. Vuelve a iniciar sesión e inténtalo de nuevo."
    override val billingFbAppCheck = "No se pudo verificar la integridad de la app (App Check)."
    override val billingFbEmailUnverified = "Verifica tu correo electrónico antes de activar la suscripción."
    override val billingFbGooglePlayApiError = "No se pudo confirmar la compra con Google Play en este momento. Pulsa «Reintentar verificación» en unos segundos."
    override val billingFbTimeout = "Tiempo de espera agotado al verificar la suscripción. No se ha concedido acceso local."
    override val billingFbNetwork = "Error de conexión al verificar la suscripción. No se ha concedido acceso local."
    override val billingFbServiceUnavailable = "El servicio de verificación de suscripciones no está disponible temporalmente."
    override val billingFbAccountRegistrationRequired = "Sincroniza el estado de tu cuenta con el servidor antes de iniciar la compra."
    override val billingFbRejected = "El servidor no pudo validar la compra. Si te han cobrado, pulsa «Restaurar compras»."
    override val billingOpenPlayError = "No se pudo abrir Google Play Store en este dispositivo."

    override val profTitle = "Perfil y Ajustes"
    override val profDisplayName = "Nombre visible"
    override val profBaselineIncome = "Ingresos netos base (€/mes)"
    override val profEfTarget = "Fondo (meses)"
    override val profSave = "Guardar perfil"
    override val profBackendTitle = "Backend Express / Cloud Run existente"
    override val profBackendSub = "Opcional: introduce la URL verificada de fjor21/finantool para probar /health vía Retrofit. Firestore y Gemini siguen funcionando de forma nativa."
    override val profBackendUrlLabel = "URL base (https://…)"
    override val profTestHealth = "Probar /health"
    override val profNotConnected = "Sin conectar"
    override val profChecking = "Comprobando…"
    override val profConnected: (String) -> String = { s -> "Conectado ($s)" }
    override val profInvalidUrl = "Introduce una URL https:// válida."
    override val profSignOut = "Cerrar sesión"

    override val txTypeIncome = "Ingreso"
    override val txTypeExpense = "Gasto"
    override val catSalary = "Nómina"
    override val catFreelance = "Autónomo"
    override val catRental = "Alquiler cobr."
    override val catInvestments = "Inversiones"
    override val catOtherIncome = "Otro ingreso"
    override val catHousing = "Vivienda"
    override val catGroceries = "Supermercado"
    override val catTransport = "Transporte"
    override val catDining = "Restaurantes"
    override val catUtilities = "Suministros"
    override val catHealth = "Salud"
    override val catEntertainment = "Ocio"
    override val catShopping = "Compras"
    override val catSubscriptions = "Suscripciones"
    override val catEducation = "Educación"
    override val catSavingsTransfer = "Ahorro"
    override val catOtherExpense = "Otros"
    override val goalEmergency = "Fondo de emergencia"
    override val goalHomeDeposit = "Entrada vivienda"
    override val goalTravel = "Viajes"
    override val goalRetirement = "Jubilación"
    override val goalEducation = "Educación"
    override val goalCustom = "Personalizada"
    override val rateFixed = "Fija"
    override val rateVariable = "Variable"
    override val rateMixed = "Mixta"
    override val condResale = "Segunda mano (ITP)"
    override val condNewBuild = "Obra nueva (IVA/IGIC)"
    override val affordComfortable = "Cómoda (≤30%)"
    override val affordCaution = "Asumible (30–35%)"
    override val affordStretched = "Tensa (>35%)"
    override val affordUnknown = "Añade ingresos"

    override val errorLabel = "Error"
    override val sendLabel = "Enviar"
    override val errQuotaExceeded = "Se alcanzó la cuota diaria de la base de datos. Inténtalo mañana."
    override val errPermissionDenied = "Permiso denegado. Inicia sesión de nuevo o revisa los datos."
    override val errCloudUnavailable = "Sincronización no disponible temporalmente. Revisa tu conexión."
    override val errInvalidInput = "Revisa los valores introducidos."
    override val errCloudGeneric = "No se pudo completar la operación en la nube."
    override val authErrMissingActivity = "No se pudo iniciar Google Sign-In desde esta pantalla."
    override val authErrMissingConfig = "Falta la configuración de Google Sign-In (default_web_client_id)."
    override val authErrNoCredentials = "No hay ninguna cuenta de Google disponible en este dispositivo. Añade una en Ajustes."
    override val authErrUnexpectedCredential = "Tipo de credencial inesperado."
    override val authErrSignInFailed = "No se pudo iniciar sesión con Google. Inténtalo de nuevo."
    override val snackProfileUpdated = "Perfil actualizado."
    override val snackTxSaved: (String) -> String = { type -> "$type guardado." }
    override val snackTxRemoved = "Movimiento eliminado."
    override val snackBudgetUpdated: (String) -> String = { cat -> "Presupuesto actualizado para $cat." }
    override val snackGoalAdded = "Meta de ahorro añadida."
    override val snackGoalDeposit: (String) -> String = { name -> "Aportación añadida a $name." }
    override val snackGoalDeleted = "Meta eliminada."
    override val snackScenarioPriceMin = "El precio de la vivienda debe ser al menos 10.000 €."
    override val snackScenarioDownPaymentMax = "La entrada no puede superar el precio de la vivienda."
    override val snackScenarioSaved: (String) -> String = { label -> "Escenario «$label» guardado." }
    override val snackScenarioRemoved = "Escenario eliminado."
    override val snackScenarioLoaded: (String) -> String = { label -> "Cargado «$label»." }
    override val snackAiCleared = "Conversación borrada."
    override val snackAiSaveFailed = "No se pudo guardar el mensaje en la nube."

    override val homeBaselinePlusExtra: (String, String) -> String = { base, extra -> "Base $base + extras $extra" }
    override val mortCatastroWarning = "Aviso fiscal: el ITP puede calcularse sobre el valor de referencia del Catastro si es superior al precio de compra."
    override val mortEligibilityCheckbox = "Confirmo que cumplo los requisitos legales de edad, renta y vivienda habitual de mi CCAA."
    override val mortNoReducedRate = "Esta CCAA no ofrece un tipo joven generalizado; se aplica el tipo general."
    override val mortTaxConfirmBadge = "Confirmar fuente oficial"
    override val mortTaxVerifiedBadge: (String, String) -> String = { src, period -> "Fuente: $src ($period)" }
    override val mortTaxSourceLine: (String, String) -> String = { src, period -> "Referencia: $src · $period" }
    override val mortAffordSavingsNote: (String, String) -> String = { expenses, down -> "Tras deducir impuestos y gastos ($expenses), quedan $down para la entrada." }

    override val aiRemainingBadge: (Int, Int) -> String = { left, total -> "$left/$total hoy" }
    override val aiLimitReachedTitle = "Límite diario de consultas alcanzado"
    override val aiLimitReachedBody: (Int) -> String = { limit -> "Has usado tus $limit consultas diarias del plan actual. El contador se reinicia a las 00:00 UTC (límite local orientativo; en producción se aplica en servidor)." }
    override val aiCooldownMsg: (Int) -> String = { sec -> "Espera $sec s antes de enviar otra consulta." }
    override val aiEmptyResponse = "El asistente devolvió una respuesta vacía."
    override val aiTimeoutError = "El asistente tardó demasiado en responder. Inténtalo en un momento."
    override val aiGenericError = "No se puede contactar con el asistente IA ahora mismo."
    override val aiLocalLimitNote = "Contador local orientativo (vista previa; no sustituye control de costes en servidor)"
    override val aiViewPlans = "Ver planes"

    override val mortAvailableSavings = "Ahorro total disponible (€)"
    override val mortDesiredDownPayment = "Entrada deseada (€)"
    override val mortMaxLtvTitle: (Int) -> String = { pct -> "Límite prudencial LTV: $pct%" }
    override val mortMaxLtvAssumptionNote = "Supuesto prudencial configurable (no garantiza la aprobación bancaria)."
    override val mortRemainingSavings = "Ahorro restante tras la compra"
    override val mortSavingsShortfall = "Déficit de ahorro para la compra"
    override val mortLtvComparisonTitle = "Ahorro necesario según financiación"
    override val mortLtvPresetLabel: (Int) -> String = { pct -> "Hipoteca $pct% LTV" }
    override val mortCashPresetLabel = "Compra al contado (0% LTV)"
    override val mortOwnCashNeeded = "Capital propio necesario"
    override val mortFinancedAmount = "Préstamo"
    override val mortCoveredBySavings = "Cubierto"
    override val mortExtraSavingsNeeded: (String) -> String = { amt -> "Faltan $amt" }
    override val mortBankApprovalDisclaimer = "Cumplir estos límites no garantiza que el banco conceda la hipoteca; depende de tasación, perfil de riesgo y FEIN."
    override val mortPrimaryAjdToggle: (Double) -> String = { pct -> "Aplicar AJD reducido vivienda habitual (${pct}%)" }
    override val mortPrimaryAjdSub = "Primera vivienda habitual dentro de los límites legales de tu CCAA."
    override val mortTotalBaseJumpWarning = "Atención: en esta CCAA, superar el umbral aplica el tipo superior sobre el TOTAL del valor (salto fiscal, no marginal)."
    override val mortLtvExceededBanner: (String, Int) -> String = { actual, max -> "Financiación del $actual% supera el límite prudencial del $max%. Requiere más ahorro o aval público/adicional." }
    override val mortConstraintSavings = "Ahorro disponible"
    override val mortConstraintIncome = "Esfuerzo mensual (35% DTI)"
    override val mortConstraintLtv = "Límite prudencial LTV"
    override val mortMaxPriceConstraintLine: (String, String) -> String = { constraint, ltv -> "Limitado por: $constraint · LTV resultante: $ltv" }
    override val errFixInvalidFields = "Corrige los campos marcados antes de guardar."
    override val errTitleRequired = "Introduce un título válido."
    override val errAmountPositive = "El importe debe ser mayor que 0 €."
    override val errInvalidMonths = "Introduce un número de meses válido."
    override val aiConsentTitle = "Consentimiento de privacidad (RGPD)"
    override val aiConsentBody = "Antes de usar el asistente IA, confirma que autorizas el envío de un resumen financiero minimizado al backend seguro de FinanTool y a Gemini únicamente para generar explicaciones y comparativas personalizadas."
    override val aiConsentDataItems = listOf(
        "Resumen numérico mensual: ingresos, gastos y ahorro disponible",
        "Totales por categoría principal (sin nombres de comercios ni notas)",
        "Resumen de metas y escenarios hipotecarios (sin etiquetas personales)",
        "Tu pregunta actual y los últimos mensajes del chat",
        "NO se envían tu email, nombre, teléfono ni identificadores personales",
    )
    override val aiConsentAccept = "Aceptar y usar IA"
    override val aiConsentDecline = "Rechazar"
    override val aiConsentDeclinedTitle = "Asistente IA desactivado"
    override val aiConsentDeclinedBody = "No se enviará ningún dato financiero a Gemini sin tu consentimiento explícito. Puedes activarlo cuando quieras."
    override val aiConsentEnableAgain = "Revisar consentimiento"
    override val aiConsentRevoke = "Revocar consentimiento IA"
    override val aiConsentRequiredSnack = "Acepta primero el aviso de privacidad para consultar al asistente IA."
    override val aiLocalQuotaDisclaimer = "Las cuotas y el consentimiento se validan de forma autoritativa en el servidor."

    override val aiBackendNotConfiguredTitle = "Backend de IA sin configurar"
    override val aiBackendNotConfiguredBody = "Esta compilación todavía no tiene una URL HTTPS de staging/producción configurada (FINANTOOL_API_BASE_URL). Las llamadas directas a Gemini desde Android están desactivadas por seguridad."
    override val aiBackendNotConnectedBadge = "Sin backend"
    override val aiServerPausedBadge = "IA en pausa"
    override val aiPlanQuotaLine: (String, Int, Int, Int) -> String = { plan, used, limit, remaining -> "Plan $plan · $used/$limit usadas · $remaining restantes" }
    override val aiQuotaLoading = "Consultando cuota…"
    override val aiEmailNotVerifiedError = "Debes verificar tu correo electrónico antes de usar el asistente IA."
    override val aiUnauthorizedError = "Tu sesión ha caducado. Inicia sesión de nuevo."
    override val aiAppCheckError = "No se pudo verificar la integridad de la aplicación (App Check)."
    override val aiForbiddenError = "No tienes permiso para realizar esta consulta."
    override val aiConflictInFlightError = "Ya hay una consulta en curso con esta misma petición. Espera un momento o reintenta."
    override val aiServiceDisabledTitle = "Asistente IA temporalmente desactivado"
    override val aiServiceDisabledBody = "El servidor ha pausado temporalmente el servicio de IA. Tus datos siguen seguros y disponibles."
    override val aiNetworkError = "Error de conexión. Revisa tu red e inténtalo de nuevo."
    override val aiBadRequestError = "La consulta no cumple los límites permitidos (longitud o formato)."
    override val aiRetryAction = "Reintentar"
    override val aiConsentSyncFailed = "No se pudo sincronizar tu consentimiento con el servidor."
    override val aiConsentBackendNote = "Tu decisión se registra en el backend de FinanTool antes de enviar cualquier consulta."
}
