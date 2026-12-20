
package ie.almobile.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ie.almobile.data.AffordabilityInput
import ie.almobile.data.LoanApplication
import ie.almobile.data.ReviewInput
import ie.almobile.data.SupportRequest
import ie.almobile.domain.AffordabilityCalculator
import java.text.NumberFormat
import java.util.Locale
import androidx.compose.material3.ExperimentalMaterial3Api
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ALMobileApp() {
    var screen by remember { mutableStateOf(Screen.HOME) }
    var notice by remember { mutableStateOf("") }

    var income by remember { mutableStateOf("80000") }
    var debts by remember { mutableStateOf("12000") }
    var deposit by remember { mutableStateOf("40000") }
    var price by remember { mutableStateOf("350000") }
    var term by remember { mutableStateOf("30") }
    var aprPercent by remember { mutableStateOf(4.0) }
    var aprDropdownExpanded by remember { mutableStateOf(false) }
    val aprOptions = AffordabilityCalculator.aprOptions
    var county by remember { mutableStateOf("Cork") }
    var area by remember { mutableStateOf("100") }
    var bedrooms by remember { mutableStateOf("3") }
    var propertyType by remember { mutableStateOf("House") }
    var ber by remember { mutableStateOf("B2") }

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var dateOfBirth by remember { mutableStateOf("") }
    var isRegistering by remember { mutableStateOf(false) }

    var chat by remember { mutableStateOf("") }
    var support by remember { mutableStateOf("") }
    var review by remember { mutableStateOf("") }
    var rating by remember { mutableIntStateOf(5) }

    var result by remember {
        mutableStateOf<ie.almobile.data.AffordabilityResult?>(null)
    }
    var valuation by remember {
        mutableStateOf<ie.almobile.data.ValuationResult?>(null)
    }

    val currency = remember {
        NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IE"))
    }

    val repo = remember { ie.almobile.data.FirebaseRepository() }
    val scope = rememberCoroutineScope()
    val signedIn = repo.currentUid() != null

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AL-Mobile") },
                navigationIcon = {
                    Icon(
                        Icons.Default.Home,
                        contentDescription = null,
                        modifier = Modifier.padding(start = 16.dp)
                    )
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
                    selected = screen == Screen.STATUS,
                    onClick = { screen = Screen.STATUS },
                    icon = { Icon(Icons.Default.Timeline, null) },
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
                    leadingIcon = { Icon(Icons.Default.Info, null) }
                )
            }

            when (screen) {
                Screen.HOME -> {
                    Text(
                        "Smarter mortgage decisions",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        "Estimate affordability, check a property, and track your mortgage application."
                    )

                    Card {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                if (signedIn) "Signed in" else "Sign in to save your application",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Button(
                                onClick = { screen = Screen.AUTH },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (signedIn) "Account" else "Register / Login")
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
                                onClick = { screen = Screen.APPLY },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Start loan application")
                            }

                            OutlinedButton(
                                onClick = { screen = Screen.MESSAGES },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Broker / Officer messages")
                            }

                            OutlinedButton(
                                onClick = { screen = Screen.PAYMENTS },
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
                        "Calculations and model outputs are indicative only, not an offer of credit or a formal valuation.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Screen.AUTH -> {
                    Text(
                        "Secure account",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text("Log in to access your AL-Mobile account.")

                    Field("Email", email) { email = it }

                    Field("Password (10+ characters)", password) {
                        password = it
                    }

                    Button(
                        onClick = {
                            scope.launchSafe(
                                { repo.login(email, password) },
                                {
                                    notice = it.ifBlank { "Signed in." }
                                    screen = Screen.HOME
                                }
                            )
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
                        "Social sign-in needs Firebase provider configuration and OAuth client setup.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Screen.REGISTER -> {
                    Text(
                        "Create your account",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text(
                        "Enter your details below to register as an AL-Mobile borrower."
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
                                label = "Date of birth (DD-MM-YYYY)",
                                value = dateOfBirth,
                                onValue = { dateOfBirth = it }
                            )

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

                            Field(
                                label = "Confirm password",
                                value = confirmPassword,
                                onValue = { confirmPassword = it }
                            )

                            Text(
                                "Your details will be used to create your borrower profile.",
                                style = MaterialTheme.typography.bodySmall
                            )

                            Button(
                                onClick = {
                                    val dateFormatter = DateTimeFormatter
                                        .ofPattern("dd-MM-uuuu", Locale.UK)
                                        .withResolverStyle(ResolverStyle.STRICT)

                                    val dobForApi = runCatching {
                                        LocalDate.parse(dateOfBirth.trim(), dateFormatter)
                                            .format(DateTimeFormatter.ISO_LOCAL_DATE)
                                    }.getOrNull()

                                    when {
                                        firstName.isBlank() ->
                                            notice = "Please enter your first name."

                                        lastName.isBlank() ->
                                            notice = "Please enter your last name."

                                        dobForApi == null ->
                                            notice = "Enter a valid date of birth in DD-MM-YYYY format."

                                        email.isBlank() ->
                                            notice = "Please enter your email address."

                                        password.length < 10 ->
                                            notice = "Your password must be at least 10 characters."

                                        password != confirmPassword ->
                                            notice = "The passwords do not match."

                                        isRegistering -> Unit

                                        else -> {
                                            notice = ""
                                            isRegistering = true


                                            scope.launchSafe(
                                                {
                                                    val enteredEmail = email.trim()

                                                    // If another account is signed in, sign it out first.
                                                    if (
                                                        repo.currentUid() != null &&
                                                        !repo.currentEmail().equals(enteredEmail, ignoreCase = true)
                                                    ) {
                                                        repo.signOut()
                                                    }

                                                    // Create the Firebase Authentication account if needed.
                                                    if (repo.currentUid() == null) {
                                                        repo.register(enteredEmail, password)
                                                    }

                                                    // Register the borrower profile using the validated DOB.
                                                    repo.registerBorrowerProfile(
                                                        firstName.trim(),
                                                        lastName.trim(),
                                                        dobForApi
                                                    )
                                                },
                                                { message ->
                                                    isRegistering = false

                                                    if (message.isBlank()) {
                                                        notice = "Your borrower account has been created successfully."
                                                        password = ""
                                                        confirmPassword = ""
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
                                    isRegistering = false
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


                Screen.AFFORDABILITY -> {
                    Text(
                        "Affordability calculator",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text(
                        "Enter your financial details and choose an estimated APR " +
                                "to see how it affects your mortgage repayments."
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

                    // APR dropdown
                    ExposedDropdownMenuBox(
                        expanded = aprDropdownExpanded,
                        onExpandedChange = {
                            aprDropdownExpanded = !aprDropdownExpanded
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = "%.1f%%".format(Locale.UK, aprPercent),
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
                                        Text("%.1f%%".format(Locale.UK, apr))
                                    },
                                    onClick = {
                                        aprPercent = apr
                                        aprDropdownExpanded = false

                                        // Recalculate immediately if results already exist.
                                        if (result != null) {
                                            runCatching {
                                                AffordabilityCalculator.calculate(
                                                    AffordabilityInput(
                                                        annualGrossIncome = income.toDouble(),
                                                        annualDebtPayments = debts.toDouble(),
                                                        deposit = deposit.toDouble(),
                                                        requestedTermYears = term.toInt(),
                                                        estimatedPropertyPrice = price.toDouble(),
                                                        aprPercent = aprPercent
                                                    )
                                                )
                                            }.onSuccess {
                                                result = it
                                                notice = ""
                                            }.onFailure {
                                                notice = it.message ?: "Check your inputs."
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
                                AffordabilityCalculator.calculate(
                                    AffordabilityInput(
                                        annualGrossIncome = income.toDouble(),
                                        annualDebtPayments = debts.toDouble(),
                                        deposit = deposit.toDouble(),
                                        requestedTermYears = term.toInt(),
                                        estimatedPropertyPrice = price.toDouble(),
                                        aprPercent = aprPercent
                                    )
                                )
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

                        Text(
                            "The repayment is indicative only. It assumes a standard " +
                                    "repayment mortgage and excludes fees and other charges. " +
                                    "The selected APR is not a mortgage offer.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }


                Screen.PROPERTY -> {
                    Text(
                        "Fair-Price Property Checker",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Field("County / location", county) { county = it }
                    Field("Floor area (m²)", area) { area = it }
                    Field("Bedrooms", bedrooms) { bedrooms = it }
                    Field("Property type", propertyType) { propertyType = it }
                    Field("BER rating", ber) { ber = it }

                    Button(
                        onClick = {
                            notice = "Valuation API is not configured. Set VALUATION_API_BASE_URL and implement/authenticate the valuation endpoint."
                            valuation = null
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
                        "The existing ML API URL and authentication must be supplied by your team.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Screen.APPLY -> {
                    Text(
                        "Loan application",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text("Review the details and save a draft to your account.")

                    Button(
                        onClick = {
                            scope.launchSafe(
                                {
                                    repo.saveApplication(
                                        LoanApplication(
                                            annualGrossIncome = income.toDouble(),
                                            annualDebtPayments = debts.toDouble(),
                                            deposit = deposit.toDouble(),
                                            requestedTermYears = term.toInt(),
                                            propertyCounty = county,
                                            propertyPrice = price.toDouble()
                                        )
                                    )
                                },
                                {
                                    notice = if (it.isBlank()) {
                                        "Application draft saved."
                                    } else {
                                        it
                                    }
                                }
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save application draft")
                    }
                }

                Screen.MESSAGES -> {
                    Text(
                        "Broker / Officer contact",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        "Messaging requires an assigned broker and a server-controlled access policy."
                    )
                    Field("Message", chat, singleLine = false) {
                        chat = it
                    }
                    Button(
                        onClick = {
                            notice = "Assign an application and broker before enabling message delivery."
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Send message")
                    }
                }

                Screen.PAYMENTS -> {
                    Text(
                        "Payments",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        "Sandbox checkout for appraisal or application verification fees."
                    )
                    Text(
                        "The app must request a PaymentIntent from the Cloud Function. Never put a Stripe secret key in Android."
                    )
                    Button(
                        onClick = {
                            notice = "Configure Stripe test keys and deploy createPaymentIntent Cloud Function first."
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Continue to sandbox payment")
                    }
                }

                Screen.SUPPORT -> {
                    Text(
                        "Customer support",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Field("How can we help?", support, singleLine = false) {
                        support = it
                    }
                    Button(
                        onClick = {
                            scope.launchSafe(
                                {
                                    repo.sendSupportRequest(
                                        SupportRequest("GENERAL", support)
                                    )
                                },
                                {
                                    notice = if (it.isBlank()) {
                                        "Support request submitted."
                                    } else {
                                        it
                                    }
                                }
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Submit support request")
                    }
                }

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

                    Field("Review (optional)", review, singleLine = false) {
                        review = it
                    }

                    Button(
                        onClick = {
                            scope.launchSafe(
                                {
                                    repo.submitReview(ReviewInput(rating, review))
                                },
                                {
                                    notice = if (it.isBlank()) {
                                        "Review submitted."
                                    } else {
                                        it
                                    }
                                }
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Submit review")
                    }
                }

                Screen.STATUS -> {
                    Text(
                        "Loan lifecycle",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    listOf(
                        "Draft",
                        "Submitted",
                        "Document verification",
                        "Property valuation",
                        "Underwriter review",
                        "Decision",
                        "Funds disbursed"
                    ).forEachIndexed { index, label ->
                        ListItem(
                            leadingContent = {
                                Icon(
                                    if (index == 0) {
                                        Icons.Default.RadioButtonChecked
                                    } else {
                                        Icons.Default.RadioButtonUnchecked
                                    },
                                    null
                                )
                            },
                            headlineContent = { Text(label) },
                            supportingContent = {
                                if (index == 0) {
                                    Text(
                                        "Status is illustrative until connected to a loan workflow backend."
                                    )
                                }
                            }
                        )
                    }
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
private fun Metric(label: String, value: String) {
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
