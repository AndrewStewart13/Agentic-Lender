package ie.almobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import com.stripe.android.PaymentConfiguration
import com.stripe.android.paymentsheet.PaymentSheet
import com.stripe.android.paymentsheet.PaymentSheetResult
import ie.almobile.ui.ALMobileApp

class MainActivity : ComponentActivity() {

    private lateinit var paymentSheet: PaymentSheet
    private val paymentResultMessage = mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialise Stripe using the test publishable key.
        PaymentConfiguration.init(
            applicationContext,
            BuildConfig.STRIPE_PUBLISHABLE_KEY
        )

        // Create PaymentSheet before the Activity is STARTED.
        paymentSheet = PaymentSheet(this) { result ->
            paymentResultMessage.value = when (result) {
                is PaymentSheetResult.Completed ->
                    "Payment submitted. Waiting for server confirmation."

                is PaymentSheetResult.Canceled ->
                    "Payment cancelled."

                is PaymentSheetResult.Failed ->
                    result.error.localizedMessage
                        ?: "Payment failed. Please try again."
            }
        }

        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF075CBD),
                    secondary = Color(0xFF16A085),
                    background = Color(0xFFF5F8FC),
                    surface = Color.White
                )
            ) {
                ALMobileApp(
                    paymentSheet = paymentSheet,
                    paymentResultMessage = paymentResultMessage.value
                )
            }
        }
    }
}