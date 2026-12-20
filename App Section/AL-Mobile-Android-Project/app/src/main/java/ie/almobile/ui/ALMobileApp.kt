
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

import ie.almobile.data.AffordabilityInput
import ie.almobile.data.AffordabilityResult
import ie.almobile.data.FirebaseRepository
import ie.almobile.data.LoanApplication
import ie.almobile.data.ReviewInput
import ie.almobile.data.SupportRequest
import ie.almobile.data.ValuationResult
import ie.almobile.domain.AffordabilityCalculator

import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

import kotlinx.coroutines.launch

import com.stripe.android.paymentsheet.PaymentSheet

import androidx.compose.runtime.LaunchedEffect

import androidx.compose.ui.Alignment

// =============================================================
// SCREENS
// =============================================================

private enum class Screen {
    HOME,
    AUTH,
    REGISTER,
    AFFORDABILITY,
    PROPERTY,
    APPLY,
    MESSAGES,
    PAYMENTS,
    SUPPORT,
    REVIEW,
    STATUS
}

// =============================================================
// CONSTANTS
// =============================================================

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
    "A1", "A2", "A3",
    "B1", "B2", "B3",
    "C1", "C2", "C3",
    "D1", "D2",
    "E1", "E2",
    "F", "G"
)




private val euroLocale = Locale.forLanguageTag("en-IE")

// =============================================================
// UTILITIES
// =============================================================

private fun parseFiniteDouble(value: String): Double? {
    return value.trim()
        .replace(",", "")
        .toDoubleOrNull()
        ?.takeIf { it.isFinite() }
}

private fun formatEuro(value: Double): String {
    return NumberFormat.getCurrencyInstance(euroLocale).format(value)
}

// =============================================================
// MAIN APPLICATION
// =============================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ALMobileApp(
    paymentSheet: PaymentSheet,
    paymentResultMessage: String
) {

    val repo = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()

    // ---------------------------------------------------------
    // SCREEN AND NOTIFICATIONS
    // ---------------------------------------------------------

    var screen by rememberSaveable {
        mutableStateOf(Screen.HOME)
    }

    var notice by rememberSaveable {
        mutableStateOf("")
    }

    LaunchedEffect(paymentResultMessage) {
        if (paymentResultMessage.isNotBlank()) {
            notice = paymentResultMessage
        }
    }

    // ---------------------------------------------------------
    // FINANCIAL DETAILS
    // ---------------------------------------------------------

    var income by rememberSaveable { mutableStateOf("") }
    var debts by rememberSaveable { mutableStateOf("") }
    var deposit by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    var term by rememberSaveable { mutableStateOf("") }

    val fixedAprPercent = 4.0

    var aprPercent by rememberSaveable {
        mutableStateOf(4.0)
    }

    var aprDropdownExpanded by remember {
        mutableStateOf(false)
    }

    val aprOptions = AffordabilityCalculator.aprOptions

    // ---------------------------------------------------------
    // PROPERTY DETAILS
    // ---------------------------------------------------------

    var county by rememberSaveable { mutableStateOf("") }
    var area by rememberSaveable { mutableStateOf("") }
    var bedrooms by rememberSaveable { mutableStateOf("") }
    var propertyType by rememberSaveable { mutableStateOf("") }
    var ber by rememberSaveable { mutableStateOf("") }

    // ---------------------------------------------------------
    // AUTHENTICATION
    // ---------------------------------------------------------

    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var firstName by rememberSaveable { mutableStateOf("") }
    var lastName by rememberSaveable { mutableStateOf("") }
    var dateOfBirth by rememberSaveable { mutableStateOf("") }

    var isRegistering by rememberSaveable {
        mutableStateOf(false)
    }

    var isAuthenticating by rememberSaveable {
        mutableStateOf(false)
    }

    var isSendingReset by rememberSaveable {
        mutableStateOf(false)
    }

    var signedIn by remember {
        mutableStateOf(repo.currentUid() != null)
    }

    // ---------------------------------------------------------
    // APPLICATION STATE
    // ---------------------------------------------------------

    var isSavingApplication by rememberSaveable {
        mutableStateOf(false)
    }

    var applicationSaved by rememberSaveable {
        mutableStateOf(false)
    }

    var savedApplicationId by rememberSaveable {
        mutableStateOf("")
    }

    // ---------------------------------------------------------
    // PAYMENT STATE
    // ---------------------------------------------------------

    var showMortgageEstimate by rememberSaveable {
        mutableStateOf(false)
    }

    var isCreatingPayment by rememberSaveable {
        mutableStateOf(false)
    }

    // ---------------------------------------------------------
    // OTHER SCREENS
    // ---------------------------------------------------------

    var chat by rememberSaveable { mutableStateOf("") }
    var support by rememberSaveable { mutableStateOf("") }
    var review by rememberSaveable { mutableStateOf("") }

    var rating by rememberSaveable {
        mutableIntStateOf(5)
    }

    var isSendingMessage by rememberSaveable {
        mutableStateOf(false)
    }

    var isSubmittingSupport by rememberSaveable {
        mutableStateOf(false)
    }

    var isSubmittingReview by rememberSaveable {
        mutableStateOf(false)
    }

    // ---------------------------------------------------------
    // CALCULATION RESULTS
    // ---------------------------------------------------------

    var result by remember {
        mutableStateOf<AffordabilityResult?>(null)
    }

    var valuation by remember {
        mutableStateOf<ValuationResult?>(null)
    }

    val currency = remember {
        NumberFormat.getCurrencyInstance(euroLocale)
    }

    // ---------------------------------------------------------
    // SESSION MANAGEMENT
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

    // ---------------------------------------------------------
    // STRIPE PAYMENT SHEET
    // ---------------------------------------------------------
    fun startPayment(paymentType: String) {

        when {

            !requireSignIn() -> Unit

            savedApplicationId.isBlank() -> {
                notice =
                    "Save an application before requesting payment."
            }

            isCreatingPayment -> Unit

            else -> {

                isCreatingPayment = true
                notice = ""

                scope.launch {

                    try {

                        val payment = repo.createPaymentIntent(
                            savedApplicationId,
                            paymentType
                        )

                        val clientSecret =
                            payment["clientSecret"] as? String
                                ?: error(
                                    "Payment server did not return a valid client secret."
                                )

                        paymentSheet.presentWithPaymentIntent(
                            clientSecret,
                            PaymentSheet.Configuration.Builder(
                                "AL-Mobile"
                            ).build()
                        )

                    } catch (e: Exception) {

                        notice = e.message
                            ?: "Unable to start payment."

                        refreshSession()

                    } finally {

                        isCreatingPayment = false
                    }
                }
            }
        }
    }


    // =========================================================
    // MAIN SCAFFOLD
    // =========================================================

    Scaffold(

        topBar = {

            TopAppBar(

                title = {
                    Text("AL-Mobile")
                },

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

                                notice = "You have signed out."
                                screen = Screen.HOME
                            }
                        ) {
                            Icon(
                                Icons.Default.Logout,
                                contentDescription = "Sign out"
                            )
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
                    icon = {
                        Icon(Icons.Default.Dashboard, null)
                    },
                    label = {
                        Text("Home")
                    }
                )

                NavigationBarItem(
                    selected = screen == Screen.AFFORDABILITY,
                    onClick = {
                        screen = Screen.AFFORDABILITY
                    },
                    icon = {
                        Icon(Icons.Default.Calculate, null)
                    },
                    label = {
                        Text("Afford")
                    }
                )

                NavigationBarItem(
                    selected = screen == Screen.PROPERTY,
                    onClick = {
                        screen = Screen.PROPERTY
                    },
                    icon = {
                        Icon(Icons.Default.House, null)
                    },
                    label = {
                        Text("Property")
                    }
                )

                NavigationBarItem(
                    selected = screen == Screen.STATUS,
                    onClick = {
                        screen = Screen.STATUS
                    },
                    icon = {
                        Icon(Icons.Default.Timeline, null)
                    },
                    label = {
                        Text("Status")
                    }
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

            // -------------------------------------------------
            // NOTIFICATIONS
            // -------------------------------------------------

            if (notice.isNotBlank()) {

                AssistChip(
                    onClick = {
                        notice = ""
                    },

                    label = {
                        Text(notice)
                    },

                    leadingIcon = {
                        Icon(Icons.Default.Info, null)
                    }
                )
            }

            // =================================================
            // SCREEN CONTENT
            // =================================================

            when (screen) {

                // =============================================
                // HOME
                // =============================================

                Screen.HOME -> {

                    Text(
                        "Smarter mortgage decisions",
                        style = MaterialTheme.typography.headlineMedium
                    )

                    Text(
                        "Estimate affordability, check a property, " +
                                "and track your mortgage application."
                    )

                    Card {

                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {

                            Text(
                                if (signedIn) {
                                    "Signed in"
                                } else {
                                    "Sign in to save your application"
                                },
                                style = MaterialTheme.typography.titleMedium
                            )

                            Button(
                                onClick = {
                                    screen = Screen.AUTH
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (signedIn) "Account"
                                    else "Register / Login"
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    screen = Screen.AFFORDABILITY
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Calculate affordability")
                            }

                            OutlinedButton(
                                onClick = {
                                    screen = Screen.PROPERTY
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Fair-Price Property Checker")
                            }

                            OutlinedButton(
                                onClick = {
                                    screen = Screen.APPLY
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Start loan application")
                            }

                            OutlinedButton(
                                onClick = {
                                    screen = Screen.MESSAGES
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Broker / Officer messages")
                            }

                            OutlinedButton(
                                onClick = {
                                    screen = Screen.PAYMENTS
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Payments (sandbox)")
                            }

                            OutlinedButton(
                                onClick = {
                                    screen = Screen.SUPPORT
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Support")
                            }

                            OutlinedButton(
                                onClick = {
                                    screen = Screen.REVIEW
                                },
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

                // =============================================
                // LOGIN
                // =============================================

                Screen.AUTH -> {

                    Text(
                        "Secure account",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text("Log in to access your AL-Mobile account.")

                    Field(
                        label = "Email",
                        value = email,
                        example = "e.g. name@example.com",
                        keyboardType = KeyboardType.Email
                    ) {
                        email = it
                    }

                    Field(
                        label = "Password",
                        value = password,
                        example = "Enter your password",
                        keyboardType = KeyboardType.Password
                    ) {
                        password = it
                    }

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
                                    notice = ""

                                    scope.launch {

                                        try {

                                            repo.login(
                                                email.trim(),
                                                password
                                            )

                                            signedIn =
                                                repo.currentUid() != null

                                            password = ""

                                            if (signedIn) {

                                                notice = "Signed in successfully."
                                                screen = Screen.HOME

                                            } else {

                                                notice =
                                                    "Login completed, but no active session was found."
                                            }

                                        } catch (e: Exception) {

                                            notice = e.message
                                                ?: "Login failed. Please try again."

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
                                modifier = Modifier.size(20.dp),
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

                            when {

                                email.isBlank() ->
                                    notice = "Enter your email address first."

                                isSendingReset -> Unit

                                else -> {

                                    isSendingReset = true

                                    scope.launch {

                                        try {

                                            repo.sendPasswordReset(
                                                email.trim()
                                            )

                                            notice =
                                                "Password reset email sent."

                                        } catch (e: Exception) {

                                            notice = e.message
                                                ?: "Unable to send password reset email."

                                        } finally {

                                            isSendingReset = false
                                        }
                                    }
                                }
                            }
                        },

                        enabled = !isSendingReset

                    ) {

                        Text(
                            if (isSendingReset) {
                                "Sending reset email..."
                            } else {
                                "Forgot password?"
                            }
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

                    Text(
                        "Social sign-in requires Firebase provider configuration.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                // =============================================
                // REGISTRATION
                // =============================================

                Screen.REGISTER -> {

                    Text(
                        "Create your account",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text(
                        "Enter your details to register as an AL-Mobile borrower."
                    )

                    Card {

                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {

                            Text(
                                "Personal details",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Field(
                                "First name",
                                firstName,
                                example = "e.g. John"
                            ) {
                                firstName = it
                            }

                            Field(
                                "Last name",
                                lastName,
                                example = "e.g. Murphy"
                            ) {
                                lastName = it
                            }

                            Field(
                                "Date of birth (DD-MM-YYYY)",
                                dateOfBirth,
                                example = "e.g. 15-06-1995"
                            ) {
                                dateOfBirth = it
                            }

                            HorizontalDivider()

                            Text(
                                "Login details",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Field(
                                "Email address",
                                email,
                                example = "e.g. name@example.com",
                                keyboardType = KeyboardType.Email
                            ) {
                                email = it
                            }

                            Field(
                                "Password (10+ characters)",
                                password,
                                example = "Enter your password",
                                keyboardType = KeyboardType.Password
                            ) {
                                password = it
                            }

                            Field(
                                "Confirm password",
                                confirmPassword,
                                example = "Re-enter your password",
                                keyboardType = KeyboardType.Password
                            ) {
                                confirmPassword = it
                            }

                            Text(
                                "Your details will be used to create your borrower profile.",
                                style = MaterialTheme.typography.bodySmall
                            )

                            Button(
                                onClick = {

                                    val formatter = DateTimeFormatter
                                        .ofPattern(
                                            "dd-MM-uuuu",
                                            Locale.UK
                                        )
                                        .withResolverStyle(
                                            ResolverStyle.STRICT
                                        )

                                    val parsedDob = runCatching {
                                        LocalDate.parse(
                                            dateOfBirth.trim(),
                                            formatter
                                        )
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
                                            notice = ""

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

                                                        repo.register(
                                                            enteredEmail,
                                                            password
                                                        )
                                                    }

                                                    repo.registerBorrowerProfile(
                                                        firstName.trim(),
                                                        lastName.trim(),
                                                        dobForApi
                                                    )

                                                    signedIn =
                                                        repo.currentUid() != null

                                                    password = ""
                                                    confirmPassword = ""

                                                    notice =
                                                        "Your borrower account has been created successfully."

                                                    screen = Screen.HOME

                                                } catch (e: Exception) {

                                                    notice = e.message
                                                        ?: "Registration failed."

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
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )

                                    Spacer(Modifier.width(8.dp))
                                    Text("Creating account...")

                                } else {

                                    Text("Create borrower account")
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    notice = ""
                                    screen = Screen.AUTH
                                },
                                enabled = !isRegistering,
                                modifier = Modifier.fillMaxWidth()
                            ) {

                                Icon(Icons.Default.ArrowBack, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Back to Login")
                            }
                        }
                    }
                }

                // =============================================
                // AFFORDABILITY
                // =============================================

                Screen.AFFORDABILITY -> {

                    Text(
                        "Affordability calculator",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text(
                        "Enter your financial details and choose an estimated APR."
                    )

                    Field(
                        "Household annual gross income (€)",
                        income,
                        example = "e.g. 80000",
                        keyboardType = KeyboardType.Decimal
                    ) {
                        income = it
                    }

                    Field(
                        "Annual debt repayments (€)",
                        debts,
                        example = "e.g. 12000",
                        keyboardType = KeyboardType.Decimal
                    ) {
                        debts = it
                    }

                    Field(
                        "Deposit (€)",
                        deposit,
                        example = "e.g. 40000",
                        keyboardType = KeyboardType.Decimal
                    ) {
                        deposit = it
                    }

                    Field(
                        "Property price (€)",
                        price,
                        example = "e.g. 350000",
                        keyboardType = KeyboardType.Decimal
                    ) {
                        price = it
                    }

                    Field(
                        "Mortgage term (years)",
                        term,
                        example = "e.g. 30",
                        keyboardType = KeyboardType.Number
                    ) {
                        term = it
                    }

                    ExposedDropdownMenuBox(
                        expanded = aprDropdownExpanded,
                        onExpandedChange = {
                            aprDropdownExpanded = !aprDropdownExpanded
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {

                        OutlinedTextField(
                            value = "%.1f%%".format(
                                Locale.UK,
                                aprPercent
                            ),
                            onValueChange = {},
                            readOnly = true,
                            label = {
                                Text("Estimated APR")
                            },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(
                                    expanded = aprDropdownExpanded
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

                            aprOptions.forEach { apr ->

                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "%.1f%%".format(
                                                Locale.UK,
                                                apr
                                            )
                                        )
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

                            val annualIncome = parseFiniteDouble(income)
                            val annualDebt = parseFiniteDouble(debts)
                            val depositValue = parseFiniteDouble(deposit)
                            val propertyValue = parseFiniteDouble(price)
                            val termYears = term.trim().toIntOrNull()

                            when {

                                annualIncome == null || annualIncome <= 0.0 ->
                                    notice = "Enter a valid annual gross income."

                                annualDebt == null || annualDebt < 0.0 ->
                                    notice = "Enter valid annual debt repayments."

                                depositValue == null || depositValue < 0.0 ->
                                    notice = "Enter a valid deposit."

                                propertyValue == null || propertyValue <= 0.0 ->
                                    notice = "Enter a valid property price."

                                termYears == null || termYears !in 1..50 ->
                                    notice = "Mortgage term must be between 1 and 50 years."

                                depositValue >= propertyValue ->
                                    notice = "Deposit must be less than property price."

                                else -> {

                                    runCatching {

                                        AffordabilityCalculator.calculate(
                                            AffordabilityInput(
                                                annualGrossIncome = annualIncome,
                                                annualDebtPayments = annualDebt,
                                                deposit = depositValue,
                                                requestedTermYears = termYears,
                                                estimatedPropertyPrice = propertyValue,
                                                aprPercent = aprPercent
                                            )
                                        )

                                    }.onSuccess {

                                        result = it
                                        notice = ""

                                    }.onFailure {

                                        result = null
                                        notice = it.message
                                            ?: "Unable to calculate affordability."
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

                        Metric(
                            "Estimated loan",
                            currency.format(calculated.estimatedLoanAmount)
                        )

                        Metric(
                            "Selected APR",
                            "%.1f%%".format(Locale.UK, aprPercent)
                        )

                        Metric(
                            "Estimated monthly repayment",
                            currency.format(
                                calculated.estimatedMonthlyRepayment
                            )
                        )

                        Metric(
                            "Estimated LTV",
                            "%.1f%%".format(calculated.ltvPercent)
                        )

                        Metric(
                            "Debt-to-income",
                            "%.1f%%".format(calculated.dtiPercent)
                        )

                        calculated.notes.forEach {
                            Text("• $it")
                        }

                        Button(
                            onClick = {
                                screen = Screen.APPLY
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Continue to application")
                        }

                        Text(
                            "Repayments are indicative and exclude fees and other charges.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                // =============================================
                // PROPERTY CHECKER
                // =============================================

                Screen.PROPERTY -> {

                    Text(
                        "Fair-Price Property Checker",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    CountyDropdown(
                        value = county,
                        onValueChange = {
                            county = it
                        }
                    )

                    Field(
                        "Floor area (m²)",
                        area,
                        example = "e.g. 100",
                        keyboardType = KeyboardType.Decimal
                    ) {
                        area = it
                    }

                    Field(
                        "Bedrooms",
                        bedrooms,
                        example = "e.g. 3",
                        keyboardType = KeyboardType.Number
                    ) {
                        bedrooms = it
                    }

                    SelectionDropdown(
                        label = "Property type",
                        value = propertyType,
                        options = propertyTypes,
                        example = "Select property type",
                        onValueChange = {
                            propertyType = it
                        }
                    )

                    SelectionDropdown(
                        label = "BER rating",
                        value = ber,
                        options = berRatings,
                        example = "Select BER rating",
                        onValueChange = {
                            ber = it
                        }
                    )

                    Button(
                        onClick = {

                            val areaValue = parseFiniteDouble(area)
                            val bedroomCount = bedrooms.trim().toIntOrNull()

                            when {

                                county !in irishCounties ->
                                    notice = "Please select a county from the dropdown."

                                areaValue == null || areaValue <= 0.0 ->
                                    notice = "Enter a valid floor area."

                                bedroomCount == null || bedroomCount <= 0 ->
                                    notice = "Enter a valid number of bedrooms."

                                propertyType !in propertyTypes ->
                                    notice = "Please select a valid property type."

                                ber !in berRatings ->
                                    notice = "Please select a valid BER rating."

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

                        Metric(
                            "Estimated value",
                            currency.format(it.estimatedValue)
                        )

                        Text(it.disclaimer)
                    }

                    Text(
                        "The valuation API URL, authentication and response mapping must be configured by your team.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                // =============================================
                // LOAN APPLICATION
                // =============================================

                Screen.APPLY -> {

                    Text(
                        "Mortgage application",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text(
                        "Enter your financial and property details to prepare your mortgage application."
                    )

                    Card {

                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {

                            Text(
                                "1. Financial details",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Field(
                                "Household annual gross income (€)",
                                income,
                                example = "e.g. 80000",
                                keyboardType = KeyboardType.Decimal
                            ) {
                                income = it
                            }

                            Field(
                                "Annual debt repayments (€)",
                                debts,
                                example = "e.g. 12000",
                                keyboardType = KeyboardType.Decimal
                            ) {
                                debts = it
                            }

                            Field(
                                "Deposit (€)",
                                deposit,
                                example = "e.g. 40000",
                                keyboardType = KeyboardType.Decimal
                            ) {
                                deposit = it
                            }

                            Field(
                                "Property price (€)",
                                price,
                                example = "e.g. 350000",
                                keyboardType = KeyboardType.Decimal
                            ) {
                                price = it
                            }

                            Field(
                                "Mortgage term (years)",
                                term,
                                example = "e.g. 30",
                                keyboardType = KeyboardType.Number
                            ) {
                                term = it
                            }
                        }
                    }

                    Card {

                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {

                            Text(
                                "2. Property details",
                                style = MaterialTheme.typography.titleMedium
                            )

                            CountyDropdown(
                                value = county,
                                onValueChange = {
                                    county = it
                                }
                            )

                            Field(
                                "Floor area (m²)",
                                area,
                                example = "e.g. 100",
                                keyboardType = KeyboardType.Decimal
                            ) {
                                area = it
                            }

                            Field(
                                "Bedrooms",
                                bedrooms,
                                example = "e.g. 3",
                                keyboardType = KeyboardType.Number
                            ) {
                                bedrooms = it
                            }

                            SelectionDropdown(
                                label = "Property type",
                                value = propertyType,
                                options = propertyTypes,
                                example = "Select property type",
                                onValueChange = {
                                    propertyType = it
                                }
                            )

                            SelectionDropdown(
                                label = "BER rating",
                                value = ber,
                                options = berRatings,
                                example = "Select BER rating",
                                onValueChange = {
                                    ber = it
                                }
                            )
                        }
                    }

                    val annualIncome = parseFiniteDouble(income)
                    val annualDebt = parseFiniteDouble(debts)
                    val depositValue = parseFiniteDouble(deposit)
                    val propertyValue = parseFiniteDouble(price)
                    val termYears = term.trim().toIntOrNull()
                    val areaValue = parseFiniteDouble(area)
                    val bedroomCount = bedrooms.trim().toIntOrNull()

                    val requestedLoan = if (
                        depositValue != null &&
                        propertyValue != null
                    ) {
                        propertyValue - depositValue
                    } else {
                        0.0
                    }

                    val applicationResult = remember(
                        income,
                        debts,
                        deposit,
                        price,
                        term,
                        fixedAprPercent
                    ) {

                        runCatching {

                            val parsedIncome = parseFiniteDouble(income)
                                ?: error("Invalid income")

                            val parsedDebt = parseFiniteDouble(debts)
                                ?: error("Invalid debt")

                            val parsedDeposit = parseFiniteDouble(deposit)
                                ?: error("Invalid deposit")

                            val parsedPrice = parseFiniteDouble(price)
                                ?: error("Invalid property price")

                            val parsedTerm = term.trim().toIntOrNull()
                                ?: error("Invalid term")

                            require(parsedIncome > 0.0)
                            require(parsedDebt >= 0.0)
                            require(parsedDeposit >= 0.0)
                            require(parsedPrice > parsedDeposit)
                            require(parsedTerm in 1..50)

                            AffordabilityCalculator.calculate(
                                AffordabilityInput(
                                    annualGrossIncome = parsedIncome,
                                    annualDebtPayments = parsedDebt,
                                    deposit = parsedDeposit,
                                    requestedTermYears = parsedTerm,
                                    estimatedPropertyPrice = parsedPrice,
                                    aprPercent = fixedAprPercent
                                )
                            )

                        }.getOrNull()
                    }

                    Card {

                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {

                            Text(
                                "3. Estimated payments",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Text(
                                "View an indicative estimate of your potential mortgage repayments."
                            )

                            Button(
                                onClick = {
                                    showMortgageEstimate =
                                        !showMortgageEstimate
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {

                                Text(
                                    if (showMortgageEstimate) {
                                        "Hide mortgage estimate"
                                    } else {
                                        "Show mortgage estimate"
                                    }
                                )
                            }

                            if (showMortgageEstimate) {

                                HorizontalDivider()

                                Metric(
                                    "Requested mortgage",
                                    if (requestedLoan > 0.0) {
                                        currency.format(requestedLoan)
                                    } else {
                                        "Not available"
                                    }
                                )

                                Metric(
                                    "Mortgage term",
                                    "${termYears ?: 0} years"
                                )

                                Metric(
                                    "Indicative APR",
                                    "%.1f%%".format(
                                        Locale.UK,
                                        fixedAprPercent
                                    )
                                )

                                Metric(
                                    "Estimated monthly repayment",
                                    applicationResult?.let {
                                        currency.format(
                                            it.estimatedMonthlyRepayment
                                        )
                                    } ?: "Enter valid financial details"
                                )

                                Metric(
                                    "Estimated LTV",
                                    applicationResult?.let {
                                        "%.1f%%".format(
                                            Locale.UK,
                                            it.ltvPercent
                                        )
                                    } ?: "Not available"
                                )

                                HorizontalDivider()

                                Text(
                                    "Important information",
                                    style = MaterialTheme.typography.titleSmall
                                )

                                Text(
                                    "This mortgage estimate is illustrative only. " +
                                            "The APR and estimated repayments are indicative " +
                                            "and may change. This estimate does not constitute " +
                                            "a mortgage offer, approval or guarantee of lending.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (!signedIn) {

                        Text(
                            "Sign in before saving your mortgage application.",
                            color = MaterialTheme.colorScheme.error
                        )

                        Button(
                            onClick = {
                                screen = Screen.AUTH
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Sign in")
                        }

                    } else {

                        Button(
                            onClick = {

                                when {

                                    isSavingApplication -> Unit

                                    annualIncome == null ||
                                            annualIncome <= 0.0 ->
                                        notice = "Enter a valid annual gross income."

                                    annualDebt == null ||
                                            annualDebt < 0.0 ->
                                        notice = "Enter valid annual debt repayments."

                                    depositValue == null ||
                                            depositValue < 0.0 ->
                                        notice = "Enter a valid deposit."

                                    propertyValue == null ||
                                            propertyValue <= 0.0 ->
                                        notice = "Enter a valid property price."

                                    depositValue >= propertyValue ->
                                        notice = "Deposit must be less than property price."

                                    termYears == null ||
                                            termYears !in 1..50 ->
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

                                    !requireSignIn() -> Unit

                                    else -> {

                                        isSavingApplication = true
                                        notice = ""

                                        scope.launch {

                                            try {

                                                val loanId =
                                                    repo.saveApplication(
                                                        LoanApplication(
                                                            annualGrossIncome = annualIncome,
                                                            annualDebtPayments = annualDebt,
                                                            deposit = depositValue,
                                                            requestedTermYears = termYears,
                                                            propertyCounty = county.trim(),
                                                            propertyPrice = propertyValue,
                                                            propertyFloorAreaSqM = areaValue,
                                                            propertyBedrooms = bedroomCount,
                                                            propertyType = propertyType.trim(),
                                                            berRating = ber.trim(),
                                                            aprPercent = fixedAprPercent
                                                        )
                                                    )

                                                savedApplicationId = loanId
                                                applicationSaved = true

                                                notice =
                                                    "Your mortgage application draft was saved."

                                                screen = Screen.STATUS

                                            } catch (e: Exception) {

                                                notice = e.message
                                                    ?: "Unable to save your application."

                                                refreshSession()

                                            } finally {

                                                isSavingApplication = false
                                            }
                                        }
                                    }
                                }
                            },

                            enabled = !isSavingApplication,
                            modifier = Modifier.fillMaxWidth()

                        ) {

                            if (isSavingApplication) {

                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )

                                Spacer(Modifier.width(8.dp))
                                Text("Saving application...")

                            } else {

                                Text("Save mortgage application")
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            screen = Screen.AFFORDABILITY
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Back to affordability calculator")
                    }

                    OutlinedButton(
                        onClick = {
                            screen = Screen.PROPERTY
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Fair-Price Property Checker")
                    }

                    Text(
                        "Saving a draft does not constitute a mortgage offer, " +
                                "formal application submission or approval.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                // =============================================
                // MESSAGES
                // =============================================

                Screen.MESSAGES -> {

                    Text(
                        "Broker / Officer contact",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text(
                        "Messaging requires an assigned broker and server-controlled access policy."
                    )

                    Field(
                        label = "Message",
                        value = chat,
                        singleLine = false,
                        example = "Type your message here..."
                    ) {
                        chat = it
                    }

                    Button(
                        onClick = {

                            when {

                                chat.isBlank() ->
                                    notice = "Enter a message first."

                                chat.length > 4000 ->
                                    notice = "Message cannot exceed 4000 characters."

                                !requireSignIn() -> Unit

                                savedApplicationId.isBlank() ->
                                    notice = "Save a mortgage application before messaging."

                                isSendingMessage -> Unit

                                else -> {

                                    isSendingMessage = true

                                    scope.launch {

                                        try {

                                            repo.sendLoanMessage(
                                                savedApplicationId,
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
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )

                            Spacer(Modifier.width(8.dp))
                            Text("Sending...")

                        } else {

                            Text("Send message")
                        }
                    }
                }

                // =============================================
                // PAYMENTS
                // =============================================

                Screen.PAYMENTS -> {

                    Text(
                        "Payment Services",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text(
                        "Choose the additional service you would like " +
                                "for your mortgage application. Each service " +
                                "has a separate purpose and can be purchased individually."
                    )

                    // -----------------------------------------
                    // FAST-TRACK APPRAISAL
                    // -----------------------------------------

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    ) {

                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {

                            Icon(
                                Icons.Default.Home,
                                contentDescription = "Property appraisal",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )

                            Text(
                                "Fast-track Property Appraisal",
                                style = MaterialTheme.typography.titleLarge
                            )

                            Text(
                                "€49.00",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Text(
                                "What does this do?",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Text(
                                "Request priority processing of your property's " +
                                        "appraisal as part of your mortgage application."
                            )

                            HorizontalDivider()

                            Text(
                                "Benefits",
                                style = MaterialTheme.typography.titleSmall
                            )

                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Priority handling of the property appraisal request.")
                            }

                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Helps progress the property valuation stage.")
                            }

                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Separate from application document verification.")
                            }

                            Button(
                                onClick = {
                                    startPayment("APPRAISAL")
                                },
                                enabled = !isCreatingPayment,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    Icons.Default.Payment,
                                    contentDescription = null
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Pay €49.00 - Fast-track Appraisal")
                            }
                        }
                    }

                    // -----------------------------------------
                    // APPLICATION VERIFICATION
                    // -----------------------------------------

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    ) {

                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {

                            Icon(
                                Icons.Default.VerifiedUser,
                                contentDescription = "Application verification",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )

                            Text(
                                "Application Verification",
                                style = MaterialTheme.typography.titleLarge
                            )

                            Text(
                                "€29.00",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Text(
                                "What does this do?",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Text(
                                "Request priority processing of the verification " +
                                        "of your mortgage application information and " +
                                        "supporting documentation."
                            )

                            HorizontalDivider()

                            Text(
                                "Benefits",
                                style = MaterialTheme.typography.titleSmall
                            )

                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Priority handling of application verification.")
                            }

                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Supports the checking of submitted information.")
                            }

                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Separate from the property's appraisal process.")
                            }

                            Button(
                                onClick = {
                                    startPayment("VERIFICATION")
                                },
                                enabled = !isCreatingPayment,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    Icons.Default.Payment,
                                    contentDescription = null
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Pay €29.00 - Application Verification")
                            }
                        }
                    }

                    // -----------------------------------------
                    // PAYMENT INFORMATION
                    // -----------------------------------------

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {

                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {

                            Text(
                                "Can I purchase both services?",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Text(
                                "Yes. These are two separate optional services. " +
                                        "You can purchase the appraisal service, the " +
                                        "verification service, or both depending on your needs."
                            )

                            Text(
                                "Purchasing either service does not guarantee " +
                                        "mortgage approval, a successful valuation, or " +
                                        "a particular processing time."
                            )

                            Text(
                                "Your payments are processed securely through Stripe. " +
                                        "Payment confirmation is handled by the AL-Core server.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    if (isCreatingPayment) {

                        CircularProgressIndicator()

                        Text("Preparing secure checkout...")
                    }
                }


                // =============================================
                // SUPPORT
                // =============================================

                Screen.SUPPORT -> {

                    Text(
                        "Customer support",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Field(
                        label = "How can we help?",
                        value = support,
                        singleLine = false,
                        example = "Describe your question or issue..."
                    ) {
                        support = it
                    }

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

                                            notice =
                                                "Support request submitted successfully."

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

                        if (isSubmittingSupport) {

                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )

                            Spacer(Modifier.width(8.dp))
                            Text("Submitting...")

                        } else {

                            Text("Submit support request")
                        }
                    }
                }

                // =============================================
                // REVIEWS
                // =============================================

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
                        label = "Review (optional)",
                        value = review,
                        singleLine = false,
                        example = "Tell us about your experience..."
                    ) {
                        review = it
                    }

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

                        if (isSubmittingReview) {

                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )

                            Spacer(Modifier.width(8.dp))
                            Text("Submitting review...")

                        } else {

                            Text("Submit review")
                        }
                    }
                }

                // =============================================
                // APPLICATION STATUS
                // =============================================

                Screen.STATUS -> {

                    Text(
                        "Loan application status",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    if (applicationSaved) {

                        Card {

                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {

                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )

                                Text(
                                    "Application draft saved",
                                    style = MaterialTheme.typography.titleMedium
                                )

                                Text(
                                    "Your application details have been saved to your account."
                                )

                                if (savedApplicationId.isNotBlank()) {

                                    Text(
                                        "Application ID: $savedApplicationId",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }

                    } else {

                        Text(
                            "No newly saved application is available in this session."
                        )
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

                        ListItem(

                            leadingContent = {

                                Icon(
                                    if (index == 0 && applicationSaved) {
                                        Icons.Default.CheckCircle
                                    } else {
                                        Icons.Default.RadioButtonUnchecked
                                    },
                                    contentDescription = null
                                )
                            },

                            headlineContent = {
                                Text(label)
                            },

                            supportingContent = {

                                when {

                                    index == 0 && applicationSaved ->
                                        Text("Application saved as a draft.")

                                    index == 0 ->
                                        Text("No saved draft in this session.")

                                    else ->
                                        Text("Pending workflow integration.")
                                }
                            }
                        )
                    }

                    Button(
                        onClick = {
                            screen = Screen.APPLY
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("View application details")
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

    var expanded by remember {
        mutableStateOf(false)
    }

    var isFocused by remember {
        mutableStateOf(false)
    }

    val filteredCounties = remember(value) {

        if (value.isBlank() || value in irishCounties) {

            irishCounties

        } else {

            irishCounties.filter {
                it.startsWith(
                    value.trim(),
                    ignoreCase = true
                )
            }
        }
    }

    ExposedDropdownMenuBox(
        expanded = expanded,

        onExpandedChange = {
            expanded = !expanded
        },

        modifier = Modifier.fillMaxWidth()

    ) {

        OutlinedTextField(

            value = value,

            onValueChange = {
                onValueChange(it)
                expanded = true
            },

            label = {
                Text("County")
            },

            placeholder = {
                if (!isFocused && value.isBlank()) {
                    Text("e.g. Cork")
                }
            },

            singleLine = true,

            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(
                    expanded = expanded
                )
            },

            supportingText = {
                Text("Type a letter to filter the county list.")
            },

            modifier = Modifier
                .menuAnchor()
                .fillMaxWidth()
                .onFocusChanged {
                    isFocused = it.isFocused
                }
        )

        ExposedDropdownMenu(
            expanded = expanded,

            onDismissRequest = {
                expanded = false
            }

        ) {

            if (filteredCounties.isEmpty()) {

                DropdownMenuItem(
                    text = {
                        Text("No matching counties")
                    },
                    onClick = {
                        expanded = false
                    },
                    enabled = false
                )

            } else {

                filteredCounties.forEach { countyName ->

                    DropdownMenuItem(
                        text = {
                            Text(countyName)
                        },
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

    var expanded by remember {
        mutableStateOf(false)
    }

    ExposedDropdownMenuBox(
        expanded = expanded,

        onExpandedChange = {
            expanded = !expanded
        },

        modifier = Modifier.fillMaxWidth()

    ) {

        OutlinedTextField(

            value = value,
            onValueChange = {},
            readOnly = true,

            label = {
                Text(label)
            },

            placeholder = {
                if (value.isBlank()) {
                    Text(example)
                }
            },

            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(
                    expanded = expanded
                )
            },

            modifier = Modifier
                .menuAnchor()
                .fillMaxWidth()
        )

        ExposedDropdownMenu(
            expanded = expanded,

            onDismissRequest = {
                expanded = false
            }

        ) {

            options.forEach { option ->

                DropdownMenuItem(
                    text = {
                        Text(option)
                    },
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

    var isFocused by remember {
        mutableStateOf(false)
    }

    OutlinedTextField(

        value = value,

        onValueChange = onValue,

        label = {
            Text(label)
        },

        placeholder = {
            if (!isFocused && value.isBlank()) {
                Text(example)
            }
        },

        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged {
                isFocused = it.isFocused
            },

        singleLine = singleLine,

        minLines = if (singleLine) 1 else 3,

        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType
        )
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
