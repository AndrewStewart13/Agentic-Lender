package ie.almobile.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

import com.stripe.android.paymentsheet.PaymentSheet

import ie.almobile.data.AffordabilityInput
import ie.almobile.data.AffordabilityResult
import ie.almobile.data.FirebaseRepository
import ie.almobile.data.LoanApplication
import ie.almobile.data.ReviewInput
import ie.almobile.data.SupportRequest
import ie.almobile.data.ValuationResult
import ie.almobile.domain.AffordabilityCalculator

import kotlinx.coroutines.launch

import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

private enum class Screen {
    HOME,
    AUTH,
    REGISTER,
    AFFORDABILITY,
    PROPERTY,
    APPLY,
    MY_APPLICATIONS,
    MESSAGES,
    PAYMENTS,
    SUPPORT,
    REVIEW,
    STATUS
}

private val irishCounties = listOf(
    "Carlow", "Cavan", "Clare", "Cork", "Donegal", "Dublin",
    "Galway", "Kerry", "Kildare", "Kilkenny", "Laois",
    "Leitrim", "Limerick", "Longford", "Louth", "Mayo",
    "Meath", "Monaghan", "Offaly", "Roscommon", "Sligo",
    "Tipperary", "Waterford", "Westmeath", "Wexford", "Wicklow"
)

private val propertyTypes = listOf(
    "Detached house",
    "Semi-detached house",
    "Terraced house",
    "Apartment",
    "Duplex",
    "Bungalow",
    "Cottage"
)

private val berRatings = listOf(
    "A1", "A2", "A3", "B1", "B2", "B3",
    "C1", "C2", "C3", "D1", "D2",
    "E1", "E2", "F", "G"
)

private val euroLocale = Locale.forLanguageTag("en-IE")

private fun parseFiniteDouble(value: String): Double? =
    value.trim()
        .replace(",", "")
        .toDoubleOrNull()
        ?.takeIf { it.isFinite() }

private fun formatEuro(value: Double): String =
    NumberFormat.getCurrencyInstance(euroLocale).format(value)

private fun Map<String, Any>.stringValue(key: String): String =
    this[key]?.toString().orEmpty()

private fun Map<String, Any>.doubleValue(key: String): Double =
    (this[key] as? Number)?.toDouble()
        ?: this[key]?.toString()?.toDoubleOrNull()
        ?: 0.0

private fun Map<String, Any>.intValue(key: String): Int =
    (this[key] as? Number)?.toInt()
        ?: this[key]?.toString()?.toIntOrNull()
        ?: 0

private fun Map<String, Any>.longValue(key: String): Long =
    (this[key] as? Number)?.toLong()
        ?: this[key]?.toString()?.toLongOrNull()
        ?: 0L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ALMobileApp(
    paymentSheet: PaymentSheet,
    paymentResultMessage: String
) {
    val repo = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()
    val currency = remember {
        NumberFormat.getCurrencyInstance(euroLocale)
    }

    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    var notice by rememberSaveable { mutableStateOf("") }

    var signedIn by remember {
        mutableStateOf(repo.currentUid() != null)
    }

    // Financial fields
    var income by rememberSaveable { mutableStateOf("") }
    var debts by rememberSaveable { mutableStateOf("") }
    var deposit by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    var term by rememberSaveable { mutableStateOf("") }

    val fixedAprPercent = 4.0
    var aprPercent by rememberSaveable { mutableStateOf(4.0) }
    var aprDropdownExpanded by remember { mutableStateOf(false) }

    // Property fields
    var county by rememberSaveable { mutableStateOf("") }
    var area by rememberSaveable { mutableStateOf("") }
    var bedrooms by rememberSaveable { mutableStateOf("") }
    var propertyType by rememberSaveable { mutableStateOf("") }
    var ber by rememberSaveable { mutableStateOf("") }

    // Authentication
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var firstName by rememberSaveable { mutableStateOf("") }
    var lastName by rememberSaveable { mutableStateOf("") }
    var dateOfBirth by rememberSaveable { mutableStateOf("") }

    var isAuthenticating by remember { mutableStateOf(false) }
    var isRegistering by remember { mutableStateOf(false) }
    var isSendingReset by remember { mutableStateOf(false) }

    // Applications
    var applications by remember {
        mutableStateOf<List<Map<String, Any>>>(emptyList())
    }

    var isLoadingApplications by remember {
        mutableStateOf(false)
    }

    var isSavingApplication by remember {
        mutableStateOf(false)
    }

    var isSubmittingApplication by remember {
        mutableStateOf(false)
    }

    var selectedApplicationId by rememberSaveable {
        mutableStateOf("")
    }

    var savedApplicationId by rememberSaveable {
        mutableStateOf("")
    }

    var selectedApplicationStatus by rememberSaveable {
        mutableStateOf("")
    }

    var selectedLoanId by rememberSaveable {
        mutableStateOf("")
    }

    var applicationSaved by rememberSaveable {
        mutableStateOf(false)
    }

    // Other screen state
    var chat by rememberSaveable { mutableStateOf("") }
    var support by rememberSaveable { mutableStateOf("") }
    var review by rememberSaveable { mutableStateOf("") }
    var rating by rememberSaveable { mutableIntStateOf(5) }

    var isSendingMessage by remember { mutableStateOf(false) }
    var isSubmittingSupport by remember { mutableStateOf(false) }
    var isSubmittingReview by remember { mutableStateOf(false) }
    var isCreatingPayment by remember { mutableStateOf(false) }

    var showMortgageEstimate by rememberSaveable {
        mutableStateOf(false)
    }

    var result by remember {
        mutableStateOf<AffordabilityResult?>(null)
    }

    var valuation by remember {
        mutableStateOf<ValuationResult?>(null)
    }

    LaunchedEffect(paymentResultMessage) {
        if (paymentResultMessage.isNotBlank()) {
            notice = paymentResultMessage
        }
    }

    // ---------------------------------------------------------
    // SESSION AND APPLICATION LOADING
    // ---------------------------------------------------------

    fun refreshSession(): Boolean {
        val active = repo.currentUid() != null
        signedIn = active
        return active
    }

    fun requireSignIn(): Boolean {
        if (!refreshSession()) {
            notice = "Please sign in to continue."
            screen = Screen.AUTH
            return false
        }
        return true
    }

    fun loadApplications() {
        if (repo.currentUid() == null) {
            applications = emptyList()
            savedApplicationId = ""
            applicationSaved = false
            return
        }

        if (isLoadingApplications) return

        isLoadingApplications = true

        scope.launch {
            try {
                val loaded = repo.getApplications()

                applications = loaded.sortedByDescending {
                    it.longValue("updatedAtEpochMs")
                }

                val latest = applications.firstOrNull()

                if (latest != null) {
                    savedApplicationId = latest.stringValue("id")
                    applicationSaved = true
                } else {
                    savedApplicationId = ""
                    applicationSaved = false
                }
            } catch (e: Exception) {
                notice = e.message ?: "Unable to load your applications."
                refreshSession()
            } finally {
                isLoadingApplications = false
            }
        }
    }

    // Automatically load applications when authentication changes.
    LaunchedEffect(signedIn) {
        if (signedIn && repo.currentUid() != null) {
            loadApplications()
        } else {
            applications = emptyList()
            selectedApplicationId = ""
            selectedApplicationStatus = ""
            selectedLoanId = ""
            savedApplicationId = ""
            applicationSaved = false
        }
    }

    // ---------------------------------------------------------
    // OPEN A SAVED APPLICATION FOR EDITING OR VIEWING
    // ---------------------------------------------------------

    fun openApplication(application: Map<String, Any>) {
        val id = application.stringValue("id")

        if (id.isBlank()) {
            notice = "This application does not have a valid ID."
            return
        }

        val status = application.stringValue("status")
            .uppercase(Locale.ROOT)

        selectedApplicationId = id
        savedApplicationId = id
        selectedApplicationStatus = status
        selectedLoanId = application.stringValue("loanId")
        applicationSaved = true

        income = application.doubleValue("annualGrossIncome")
            .takeIf { it > 0.0 }?.toString().orEmpty()

        debts = application.doubleValue("annualDebtPayments").toString()
        deposit = application.doubleValue("deposit").toString()
        price = application.doubleValue("propertyPrice").toString()

        term = application.intValue("requestedTermYears")
            .takeIf { it > 0 }?.toString().orEmpty()

        county = application.stringValue("propertyCounty")
        area = application.doubleValue("propertyFloorAreaSqM")
            .takeIf { it > 0.0 }?.toString().orEmpty()

        bedrooms = application.intValue("propertyBedrooms")
            .takeIf { it > 0 }?.toString().orEmpty()

        propertyType = application.stringValue("propertyType")
        ber = application.stringValue("berRating")

        if (status == "DRAFT") {
            screen = Screen.APPLY
            notice = "Draft opened. You can edit and save your changes."
        } else {
            screen = Screen.STATUS
            notice = "Submitted applications are read-only."
        }
    }

    // ---------------------------------------------------------
    // START A NEW APPLICATION
    // ---------------------------------------------------------

    fun startNewApplication() {
        selectedApplicationId = ""
        selectedApplicationStatus = ""
        selectedLoanId = ""

        income = ""
        debts = ""
        deposit = ""
        price = ""
        term = ""

        county = ""
        area = ""
        bedrooms = ""
        propertyType = ""
        ber = ""

        showMortgageEstimate = false
        applicationSaved = false

        screen = Screen.APPLY
    }

    // ---------------------------------------------------------
    // PAYMENT
    // ---------------------------------------------------------

    fun startPayment(paymentType: String) {
        if (!requireSignIn()) return

        if (savedApplicationId.isBlank()) {
            notice = "Save an application before requesting payment."
            return
        }

        if (isCreatingPayment) return

        isCreatingPayment = true
        notice = ""

        scope.launch {
            try {
                val payment = repo.createPaymentIntent(
                    savedApplicationId,
                    paymentType
                )

                val clientSecret = payment["clientSecret"] as? String
                    ?: error("Payment server did not return a valid client secret.")

                paymentSheet.presentWithPaymentIntent(
                    clientSecret,
                    PaymentSheet.Configuration.Builder("AL-Mobile").build()
                )
            } catch (e: Exception) {
                notice = e.message ?: "Unable to start payment."
                refreshSession()
            } finally {
                isCreatingPayment = false
            }
        }
    }

    // ---------------------------------------------------------
    // SAVE APPLICATION
    // ---------------------------------------------------------

    fun saveCurrentApplication() {
        if (!requireSignIn()) return
        if (isSavingApplication) return

        val annualIncome = parseFiniteDouble(income)
        val annualDebt = parseFiniteDouble(debts)
        val depositValue = parseFiniteDouble(deposit)
        val propertyValue = parseFiniteDouble(price)
        val termYears = term.trim().toIntOrNull()
        val areaValue = parseFiniteDouble(area)
        val bedroomCount = bedrooms.trim().toIntOrNull()

        when {
            annualIncome == null || annualIncome <= 0.0 ->
                notice = "Enter a valid annual gross income."

            annualDebt == null || annualDebt < 0.0 ->
                notice = "Enter valid annual debt repayments."

            depositValue == null || depositValue < 0.0 ->
                notice = "Enter a valid deposit."

            propertyValue == null || propertyValue <= 0.0 ->
                notice = "Enter a valid property price."

            depositValue >= propertyValue ->
                notice = "Deposit must be less than property price."

            termYears == null || termYears !in 1..50 ->
                notice = "Mortgage term must be between 1 and 50 years."

            county !in irishCounties ->
                notice = "Please select a valid county."

            areaValue == null || areaValue <= 0.0 ->
                notice = "Enter a valid floor area."

            bedroomCount == null || bedroomCount <= 0 ->
                notice = "Enter a valid number of bedrooms."

            propertyType !in propertyTypes ->
                notice = "Please select a valid property type."

            ber !in berRatings ->
                notice = "Please select a valid BER rating."

            selectedApplicationStatus == "SUBMITTED" ->
                notice = "Submitted applications cannot be edited."

            else -> {
                isSavingApplication = true
                notice = ""

                scope.launch {
                    try {
                        val existing = applications.firstOrNull {
                            it.stringValue("id") == selectedApplicationId
                        }

                        val now = System.currentTimeMillis()

                        val application = LoanApplication(
                            id = selectedApplicationId,
                            status = "DRAFT",
                            annualGrossIncome = annualIncome,
                            annualDebtPayments = annualDebt,
                            deposit = depositValue,
                            requestedTermYears = termYears,
                            propertyPrice = propertyValue,
                            propertyCounty = county.trim(),
                            propertyFloorAreaSqM = areaValue,
                            propertyBedrooms = bedroomCount,
                            propertyType = propertyType.trim(),
                            berRating = ber.trim(),
                            aprPercent = fixedAprPercent,
                            createdAtEpochMs = existing?.longValue(
                                "createdAtEpochMs"
                            )?.takeIf { it > 0L } ?: now,
                            updatedAtEpochMs = now
                        )

                        val applicationId = repo.saveApplication(application)

                        selectedApplicationId = applicationId
                        savedApplicationId = applicationId
                        selectedApplicationStatus = "DRAFT"
                        selectedLoanId = ""
                        applicationSaved = true

                        notice = "Your mortgage application draft was saved."

                        loadApplications()
                        screen = Screen.STATUS
                    } catch (e: Exception) {
                        notice = e.message ?: "Unable to save your application."
                        refreshSession()
                    } finally {
                        isSavingApplication = false
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------
    // SUBMIT APPLICATION TO AL-CORE
    // ---------------------------------------------------------

    fun submitApplication(applicationId: String) {
        if (!requireSignIn()) return

        if (applicationId.isBlank()) {
            notice = "Select an application first."
            return
        }

        if (isSubmittingApplication) return

        isSubmittingApplication = true
        notice = "Checking your application..."

        scope.launch {
            try {
                // Always retrieve the latest Firestore record.
                val latestApplication = repo.getApplication(applicationId)
                    ?: error("Application not found. Please refresh My Applications.")

                val latestStatus = latestApplication
                    .stringValue("status")
                    .uppercase(Locale.ROOT)

                when (latestStatus) {
                    "SUBMITTED" -> {
                        selectedApplicationId = applicationId
                        savedApplicationId = applicationId
                        selectedApplicationStatus = "SUBMITTED"
                        selectedLoanId = latestApplication.stringValue("loanId")
                        applicationSaved = true

                        notice = "This application has already been submitted."
                        screen = Screen.STATUS
                        return@launch
                    }

                    "DRAFT", "SUBMITTING" -> Unit

                    else -> error(
                        "This application cannot currently be submitted. " +
                                "Current status: $latestStatus"
                    )
                }

                notice = "Submitting your application to AL-Core..."

                // The repository handles the submission transaction,
                // stable loan ID and retry behaviour.
                val loanId = repo.submitLoanApplication(applicationId)

                selectedApplicationId = applicationId
                savedApplicationId = applicationId
                selectedApplicationStatus = "SUBMITTED"
                selectedLoanId = loanId
                applicationSaved = true

                notice = "Your mortgage application has been submitted successfully."

                // Refresh the list after successful submission.
                val refreshed = repo.getApplications()

                applications = refreshed.sortedByDescending {
                    it.longValue("updatedAtEpochMs")
                }

                screen = Screen.STATUS
            } catch (e: Exception) {
                notice = (e.message ?: "Unable to submit your application.") +
                        " You can retry from My Applications."

                refreshSession()

                // Reload the record so SUBMITTING can be retried.
                try {
                    val refreshed = repo.getApplications()

                    applications = refreshed.sortedByDescending {
                        it.longValue("updatedAtEpochMs")
                    }

                    val current = applications.firstOrNull {
                        it.stringValue("id") == applicationId
                    }

                    if (current != null) {
                        selectedApplicationStatus =
                            current.stringValue("status").uppercase(Locale.ROOT)

                        selectedLoanId = current.stringValue("loanId")
                    }
                } catch (_: Exception) {
                    // Preserve the original submission error.
                }
            } finally {
                isSubmittingApplication = false
            }
        }
    }

    // =========================================================
    // MAIN SCAFFOLD
    // =========================================================

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AL-Mobile") },
                navigationIcon = {
                    Icon(
                        Icons.Default.Home,
                        contentDescription = "Home",
                        modifier = Modifier.padding(start = 16.dp)
                    )
                },
                actions = {
                    if (signedIn) {
                        IconButton(
                            onClick = {
                                repo.signOut()
                                signedIn = false
                                password = ""
                                confirmPassword = ""
                                selectedApplicationId = ""
                                savedApplicationId = ""
                                selectedApplicationStatus = ""
                                selectedLoanId = ""
                                applicationSaved = false
                                applications = emptyList()
                                notice = "You have signed out."
                                screen = Screen.HOME
                            }
                        ) {
                            Icon(Icons.Default.Logout, "Sign out")
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = screen == Screen.HOME,
                    onClick = { screen = Screen.HOME },
                    icon = { Icon(Icons.Default.Dashboard, null) },
                    label = { Text("Home") }
                )

                NavigationBarItem(
                    selected = screen == Screen.AFFORDABILITY,
                    onClick = { screen = Screen.AFFORDABILITY },
                    icon = { Icon(Icons.Default.Calculate, null) },
                    label = { Text("Afford") }
                )

                NavigationBarItem(
                    selected = screen == Screen.PROPERTY,
                    onClick = { screen = Screen.PROPERTY },
                    icon = { Icon(Icons.Default.House, null) },
                    label = { Text("Property") }
                )

                NavigationBarItem(
                    selected = screen == Screen.MY_APPLICATIONS ||
                            screen == Screen.STATUS,
                    onClick = {
                        if (requireSignIn()) {
                            loadApplications()
                            screen = Screen.MY_APPLICATIONS
                        }
                    },
                    icon = { Icon(Icons.Default.Description, null) },
                    label = { Text("Applications") }
                )
            }
        }
    ) { padding ->

        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (notice.isNotBlank()) {
                AssistChip(
                    onClick = { notice = "" },
                    label = { Text(notice) },
                    leadingIcon = { Icon(Icons.Default.Info, null) }
                )
            }

            when (screen) {

                // =================================================
                // HOME
                // =================================================

                Screen.HOME -> {
                    Text(
                        "Smarter mortgage decisions",
                        style = MaterialTheme.typography.headlineMedium
                    )

                    Text(
                        "Estimate affordability, check a property, " +
                                "prepare an application and track its progress."
                    )

                    Card {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                if (signedIn) "Signed in" else "Sign in to your account",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Button(
                                onClick = { screen = Screen.AUTH },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (signedIn) "Account" else "Register / Login")
                            }

                            OutlinedButton(
                                onClick = {
                                    if (requireSignIn()) {
                                        loadApplications()
                                        screen = Screen.MY_APPLICATIONS
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("My Applications")
                            }

                            OutlinedButton(
                                onClick = { screen = Screen.AFFORDABILITY },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Calculate affordability")
                            }

                            OutlinedButton(
                                onClick = { screen = Screen.PROPERTY },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Fair-Price Property Checker")
                            }

                            OutlinedButton(
                                onClick = {
                                    startNewApplication()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Start a new application")
                            }

                            OutlinedButton(
                                onClick = {
                                    if (requireSignIn()) {
                                        loadApplications()
                                        screen = Screen.MESSAGES
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Broker / Officer messages")
                            }

                            OutlinedButton(
                                onClick = {
                                    if (requireSignIn()) {
                                        loadApplications()
                                        screen = Screen.PAYMENTS
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Payments (sandbox)")
                            }

                            OutlinedButton(
                                onClick = { screen = Screen.SUPPORT },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Support")
                            }

                            OutlinedButton(
                                onClick = { screen = Screen.REVIEW },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Rate AL-Mobile")
                            }
                        }
                    }

                    Text(
                        "Calculations and model outputs are indicative only, " +
                                "not an offer of credit or a formal valuation.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                // =================================================
                // LOGIN
                // =================================================

                Screen.AUTH -> {
                    Text(
                        "Secure account",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Field(
                        "Email",
                        email,
                        example = "name@example.com",
                        keyboardType = KeyboardType.Email
                    ) { email = it }

                    Field(
                        "Password",
                        password,
                        example = "Enter your password",
                        keyboardType = KeyboardType.Password
                    ) { password = it }

                    Button(
                        onClick = {
                            when {
                                email.isBlank() ->
                                    notice = "Enter your email address."

                                password.length < 10 ->
                                    notice = "Password must contain at least 10 characters."

                                isAuthenticating -> Unit

                                else -> {
                                    isAuthenticating = true
                                    scope.launch {
                                        try {
                                            repo.login(email.trim(), password)
                                            signedIn = repo.currentUid() != null
                                            password = ""

                                            if (signedIn) {
                                                notice = "Signed in successfully."
                                                screen = Screen.HOME
                                                loadApplications()
                                            } else {
                                                notice = "No active session was found."
                                            }
                                        } catch (e: Exception) {
                                            notice = e.message ?: "Login failed."
                                        } finally {
                                            isAuthenticating = false
                                        }
                                    }
                                }
                            }
                        },
                        enabled = !isAuthenticating,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isAuthenticating) {
                            CircularProgressIndicator(
                                Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Signing in...")
                        } else {
                            Text("Login")
                        }
                    }

                    TextButton(
                        onClick = {
                            if (email.isBlank()) {
                                notice = "Enter your email address first."
                            } else if (!isSendingReset) {
                                isSendingReset = true
                                scope.launch {
                                    try {
                                        repo.sendPasswordReset(email.trim())
                                        notice = "Password reset email sent."
                                    } catch (e: Exception) {
                                        notice = e.message
                                            ?: "Unable to send password reset email."
                                    } finally {
                                        isSendingReset = false
                                    }
                                }
                            }
                        },
                        enabled = !isSendingReset
                    ) {
                        Text(
                            if (isSendingReset) "Sending reset email..."
                            else "Forgot password?"
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            notice = ""
                            screen = Screen.REGISTER
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Create an account")
                    }
                }

                // =================================================
                // REGISTRATION
                // =================================================

                Screen.REGISTER -> {
                    Text(
                        "Create your account",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Field("First name", firstName) { firstName = it }
                    Field("Last name", lastName) { lastName = it }

                    Field(
                        "Date of birth (DD-MM-YYYY)",
                        dateOfBirth,
                        example = "15-06-1995"
                    ) { dateOfBirth = it }

                    Field(
                        "Email address",
                        email,
                        keyboardType = KeyboardType.Email
                    ) { email = it }

                    Field(
                        "Password (10+ characters)",
                        password,
                        keyboardType = KeyboardType.Password
                    ) { password = it }

                    Field(
                        "Confirm password",
                        confirmPassword,
                        keyboardType = KeyboardType.Password
                    ) { confirmPassword = it }

                    Button(
                        onClick = {
                            val formatter = DateTimeFormatter
                                .ofPattern("dd-MM-uuuu", Locale.UK)
                                .withResolverStyle(ResolverStyle.STRICT)

                            val parsedDob = runCatching {
                                LocalDate.parse(dateOfBirth.trim(), formatter)
                            }.getOrNull()

                            val dobForApi = parsedDob?.format(
                                DateTimeFormatter.ISO_LOCAL_DATE
                            )

                            when {
                                firstName.isBlank() ->
                                    notice = "Enter your first name."

                                lastName.isBlank() ->
                                    notice = "Enter your last name."

                                dobForApi == null ->
                                    notice = "Enter a valid date of birth."

                                parsedDob!!.isAfter(LocalDate.now()) ->
                                    notice = "Date of birth cannot be in the future."

                                email.isBlank() ->
                                    notice = "Enter your email address."

                                password.length < 10 ->
                                    notice = "Password must contain at least 10 characters."

                                password != confirmPassword ->
                                    notice = "Passwords do not match."

                                isRegistering -> Unit

                                else -> {
                                    isRegistering = true
                                    scope.launch {
                                        try {
                                            val enteredEmail = email.trim()

                                            if (
                                                repo.currentUid() != null &&
                                                !repo.currentEmail().equals(
                                                    enteredEmail,
                                                    ignoreCase = true
                                                )
                                            ) {
                                                repo.signOut()
                                            }

                                            if (repo.currentUid() == null) {
                                                repo.register(enteredEmail, password)
                                            }

                                            repo.registerBorrowerProfile(
                                                firstName.trim(),
                                                lastName.trim(),
                                                dobForApi
                                            )

                                            signedIn = repo.currentUid() != null
                                            password = ""
                                            confirmPassword = ""

                                            notice = "Your borrower account has been created."
                                            screen = Screen.HOME
                                            loadApplications()
                                        } catch (e: Exception) {
                                            notice = e.message ?: "Registration failed."
                                        } finally {
                                            isRegistering = false
                                        }
                                    }
                                }
                            }
                        },
                        enabled = !isRegistering,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isRegistering) {
                            CircularProgressIndicator(
                                Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Creating account...")
                        } else {
                            Text("Create borrower account")
                        }
                    }

                    OutlinedButton(
                        onClick = { screen = Screen.AUTH },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Back to Login")
                    }
                }

                // =================================================
                // AFFORDABILITY
                // =================================================

                Screen.AFFORDABILITY -> {
                    Text(
                        "Affordability calculator",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Field(
                        "Household annual gross income (€)",
                        income,
                        keyboardType = KeyboardType.Decimal
                    ) { income = it }

                    Field(
                        "Annual debt repayments (€)",
                        debts,
                        keyboardType = KeyboardType.Decimal
                    ) { debts = it }

                    Field(
                        "Deposit (€)",
                        deposit,
                        keyboardType = KeyboardType.Decimal
                    ) { deposit = it }

                    Field(
                        "Property price (€)",
                        price,
                        keyboardType = KeyboardType.Decimal
                    ) { price = it }

                    Field(
                        "Mortgage term (years)",
                        term,
                        keyboardType = KeyboardType.Number
                    ) { term = it }

                    ExposedDropdownMenuBox(
                        expanded = aprDropdownExpanded,
                        onExpandedChange = {
                            aprDropdownExpanded = !aprDropdownExpanded
                        }
                    ) {
                        OutlinedTextField(
                            value = "%.1f%%".format(Locale.UK, aprPercent),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Estimated APR") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(
                                    aprDropdownExpanded
                                )
                            },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                        )

                        ExposedDropdownMenu(
                            expanded = aprDropdownExpanded,
                            onDismissRequest = {
                                aprDropdownExpanded = false
                            }
                        ) {
                            AffordabilityCalculator.aprOptions.forEach { apr ->
                                DropdownMenuItem(
                                    text = {
                                        Text("%.1f%%".format(Locale.UK, apr))
                                    },
                                    onClick = {
                                        aprPercent = apr
                                        aprDropdownExpanded = false
                                        result = null
                                    }
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            val parsedIncome = parseFiniteDouble(income)
                            val parsedDebt = parseFiniteDouble(debts)
                            val parsedDeposit = parseFiniteDouble(deposit)
                            val parsedPrice = parseFiniteDouble(price)
                            val parsedTerm = term.toIntOrNull()

                            when {
                                parsedIncome == null || parsedIncome <= 0.0 ->
                                    notice = "Enter a valid annual gross income."

                                parsedDebt == null || parsedDebt < 0.0 ->
                                    notice = "Enter valid annual debt repayments."

                                parsedDeposit == null || parsedDeposit < 0.0 ->
                                    notice = "Enter a valid deposit."

                                parsedPrice == null || parsedPrice <= 0.0 ->
                                    notice = "Enter a valid property price."

                                parsedTerm == null || parsedTerm !in 1..50 ->
                                    notice = "Mortgage term must be between 1 and 50 years."

                                parsedDeposit >= parsedPrice ->
                                    notice = "Deposit must be less than property price."

                                else -> {
                                    runCatching {
                                        AffordabilityCalculator.calculate(
                                            AffordabilityInput(
                                                annualGrossIncome = parsedIncome,
                                                annualDebtPayments = parsedDebt,
                                                deposit = parsedDeposit,
                                                requestedTermYears = parsedTerm,
                                                estimatedPropertyPrice = parsedPrice,
                                                aprPercent = aprPercent
                                            )
                                        )
                                    }.onSuccess {
                                        result = it
                                        notice = ""
                                    }.onFailure {
                                        result = null
                                        notice = it.message ?: "Unable to calculate."
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Calculate")
                    }

                    result?.let { calculated ->
                        Text(
                            "Your affordability results",
                            style = MaterialTheme.typography.titleLarge
                        )

                        Metric("Estimated loan", currency.format(calculated.estimatedLoanAmount))
                        Metric("Selected APR", "%.1f%%".format(Locale.UK, aprPercent))
                        Metric(
                            "Monthly repayment",
                            currency.format(calculated.estimatedMonthlyRepayment)
                        )
                        Metric("Estimated LTV", "%.1f%%".format(calculated.ltvPercent))
                        Metric("Debt-to-income", "%.1f%%".format(calculated.dtiPercent))

                        calculated.notes.forEach {
                            Text("• $it")
                        }

                        Button(
                            onClick = {
                                startNewApplication()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Continue to application")
                        }
                    }
                }

                // =================================================
                // PROPERTY CHECKER
                // =================================================

                Screen.PROPERTY -> {
                    Text(
                        "Fair-Price Property Checker",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    CountyDropdown(county) { county = it }

                    Field(
                        "Floor area (m²)",
                        area,
                        keyboardType = KeyboardType.Decimal
                    ) { area = it }

                    Field(
                        "Bedrooms",
                        bedrooms,
                        keyboardType = KeyboardType.Number
                    ) { bedrooms = it }

                    SelectionDropdown(
                        "Property type",
                        propertyType,
                        propertyTypes,
                        "Select property type"
                    ) { propertyType = it }

                    SelectionDropdown(
                        "BER rating",
                        ber,
                        berRatings,
                        "Select BER rating"
                    ) { ber = it }

                    Button(
                        onClick = {
                            val parsedArea = parseFiniteDouble(area)
                            val parsedBedrooms = bedrooms.toIntOrNull()

                            when {
                                county !in irishCounties ->
                                    notice = "Please select a county."

                                parsedArea == null || parsedArea <= 0.0 ->
                                    notice = "Enter a valid floor area."

                                parsedBedrooms == null || parsedBedrooms <= 0 ->
                                    notice = "Enter a valid number of bedrooms."

                                propertyType !in propertyTypes ->
                                    notice = "Select a valid property type."

                                ber !in berRatings ->
                                    notice = "Select a valid BER rating."

                                else -> {
                                    valuation = null
                                    notice =
                                        "Valuation service is not configured. Connect your valuation API to enable estimates."
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Get ML valuation")
                    }

                    valuation?.let {
                        Metric("Estimated value", currency.format(it.estimatedValue))
                        Text(it.disclaimer)
                    }

                    Text(
                        "The valuation API URL, authentication and response mapping " +
                                "must be configured by your team.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                // =================================================
                // APPLICATION EDITOR
                // =================================================

                Screen.APPLY -> {
                    Text(
                        if (selectedApplicationId.isBlank()) {
                            "New mortgage application"
                        } else {
                            "Edit mortgage application"
                        },
                        style = MaterialTheme.typography.headlineSmall
                    )

                    if (selectedApplicationStatus == "SUBMITTED") {
                        Text(
                            "This application has been submitted and cannot be edited.",
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        Text(
                            "Enter your financial and property details. " +
                                    "You can save this application as a draft and submit it later."
                        )

                        Card {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    "1. Financial details",
                                    style = MaterialTheme.typography.titleMedium
                                )

                                Field(
                                    "Household annual gross income (€)",
                                    income,
                                    keyboardType = KeyboardType.Decimal
                                ) { income = it }

                                Field(
                                    "Annual debt repayments (€)",
                                    debts,
                                    keyboardType = KeyboardType.Decimal
                                ) { debts = it }

                                Field(
                                    "Deposit (€)",
                                    deposit,
                                    keyboardType = KeyboardType.Decimal
                                ) { deposit = it }

                                Field(
                                    "Property price (€)",
                                    price,
                                    keyboardType = KeyboardType.Decimal
                                ) { price = it }

                                Field(
                                    "Mortgage term (years)",
                                    term,
                                    keyboardType = KeyboardType.Number
                                ) { term = it }
                            }
                        }

                        Card {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    "2. Property details",
                                    style = MaterialTheme.typography.titleMedium
                                )

                                CountyDropdown(county) { county = it }

                                Field(
                                    "Floor area (m²)",
                                    area,
                                    keyboardType = KeyboardType.Decimal
                                ) { area = it }

                                Field(
                                    "Bedrooms",
                                    bedrooms,
                                    keyboardType = KeyboardType.Number
                                ) { bedrooms = it }

                                SelectionDropdown(
                                    "Property type",
                                    propertyType,
                                    propertyTypes,
                                    "Select property type"
                                ) { propertyType = it }

                                SelectionDropdown(
                                    "BER rating",
                                    ber,
                                    berRatings,
                                    "Select BER rating"
                                ) { ber = it }
                            }
                        }

                        val requestedLoan = (
                                (parseFiniteDouble(price) ?: 0.0) -
                                        (parseFiniteDouble(deposit) ?: 0.0)
                                )

                        val estimate = remember(
                            income, debts, deposit, price, term
                        ) {
                            runCatching {
                                AffordabilityCalculator.calculate(
                                    AffordabilityInput(
                                        annualGrossIncome = parseFiniteDouble(income)
                                            ?: error("Invalid income"),
                                        annualDebtPayments = parseFiniteDouble(debts)
                                            ?: error("Invalid debts"),
                                        deposit = parseFiniteDouble(deposit)
                                            ?: error("Invalid deposit"),
                                        requestedTermYears = term.toIntOrNull()
                                            ?: error("Invalid term"),
                                        estimatedPropertyPrice = parseFiniteDouble(price)
                                            ?: error("Invalid price"),
                                        aprPercent = fixedAprPercent
                                    )
                                )
                            }.getOrNull()
                        }

                        Card {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "3. Estimated payments",
                                    style = MaterialTheme.typography.titleMedium
                                )

                                Button(
                                    onClick = {
                                        showMortgageEstimate = !showMortgageEstimate
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        if (showMortgageEstimate) "Hide mortgage estimate"
                                        else "Show mortgage estimate"
                                    )
                                }

                                if (showMortgageEstimate) {
                                    Metric(
                                        "Requested mortgage",
                                        if (requestedLoan > 0.0) currency.format(requestedLoan)
                                        else "Not available"
                                    )

                                    Metric("Indicative APR", "4.0%")

                                    Metric(
                                        "Estimated monthly repayment",
                                        estimate?.let {
                                            currency.format(it.estimatedMonthlyRepayment)
                                        } ?: "Enter valid financial details"
                                    )

                                    Metric(
                                        "Estimated LTV",
                                        estimate?.let {
                                            "%.1f%%".format(Locale.UK, it.ltvPercent)
                                        } ?: "Not available"
                                    )

                                    Text(
                                        "This estimate is illustrative only and does not " +
                                                "constitute a mortgage offer, approval or guarantee.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = { saveCurrentApplication() },
                            enabled = !isSavingApplication,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isSavingApplication) {
                                CircularProgressIndicator(
                                    Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Saving...")
                            } else {
                                Text(
                                    if (selectedApplicationId.isBlank()) {
                                        "Save mortgage application draft"
                                    } else {
                                        "Save changes to draft"
                                    }
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            screen = Screen.MY_APPLICATIONS
                            loadApplications()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Back to My Applications")
                    }

                    Text(
                        "Saving a draft does not constitute formal submission, " +
                                "mortgage approval or an offer of credit.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                // =================================================
                // MY APPLICATIONS
                // =================================================

                Screen.MY_APPLICATIONS -> {
                    Text(
                        "My Applications",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text(
                        "View your saved drafts and submitted mortgage applications."
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { loadApplications() },
                            enabled = !isLoadingApplications,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isLoadingApplications) {
                                CircularProgressIndicator(
                                    Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Default.Refresh, null)
                                Spacer(Modifier.width(6.dp))
                                Text("Refresh")
                            }
                        }

                        Button(
                            onClick = { startNewApplication() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Add, null)
                            Spacer(Modifier.width(6.dp))
                            Text("New application")
                        }
                    }

                    if (isLoadingApplications && applications.isEmpty()) {
                        CircularProgressIndicator()
                        Text("Loading your applications...")
                    } else if (applications.isEmpty()) {
                        Card {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "No applications found",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    "When you save a mortgage application, it will appear here."
                                )
                                Button(
                                    onClick = { startNewApplication() },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Start your first application")
                                }
                            }
                        }
                    } else {
                        applications.forEach { application ->
                            val id = application.stringValue("id")
                            val status = application.stringValue("status")
                                .uppercase(Locale.ROOT)

                            val priceValue = application.doubleValue("propertyPrice")
                            val countyValue = application.stringValue("propertyCounty")
                            val updated = application.longValue("updatedAtEpochMs")

                            Card(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            when (status) {
                                                "SUBMITTED" -> "Submitted application"
                                                "SUBMITTING" -> "Submission pending"
                                                else -> "Application draft"
                                            },
                                            style = MaterialTheme.typography.titleMedium
                                        )

                                        AssistChip(
                                            onClick = {},
                                            label = { Text(status.ifBlank { "UNKNOWN" }) }
                                        )
                                    }

                                    Text("Application ID: $id")

                                    if (countyValue.isNotBlank()) {
                                        Text("County: $countyValue")
                                    }

                                    if (priceValue > 0.0) {
                                        Text("Property price: ${formatEuro(priceValue)}")
                                    }

                                    if (updated > 0L) {
                                        Text(
                                            "Last updated: " +
                                                    java.text.SimpleDateFormat(
                                                        "dd MMM yyyy, HH:mm",
                                                        Locale.UK
                                                    ).format(java.util.Date(updated)),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }

                                    when (status) {
                                        "DRAFT" -> {
                                            Button(
                                                onClick = {
                                                    openApplication(application)
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Icon(Icons.Default.Edit, null)
                                                Spacer(Modifier.width(8.dp))
                                                Text("Open and edit draft")
                                            }

                                            OutlinedButton(
                                                onClick = {
                                                    submitApplication(id)
                                                },
                                                enabled = !isSubmittingApplication,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Icon(Icons.Default.Send, null)
                                                Spacer(Modifier.width(8.dp))
                                                Text("Submit application")
                                            }
                                        }

                                        "SUBMITTING" -> {
                                            Text(
                                                "This application has an unfinished submission. " +
                                                        "You can retry safely.",
                                                style = MaterialTheme.typography.bodySmall
                                            )

                                            Button(
                                                onClick = {
                                                    submitApplication(id)
                                                },
                                                enabled = !isSubmittingApplication,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text("Retry submission")
                                            }

                                            OutlinedButton(
                                                onClick = {
                                                    openApplication(application)
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text("View application")
                                            }
                                        }

                                        "SUBMITTED" -> {
                                            Text(
                                                "Your application has been submitted to AL-Core.",
                                                color = MaterialTheme.colorScheme.primary
                                            )

                                            OutlinedButton(
                                                onClick = {
                                                    openApplication(application)
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text("View submitted application")
                                            }
                                        }

                                        else -> {
                                            Text(
                                                "Application status: $status",
                                                style = MaterialTheme.typography.bodySmall
                                            )

                                            OutlinedButton(
                                                onClick = {
                                                    openApplication(application)
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text("View application")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isSubmittingApplication) {
                        CircularProgressIndicator()
                        Text("Submitting application to AL-Core...")
                    }
                }

                // =================================================
                // MESSAGES
                // =================================================

                Screen.MESSAGES -> {
                    Text(
                        "Broker / Officer contact",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    val submittedApplications = applications.filter {
                        it.stringValue("status")
                            .equals("SUBMITTED", ignoreCase = true) &&
                                it.stringValue("loanId").isNotBlank()
                    }

                    if (submittedApplications.isEmpty()) {
                        Text(
                            "Messaging becomes available when you have a submitted " +
                                    "application with an AL-Core loan ID."
                        )

                        Button(
                            onClick = {
                                screen = Screen.MY_APPLICATIONS
                                loadApplications()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("View My Applications")
                        }
                    } else {
                        var messageApplicationId by rememberSaveable {
                            mutableStateOf("")
                        }

                        val chosen = submittedApplications.firstOrNull {
                            it.stringValue("id") == messageApplicationId
                        } ?: submittedApplications.first()

                        LaunchedEffect(chosen) {
                            messageApplicationId = chosen.stringValue("id")
                            selectedApplicationId = chosen.stringValue("id")
                            selectedLoanId = chosen.stringValue("loanId")
                        }

                        Text("Choose the submitted application for this message.")

                        submittedApplications.forEach { item ->
                            val itemId = item.stringValue("id")

                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = messageApplicationId == itemId,
                                    onClick = {
                                        messageApplicationId = itemId
                                        selectedApplicationId = itemId
                                        selectedLoanId = item.stringValue("loanId")
                                    }
                                )

                                Text(
                                    "Application ${itemId.take(12)}"
                                )
                            }
                        }

                        Field(
                            "Message",
                            chat,
                            singleLine = false,
                            example = "Type your message..."
                        ) { chat = it }

                        Button(
                            onClick = {
                                when {
                                    chat.isBlank() ->
                                        notice = "Enter a message first."

                                    chat.length > 2000 ->
                                        notice = "Message cannot exceed 2000 characters."

                                    !requireSignIn() -> Unit

                                    chosen.stringValue("loanId").isBlank() ->
                                        notice = "This application has no AL-Core loan ID."

                                    isSendingMessage -> Unit

                                    else -> {
                                        isSendingMessage = true

                                        scope.launch {
                                            try {
                                                // Messaging API expects the AL-Core loan ID,
                                                // not the Firestore application document ID.
                                                repo.sendLoanMessage(
                                                    chosen.stringValue("loanId"),
                                                    chat.trim()
                                                )

                                                chat = ""
                                                notice = "Message sent successfully."
                                            } catch (e: Exception) {
                                                notice = e.message
                                                    ?: "Unable to send message."
                                                refreshSession()
                                            } finally {
                                                isSendingMessage = false
                                            }
                                        }
                                    }
                                }
                            },
                            enabled = !isSendingMessage,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isSendingMessage) {
                                CircularProgressIndicator(
                                    Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Sending...")
                            } else {
                                Text("Send message")
                            }
                        }
                    }
                }

                // =================================================
                // PAYMENTS
                // =================================================

                Screen.PAYMENTS -> {
                    Text(
                        "Payment Services",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text(
                        "Choose an optional service for your mortgage application."
                    )

                    if (applications.isEmpty()) {
                        Text("Save an application before requesting payment.")

                        Button(
                            onClick = {
                                screen = Screen.MY_APPLICATIONS
                                loadApplications()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("View My Applications")
                        }
                    } else {
                        Text("Select the application associated with your payment.")

                        applications.forEach { application ->
                            val id = application.stringValue("id")

                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = savedApplicationId == id,
                                    onClick = {
                                        savedApplicationId = id
                                        selectedApplicationId = id
                                    }
                                )

                                Column {
                                    Text("Application ${id.take(12)}")
                                    Text(
                                        application.stringValue("status"),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }

                        Card {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.Home,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )

                                Text(
                                    "Fast-track Property Appraisal",
                                    style = MaterialTheme.typography.titleLarge
                                )

                                Text(
                                    "€49.00",
                                    style = MaterialTheme.typography.headlineMedium
                                )

                                Text(
                                    "Request priority processing of your property's appraisal."
                                )

                                Button(
                                    onClick = { startPayment("APPRAISAL") },
                                    enabled = !isCreatingPayment &&
                                            savedApplicationId.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Pay €49.00 - Fast-track Appraisal")
                                }
                            }
                        }

                        Card {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )

                                Text(
                                    "Application Verification",
                                    style = MaterialTheme.typography.titleLarge
                                )

                                Text(
                                    "€29.00",
                                    style = MaterialTheme.typography.headlineMedium
                                )

                                Text(
                                    "Request priority processing of application information and supporting documentation."
                                )

                                Button(
                                    onClick = { startPayment("VERIFICATION") },
                                    enabled = !isCreatingPayment &&
                                            savedApplicationId.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Pay €29.00 - Application Verification")
                                }
                            }
                        }

                        Text(
                            "Payments are processed securely through Stripe. " +
                                    "Payment does not guarantee mortgage approval, " +
                                    "a successful valuation or a particular processing time.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    if (isCreatingPayment) {
                        CircularProgressIndicator()
                        Text("Preparing secure checkout...")
                    }
                }

                // =================================================
                // SUPPORT
                // =================================================

                Screen.SUPPORT -> {
                    Text(
                        "Customer support",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Field(
                        "How can we help?",
                        support,
                        singleLine = false,
                        example = "Describe your question or issue..."
                    ) { support = it }

                    Button(
                        onClick = {
                            when {
                                support.isBlank() ->
                                    notice = "Enter a support message."

                                support.length > 4000 ->
                                    notice = "Support message cannot exceed 4000 characters."

                                !requireSignIn() -> Unit

                                isSubmittingSupport -> Unit

                                else -> {
                                    isSubmittingSupport = true
                                    scope.launch {
                                        try {
                                            repo.sendSupportRequest(
                                                SupportRequest(
                                                    "GENERAL",
                                                    support.trim()
                                                )
                                            )
                                            support = ""
                                            notice = "Support request submitted successfully."
                                        } catch (e: Exception) {
                                            notice = e.message
                                                ?: "Unable to submit support request."
                                            refreshSession()
                                        } finally {
                                            isSubmittingSupport = false
                                        }
                                    }
                                }
                            }
                        },
                        enabled = !isSubmittingSupport,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (isSubmittingSupport) "Submitting..."
                            else "Submit support request"
                        )
                    }
                }

                // =================================================
                // REVIEWS
                // =================================================

                Screen.REVIEW -> {
                    Text(
                        "Reviews",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text("Your rating: $rating / 5")

                    Slider(
                        value = rating.toFloat(),
                        onValueChange = {
                            rating = it.toInt().coerceIn(1, 5)
                        },
                        valueRange = 1f..5f,
                        steps = 3
                    )

                    Field(
                        "Review (optional)",
                        review,
                        singleLine = false,
                        example = "Tell us about your experience..."
                    ) { review = it }

                    Button(
                        onClick = {
                            when {
                                !requireSignIn() -> Unit

                                review.length > 1000 ->
                                    notice = "Review cannot exceed 1000 characters."

                                isSubmittingReview -> Unit

                                else -> {
                                    isSubmittingReview = true
                                    scope.launch {
                                        try {
                                            repo.submitReview(
                                                ReviewInput(
                                                    rating,
                                                    review.trim()
                                                )
                                            )
                                            review = ""
                                            notice = "Review submitted successfully."
                                        } catch (e: Exception) {
                                            notice = e.message
                                                ?: "Unable to submit review."
                                            refreshSession()
                                        } finally {
                                            isSubmittingReview = false
                                        }
                                    }
                                }
                            }
                        },
                        enabled = !isSubmittingReview,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (isSubmittingReview) "Submitting review..."
                            else "Submit review"
                        )
                    }
                }

                // =================================================
                // APPLICATION STATUS
                // =================================================

                Screen.STATUS -> {
                    Text(
                        "Loan application status",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    val current = applications.firstOrNull {
                        it.stringValue("id") == selectedApplicationId
                    }

                    val status = current?.stringValue("status")
                        ?.uppercase(Locale.ROOT)
                        ?: selectedApplicationStatus

                    Card {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                when (status) {
                                    "SUBMITTED" -> Icons.Default.CheckCircle
                                    "SUBMITTING" -> Icons.Default.Sync
                                    else -> Icons.Default.Description
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )

                            Text(
                                when (status) {
                                    "SUBMITTED" -> "Application submitted"
                                    "SUBMITTING" -> "Submission pending"
                                    "DRAFT" -> "Application draft saved"
                                    else -> "Application status"
                                },
                                style = MaterialTheme.typography.titleMedium
                            )

                            Text(
                                when (status) {
                                    "SUBMITTED" ->
                                        "Your application has been submitted to AL-Core."

                                    "SUBMITTING" ->
                                        "Your submission is awaiting completion. You can retry from My Applications."

                                    "DRAFT" ->
                                        "Your application details have been saved to your account."

                                    else ->
                                        "Select an application from My Applications to view its status."
                                }
                            )

                            if (selectedApplicationId.isNotBlank()) {
                                Text(
                                    "Application ID: $selectedApplicationId",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }

                            if (selectedLoanId.isNotBlank()) {
                                Text(
                                    "AL-Core Loan ID: $selectedLoanId",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }

                    val stages = listOf(
                        "Draft",
                        "Submitted",
                        "Document verification",
                        "Property valuation",
                        "Underwriter review",
                        "Decision",
                        "Funds disbursed"
                    )

                    stages.forEachIndexed { index, label ->
                        val completed = when (status) {
                            "SUBMITTED" -> index <= 1
                            "SUBMITTING" -> index == 0
                            "DRAFT" -> index == 0
                            else -> false
                        }

                        ListItem(
                            leadingContent = {
                                Icon(
                                    if (completed) Icons.Default.CheckCircle
                                    else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (completed) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            },
                            headlineContent = { Text(label) },
                            supportingContent = {
                                Text(
                                    when {
                                        completed && index == 0 ->
                                            "Application saved."

                                        completed && index == 1 ->
                                            "Application submitted to AL-Core."

                                        index > 1 ->
                                            "Pending workflow integration."

                                        else ->
                                            "Not yet completed."
                                    }
                                )
                            }
                        )
                    }

                    if (status == "DRAFT" || status == "SUBMITTING") {
                        Button(
                            onClick = {
                                submitApplication(selectedApplicationId)
                            },
                            enabled = !isSubmittingApplication,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (status == "SUBMITTING") {
                                    "Retry submission"
                                } else {
                                    "Submit application"
                                }
                            )
                        }
                    }

                    if (status == "DRAFT") {
                        OutlinedButton(
                            onClick = {
                                val app = applications.firstOrNull {
                                    it.stringValue("id") == selectedApplicationId
                                }
                                if (app != null) openApplication(app)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Edit draft")
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            loadApplications()
                            screen = Screen.MY_APPLICATIONS
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Back to My Applications")
                    }
                }
            }
        }
    }
}

// =============================================================
// COUNTY DROPDOWN
// =============================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CountyDropdown(
    value: String,
    onValueChange: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }

    val filteredCounties = remember(value) {
        if (value.isBlank() || value in irishCounties) {
            irishCounties
        } else {
            irishCounties.filter {
                it.startsWith(value.trim(), ignoreCase = true)
            }
        }
    }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = {
                onValueChange(it)
                expanded = true
            },
            label = { Text("County") },
            placeholder = {
                if (!isFocused && value.isBlank()) Text("e.g. Cork")
            },
            singleLine = true,
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded)
            },
            supportingText = {
                Text("Type a letter to filter the county list.")
            },
            modifier = Modifier
                .menuAnchor()
                .fillMaxWidth()
                .onFocusChanged { isFocused = it.isFocused }
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            if (filteredCounties.isEmpty()) {
                DropdownMenuItem(
                    text = { Text("No matching counties") },
                    onClick = { expanded = false },
                    enabled = false
                )
            } else {
                filteredCounties.forEach { countyName ->
                    DropdownMenuItem(
                        text = { Text(countyName) },
                        onClick = {
                            onValueChange(countyName)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

// =============================================================
// SELECTION DROPDOWN
// =============================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionDropdown(
    label: String,
    value: String,
    options: List<String>,
    example: String,
    onValueChange: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            placeholder = {
                if (value.isBlank()) Text(example)
            },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded)
            },
            modifier = Modifier
                .menuAnchor()
                .fillMaxWidth()
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onValueChange(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

// =============================================================
// REUSABLE FIELD
// =============================================================

@Composable
private fun Field(
    label: String,
    value: String,
    singleLine: Boolean = true,
    example: String = "Enter $label",
    keyboardType: KeyboardType = KeyboardType.Text,
    onValue: (String) -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        placeholder = {
            if (!isFocused && value.isBlank()) Text(example)
        },
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType)
    )
}

// =============================================================
// METRIC CARD
// =============================================================

@Composable
private fun Metric(
    label: String,
    value: String
) {
    Card {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                label,
                modifier = Modifier.weight(1f)
            )

            Spacer(Modifier.width(12.dp))

            Text(
                value,
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}