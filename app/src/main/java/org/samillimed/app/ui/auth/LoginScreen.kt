package org.samillimed.app.ui.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.samillimed.app.R
import org.samillimed.app.data.auth.LoginMemory
import org.samillimed.app.data.facility.FacilityConnection
import org.samillimed.app.data.facility.FacilityDirectory
import org.samillimed.app.ui.home.SamilliCard
import org.samillimed.app.ui.theme.SamilliTheme

private const val STEP_EMAIL = 0
private const val STEP_CODE = 1
private const val STEP_PASSWORD = 2

/**
 * Sign-in in three steps: email, then the facility code (only when this phone does not know which
 * facility the email belongs to), then the password. People only ever see their facility's name.
 * onSignIn is called with the email and password; it must call onResult with null on success,
 * or a message to show when sign-in fails.
 */
@Composable
fun LoginScreen(
    onSignIn: (email: String, password: String, onResult: (errorMessage: String?) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = SamilliTheme.colors
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val pending = remember { LoginMemory.takePending(context) }

    var step by rememberSaveable { mutableStateOf(if (pending != null) STEP_PASSWORD else STEP_EMAIL) }
    var email by rememberSaveable { mutableStateOf(pending?.first.orEmpty()) }
    var facilityName by rememberSaveable { mutableStateOf(pending?.second.orEmpty()) }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var autoSignIn by remember { mutableStateOf(false) }

    // Connects to the chosen facility straight away, with no restart, then carries on at the password step.
    fun switchTo(main: Boolean, settings: FacilityConnection.Settings?, name: String, signInAfter: Boolean = false) {
        if (main) FacilityConnection.clear(context) else FacilityConnection.save(context, settings!!)
        FacilityConnection.reconnect(context)
        loading = false; error = null
        facilityName = name; step = STEP_PASSWORD
        if (signInAfter) autoSignIn = true else password = ""
    }

    fun fromEmail() {
        val e = email.trim()
        if (!e.contains("@") || e.length < 5) { error = "Enter your email address."; return }
        email = e
        focus.clearFocus()
        val p = LoginMemory.recall(context, e)
        when {
            p == null -> { step = STEP_CODE; error = null }
            LoginMemory.matchesCurrent(context, p) -> { facilityName = p.name; step = STEP_PASSWORD; error = null }
            else -> switchTo(p.main, p.settings, p.name)
        }
    }

    // The code step also holds the password, so a new facility takes one tap, not two.
    fun fromCode() {
        val raw = code.trim().uppercase()
        if (password.isEmpty()) { error = "Enter your password too."; return }
        focus.clearFocus()
        if (raw == "MAIN") {
            if (FacilityConnection.saved(context) == null) { facilityName = ""; step = STEP_PASSWORD; autoSignIn = true } else switchTo(true, null, "", true)
            return
        }
        loading = true; error = null
        FacilityDirectory.lookup(raw) { entry, message ->
            if (entry == null) { loading = false; error = message; return@lookup }
            val cur = FacilityConnection.saved(context)
            val same = if (cur == null) LoginMemory.isMainId(entry.settings.projectId) else cur.projectId == entry.settings.projectId
            if (same) { loading = false; facilityName = entry.name; step = STEP_PASSWORD; autoSignIn = true }
            else if (LoginMemory.isMainId(entry.settings.projectId)) switchTo(true, null, entry.name, true)
            else switchTo(false, entry.settings, entry.name, true)
        }
    }

    fun fromPassword() {
        if (password.isEmpty() || loading) return
        focus.clearFocus()
        loading = true; error = null
        onSignIn(email, password) { message ->
            loading = false
            if (message == null) LoginMemory.remember(context, email, FacilityConnection.saved(context), facilityName) else error = message
        }
    }

    // Signs in once the new facility's connection is ready (the screen has rebuilt its sign-in by then).
    LaunchedEffect(autoSignIn, FacilityConnection.version) {
        if (autoSignIn) { autoSignIn = false; fromPassword() }
    }

    val canContinue = !loading && when (step) {
        STEP_EMAIL -> email.isNotBlank()
        STEP_CODE -> code.isNotBlank() && password.isNotEmpty()
        else -> password.isNotEmpty()
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = c.textPrimary,
        unfocusedTextColor = c.textPrimary,
        focusedBorderColor = c.accentText,
        unfocusedBorderColor = c.textSecondary.copy(alpha = 0.35f),
        focusedLabelColor = c.accentText,
        unfocusedLabelColor = c.textSecondary,
        cursorColor = c.accentText,
        errorBorderColor = c.urgent,
    )

    Column(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(c.headerStart, c.headerEnd)))
            .windowInsetsPadding(WindowInsets.systemBars)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(56.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.samillimed_logo),
                contentDescription = "SamilliMed",
                modifier = Modifier.height(64.dp).aspectRatio(600f / 850f),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = c.onHeader)) { append("amilli") }
                    withStyle(SpanStyle(color = c.gold)) { append("med") }
                },
                fontSize = 38.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(text = "Pharmacy & Clinic Management", color = c.onHeader.copy(alpha = 0.7f), fontSize = 13.sp)

        Spacer(Modifier.height(40.dp))

        SamilliCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
            when (step) {
                STEP_EMAIL -> {
                    Text("Sign in", color = c.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Enter the email your administrator registered for you.", modifier = Modifier.padding(top = 4.dp, bottom = 18.dp), color = c.textSecondary, fontSize = 13.sp)
                    OutlinedTextField(
                        value = email, onValueChange = { email = it; error = null },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Email") }, singleLine = true,
                        isError = error != null, shape = RoundedCornerShape(14.dp), colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { fromEmail() }),
                    )
                }
                STEP_CODE -> {
                    Text("Your facility", color = c.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Enter the facility code your administrator gave you, and your password.", modifier = Modifier.padding(top = 4.dp, bottom = 18.dp), color = c.textSecondary, fontSize = 13.sp)
                    OutlinedTextField(
                        value = code, onValueChange = { code = it.uppercase().take(8); error = null },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Facility code") }, singleLine = true,
                        isError = error != null, shape = RoundedCornerShape(14.dp), colors = fieldColors,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Down) }),
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = password, onValueChange = { password = it; error = null },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Password") }, singleLine = true,
                        isError = error != null, shape = RoundedCornerShape(14.dp), colors = fieldColors,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { showPassword = !showPassword }) {
                                Text(if (showPassword) "Hide" else "Show", color = c.accentText, fontWeight = FontWeight.Bold)
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { fromCode() }),
                    )
                }
                else -> {
                    Text(facilityName.ifBlank { "Sign in" }, color = c.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(email, modifier = Modifier.padding(top = 4.dp, bottom = 18.dp), color = c.textSecondary, fontSize = 13.sp)
                    OutlinedTextField(
                        value = password, onValueChange = { password = it; error = null },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Password") }, singleLine = true,
                        isError = error != null, shape = RoundedCornerShape(14.dp), colors = fieldColors,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { showPassword = !showPassword }) {
                                Text(if (showPassword) "Hide" else "Show", color = c.accentText, fontWeight = FontWeight.Bold)
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { fromPassword() }),
                    )
                }
            }

            if (error != null) {
                Text(text = error.orEmpty(), modifier = Modifier.padding(top = 10.dp), color = c.urgent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }

            Spacer(Modifier.height(20.dp))
            Button(
                onClick = { when (step) { STEP_EMAIL -> fromEmail(); STEP_CODE -> fromCode(); else -> fromPassword() } },
                enabled = canContinue,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.gold, contentColor = c.onReorder,
                    disabledContainerColor = c.gold.copy(alpha = 0.4f), disabledContentColor = c.onReorder.copy(alpha = 0.6f),
                ),
            ) {
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp, color = c.onReorder)
                } else {
                    Text(if (step == STEP_EMAIL) "Continue" else "Sign in", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (step != STEP_EMAIL) {
                Row {
                    TextButton(enabled = !loading, onClick = { step = STEP_EMAIL; password = ""; code = ""; error = null }) { Text("Use a different email") }
                    if (step == STEP_PASSWORD) {
                        TextButton(enabled = !loading, onClick = {
                            LoginMemory.forget(context, email); step = STEP_CODE; password = ""; error = null
                        }) { Text("Different facility") }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Text(text = "No account? Ask your administrator.", color = c.onHeader.copy(alpha = 0.7f), fontSize = 12.sp)
        Spacer(Modifier.height(24.dp))
    }
}
