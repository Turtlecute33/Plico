package app.plico.ui.settings

import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.annotation.StringRes
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.plico.R
import app.plico.account.OAuthIssuer
import app.plico.app
import app.plico.data.Account
import app.plico.data.Prefs
import app.plico.ui.DONATE_URL
import app.plico.ui.components.Avatar
import app.plico.ui.components.Icons
import app.plico.ui.components.SystemPages
import app.plico.ui.components.rememberPref
import app.plico.ui.nav.Navigator
import app.plico.ui.nav.Route

/**
 * App settings (DESIGN §13): accounts, notifications, privacy and security, mail, message list, sign-in clients,
 * push and battery, about, support. Every change applies at once.
 */
@Composable
fun SettingsScreen(nav: Navigator) {
    val app = LocalContext.current.app
    val accounts by remember(app) { app.accounts.observeAll() }.collectAsStateWithLifecycle(null)
    SettingsScaffold(title = stringResource(R.string.ui_settings), onBack = nav::back) {
        val list = accounts ?: return@SettingsScaffold
        AccountsGroup(list, nav)
        NotificationsGroup()
        PrivacyGroup()
        MailGroup()
        ListLookGroup()
        SignInClientsGroup(list)
        PushGroup(hasAccounts = list.isNotEmpty())
        SettingsGroup(title = null) {
            item { ClickRow(it, stringResource(R.string.ui_about), { nav.go(Route.About) }, icon = Icons.Info) }
        }
        SupportGroup()
    }
}

/** Links to donate and to the developer. The browser opens them; Plico itself makes no request. */
@Composable
private fun SupportGroup() {
    SettingsGroup(stringResource(R.string.settings_support)) {
        link(
            R.string.settings_support_donate, R.string.settings_support_donate_text, Icons.Bitcoin,
            DONATE_URL,
        )
        link(R.string.settings_support_x, R.string.settings_support_x_text, Icons.AlternateEmail, "https://x.com/turtlecute33")
        link(R.string.settings_support_nostr, R.string.settings_support_nostr_text, Icons.Hub, "https://primal.net/turtlecute")
    }
}

/** Adds a [ClickRow] that opens [url] in the browser, with the open-in-new mark of the other web links. */
private fun SettingsGroupScope.link(@StringRes title: Int, @StringRes summary: Int, icon: ImageVector, url: String) = item {
    val context = LocalContext.current
    ClickRow(
        it, stringResource(title), { SystemPages.browser(context, url) },
        summary = stringResource(summary), icon = icon,
        trailing = { Icon(Icons.OpenInNew, contentDescription = null) },
    )
}

@Composable
private fun AccountsGroup(accounts: List<Account>, nav: Navigator) {
    SettingsGroup(stringResource(R.string.settings_accounts)) {
        accounts.forEach { account ->
            item {
                val problem = account.state.problemTitle()?.let { res -> stringResource(res) }
                ClickRow(
                    shapes = it,
                    title = account.label,
                    summary = listOfNotNull(account.email, problem).joinToString("\n"),
                    leading = { Avatar(account.label, colorIndex = account.color) },
                    onClick = { nav.go(Route.AccountSettings(account.id)) },
                )
            }
        }
        item { ClickRow(it, stringResource(R.string.settings_add_account), { nav.go(Route.Setup) }, icon = Icons.Add) }
    }
}

private enum class ClientDialog { GOOGLE, MICROSOFT }

/**
 * The user's own OAuth client IDs (DESIGN §6): Google turns on both Google sign-in methods, Microsoft turns on the
 * Outlook.com and Microsoft 365 sign-in. Shown when an account uses a client or an ID is set; the first ID is
 * entered on setup's own-client page (debug builds preset both).
 */
@Composable
private fun SignInClientsGroup(accounts: List<Account>) {
    val context = LocalContext.current
    val prefs = context.app.prefs
    val googleId by rememberPref(prefs.googleClientId) { googleClientId }
    val microsoftId by rememberPref(prefs.microsoftClientId) { microsoftClientId }
    var dialog by rememberSaveable { mutableStateOf<ClientDialog?>(null) }
    if (!showsSignInClients(accounts, googleId, microsoftId)) return

    SettingsGroup(stringResource(R.string.settings_sign_in_clients)) {
        item {
            ClickRow(
                shapes = it,
                title = stringResource(R.string.settings_client_id),
                summary = googleId.ifEmpty { stringResource(R.string.settings_client_id_none) },
                icon = Icons.Account,
                onClick = { dialog = ClientDialog.GOOGLE },
            )
        }
        item {
            ClickRow(
                shapes = it,
                title = stringResource(R.string.settings_ms_client_id),
                summary = microsoftId.ifEmpty { stringResource(R.string.settings_ms_client_id_none) },
                icon = Icons.Account,
                onClick = { dialog = ClientDialog.MICROSOFT },
            )
        }
    }

    val keyboard = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false)
    when (dialog) {
        ClientDialog.GOOGLE -> {
            val invalid = stringResource(R.string.settings_client_id_invalid)
            val guide = stringResource(R.string.settings_client_id_guide, context.packageName)
            val inUse = stringResource(R.string.settings_client_id_in_use)
            TextFieldDialog(
                title = stringResource(R.string.settings_client_id),
                initial = googleId,
                onSave = { prefs.googleClientId = ClientIds.normalize(it).orEmpty() },
                onDismiss = { dialog = null },
                label = stringResource(R.string.settings_client_id_label),
                message = if (usesGoogleClient(accounts)) "$guide\n\n$inUse" else guide,
                keyboardOptions = keyboard,
                // An empty field is valid: it removes the client ID.
                check = { if (ClientIds.normalize(it) == null) invalid else null },
            )
        }
        ClientDialog.MICROSOFT -> {
            val invalid = stringResource(R.string.settings_ms_client_id_invalid)
            val redirect = OAuthIssuer.MICROSOFT.redirectUri(context.packageName)
            val guide = stringResource(R.string.settings_ms_client_id_guide, redirect)
            val inUse = stringResource(R.string.settings_ms_client_id_in_use)
            TextFieldDialog(
                title = stringResource(R.string.settings_ms_client_id),
                initial = microsoftId,
                onSave = { prefs.microsoftClientId = ClientIds.normalizeMicrosoft(it).orEmpty() },
                onDismiss = { dialog = null },
                label = stringResource(R.string.settings_client_id_label),
                message = if (usesMicrosoftClient(accounts)) "$guide\n\n$inUse" else guide,
                keyboardOptions = keyboard,
                check = { if (ClientIds.normalizeMicrosoft(it) == null) invalid else null },
            )
        }
        null -> Unit
    }
}

@Composable
private fun NotificationsGroup() {
    val prefs = LocalContext.current.app.prefs
    val hide by rememberPref(prefs.hideNotificationContent) { hideNotificationContent }
    val lock by rememberPref(prefs.appLock) { appLock }

    SettingsGroup(stringResource(R.string.settings_notifications)) {
        // With the app lock on, notifications never show content (DESIGN §9).
        switch(
            R.string.settings_hide_content,
            if (lock) R.string.settings_hide_content_locked else R.string.settings_hide_content_text,
            checked = hide || lock,
            enabled = !lock,
        ) { prefs.hideNotificationContent = it }
    }
}

@Composable
private fun PrivacyGroup() {
    val prefs = LocalContext.current.app.prefs
    val remote by rememberPref(prefs.remoteContentDefault) { remoteContentDefault }
    val confirmLinks by rememberPref(prefs.confirmLinks) { confirmLinks }
    val darkEmail by rememberPref(prefs.darkEmail) { darkEmail }
    val lock by rememberPref(prefs.appLock) { appLock }
    val timeout by rememberPref(prefs.appLockTimeoutMinutes) { appLockTimeoutMinutes }
    val hideInRecents by rememberPref(prefs.hideInRecents) { hideInRecents }
    val blockScreenshots by rememberPref(prefs.blockScreenshots) { blockScreenshots }
    val incognito by rememberPref(prefs.incognitoKeyboard) { incognitoKeyboard }
    val canLock = rememberCanLock()
    var choosingTimeout by rememberSaveable { mutableStateOf(false) }

    SettingsGroup(stringResource(R.string.settings_privacy)) {
        switch(R.string.settings_remote_content, R.string.settings_remote_content_text, remote) {
            prefs.remoteContentDefault = it
        }
        switch(R.string.settings_confirm_links, R.string.settings_confirm_links_text, confirmLinks) {
            prefs.confirmLinks = it
        }
        switch(R.string.settings_dark_email, R.string.settings_dark_email_text, darkEmail) { prefs.darkEmail = it }
        // Turning the lock on needs a strong biometric or a screen lock; turning it off is always possible.
        switch(
            R.string.settings_app_lock,
            if (canLock || lock) R.string.settings_app_lock_text else R.string.settings_app_lock_unavailable,
            checked = lock,
            enabled = canLock || lock,
        ) { prefs.appLock = it }
        if (lock) {
            item {
                ClickRow(
                    it, stringResource(R.string.settings_lock_timeout), { choosingTimeout = true },
                    summary = lockTimeoutTitle(timeout),
                )
            }
        }
        // MainActivity hides the Recents preview anyway while the app lock is on.
        switch(
            R.string.settings_hide_in_recents,
            if (lock) R.string.settings_hide_in_recents_locked else R.string.settings_hide_in_recents_text,
            checked = hideInRecents || lock,
            enabled = !lock,
        ) { prefs.hideInRecents = it }
        switch(R.string.settings_block_screenshots, R.string.settings_block_screenshots_text, blockScreenshots) {
            prefs.blockScreenshots = it
        }
        switch(R.string.settings_incognito_keyboard, R.string.settings_incognito_keyboard_text, incognito) {
            prefs.incognitoKeyboard = it
        }
    }

    if (choosingTimeout) {
        ChoiceDialog(
            title = stringResource(R.string.settings_lock_timeout),
            choices = Choices.LOCK_TIMEOUT_MINUTES.map { Choice(it, lockTimeoutTitle(it)) },
            selected = timeout,
            onSelect = { prefs.appLockTimeoutMinutes = it },
            onDismiss = { choosingTimeout = false },
        )
    }
}

@Composable
private fun lockTimeoutTitle(minutes: Int): String = if (minutes == 0) {
    stringResource(R.string.settings_lock_at_once)
} else {
    pluralStringResource(R.plurals.settings_lock_after, minutes, minutes)
}

/** True when the phone can show the system unlock prompt (DESIGN §12); checked again at every resume. */
@Composable
private fun rememberCanLock(): Boolean {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(BiometricManager::class.java) }
    var canLock by remember { mutableStateOf(true) }
    LifecycleResumeEffect(manager) {
        canLock = manager.canAuthenticate(BIOMETRIC_STRONG or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
        onPauseOrDispose {}
    }
    return canLock
}

@Composable
private fun MailGroup() {
    val prefs = LocalContext.current.app.prefs
    val swipeStart by rememberPref(prefs.swipeStart) { swipeStart }
    val swipeEnd by rememberPref(prefs.swipeEnd) { swipeEnd }
    val undoSeconds by rememberPref(prefs.undoSendSeconds) { undoSendSeconds }
    var dialog by rememberSaveable { mutableStateOf<MailDialog?>(null) }
    // A start-to-end swipe goes to the right in left-to-right layouts.
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val startTitle = stringResource(if (ltr) R.string.settings_swipe_right else R.string.settings_swipe_left)
    val endTitle = stringResource(if (ltr) R.string.settings_swipe_left else R.string.settings_swipe_right)

    SettingsGroup(stringResource(R.string.settings_mail)) {
        item {
            ClickRow(it, startTitle, { dialog = MailDialog.SWIPE_START }, summary = stringResource(swipeStart.title()))
        }
        item {
            ClickRow(it, endTitle, { dialog = MailDialog.SWIPE_END }, summary = stringResource(swipeEnd.title()))
        }
        item {
            ClickRow(
                it, stringResource(R.string.settings_undo_send), { dialog = MailDialog.UNDO_SEND },
                summary = undoSendTitle(undoSeconds),
            )
        }
    }

    val swipeChoices = Prefs.Swipe.entries.map { Choice(it, stringResource(it.title())) }
    when (dialog) {
        MailDialog.SWIPE_START ->
            ChoiceDialog(startTitle, swipeChoices, swipeStart, { prefs.swipeStart = it }, { dialog = null })
        MailDialog.SWIPE_END ->
            ChoiceDialog(endTitle, swipeChoices, swipeEnd, { prefs.swipeEnd = it }, { dialog = null })
        MailDialog.UNDO_SEND -> ChoiceDialog(
            title = stringResource(R.string.settings_undo_send),
            choices = Choices.UNDO_SEND_SECONDS.map { Choice(it, undoSendTitle(it)) },
            selected = undoSeconds,
            onSelect = { prefs.undoSendSeconds = it },
            onDismiss = { dialog = null },
        )
        null -> Unit
    }
}

private enum class MailDialog { SWIPE_START, SWIPE_END, UNDO_SEND }

@Composable
private fun undoSendTitle(seconds: Int): String = if (seconds == 0) {
    stringResource(R.string.settings_off)
} else {
    pluralStringResource(R.plurals.settings_seconds, seconds, seconds)
}
