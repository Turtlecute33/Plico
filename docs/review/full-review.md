# full-review
Lens: the full app after 0.2.12, in two sweeps. Sweep 1 went by code area (sync, ops and send, push and notify, data, HTML, account, `:mail`, the UI groups, build hardening, product). Sweep 2 went by flow (lifecycle, battery in 24 h, privacy data flow, smoothness, accessibility, concurrency, mail compatibility). A second reviewer tried to refute each finding: 52 stayed, 13 were refuted. The account and the build-hardening areas had no finding. No critical finding.

Status: `fixed` (in 0.2.13), `open` (not changed, with the reason), `declined` (the owner said no). JVM unit tests, lint, the debug build and the release build pass. No device test was made: the behaviour on a device is not verified.

## Sync and ops

## FR1 [major] [fixed] §7.4 Ops.waits
PROBLEM: A flag op that waits in backoff was overtaken by a later op on the same message. The server ended with the older value, and the next flag sync changed the local row back.
FIX: A flags or labels op waits while an earlier op of the same kind for the same message is queued (`Ops.blockedByEarlier`, `OpOrderTest`).

## FR2 [minor] [fixed] §7.3 GmailSync.fill
PROBLEM: A new label view whose first fill failed was never filled again, because its row was there at the next LIST.
FIX: On a failure, the row of that view and of each later new view is deleted, then the error goes on.

## FR3 [minor] [fixed] §7.2 SyncAccount
PROBLEM: A tagged NO or BAD from one mailbox ended the cycle, so the other mailboxes, the bodies and IDLE did not run, at each reconnect.
FIX: `skipRefused` skips that mailbox until the next sweep. A throttling NO and all other errors still end the cycle. A mailbox that always fails is now silent.

## FR4 [minor] [fixed] §7.5 Sender
PROBLEM: Each send wrote the built message to `outbox/<id>/message.eml`. No main code read it. It was a second plaintext copy, and a full disk made the send fail as a network error.
FIX: The file is not written. `Files.outboxMessage` is removed.

## FR5 [minor] [fixed] §7.5 Sender
PROBLEM: An OutOfMemoryError in the MIME build left the draft in SENDING, and the next start showed "may have been sent".
FIX: The build catches it and fails the draft with the "too large" text.

## FR6 [minor] [open] §7.5 Sender
PROBLEM: A server where Plico saves the Sent copy gets two full MIME builds.
REASON: Bcc goes between Cc and Subject, and the formatter is private in `:mail`. A single build needs a `MessageBuilder` change. A message without Bcc has one build since 0.2.16 (FR71).

## FR7 [minor] [fixed] §7.7 MailActions.searchServerIds
PROBLEM: In a search of all accounts, one account that failed dropped the hits of the others.
FIX: The hits of the accounts that answered are shown. The error shows only when all accounts fail.

## FR9 [minor] [open] §7.2 MailboxSync.expunge
PROBLEM: A search hit below `backfill_uid` makes each expunge check load all local UIDs.
REASON: A bound at `backfill_uid` would leave a deleted search hit for ever on metered data, where backfill does not run. A stale row is worse than a slow check.

## Data, start and push

## FR8 [minor] [fixed] §5 MessageDao.listSql
PROBLEM: The All inboxes query used `IN (SELECT …)`. SQLite sorted the whole inbox before LIMIT (checked with the sqlite3 CLI on 6,000 rows: TEMP B-TREE FOR ORDER BY).
FIX: A correlated EXISTS, as for a folder. The plan walks `message_date`. A plan assertion is in `MessageDaoTest` (instrumented, not run in this review).

## FR10 [minor] [fixed] PlicoApp start-cleanup
PROBLEM: One exception in the start-cleanup thread ended the process at each start and skipped the later tasks.
FIX: Each task has its own guard. Only the exception class is logged.

## FR11 [minor] [fixed] §8.2 PushEngine
PROBLEM: `refreshStatus`, `pauseByUser` and `resume` made binder calls and armed alarms on the main thread.
FIX: They run in the engine scope (Dispatchers.IO).

## FR27 [major] [fixed] §9 Notifier
PROBLEM: The 1 s gap between notification updates held only for an update that drew something. With one notification shown, each commit of a sync ran a full update.
FIX: Each update sets the time, also a no-op or a failed one.

## FR29 [minor] [fixed] §5 account removal
PROBLEM: The IMAP host of a removed account stayed in the learned keepalive intervals.
FIX: `LearnedIntervals.forget(scope)` at removal, when no other account uses the scope.

## FR30 [minor] [fixed] §6 AccountCredentials.rotate
PROBLEM: A cancel between the token reply and the write lost a rotated refresh token.
FIX: The write is not cancellable.

## Reading and writing mail

## FR12 [major] [fixed] §11.3 LinkCleaner
PROBLEM: A link of about 1.5 MB reached the browser Intent. The Binder limit made the app crash on a tap.
FIX: A URL over 8,192 characters is copy-only, with a shortened text.

## FR13 [minor] [fixed] §11 Idn.toAscii
PROBLEM: The punycode step ran on a host of any length.
FIX: A host over 253 characters is refused first.

## FR14 [minor] [fixed] §4 MailSocket.open
PROBLEM: The connect tried only the first address of the host.
FIX: Each address gets a try, with a share of the timeout (at least 3 s). SNI and the certificate check still use the host name. Not tested with more than one address.

## FR15 [minor] [fixed] §4 SmtpClient
PROBLEM: A non-ASCII domain went raw into MAIL and RCPT on a server without SMTPUTF8.
FIX: The domain goes as punycode there.

## FR40 [major] [fixed] §4.5 format=flowed
PROBLEM: A `format=flowed` plain text showed each soft line break as a real one.
FIX: `unflow` (RFC 3676) in `:mail`, used by `BodyPlan.assemble` (`FlowedTest`).

## FR41 [minor] [fixed] §11 HtmlSanitizer.text
PROBLEM: Lines of invisible padding characters stayed in the text of an HTML mail, in reply quotes and in snippets.
FIX: U+00AD, U+034F, U+200B, U+2060 and U+FEFF do not make a line visible and are not in the snippet. U+200C and U+200D stay.

## FR42 [minor] [fixed] §4.5 displayParts
PROBLEM: An HTML alternative over 2 MB became an attachment, and its plain twin was dropped already: an empty body.
FIX: The alternative choice skips an option over the limit while a smaller one has text.

## FR44 [minor] [fixed] §11.1 Safelist (owner decision)
PROBLEM: The sanitizer dropped `class`, so the class rules of the kept `<style>` blocks did not match: hidden preheaders and dark-mode image twins showed.
FIX: `class` is allowed. `id` is not. The base CSS has no class rule. Check some real newsletters on a device.

## UI

## FR16 [minor] [open] MailboxScreen Undo
PROBLEM: An Undo snackbar is lost when the user opens another folder from the drawer in its 4 s.
REASON: The shared Undo notice cannot carry the plural text without a larger change.

## FR17 [minor] [fixed] MailboxViewModel Open event
PROBLEM: An Open event can wait in the channel and open Compose later, with no tap.
FIX (0.2.14): `Navigator.moves` counts each change of the back stack. A server draft opens only when the count did not change since the tap (FR63). A cancel on dispose was not used: the activity is made again on rotation.

## FR18 [minor] [fixed] FolderPicker
PROBLEM: A second tap while the sheet closed moved or applied twice.
FIX: A `closing` flag.

## FR19 [minor] [fixed] DraftsScreen
PROBLEM: A storage error in "Try again" of a failed draft crashed the app.
FIX: The error is caught; the draft stays failed.

## FR20 [minor] [fixed] MailboxScreen
PROBLEM: "Your inbox is empty" could flash before "Loading mail".
FIX: The empty text waits for the accounts and the folder.

## FR21 [minor] [fixed] MailboxFolders.sections
PROBLEM: Each unread change sorted the drawer folders with a new path string for each comparison.
FIX: The path is made one time for each folder.

## FR22 [minor] [fixed] §13 offline banner
PROBLEM: With no network the list looked current and queued changes gave no hint.
FIX: An "Offline" banner, only while push runs (a stopped watcher does not report that the network is back).

## FR23 [minor] [fixed] ComposeViewModel
PROBLEM: An attach failure showed only a general text.
FIX: The text of an `ActionError` shows (too large, type not allowed). No other exception text shows.

## FR24 [minor] [fixed] MessageScreen events
PROBLEM: Open or Save of a large attachment ended in the background, where the start of an activity can fail.
FIX: Events are collected only while the screen is started; they wait in the channel.

## FR25 [minor] [fixed] §6 SetupViewModel.back
PROBLEM: Back during the browser sign-in left the pending entry. A later redirect signed in the cancelled account.
FIX: Back removes the pending entry.

## FR26 [minor] [fixed] §13 Search this sender
PROBLEM: There was no way from a message to the mail of its sender.
FIX: An overflow entry opens the mailbox search for the address.

## FR28 [minor] [fixed] Donate
PROBLEM: The donation card could show after a tap on a notification.
FIX: The notification intent has an extra; the card does not show for it. The intent matching is not changed.

## FR31 [minor] [fixed] MessageViewModel
PROBLEM: The flows of an open message ran while the app was stopped, at each commit of a sync.
FIX: `WhileSubscribed(5_000)`.

## FR32 [minor] [fixed] MessageViewModel.cidImage
PROBLEM: An inline image request held a WebView thread with no time limit.
FIX: A 30 s limit.

## FR33 [minor] [fixed] MailboxViewModel.folders
PROBLEM: Each sync step changed a folder row and made the list context and the drawer again.
FIX: The sync counters are cleared in this flow (the UI reads only "backfill done or not").

## FR34 [minor] [fixed] MailboxScreen picker
PROBLEM: The Move-to and Labels sheet closed on rotation or app lock.
FIX: The view model holds the request.

## FR35 [minor] [fixed] SetupParts.Step
FIX: The step number column grows with the font.

## FR36 [minor] [fixed] NewFolderDialog
FIX: The Create button keeps its name for TalkBack while it shows the indicator.

## FR37 [minor] [fixed] Compose FAB
FIX: TalkBack reads "Compose" one time.

## FR38 [minor] [fixed] ServerSearchRow
FIX: Progress, result and error of the server search are a polite live region.

## FR39 [minor] [fixed] strings
FIX: The failed-draft button says "Try again", as the other screens.

## FR43 [minor] [fixed] README
PROBLEM: The README said that remote content loads only after a tap. Two settings load images without one.
FIX: The README names them.

## FR45 [minor] [fixed] §13 Star toggle (owner decision)
PROBLEM: An open message did not show its star state.
FIX: A star toggle in the top bar in place of the menu entry.

## Open, for the owner

## FR46 [minor] [open] Starred view index
PROBLEM: The Starred query has no index on `flagged`. FIX would be a partial index and schema version 7. Small gain.

## FR47 [minor] [open] fresh draft after a process kill
PROBLEM: A new, empty draft stays in Drafts when the process is killed in Compose. A clean-up at start could delete the draft of a Compose screen that opens at the same time.

## FR48 [major] [open] first WebView on the main thread
PROBLEM: The first HTML message of a process loads the WebView provider in composition. A warm-up needs a measurement on a device first.

## FR49 [minor] [open] PushService start
PROBLEM: `onServiceStarted` makes some binder calls on the main thread. To move them adds a start/stop race.

## FR50 [minor] [declined] baseline profile for app code
## FR51 [minor] [declined] note about the Google grant when a device account is removed
## FR52 [minor] [declined] features from the panel: show as plain text, Lock now, trusted-senders list, blocked tracker hosts, tap the avatar to select, has-attachment filter

## Second review (after 0.2.13)
Lens: the full app at 0.2.13, in 8 areas (app lock, shares and send, message rendering, sign-in, `:mail`, push and notify, sync and data, mailbox list). 53 findings (1 MEDIUM, 52 LOW) and 5 that the second reviewer refuted. Each was checked again against the code: 15 are fixed in 0.2.14, the others are not changed. JVM unit tests, lint, the debug build and the release build pass. No device test was made.

## FR53 [minor] [fixed] §11.6 share at start
PROBLEM: A share that starts the app kept the splash until all files were copied. A slow or stalled provider kept it open with no limit.
FIX: The splash waits at most 3 s (`SHARE_SPLASH_MS`). Then the inbox shows, and Compose opens when the copy ends.

## FR54 [minor] [fixed] §12 LockScreen
PROBLEM: With large text, the Unlock button could go below the window.
FIX: The lock screen content scrolls.

## FR55 [minor] [fixed] §4 SmtpClient.quit
PROBLEM: QUIT waited up to 60 s for 221, before the send was recorded.
FIX: QUIT waits 5 s, as IMAP LOGOUT (`SmtpClientTest`).

## FR56 [minor] [fixed] §7.5 Sender.failInterrupted
PROBLEM: A failed start-up recovery was marked as done, so drafts stayed in SENDING until the next process.
FIX: It is marked as done only after its transaction commits.

## FR57 [minor] [fixed] §9 Notifier.postNew
PROBLEM: A new-mail post that read the account before its removal could show the notifications again after the removal.
FIX: The post checks the account again under the notifier lock.

## FR58 [minor] [fixed] §9 Notifier start
PROBLEM: Notifications that a process restored were checked against the database only when content was hidden, so a removed account's mail could stay.
FIX: At start, each restored account gets one silent update.

## FR59 [minor] [fixed] §11 RemoteFetcher.Budget
PROBLEM: After the 20 MB budget was spent, each image still opened a connection and sent a request.
FIX: No request starts when the budget is spent (`HostRulesTest`).

## FR60 [minor] [fixed] §7.1 AccountSession.cycle
PROBLEM: A cycle that failed during the full sweep lost the foreground or refresh request for that sweep.
FIX: A sweep stays due until it runs to its end.

## FR61 [minor] [fixed] §7.7 AccountSession.runRequests
PROBLEM: A cancel just after a server search left the queue did not close the connection, so the search still ran.
FIX: The request records its connection before the cancel check.

## FR62 [minor] [fixed] §8.3 AccountSession.connect
PROBLEM: When the IDLE setting update failed after login, the logged-in connection stayed open.
FIX: The update is inside the block that closes the client on a failure.

## FR63 [minor] [fixed] MailboxScreen draft open
PROBLEM: A server draft that was ready after the user opened another screen opened Compose over it, or when the user came back.
FIX: See FR17 (`NavigatorTest`).

## FR64 [minor] [fixed] MailboxScreen search
PROBLEM: A new search query kept the scroll position of the old results.
FIX: The list goes to the top when the shown view changes.

## FR65 [minor] [fixed] MessageRow bidi
PROBLEM: The snippet, and the recipient names and subject of a local draft, showed bidi controls of the sender as they are.
FIX: `revealBidi` and `revealName`, as for the subject and the sender.

## Not changed in the second review
- Intentional and documented: SMTPUTF8 local part, MHTML as `message/rfc822`, a 3xx unsubscribe reply, a link text that names the real site, the expunge in Trash and Spam, the fallback move that can copy twice.
- No real effect: the IMAP reader value count (bounded by the line limit), a denied background start, a blocked or missed network callback, CSS comments in the pixel check, the attachment prune race.
- A redesign is necessary: the process-death cases of shares, attachments and fresh drafts (FR47), the attachment save after process death, the OAuth result after process death, Undo across folders (FR16), cursor paging, selection pruning, a session during account removal.
- The fix is worse than the problem, or a server must break the RFC: an incomplete FETCH, UIDVALIDITY 0, an unbounded LIST, BYE "expired", a request queued when the worker stops.
- Small gain: the body size scan, the Sent copy build (FR6), the CID scan, a long attachment name, the image request count, the Date header parse, the COPYUID split, no-snippet ids, binder reads at push start (FR49), the Starred index (FR46), a lost refresh kick, a server search in the debounce, a live region on banners.
- DNS to a private address: no small safe fix. Only HTTPS on port 443 with the system certificate check is allowed, and Android 17 blocks LAN connections. A socket wrapper breaks users behind a proxy.
- COMPRESS over TLS: theoretical. The fix removes compression.

## Third review (after 0.2.15)
Lens: a report from an external tool with about 100 findings in six areas (push latency, battery, protocol and sync, database, privacy and security, UI). The report gave 10 findings as critical and 25 as high. Each finding was checked against the code, the tests and the decisions in `docs/review` and DESIGN.md. No finding is critical. The fixes of 0.2.16 are FR66 to FR80; the other findings are refuted, decided before, or wait for a device test. The SQL claims were measured on a synthetic database of 100,000 messages (estimates from a Mac). A second reviewer then checked the complete change and found no critical defect; its findings are in FR68, FR70, FR72 and FR73. JVM unit tests, lint, the instrumented tests on an emulator, the debug build and the release build pass. On the owner's phone with 0.2.15 (Android 17, a VPN, battery exemption on), push of a Riseup account was measured: 6 test mails, each with a notification in 4 to 7 s, awake, in forced Doze and in real Doze on battery (estimates from one evening). 0.2.16 itself was not tested on a device.

## FR66 [minor] [fixed] §8.3 AccountSession.nextDueAt
PROBLEM: An account that polls got no alarm when its poll time was already over, for example after the user made the poll interval shorter. It polled again only at the next wake from another source (app open, network change, another account).
FIX: `DueTimes.pollAt`: a poll time that is over gets a wake in 1 s. That wake requests the poll, so the alarm does not repeat (`SmallRulesTest` for the time; the chain through the session was checked by reading, it has no JVM harness).

## FR67 [minor] [fixed] §5 FolderDao.observeUnifiedUnread
PROBLEM: The All inboxes unread count made a list of all inbox memberships at each read. The cost followed the size of the inboxes (about 10 ms for 34,000 inbox rows, estimate).
FIX: EXISTS for each row of the partial index `message_unread` (about 0.9 ms, estimate). The plan is checked in `MessageDaoTest`.

## FR68 [minor] [fixed] §11.4 Psl.domainsIn, AttachmentSafety.check
PROBLEM: A character that does not show (soft hyphen, zero-width joiner, variation selector) or a dot of another script hid a domain from the checks: the name "paypal<U+00AD>.com" from another domain got no warning, the same for link text, and "invoice.apk<U+200B>" was not a dangerous extension.
FIX: `withoutInvisible` removes these characters for the checks only; the dots U+2024 and U+FF0E count as dots (not U+3002: it ends a sentence in Chinese and Japanese text). The name check gets the name as the screen shows it (`revealName`), so a mark that shows as U+FFFD still splits a name (`SenderCheckTest`, `LinkCleanerTest`, `AttachmentSafetyTest`, and `InvisibleTextDeviceTest` for the regex engine of Android).

## FR69 [minor] [fixed] §11.4 HeaderParser
PROBLEM: A `From` with two addresses showed the first one, and took `dmarc=pass` as it was. A pass for the domain of the second address could make the first one look verified. The behaviour of Gmail for such mail was not checked.
FIX: With more than one From address a pass is `UNKNOWN`. A fail stays a fail (`HeaderParserTest`). Rows stored before 0.2.16 keep their value.

## FR70 [minor] [fixed] MessageViewModel.save
PROBLEM: With two attachment downloads for "Save", the second one could end while the picker of the first was open. Its bytes then went into the first file, and the second file was lost.
FIX: The save event carries its file, and the pending file is set when its picker opens. A save that comes while a picker is open waits for that result: one picker at a time.

## FR71 [minor] [fixed] §7.5 Sender, Drafts.upload
PROBLEM: The Sent copy was built a second time also without Bcc, where it is the same message (see FR6). An OutOfMemoryError in the build of a draft upload was not an op failure: the op stayed queued and each cycle failed on it.
FIX: Without Bcc the copy is the wire message (`MessageBuilderTest` shows that the two builds are equal for a message without attachments; `Sender` itself has no JVM test). The upload refuses with the "too large" text, as FR5.

## FR72 [minor] [fixed] §8.3 AccountSession IDLE start
PROBLEM: The wake lock was released before the server's `+`. A path that died in that moment was found only after the read timeout, which does not count while the CPU sleeps.
FIX: The lock stays until IDLE has started (65 s at most, a little longer than the read timeout); the first read after `+` releases it. No JVM test: the session has no harness.

## FR73 [minor] [fixed] AccountSession.fail, scheduleSoonWork
PROBLEM: A reconnect that was asked for stayed set when the connection failed first, so the new connection logged out at once. A timer for work that an Undo removed kept the wake lock for up to 61 s.
FIX: `fail` clears the flag. `scheduleSoonWork` cancels the old timer first, and the end of a timer signals the loop, so that a loop that waits releases the lock.

## FR74 [minor] [fixed] Settings
PROBLEM: 13 switches and choices of Settings started with a fixed value and changed to the stored value after the first read. With default settings, "Hide notification content" moved at each open.
FIX: They start with the stored value, as the other groups.

## FR75 [minor] [fixed] accessibility and names
PROBLEM: The label, name and signature dialogs had a text field without a name. Drawer entries that are not views (More, Settings, Drafts) said "Not selected". The attachments title of a message was not a heading. The identity dialog did not scroll. An attachment name in Compose showed bidi controls of the sender as they are.
FIX: The field takes the dialog title as its name; only the open view has a selected state; the title is a heading; the dialog scrolls; `revealBidi` as in the message view. No TalkBack test was made.

## FR76 [minor] [fixed] MailboxScreen rows
PROBLEM: The open callback of the rows read the row infos, so it was new for each list change and every visible row composed again.
FIX: The row gives its id and draft state to a callback that does not change.

## FR77 [minor] [fixed] §11.4 one-click unsubscribe
PROBLEM: The confirmation of a one-click unsubscribe did not name the server that gets the request. The address in `List-Unsubscribe` can be on another host than the sender.
FIX: The text names the host ("Plico asks the server lists.example.org to remove your address from this list."). No warning when the host is not the sender's: most newsletters use the host of a mail service (`MessageModelsTest`).

## FR78 [minor] [fixed] §7.7 Search on other servers
PROBLEM: A server search with two words was one `TEXT` key, so the server found only mail with that exact text. The local search finds mail with every word.
FIX: One `TEXT` key for each word, at most 8 (`SearchTest`). Gmail keeps `X-GM-RAW`.

## FR79 [minor] [fixed] Ops.allMailUids
PROBLEM: The search by X-GM-MSGID wrote the id as a signed number, but the reader takes it as unsigned. No id of today has bit 63 set, so this had no effect.
FIX: The id is written unsigned.

## FR80 [minor] [fixed] §9 GmailSync.filterCategories
PROBLEM: The filter searched the new mail for the categories that notify, 1 to 2 s after the mail came, and made all other mail silent for good. A mail that the Gmail search index did not know yet was then silent too. The delay of the index was not measured; the owner reported missing notifications.
FIX: The search is for the categories that are off, and only its hits are silent. With a late index the result is a notification too many, not one too few. The search text has the same form as before (`GmailSyncDeviceTest`). Not tested on Gmail: LIVE-TESTS G2.

## Not changed in the third review
- Refuted against the code: the scroll-to-top call in composition (it is the keep-at-top API, and the comment gives the reason), `m.id IN ()` in search (the present plan is faster for the short prefixes of typing: 37 ms against 57 ms for a 2-character prefix, estimate), the callbacks of a network that is not the default one, `Grants.reliable`, `CHARSET` on IMAP4rev2, `SELECT (CONDSTORE)`, the 60 s wake-lock race of `timers`, three binder calls for each alarm, statement reuse, the FTS merge, missing insets of Scaffold and the top bars, the per-row coroutines.
- Decided before, and still valid: coalescing of keepalives and polls across accounts (PB13, pinned by `CoalescingTest`), the 24 h interval lock (PB11), the 1 s debounce (PB15), DONE in 20 s, no QRESYNC (PS28), `body_days` as a prefetch window with no pruning, Authentication-Results for Gmail only (PS4), the app lock scope, account discovery, the swipe from Recents (PB6), small folders in a large database (PLICO-PERF-003), FR9, FR46, FR48, FR50.
- For a device or a live server first: a connect that cannot be stopped, the capped restart of the push service, `prefix=` for FTS (search of 2 characters 34 ms to 1.5 ms, but twice the index size, estimates), the non-CONDSTORE flag range after a server search (with FR9), the keepalive gaps of another network, contact suggestions with a hardware keyboard, the reply bar and a corner cutout, the TalkBack order of the recipient fields, `onTrimMemory`.
- Small gain, or each form is slower for some data: `needingBodies` with a planner hint (faster for a large folder, slower for a small folder in a large database; both under about 15 ms, estimate), transaction batching of the folder list, LIST merges, reader allocations.
- A redesign is necessary: streaming of outgoing MIME (the largest gain in memory for a send with large attachments), sends outside the IMAP loop, a native view for plain text (see FR48), a lock that a renewal cannot shorten.
- Product decisions for the owner: a longer tracker list and more tracking parameters, `prefix=` for FTS.
- A fix with a cost of its own: a longer wait between failed starts of the push service (push comes back later after a refused start), and `onTrimMemory` for the logo cache (the logos load again at each return to the app).

