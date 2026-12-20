
package ie.almobile.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

/** The 26 counties of the Republic of Ireland. */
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ALMobileApp() {

    var screen by rememberSaveable {
        mutableStateOf(Screen.HOME)
    }

    var notice by rememberSaveable {
        mutableStateOf("")
    }

    // ---------------------------------------------------------
    // FINANCIAL DETAILS
    // ---------------------------------------------------------

    var income by rememberSaveable { mutableStateOf("") }
    var debts by rememberSaveable { mutableStateOf("") }
    var deposit by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    var term by rememberSaveable { mutableStateOf("") }

    // Fixed APR used for the application estimate.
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
    // PAYMENT / ESTIMATE STATE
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

    var isSubmittingSupport by rememberSaveable {
        mutableStateOf(false)
    }

    var isSubmittingReview by rememberSaveable {
        mutableStateOf(false)
    }

    var result by remember {
        mutableStateOf<AffordabilityResult?>(null)
    }

    var valuation by remember {
        mutableStateOf<ValuationResult?>(null)
    }

    // ---------------------------------------------------------
    // REPOSITORY
    // ---------------------------------------------------------

    val repo = remember {
        FirebaseRepository()
    }

    val scope = rememberCoroutineScope()

    var signedIn by remember {
        mutableStateOf(repo.currentUid() != null)
    }

    val currency = remember {
        NumberFormat.getCurrencyInstance(
            Locale.forLanguageTag("en-IE")
        )
    }

    // ---------------------------------------------------------
    // MAIN SCAFFOLD
    // ---------------------------------------------------------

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
                    label = { Text("Home") }
                )

                NavigationBarItem(
                    selected = screen == Screen.AFFORDABILITY,
                    onClick = {
                        screen = Screen.AFFORDABILITY
                    },
                    icon = {
                        Icon(Icons.Default.Calculate, null)
                    },
                    label = { Text("Afford") }
                )

                NavigationBarItem(
                    selected = screen == Screen.PROPERTY,
                    onClick = {
                        screen = Screen.PROPERTY
                    },
                    icon = {
                        Icon(Icons.Default.House, null)
                    },
                    label = { Text("Property") }
                )

                NavigationBarItem(
                    selected = screen == Screen.STATUS,
                    onClick = {
                        screen = Screen.STATUS
                    },
                    icon = {
                        Icon(Icons.Default.Timeline, null)
                    },
                    label = { Text("Status") }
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

            // -------------------------------------------------
            // SCREEN ROUTING
            // -------------------------------------------------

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
                // AUTHENTICATION
                // =============================================

                Screen.AUTH -> {

                    Text(
                        "Secure account",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text(
                        "Log in to access your AL-Mobile account."
                    )

                    Field(
                        label = "Email",
                        value = email,
                        example = "e.g. name@example.com"
                    ) {
                        email = it
                    }

                    Field(
                        label = "Password",
                        value = password,
                        example = "Enter your password"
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

                                            signedIn = repo.currentUid() != null
                                            password = ""

                                            notice = "Signed in successfully."
                                            screen = Screen.HOME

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

                            if (email.isBlank()) {

                                notice = "Enter your email address first."

                            } else if (isSendingReset) {

                                Unit

                            } else {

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
                                example = "e.g. name@example.com"
                            ) {
                                email = it
                            }

                            Field(
                                "Password (10+ characters)",
                                password,
                                example = "Enter your password"
                            ) {
                                password = it
                            }

                            Field(
                                "Confirm password",
                                confirmPassword,
                                example = "Re-enter your password"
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
                                        .ofPattern("dd-MM-uuuu", Locale.UK)
                                        .withResolverStyle(ResolverStyle.STRICT)

                                    val dobForApi = runCatching {

                                        LocalDate.parse(
                                            dateOfBirth.trim(),
                                            formatter
                                        ).format(
                                            DateTimeFormatter.ISO_LOCAL_DATE
                                        )

                                    }.getOrNull()

                                    when {

                                        firstName.isBlank() ->
                                            notice = "Enter your first name."

                                        lastName.isBlank() ->
                                            notice = "Enter your last name."

                                        dobForApi == null ->
                                            notice = "Enter a valid date of birth."

                                        LocalDate.parse(dobForApi)
                                            .isAfter(LocalDate.now()) ->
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

                                                    signedIn = repo.currentUid() != null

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
                        example = "e.g. 80000"
                    ) {
                        income = it
                    }

                    Field(
                        "Annual debt repayments (€)",
                        debts,
                        example = "e.g. 12000"
                    ) {
                        debts = it
                    }

                    Field(
                        "Deposit (€)",
                        deposit,
                        example = "e.g. 40000"
                    ) {
                        deposit = it
                    }

                    Field(
                        "Property price (€)",
                        price,
                        example = "e.g. 350000"
                    ) {
                        price = it
                    }

                    Field(
                        "Mortgage term (years)",
                        term,
                        example = "e.g. 30"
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

                            runCatching {

                                val input = AffordabilityInput(

                                    annualGrossIncome = income.toDouble(),

                                    annualDebtPayments = debts.toDouble(),

                                    deposit = deposit.toDouble(),

                                    requestedTermYears = term.toInt(),

                                    estimatedPropertyPrice = price.toDouble(),

                                    aprPercent = aprPercent
                                )

                                require(input.annualGrossIncome > 0) {
                                    "Income must be greater than zero."
                                }

                                require(input.annualDebtPayments >= 0) {
                                    "Debt repayments cannot be negative."
                                }

                                require(input.deposit >= 0) {
                                    "Deposit cannot be negative."
                                }

                                require(input.estimatedPropertyPrice > 0) {
                                    "Property price must be greater than zero."
                                }

                                require(input.requestedTermYears in 1..50) {
                                    "Mortgage term must be between 1 and 50 years."
                                }

                                require(input.deposit < input.estimatedPropertyPrice) {
                                    "Deposit must be less than property price."
                                }

                                AffordabilityCalculator.calculate(input)

                            }.onSuccess {

                                result = it
                                notice = ""

                            }.onFailure {

                                result = null

                                notice = it.message
                                    ?: "Check your inputs."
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
                            currency.format(calculated.estimatedMonthlyRepayment)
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
                        example = "e.g. 100"
                    ) {
                        area = it
                    }

                    Field(
                        "Bedrooms",
                        bedrooms,
                        example = "e.g. 3"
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

                            when {

                                county !in irishCounties ->
                                    notice = "Please select a county from the dropdown."

                                area.toDoubleOrNull()?.let { it <= 0.0 } != false ->
                                    notice = "Enter a valid floor area."

                                bedrooms.toIntOrNull()?.let { it <= 0 } != false ->
                                    notice = "Enter a valid number of bedrooms."

                                propertyType !in propertyTypes ->
                                    notice = "Please select a valid property type."

                                ber !in berRatings ->
                                    notice = "Please select a valid BER rating."

                                else -> {

                                    valuation = null

                                    notice =
                                        "Valuation API is not configured. Configure your valuation endpoint."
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
                        "The valuation API URL and authentication must be configured by your team.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                // =============================================
                // COMPLETE LOAN APPLICATION
                // =============================================

                Screen.APPLY -> {

                    Text(
                        "Mortgage application",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text(
                        "Enter your financial and property details to prepare your mortgage application."
                    )

                    // FINANCIAL DETAILS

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
                                example = "e.g. 80000"
                            ) {
                                income = it
                            }

                            Field(
                                "Annual debt repayments (€)",
                                debts,
                                example = "e.g. 12000"
                            ) {
                                debts = it
                            }

                            Field(
                                "Deposit (€)",
                                deposit,
                                example = "e.g. 40000"
                            ) {
                                deposit = it
                            }

                            Field(
                                "Property price (€)",
                                price,
                                example = "e.g. 350000"
                            ) {
                                price = it
                            }

                            Field(
                                "Mortgage term (years)",
                                term,
                                example = "e.g. 30"
                            ) {
                                term = it
                            }
                        }
                    }

                    // PROPERTY DETAILS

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
                                example = "e.g. 100"
                            ) {
                                area = it
                            }

                            Field(
                                "Bedrooms",
                                bedrooms,
                                example = "e.g. 3"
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

                    // PARSE INPUTS

                    val annualIncome = income.toDoubleOrNull()
                    val annualDebt = debts.toDoubleOrNull()
                    val depositValue = deposit.toDoubleOrNull()
                    val propertyValue = price.toDoubleOrNull()
                    val termYears = term.toIntOrNull()
                    val areaValue = area.toDoubleOrNull()
                    val bedroomCount = bedrooms.toIntOrNull()

                    val requestedLoan = if (
                        depositValue != null &&
                        propertyValue != null
                    ) {
                        propertyValue - depositValue
                    } else {
                        0.0
                    }

                    // REPAYMENT ESTIMATE

                    val applicationResult = remember(
                        income,
                        debts,
                        deposit,
                        price,
                        term,
                        fixedAprPercent
                    ) {

                        runCatching {

                            AffordabilityCalculator.calculate(

                                AffordabilityInput(

                                    annualGrossIncome = income.toDouble(),

                                    annualDebtPayments = debts.toDouble(),

                                    deposit = deposit.toDouble(),

                                    requestedTermYears = term.toInt(),

                                    estimatedPropertyPrice = price.toDouble(),

                                    aprPercent = fixedAprPercent
                                )
                            )

                        }.getOrNull()
                    }

                    // ESTIMATED PAYMENTS

                    Card {

                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {

                            Text(
                                "3. Estimated Payments",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Text(
                                "View an indicative estimate of your potential mortgage repayments."
                            )

                            Button(
                                onClick = {
                                    showMortgageEstimate = !showMortgageEstimate
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (showMortgageEstimate) {
                                        "Hide mortgage estimate"
                                    } else {
                                        "Would you like to see an estimate?"
                                    }
                                )
                            }

                            if (showMortgageEstimate) {

                                HorizontalDivider()

                                Metric(
                                    "Requested mortgage",
                                    currency.format(requestedLoan.coerceAtLeast(0.0))
                                )

                                Metric(
                                    "Mortgage term",
                                    "${termYears ?: 0} years"
                                )

                                Metric(
                                    "Indicative APR",
                                    "%.1f%%".format(Locale.UK, fixedAprPercent)
                                )

                                Metric(
                                    "Estimated monthly repayment",
                                    applicationResult?.let {
                                        currency.format(it.estimatedMonthlyRepayment)
                                    } ?: "Enter valid financial details"
                                )

                                Metric(
                                    "Estimated LTV",
                                    applicationResult?.let {
                                        "%.1f%%".format(Locale.UK, it.ltvPercent)
                                    } ?: "Not available"
                                )

                                HorizontalDivider()

                                Text(
                                    "Important information",
                                    style = MaterialTheme.typography.titleSmall
                                )

                                Text(
                                    "This mortgage estimate is provided for illustrative " +
                                            "purposes only. The APR and estimated repayments " +
                                            "are indicative and may change. The figures may " +
                                            "be amended following further assessment. This " +
                                            "estimate does not constitute a mortgage offer, " +
                                            "approval, or guarantee of lending.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // SAVE APPLICATION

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
                                            !annualIncome.isFinite() ||
                                            annualIncome <= 0.0 ->
                                        notice = "Enter a valid annual gross income."

                                    annualDebt == null ||
                                            !annualDebt.isFinite() ||
                                            annualDebt < 0.0 ->
                                        notice = "Enter valid annual debt repayments."

                                    depositValue == null ||
                                            !depositValue.isFinite() ||
                                            depositValue < 0.0 ->
                                        notice = "Enter a valid deposit."

                                    propertyValue == null ||
                                            !propertyValue.isFinite() ||
                                            propertyValue <= 0.0 ->
                                        notice = "Enter a valid property price."

                                    depositValue >= propertyValue ->
                                        notice = "Deposit must be less than property price."

                                    termYears == null ||
                                            termYears !in 1..50 ->
                                        notice = "Mortgage term must be between 1 and 50 years."

                                    county !in irishCounties ->
                                        notice = "Please select a valid county."

                                    areaValue == null ||
                                            !areaValue.isFinite() ||
                                            areaValue <= 0.0 ->
                                        notice = "Enter a valid floor area."

                                    bedroomCount == null ||
                                            bedroomCount <= 0 ->
                                        notice = "Enter a valid number of bedrooms."

                                    propertyType !in propertyTypes ->
                                        notice = "Please select a valid property type."

                                    ber !in berRatings ->
                                        notice = "Please select a valid BER rating."

                                    repo.currentUid() == null -> {

                                        signedIn = false
                                        notice = "Your session has expired. Please sign in."
                                        screen = Screen.AUTH
                                    }

                                    else -> {

                                        isSavingApplication = true
                                        notice = ""

                                        scope.launch {

                                            try {

                                                val loanId = repo.saveApplication(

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
                                                    "Your mortgage application draft was saved successfully."

                                                screen = Screen.STATUS

                                            } catch (e: Exception) {

                                                notice = e.message
                                                    ?: "Unable to save your application."

                                                if (repo.currentUid() == null) {
                                                    signedIn = false
                                                }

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
                        "Saving a draft does not constitute a mortgage offer or approval.",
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

                                savedApplicationId.isBlank() ->
                                    notice = "Save a mortgage application before messaging."

                                else -> {

                                    scope.launch {

                                        try {

                                            repo.sendMessage(
                                                savedApplicationId,
                                                chat.trim()
                                            )

                                            chat = ""
                                            notice = "Message sent successfully."

                                        } catch (e: Exception) {

                                            notice = e.message
                                                ?: "Unable to send message."
                                        }
                                    }
                                }
                            }
                        },

                        modifier = Modifier.fillMaxWidth()

                    ) {
                        Text("Send message")
                    }
                }

                // =============================================
                // PAYMENTS
                // =============================================

                Screen.PAYMENTS -> {

                    Text(
                        "Payments",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text(
                        "Sandbox checkout for appraisal or application verification fees."
                    )

                    Text(
                        "The app requests a PaymentIntent from Firebase Cloud Functions. " +
                                "Never put a Stripe secret key in Android."
                    )

                    Button(

                        onClick = {

                            when {

                                !signedIn ->
                                    notice = "Please sign in before making a payment."

                                savedApplicationId.isBlank() ->
                                    notice = "Save an application before requesting payment."

                                isCreatingPayment -> Unit

                                else -> {

                                    isCreatingPayment = true

                                    scope.launch {

                                        try {

                                            repo.createPaymentIntent(
                                                savedApplicationId,
                                                "APPLICATION"
                                            )

                                            notice =
                                                "Payment intent created successfully. " +
                                                        "Connect the returned client secret to Stripe PaymentSheet."

                                        } catch (e: Exception) {

                                            notice = e.message
                                                ?: "Unable to create payment intent."

                                        } finally {

                                            isCreatingPayment = false
                                        }
                                    }
                                }
                            }
                        },

                        enabled = !isCreatingPayment,

                        modifier = Modifier.fillMaxWidth()

                    ) {

                        if (isCreatingPayment) {

                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )

                            Spacer(Modifier.width(8.dp))
                            Text("Creating payment...")

                        } else {

                            Text("Continue to sandbox payment")
                        }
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

                                !signedIn ->
                                    notice = "Please sign in before submitting a support request."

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

                                !signedIn ->
                                    notice = "Please sign in before submitting a review."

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

                                if (index == 0 && applicationSaved) {
                                    Text("Application saved as a draft.")
                                } else if (index > 0) {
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

    var filteredCounties by remember {
        mutableStateOf(irishCounties)
    }

    LaunchedEffect(value) {

        delay(350)

        filteredCounties = if (value.isBlank()) {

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

        minLines = if (singleLine) 1 else 3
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

            Text(label)

            Text(
                value,
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}
