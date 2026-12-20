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
import androidx.compose.ui.unit.dp
import ie.almobile.data.AffordabilityInput
import ie.almobile.data.LoanApplication
import ie.almobile.data.ReviewInput
import ie.almobile.data.SupportRequest
import ie.almobile.domain.AffordabilityCalculator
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
    MESSAGES,
    PAYMENTS,
    SUPPORT,
    REVIEW,
    STATUS
}

/**
 * The 26 counties of the Republic of Ireland.
 */
private val irishCounties = listOf(
    "Carlow",
    "Cavan",
    "Clare",
    "Cork",
    "Donegal",
    "Dublin",
    "Galway",
    "Kerry",
    "Kildare",
    "Kilkenny",
    "Laois",
    "Leitrim",
    "Limerick",
    "Longford",
    "Louth",
    "Mayo",
    "Meath",
    "Monaghan",
    "Offaly",
    "Roscommon",
    "Sligo",
    "Tipperary",
    "Waterford",
    "Westmeath",
    "Wexford",
    "Wicklow"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ALMobileApp() {

    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    var notice by rememberSaveable { mutableStateOf("") }

    // Financial details
    var income by rememberSaveable { mutableStateOf("80000") }
    var debts by rememberSaveable { mutableStateOf("12000") }
    var deposit by rememberSaveable { mutableStateOf("40000") }
    var price by rememberSaveable { mutableStateOf("350000") }
    var term by rememberSaveable { mutableStateOf("30") }

    // Temporary fixed APR for the application screen.
    // Replace this with the server-configured APR.
    val fixedAprPercent = 4.0

    var aprPercent by rememberSaveable { mutableStateOf(4.0) }
    var aprDropdownExpanded by remember {
        mutableStateOf(false)
    }

    val aprOptions = AffordabilityCalculator.aprOptions

    // Property details
    var county by rememberSaveable { mutableStateOf("Cork") }
    var area by rememberSaveable { mutableStateOf("100") }
    var bedrooms by rememberSaveable { mutableStateOf("3") }
    var propertyType by rememberSaveable { mutableStateOf("House") }
    var ber by rememberSaveable { mutableStateOf("B2") }

    // Authentication
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }

    var firstName by rememberSaveable { mutableStateOf("") }
    var lastName by rememberSaveable { mutableStateOf("") }
    var dateOfBirth by rememberSaveable { mutableStateOf("") }

    var isRegistering by rememberSaveable {
        mutableStateOf(false)
    }

    // Application state
    var isSavingApplication by rememberSaveable {
        mutableStateOf(false)
    }

    var applicationSaved by rememberSaveable {
        mutableStateOf(false)
    }

    // Other screens
    var chat by rememberSaveable { mutableStateOf("") }
    var support by rememberSaveable { mutableStateOf("") }
    var review by rememberSaveable { mutableStateOf("") }
    var rating by rememberSaveable { mutableIntStateOf(5) }

    var result by remember {
        mutableStateOf<ie.almobile.data.AffordabilityResult?>(null)
    }

    var valuation by remember {
        mutableStateOf<ie.almobile.data.ValuationResult?>(null)
    }

    val currency = remember {
        NumberFormat.getCurrencyInstance(
            Locale.forLanguageTag("en-IE")
        )
    }

    val repo = remember {
        ie.almobile.data.FirebaseRepository()
    }

    val scope = rememberCoroutineScope()

    var signedIn by remember {
        mutableStateOf(repo.currentUid() != null)
    }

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
                    onClick = { screen = Screen.AFFORDABILITY },
                    icon = {
                        Icon(Icons.Default.Calculate, null)
                    },
                    label = { Text("Afford") }
                )

                NavigationBarItem(
                    selected = screen == Screen.PROPERTY,
                    onClick = { screen = Screen.PROPERTY },
                    icon = {
                        Icon(Icons.Default.House, null)
                    },
                    label = { Text("Property") }
                )

                NavigationBarItem(
                    selected = screen == Screen.STATUS,
                    onClick = { screen = Screen.STATUS },
                    icon = {
                        Icon(Icons.Default.Timeline, null)
                    },
                    label = { Text("Status") }
                )
            }
        }
    ) { padding ->

        Column(
            Modifier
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
                    leadingIcon = {
                        Icon(Icons.Default.Info, null)
                    }
                )
            }

            when (screen) {

                // HOME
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
                            Modifier.padding(16.dp),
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
                                    if (signedIn) "Account" else "Register / Login"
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

                // AUTHENTICATION
                Screen.AUTH -> {

                    Text(
                        "Secure account",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text("Log in to access your AL-Mobile account.")

                    Field("Email", email) {
                        email = it
                    }

                    Field("Password (10+ characters)", password) {
                        password = it
                    }

                    Button(
                        onClick = {

                            when {
                                email.isBlank() ->
                                    notice = "Enter your email address."

                                password.length < 10 ->
                                    notice = "Password must be at least 10 characters."

                                else -> {
                                    scope.launchSafe(
                                        {
                                            repo.login(
                                                email.trim(),
                                                password
                                            )
                                        },
                                        {
                                            signedIn = repo.currentUid() != null
                                            password = ""

                                            if (it.isBlank()) {
                                                notice = "Signed in successfully."
                                                screen = Screen.HOME
                                            } else {
                                                notice = it
                                            }
                                        }
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Login")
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

                // REGISTRATION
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
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {

                            Text(
                                "Personal details",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Field("First name", firstName) {
                                firstName = it
                            }

                            Field("Last name", lastName) {
                                lastName = it
                            }

                            Field(
                                "Date of birth (DD-MM-YYYY)",
                                dateOfBirth
                            ) {
                                dateOfBirth = it
                            }

                            HorizontalDivider()

                            Text(
                                "Login details",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Field("Email address", email) {
                                email = it
                            }

                            Field("Password (10+ characters)", password) {
                                password = it
                            }

                            Field("Confirm password", confirmPassword) {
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

                                        email.isBlank() ->
                                            notice = "Enter your email address."

                                        password.length < 10 ->
                                            notice = "Password must be at least 10 characters."

                                        password != confirmPassword ->
                                            notice = "Passwords do not match."

                                        isRegistering -> Unit

                                        else -> {

                                            isRegistering = true
                                            notice = ""

                                            scope.launchSafe(
                                                {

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
                                                },
                                                { message ->

                                                    isRegistering = false

                                                    if (message.isBlank()) {

                                                        signedIn =
                                                            repo.currentUid() != null

                                                        password = ""
                                                        confirmPassword = ""

                                                        notice =
                                                            "Your borrower account has been created successfully."

                                                        screen = Screen.HOME

                                                    } else {
                                                        notice = message
                                                    }
                                                }
                                            )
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

                // AFFORDABILITY
                Screen.AFFORDABILITY -> {

                    Text(
                        "Affordability calculator",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text(
                        "Enter your financial details and choose an estimated APR."
                    )

                    Field("Household annual gross income (€)", income) {
                        income = it
                    }

                    Field("Annual debt repayments (€)", debts) {
                        debts = it
                    }

                    Field("Deposit (€)", deposit) {
                        deposit = it
                    }

                    Field("Property price (€)", price) {
                        price = it
                    }

                    Field("Mortgage term (years)", term) {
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
                            label = { Text("Estimated APR") },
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

                                        if (result != null) {

                                            runCatching {
                                                AffordabilityCalculator.calculate(
                                                    AffordabilityInput(
                                                        annualGrossIncome =
                                                            income.toDouble(),
                                                        annualDebtPayments =
                                                            debts.toDouble(),
                                                        deposit =
                                                            deposit.toDouble(),
                                                        requestedTermYears =
                                                            term.toInt(),
                                                        estimatedPropertyPrice =
                                                            price.toDouble(),
                                                        aprPercent = aprPercent
                                                    )
                                                )
                                            }.onSuccess {
                                                result = it
                                                notice = ""
                                            }.onFailure {
                                                notice =
                                                    it.message ?: "Check your inputs."
                                            }
                                        }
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
                                    "Deposit must be less than the property price."
                                }

                                AffordabilityCalculator.calculate(input)

                            }.onSuccess {
                                result = it
                                notice = ""
                            }.onFailure {
                                notice = it.message ?: "Check your inputs."
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Calculate")
                    }

                    result?.let {

                        Text(
                            "Your affordability results",
                            style = MaterialTheme.typography.titleLarge
                        )

                        Metric(
                            "Estimated loan",
                            currency.format(it.estimatedLoanAmount)
                        )

                        Metric(
                            "Selected APR",
                            "%.1f%%".format(Locale.UK, aprPercent)
                        )

                        Metric(
                            "Estimated monthly repayment",
                            currency.format(it.estimatedMonthlyRepayment)
                        )

                        Metric(
                            "Estimated LTV",
                            "%.1f%%".format(it.ltvPercent)
                        )

                        Metric(
                            "Debt-to-income",
                            "%.1f%%".format(it.dtiPercent)
                        )

                        it.notes.forEach { note ->
                            Text("• $note")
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

                // PROPERTY CHECKER
                Screen.PROPERTY -> {

                    Text(
                        "Fair-Price Property Checker",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    // Searchable county dropdown
                    CountyDropdown(
                        value = county,
                        onValueChange = {
                            county = it
                        }
                    )

                    Field("Floor area (m²)", area) {
                        area = it
                    }

                    Field("Bedrooms", bedrooms) {
                        bedrooms = it
                    }

                    Field("Property type", propertyType) {
                        propertyType = it
                    }

                    Field("BER rating", ber) {
                        ber = it
                    }

                    Button(
                        onClick = {

                            if (county !in irishCounties) {
                                notice = "Please select a county from the dropdown."
                            } else {
                                notice =
                                    "Valuation API is not configured. Configure your valuation endpoint."
                                valuation = null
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

                // COMPLETE LOAN APPLICATION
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
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {

                            Text(
                                "1. Financial details",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Field(
                                "Household annual gross income (€)",
                                income
                            ) {
                                income = it
                            }

                            Field(
                                "Annual debt repayments (€)",
                                debts
                            ) {
                                debts = it
                            }

                            Field("Deposit (€)", deposit) {
                                deposit = it
                            }

                            Field("Property price (€)", price) {
                                price = it
                            }

                            Field("Mortgage term (years)", term) {
                                term = it
                            }
                        }
                    }

                    // PROPERTY DETAILS
                    Card {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {

                            Text(
                                "2. Property details",
                                style = MaterialTheme.typography.titleMedium
                            )

                            // Same searchable county dropdown
                            CountyDropdown(
                                value = county,
                                onValueChange = {
                                    county = it
                                }
                            )

                            Field("Floor area (m²)", area) {
                                area = it
                            }

                            Field("Bedrooms", bedrooms) {
                                bedrooms = it
                            }

                            Field("Property type", propertyType) {
                                propertyType = it
                            }

                            Field("BER rating", ber) {
                                ber = it
                            }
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

                    val requestedLoan =
                        if (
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

                    // MORTGAGE SUMMARY
                    Card {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {

                            Text(
                                "3. Mortgage summary",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Metric(
                                "Requested mortgage",
                                currency.format(
                                    requestedLoan.coerceAtLeast(0.0)
                                )
                            )

                            Metric(
                                "Mortgage term",
                                "${termYears ?: 0} years"
                            )

                            Metric(
                                "Fixed APR",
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

                            Text(
                                "The APR shown here is a temporary display value. " +
                                        "Your backend must supply the actual fixed rate " +
                                        "before a real application is submitted.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    // SIGN-IN OR SAVE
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
                                        notice = "Please select a valid county from the dropdown."

                                    areaValue == null ||
                                            areaValue <= 0.0 ->
                                        notice = "Enter a valid floor area."

                                    bedroomCount == null ||
                                            bedroomCount <= 0 ->
                                        notice = "Enter a valid number of bedrooms."

                                    propertyType.isBlank() ->
                                        notice = "Enter the property type."

                                    ber.isBlank() ->
                                        notice = "Enter the BER rating."

                                    repo.currentUid() == null -> {
                                        signedIn = false
                                        notice = "Your session has expired. Please sign in."
                                        screen = Screen.AUTH
                                    }

                                    else -> {

                                        isSavingApplication = true
                                        notice = ""

                                        scope.launchSafe(
                                            {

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
                                            },
                                            { error ->

                                                isSavingApplication = false

                                                if (error.isBlank()) {

                                                    applicationSaved = true

                                                    notice =
                                                        "Your mortgage application draft was saved successfully."

                                                    screen = Screen.STATUS

                                                } else {
                                                    notice = error
                                                }
                                            }
                                        )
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

                // MESSAGES
                Screen.MESSAGES -> {

                    Text(
                        "Broker / Officer contact",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text(
                        "Messaging requires an assigned broker and server-controlled access policy."
                    )

                    Field(
                        "Message",
                        chat,
                        singleLine = false
                    ) {
                        chat = it
                    }

                    Button(
                        onClick = {
                            notice =
                                "Assign an application and broker before enabling message delivery."
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Send message")
                    }
                }

                // PAYMENTS
                Screen.PAYMENTS -> {

                    Text(
                        "Payments",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text(
                        "Sandbox checkout for appraisal or application verification fees."
                    )

                    Text(
                        "The app must request a PaymentIntent from the Cloud Function. " +
                                "Never put a Stripe secret key in Android."
                    )

                    Button(
                        onClick = {
                            notice =
                                "Configure Stripe test keys and deploy createPaymentIntent first."
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Continue to sandbox payment")
                    }
                }

                // SUPPORT
                Screen.SUPPORT -> {

                    Text(
                        "Customer support",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Field(
                        "How can we help?",
                        support,
                        singleLine = false
                    ) {
                        support = it
                    }

                    Button(
                        onClick = {

                            when {
                                support.isBlank() ->
                                    notice = "Enter a support message."

                                else -> {
                                    scope.launchSafe(
                                        {
                                            repo.sendSupportRequest(
                                                SupportRequest(
                                                    "GENERAL",
                                                    support.trim()
                                                )
                                            )
                                        },
                                        {
                                            if (it.isBlank()) {
                                                support = ""
                                                notice = "Support request submitted."
                                            } else {
                                                notice = it
                                            }
                                        }
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Submit support request")
                    }
                }

                // REVIEW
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
                        singleLine = false
                    ) {
                        review = it
                    }

                    Button(
                        onClick = {
                            scope.launchSafe(
                                {
                                    repo.submitReview(
                                        ReviewInput(rating, review)
                                    )
                                },
                                {
                                    if (it.isBlank()) {
                                        review = ""
                                        notice = "Review submitted."
                                    } else {
                                        notice = it
                                    }
                                }
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Submit review")
                    }
                }

                // STATUS
                Screen.STATUS -> {

                    Text(
                        "Loan application status",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    if (applicationSaved) {

                        Card {
                            Column(
                                Modifier.padding(16.dp),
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

/**
 * Searchable county dropdown.
 *
 * Typing "C" displays counties beginning with C.
 * Typing "Co" narrows the results to counties beginning with Co.
 * Selecting a result fills the field with the full county name.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CountyDropdown(
    value: String,
    onValueChange: (String) -> Unit
) {

    var expanded by remember {
        mutableStateOf(false)
    }

    val filteredCounties = remember(value) {
        if (value.isBlank()) {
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
                Text("Type or select a county")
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

@Composable
private fun Field(
    label: String,
    value: String,
    singleLine: Boolean = true,
    onValue: (String) -> Unit
) {

    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = singleLine
    )
}

@Composable
private fun Metric(
    label: String,
    value: String
) {

    Card {

        Row(
            Modifier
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