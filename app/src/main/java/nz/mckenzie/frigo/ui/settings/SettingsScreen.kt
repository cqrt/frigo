package nz.mckenzie.frigo.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nz.mckenzie.frigo.BuildConfig
import nz.mckenzie.frigo.R
import nz.mckenzie.frigo.data.Camera
import nz.mckenzie.frigo.data.CameraSwitchPage
import nz.mckenzie.frigo.data.FrigoRepository
import nz.mckenzie.frigo.data.LastSave
import nz.mckenzie.frigo.data.Language
import nz.mckenzie.frigo.data.ServerPrefs
import nz.mckenzie.frigo.data.SettingsBackup
import nz.mckenzie.frigo.data.SettingsFile
import nz.mckenzie.frigo.data.Update
import nz.mckenzie.frigo.data.UpdateWatch
import nz.mckenzie.frigo.data.askToInstallApps
import nz.mckenzie.frigo.data.canInstallApps
import nz.mckenzie.frigo.data.cameraState
import nz.mckenzie.frigo.data.installUpdate
import nz.mckenzie.frigo.ui.FrigoIcons
import nz.mckenzie.frigo.ui.friendlyMessage
import nz.mckenzie.frigo.ui.lock.rememberAskForLock
import nz.mckenzie.frigo.ui.lock.rememberLockAvailable
import nz.mckenzie.frigo.ui.login.Field
import nz.mckenzie.frigo.ui.openBatterySettings
import nz.mckenzie.frigo.ui.relativeTime
import nz.mckenzie.frigo.ui.components.CardDivider
import nz.mckenzie.frigo.ui.components.Group
import nz.mckenzie.frigo.ui.components.Item
import nz.mckenzie.frigo.ui.components.Note
import nz.mckenzie.frigo.ui.components.OpenMark
import nz.mckenzie.frigo.ui.components.attention
import nz.mckenzie.frigo.ui.theme.ThemeMode
import java.io.File
import java.io.IOException
import kotlin.math.abs

/**
 * The page is a stack of groups: a small heading, and a card under it holding
 * the rows. Every group is one thing you came here to change.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    repository: FrigoRepository,
    updates: UpdateWatch,
    baseUrl: String,
    modifier: Modifier = Modifier,
    onOpenCamera: (String) -> Unit = {},
    onOpenAlerts: () -> Unit = {},
    onOpenAi: () -> Unit = {},
    onOpenAlertObjects: () -> Unit = {},
    onOpenAlertPeople: () -> Unit = {},
    onOpenQuiet: () -> Unit = {},
    onOpenLanguage: () -> Unit = {},
    onOpenSystem: () -> Unit = {},
    onOpenLogs: () -> Unit = {},
    onOpenHomeAssistant: () -> Unit = {},
    onAddServer: () -> Unit = {},
    onLinkTv: () -> Unit = {},
    onOpenPrivacy: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val alerts by repository.alerts.collectAsStateWithLifecycle()
    val rules by repository.alertRules.collectAsStateWithLifecycle()
    val quiet by repository.quietTimes.collectAsStateWithLifecycle()
    val objects by repository.alertObjects.collectAsStateWithLifecycle()
    val people by repository.alertPeople.collectAsStateWithLifecycle()
    val servers by repository.servers.collectAsStateWithLifecycle()
    val admin by repository.admin.collectAsStateWithLifecycle()
    val liveTiles by repository.liveTiles.collectAsStateWithLifecycle(initialValue = false)
    val theme by repository.theme.collectAsStateWithLifecycle(
        initialValue = ThemeMode.System.ordinal,
    )
    val lockOn by repository.lock.collectAsStateWithLifecycle()
    // The other box in the house, which the floodlight row names.
    val homeAssistant by repository.homeAssistant.collectAsStateWithLifecycle()
    // What this server has, so a row for something it doesn't is not drawn.
    val capabilities by repository.capabilities.collectAsStateWithLifecycle()

    // Whether the server has a model that can describe a picture. A server without
    // one has nothing behind AI descriptions, so the row is not drawn: an empty
    // promise is worse than no row.
    var aiReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        aiReady = runCatching { repository.aiSetup().ready }.getOrDefault(false)
    }

    // Whether this phone can ask for anything, and the prompt itself. The switch
    // only moves once the phone has said who is holding it, so nobody switches on
    // a lock they have no way through.
    var lockProblem by remember { mutableStateOf(false) }
    val canLock = rememberLockAvailable()
    val askForLock = rememberAskForLock {
        lockProblem = false
        scope.launch { repository.setLock(true) }
    }

    var cameras by remember { mutableStateOf<List<Camera>>(emptyList()) }
    var switches by remember { mutableStateOf<CameraSwitchPage?>(null) }
    var blocked by remember { mutableStateOf(false) }
    // The server couldn't be asked, so the list below is nothing rather than empty.
    var offline by remember { mutableStateOf(false) }

    // This phone's own list of the cameras: which ones it leaves out, what it calls
    // them, and their order. Collected, so a switch here lands on the row at once.
    val list by repository.cameraList.collectAsStateWithLifecycle()
    // The rows as drawn: named, in this phone's order, the ones it turned off still
    // in. While a row is held it is this copy that shuffles, and the order is written
    // when the finger comes up.
    var rows by remember { mutableStateOf<List<Camera>>(emptyList()) }
    var held by remember { mutableStateOf<String?>(null) }
    var drift by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableStateMapOf<String, Float>() }

    LaunchedEffect(cameras, list) {
        if (held == null) rows = list.all(cameras)
    }

    LaunchedEffect(Unit) {
        // One trip answers both: the cameras to list, and what each camera has
        // switched off.
        runCatching { repository.cameraSwitchPage() }
            .onSuccess { page ->
                switches = page
                cameras = page.cameras
            }
            .onFailure {
                offline = true
                runCatching { repository.cameras() }.onSuccess { cameras = it }
            }
    }

    fun save(next: ServerPrefs.Alerts) {
        scope.launch { repository.setAlerts(next) }
    }

    val askPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        blocked = !granted
        if (granted) save(alerts.copy(on = true))
    }

    // What GitHub says about the newest Frigo, kept by the app rather than by this
    // page: the tab draws its dot from the same answer. Opening Settings clears that
    // dot, so this page marks what it found as seen.
    var release by remember { mutableStateOf<Update?>(null) }
    var fetching by remember { mutableStateOf(false) }
    var percent by remember { mutableIntStateOf(0) }
    var ready by remember { mutableStateOf<File?>(null) }
    var needsPermission by remember { mutableStateOf(false) }
    var lookProblem by remember { mutableStateOf<String?>(null) }
    val looking by updates.looking.collectAsStateWithLifecycle()
    val answered by updates.answered.collectAsStateWithLifecycle()

    fun look() {
        scope.launch {
            lookProblem = null
            runCatching { updates.look() }
                .onFailure {
                    lookProblem = context.getString(R.string.settings_couldnt_reach_github)
                }
        }
    }

    fun fetch(wanted: Update) {
        scope.launch {
            fetching = true
            percent = 0
            runCatching {
                updates.download(wanted) { got, total ->
                    percent = if (total > 0) (got * 100 / total).toInt() else 0
                }
            }
                .onSuccess { ready = it }
                .onFailure {
                    lookProblem = context.getString(R.string.settings_couldnt_fetch)
                }
            fetching = false
        }
    }

    // The page starts on the answer the app already has, which is usually there before
    // this screen opens. A file fetched on an earlier visit is still on the phone, so
    // it is offered again rather than fetched again.
    LaunchedEffect(Unit) {
        updates.load()
        release = updates.release.value
        ready = updates.release.value
            ?.takeIf { it.isNewerThan(BuildConfig.VERSION_NAME) }
            ?.let { updates.downloaded(it.version) }
        // Opening this page is seeing the update, so the dot goes.
        updates.markSeen()
        // A phone that has never been asked gets its first answer here, rather than
        // sitting empty because the launch check had no signal. If one is already in
        // flight, that one is the answer.
        if (!updates.answered.value && !updates.looking.value) updates.look()

        updates.release.collect { found ->
            release = found
            ready = found
                ?.takeIf { it.isNewerThan(BuildConfig.VERSION_NAME) }
                ?.let { updates.downloaded(it.version) }
            // A release that arrives while you are on this page is one you are
            // watching arrive, so it must not put a dot on the tab under it.
            updates.markSeen()
        }
    }

    fun install(apk: File) {
        // Android keeps this switch itself, and nothing in the app can grant it.
        if (!canInstallApps(context)) {
            needsPermission = true
            askToInstallApps(context)
            return
        }
        needsPermission = false
        runCatching { installUpdate(context, apk) }
            .onFailure { lookProblem = context.getString(R.string.settings_no_installer) }
    }

    // Android keeps the switch itself, so the note about it goes away by itself once
    // the switch has been turned on and you come back.
    LifecycleResumeEffect(Unit) {
        if (needsPermission && canInstallApps(context)) needsPermission = false
        onPauseOrDispose { }
    }

    // The backup group's own answers: where the last file went, what came of the
    // last save or restore, and the file waiting on a yes or no.
    var lastSave by remember { mutableStateOf(LastSave()) }
    var backupProblem by remember { mutableStateOf<String?>(null) }
    var backupDone by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingRestore by remember { mutableStateOf<SettingsBackup?>(null) }

    // The one question Stay signed in asks: the password, which the phone cannot
    // know, and what came of the last try.
    var stayOn by remember { mutableStateOf(false) }
    var stayPassword by remember { mutableStateOf("") }
    var stayShown by remember { mutableStateOf(false) }
    var stayBusy by remember { mutableStateOf(false) }
    var stayProblem by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { lastSave = repository.lastSave() }

    // Saving asks where first, the same way saving a clip does: nothing is written
    // until the phone has a place to write it.
    val savePlace = remember { ActivityResultContracts.CreateDocument(SettingsFile.Mime) }
    val chooseSavePlace = rememberLauncherForActivityResult(savePlace) { place ->
        if (place == null) return@rememberLauncherForActivityResult
        backupProblem = null
        backupDone = null
        scope.launch {
            runCatching {
                val name = displayName(context, place) ?: SettingsFile.suggestedName()
                val file = repository.backup()
                withContext(Dispatchers.IO) {
                    writeBackup(context, SettingsFile.write(file), place)
                }
                name
            }
                .onSuccess { kept ->
                    repository.noteSaved(kept)
                    lastSave = repository.lastSave()
                }
                .onFailure {
                    backupProblem = context.getString(R.string.backup_couldnt_save)
                }
        }
    }

    // A file is read as soon as it is picked, and nothing on the phone changes until
    // the question under it is answered.
    val openPlace = remember { ActivityResultContracts.OpenDocument() }
    val chooseOpenPlace = rememberLauncherForActivityResult(openPlace) { place ->
        if (place == null) return@rememberLauncherForActivityResult
        backupProblem = null
        backupDone = null
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { readBackup(context, place) }.getOrNull()
            }
            val file = text?.let { SettingsFile.read(it) }
            when {
                text == null -> backupProblem = context.getString(R.string.backup_couldnt_read)
                file == null -> backupProblem = context.getString(R.string.backup_not_frigo)
                else -> pendingRestore = file
            }
        }
    }

    Column(modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.settings_title)) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Adding a server and moving the phone to another one are an admin's.
            // A phone that is shared should stay on the box it was set to, so the
            // list still shows every server it holds but only the one in use is
            // ticked, and only an admin can leave it. The role is the one the app
            // keeps for the account on this server; no answer yet reads as not an
            // admin, so the rows stay hidden until there is one.
            val canManage = admin == true
            Group(stringResource(R.string.settings_servers)) {
                servers.forEachIndexed { index, server ->
                    if (index > 0) CardDivider()
                    val here = server.baseUrl == baseUrl
                    val switchable = !here && canManage
                    Item(
                        icon = FrigoIcons.Server,
                        title = server.baseUrl.shortName(),
                        // A server with sign-in turned off has no account to name,
                        // so the row says that rather than showing a blank.
                        value = server.username.ifBlank {
                            stringResource(R.string.settings_no_sign_in)
                        },
                        // The one you are on is not a tap, and neither is one you
                        // are not allowed to move to.
                        onClick = if (switchable) {
                            { scope.launch { repository.switchTo(server.baseUrl) } }
                        } else {
                            null
                        },
                        trailing = {
                            when {
                                here -> Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = stringResource(R.string.settings_signed_in),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                // A mark that opens nothing is a lie, so a row
                                // nobody may move to carries none.
                                switchable -> OpenMark()
                            }
                        },
                    )
                }

                if (servers.isNotEmpty()) CardDivider()

                // The password this phone keeps is what signs it back in when the
                // session runs out, so the row says what you get from it rather
                // than what is stored. A server with no sign-in has no session and
                // no password, so the row has nothing to offer and isn't shown.
                val here = servers.firstOrNull { it.baseUrl == baseUrl }
                if (here?.username?.isNotBlank() != false) {
                    val keptOn = here?.password != null
                    Item(
                        icon = FrigoIcons.Key,
                        title = stringResource(R.string.settings_stay_signed_in),
                        supporting = stringResource(
                            if (keptOn) {
                                R.string.settings_stay_signed_in_supporting
                            } else {
                                R.string.settings_stay_signed_in_off
                            },
                        ),
                        trailing = {
                            Switch(
                                checked = keptOn,
                                onCheckedChange = { on ->
                                    if (!on) {
                                        scope.launch { repository.setKeepSignedIn(false) }
                                        return@Switch
                                    }
                                    // Keeping it needs the password, which the phone
                                    // cannot know, so it is asked for once.
                                    stayPassword = ""
                                    stayShown = false
                                    stayProblem = null
                                    stayOn = true
                                },
                            )
                        },
                    )

                    CardDivider()
                }

                Item(
                    icon = FrigoIcons.Television,
                    title = stringResource(R.string.link_tv_title),
                    supporting = stringResource(R.string.link_tv_supporting),
                    onClick = onLinkTv,
                )

                CardDivider()

                if (canManage) {
                    Item(
                        icon = Icons.Filled.Add,
                        title = stringResource(R.string.settings_add_server),
                        onClick = onAddServer,
                    )

                    CardDivider()
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = { scope.launch { repository.signOut() } }) {
                        Text(
                            if (servers.size > 1) {
                                stringResource(R.string.settings_sign_out_this)
                            } else {
                                stringResource(R.string.settings_sign_out)
                            },
                        )
                    }
                }
            }

            // What belongs to the server rather than to this phone: the lists it
            // makes an alert from, how it describes one, and how the box is doing.
            // Only an admin changes any of it, so the card is not there for anyone
            // else. It sits under the servers it belongs to.
            if (admin == true) {
                Group(stringResource(R.string.settings_frigate)) {
                    // A row for a page the server has no answers for is a promise
                    // it can't keep, so only what exists is drawn.
                    var rows = 0
                    if (capabilities.reviews && capabilities.configSet) {
                        rows++
                        Item(
                            icon = FrigoIcons.Tune,
                            title = stringResource(R.string.settings_alerts_and_detections),
                            supporting = stringResource(R.string.settings_alerts_supporting),
                            onClick = onOpenAlerts,
                            trailing = { OpenMark() },
                        )
                    }

                    if (capabilities.genai && aiReady) {
                        if (rows++ > 0) CardDivider()
                        Item(
                            icon = FrigoIcons.Sparkle,
                            title = stringResource(R.string.settings_ai),
                            supporting = stringResource(R.string.settings_ai_supporting),
                            onClick = onOpenAi,
                            trailing = { OpenMark() },
                        )
                    }

                    if (rows++ > 0) CardDivider()
                    Item(
                        icon = FrigoIcons.Gauge,
                        title = stringResource(R.string.settings_system),
                        supporting = stringResource(R.string.settings_system_supporting),
                        onClick = onOpenSystem,
                        trailing = { OpenMark() },
                    )

                    CardDivider()

                    // No supporting line: the row is the title and the chevron.
                    Item(
                        icon = FrigoIcons.Lines,
                        title = stringResource(R.string.settings_logs),
                        onClick = onOpenLogs,
                        trailing = { OpenMark() },
                    )

                    // The one line that says why something is missing, rather than
                    // leaving a gap that looks like a fault.
                    if (capabilities.limited) {
                        Note(text = stringResource(R.string.settings_server_limited))
                    }
                }
            }

            Group(stringResource(R.string.settings_notifications)) {
                Item(
                    icon = FrigoIcons.Bell,
                    title = stringResource(R.string.action_enable),
                    supporting = stringResource(R.string.settings_notifications_supporting),
                    trailing = {
                        Switch(
                            checked = alerts.on,
                            onCheckedChange = { wanted ->
                                blocked = false
                                if (!wanted) {
                                    save(alerts.copy(on = false))
                                    return@Switch
                                }
                                val needsPermission =
                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS,
                                        ) != PackageManager.PERMISSION_GRANTED
                                if (needsPermission) {
                                    askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    save(alerts.copy(on = true))
                                }
                            },
                        )
                    },
                )

                if (blocked) {
                    Note(
                        text = stringResource(R.string.settings_notifications_blocked),
                        colour = MaterialTheme.colorScheme.error,
                    )
                }

                CardDivider()

                // With alerts off this phone sends nothing, so the rows below have
                // nothing to work on. They stay where they are, read quietly, and
                // wait for the switch above.
                val sending = alerts.on
                Column(Modifier.alpha(if (sending) 1f else 0.38f)) {
                    // A server set up with detections alone sends no alert at all, so
                    // without this it would never notify however the phone is set. Off
                    // until you ask, so the server's own alerts stay in charge.
                    Item(
                        icon = FrigoIcons.Motion,
                        title = stringResource(R.string.settings_detections),
                        supporting = stringResource(R.string.settings_detections_supporting),
                        trailing = {
                            Switch(
                                checked = alerts.detections,
                                onCheckedChange = if (sending) {
                                    { on -> save(alerts.copy(detections = on)) }
                                } else {
                                    null
                                },
                            )
                        },
                    )

                    CardDivider()

                    Item(
                        icon = FrigoIcons.Tag,
                        title = stringResource(R.string.alert_objects_title),
                        supporting = objects.said(),
                        onClick = if (sending) onOpenAlertObjects else null,
                        trailing = { OpenMark() },
                    )

                    CardDivider()

                    // The list for the person rather than the object: Frigate names a
                    // face on the alert, and this phone can stay quiet about that name.
                    // A server that has learned no names has nothing to offer here.
                    if (capabilities.subLabels) {
                        Item(
                            icon = FrigoIcons.Person,
                            title = stringResource(R.string.alert_people_title),
                            supporting = people.said(),
                            onClick = if (sending) onOpenAlertPeople else null,
                            trailing = { OpenMark() },
                        )

                        CardDivider()
                    }

                    // Quiet without saying why would look broken. Every camera off on
                    // the server is the one thing that can silence all of them.
                    if (rules.cameras.values.none { it.notify }) {
                        Note(
                            text = stringResource(R.string.settings_all_cameras_off),
                            colour = MaterialTheme.colorScheme.error,
                        )
                    }

                    CardDivider()

                    Item(
                        icon = FrigoIcons.Quiet,
                        title = stringResource(R.string.settings_quiet_times),
                        supporting = quiet.said(context, System.currentTimeMillis()),
                        onClick = if (sending) onOpenQuiet else null,
                        trailing = { OpenMark() },
                    )

                    CardDivider()

                    Note(text = stringResource(R.string.settings_battery_note))

                    TextButton(
                        onClick = { context.openBatterySettings() },
                        enabled = sending,
                        modifier = Modifier.padding(start = 8.dp, bottom = 6.dp),
                    ) {
                        Text(stringResource(R.string.settings_battery_settings))
                    }
                }
            }

            Group(stringResource(R.string.settings_live_view)) {
                Item(
                    icon = Icons.Filled.PlayArrow,
                    title = stringResource(R.string.action_enable),
                    supporting = stringResource(R.string.settings_live_supporting),
                    trailing = {
                        Switch(
                            checked = liveTiles,
                            onCheckedChange = { on ->
                                scope.launch { repository.setLiveTiles(on) }
                            },
                        )
                    },
                )
            }

            // A camera's light is an entity in Home Assistant, which is another box
            // in the house rather than part of the server. It sits with the phone's
            // own settings for that reason, and the token it needs is asked for once.
            Group(stringResource(R.string.settings_floodlights)) {
                Item(
                    icon = FrigoIcons.Floodlight,
                    title = stringResource(R.string.settings_home_assistant),
                    value = homeAssistant?.address?.shortName()
                        ?: stringResource(R.string.settings_home_assistant_off),
                    onClick = onOpenHomeAssistant,
                    trailing = { OpenMark() },
                )

                // One box per phone, however many servers are in the app, so the
                // card says whose it is rather than leaving it to be guessed.
                Note(text = stringResource(R.string.settings_home_assistant_note))
            }

            // The server's cameras, one line each. Nothing about this device sits
            // beside them: a line is the way into what that camera does.
            Group(stringResource(R.string.settings_camera_config)) {
                val stale = switches?.readAt
                when {
                    stale != null -> Note(
                        stringResource(
                            R.string.settings_cameras_stale,
                            relativeTime(stale).lowercase(),
                        ),
                    )

                    offline -> Note(stringResource(R.string.settings_cameras_offline))
                    cameras.isEmpty() -> Note(stringResource(R.string.settings_no_cameras))
                }
                rows.forEachIndexed { index, camera ->
                    if (index > 0) CardDivider()
                    val state = switches?.cameraState(context, camera.name)
                    Item(
                        icon = FrigoIcons.Camera,
                        title = camera.title,
                        supporting = state?.said,
                        colour = if (state?.somethingOff == true) attention() else null,
                        onClick = { onOpenCamera(camera.name) },
                        trailing = { OpenMark() },
                    )
                }
            }

            // This device's own list: which of those cameras it shows, and the order
            // it shows them in. A camera turned off here keeps recording on the
            // server, so it stays on both lists with its name read quietly.
            if (rows.isNotEmpty()) {
                Group(stringResource(R.string.settings_device)) {
                    rows.forEachIndexed { index, camera ->
                        if (index > 0) CardDivider()
                        // Keyed by the camera rather than by its place in the list: a row
                        // that changes places mid-drag keeps its composition, and with it
                        // the gesture the finger is making.
                        key(camera.name) {
                            val dragging = held == camera.name
                            CameraRow(
                                title = camera.title,
                                hidden = list.hides(camera.name),
                                dragging = dragging,
                                onShow = { on ->
                                    scope.launch { repository.setCameraShown(camera.name, on) }
                                },
                                onMeasured = { heights[camera.name] = it },
                                drag = Modifier.cameraDrag(
                                    camera = camera.name,
                                    offset = { if (held == camera.name) drift else 0f },
                                    rows = { rows },
                                    heightOf = { heights[it] ?: 0f },
                                    onHold = { held = it },
                                    onDrift = { drift = it },
                                    onShuffle = { rows = it },
                                    onAbandon = { rows = list.all(cameras) },
                                    onDrop = { moved, to ->
                                        // Read as the drop happens, not as the row was built:
                                        // the cameras arrive after the first look at this page.
                                        val before = list.all(cameras).map { it.name }
                                        if (before.indexOf(moved) != to) {
                                            scope.launch { repository.moveCamera(moved, to, before) }
                                        }
                                    },
                                ),
                            )
                        }
                    }
                }
            }

            // The phone's own lock, above the colours because both are about this
            // phone rather than about the server it is looking at.
            Group(stringResource(R.string.settings_privacy)) {
                Item(
                    icon = FrigoIcons.Lock,
                    title = stringResource(R.string.settings_lock),
                    supporting = stringResource(R.string.settings_lock_supporting),
                    trailing = {
                        Switch(
                            checked = lockOn == true,
                            onCheckedChange = { on ->
                                lockProblem = false
                                when {
                                    // Off never asks: you are already inside, which
                                    // means you already got through it.
                                    !on -> scope.launch { repository.setLock(false) }
                                    !canLock -> lockProblem = true
                                    else -> askForLock()
                                }
                            },
                        )
                    },
                )

                if (lockProblem) {
                    Note(
                        text = stringResource(R.string.settings_lock_no_screen_lock),
                        colour = MaterialTheme.colorScheme.error,
                    )
                }

                // Turned on, and the screen lock taken off since. The cover opens
                // on a tap, and this is the line that says why.
                if (lockOn == true && !canLock) {
                    Note(
                        text = stringResource(R.string.settings_lock_gone),
                        colour = MaterialTheme.colorScheme.error,
                    )
                }
            }

            Group(stringResource(R.string.settings_appearance)) {
                Column(Modifier.padding(16.dp)) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = theme == mode.ordinal,
                                onClick = { scope.launch { repository.setTheme(mode.ordinal) } },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = ThemeMode.entries.size,
                                ),
                            ) {
                                Text(mode.label())
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.settings_appearance_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp, start = 4.dp),
                    )
                }

                CardDivider()

                // The language sits with the colours: both are about how the app
                // looks to you rather than about the server it is looking at.
                Item(
                    icon = FrigoIcons.Globe,
                    title = stringResource(R.string.settings_language),
                    value = Language.current().let { picked ->
                        if (picked == Language.System) {
                            stringResource(R.string.language_follow_phone)
                        } else {
                            picked.ownName
                        }
                    },
                    onClick = onOpenLanguage,
                    trailing = { OpenMark() },
                )
            }

            Group(stringResource(R.string.settings_updates)) {
                // Worked out before the branches below, so each of them is one value
                // the screen can hold on to rather than something that can change
                // under it.
                val newer = release?.takeIf { it.isNewerThan(BuildConfig.VERSION_NAME) }
                val apk = ready

                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_version_here, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.bodyLarge,
                    )

                    when {
                        fetching -> Text(
                            text = stringResource(R.string.settings_downloading, percent),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        newer != null && apk != null -> {
                            Text(
                                text = stringResource(
                                    R.string.settings_ready_to_install,
                                    newer.version,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = { install(apk) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.settings_install))
                            }
                        }

                        newer != null -> {
                            Text(
                                text = stringResource(R.string.settings_is_out, newer.version),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = { fetch(newer) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.settings_download))
                            }
                            if (newer.page.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(newer.page))
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    },
                                    modifier = Modifier.padding(start = 0.dp),
                                ) {
                                    Text(stringResource(R.string.settings_whats_new))
                                }
                            }
                        }

                        looking -> Text(
                            text = stringResource(R.string.settings_looking),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        else -> if (answered) Text(
                            text = stringResource(R.string.settings_newest),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    // Said on its own line rather than in place of the version, so a
                    // look that failed once does not hide a download already here.
                    if (lookProblem != null) {
                        Text(
                            text = lookProblem.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    if (needsPermission) {
                        Text(
                            text = stringResource(R.string.settings_install_permission),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    if (!looking && !fetching && (newer == null || apk != null)) {
                        TextButton(
                            onClick = { look() },
                            modifier = Modifier.padding(start = 0.dp),
                        ) {
                            Text(stringResource(R.string.settings_check_again))
                        }
                    }
                }
            }

            // Your settings as one file: the phone's own answers rather than the
            // server's, so they can be put back on the next phone.
            Group(stringResource(R.string.settings_backup)) {
                Item(
                    icon = FrigoIcons.Save,
                    title = stringResource(R.string.backup_save),
                    supporting = if (lastSave.any) {
                        context.getString(
                            R.string.backup_saved_to,
                            relativeTime(lastSave.at).lowercase(),
                            lastSave.name,
                        )
                    } else {
                        stringResource(R.string.backup_save_supporting)
                    },
                    onClick = { chooseSavePlace.launch(SettingsFile.suggestedName()) },
                )

                CardDivider()

                Item(
                    icon = Icons.Filled.Refresh,
                    title = stringResource(R.string.backup_restore),
                    supporting = stringResource(R.string.backup_restore_supporting),
                    onClick = { chooseOpenPlace.launch(arrayOf("*/*")) },
                    trailing = { OpenMark() },
                )

                // What came of the last save or restore sits under both rows, so it
                // never looks like it belongs to the one it is nearest.
                val said = backupProblem ?: backupDone
                if (said != null) {
                    CardDivider()
                    Note(
                        text = said,
                        colour = if (backupProblem != null) MaterialTheme.colorScheme.error else null,
                    )
                }
            }

            Group(stringResource(R.string.settings_about)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Fact(stringResource(R.string.settings_version), BuildConfig.VERSION_NAME)
                    Fact(stringResource(R.string.settings_author), "Matt Mckenzie")
                    Fact(stringResource(R.string.settings_copyright), "© 2026 Matt Mckenzie")
                    // What leaves the phone, next to who made it: the two things
                    // someone reads before installing something they didn't write.
                    TextButton(
                        onClick = onOpenPrivacy,
                        modifier = Modifier.padding(start = 0.dp),
                    ) {
                        Text(stringResource(R.string.privacy_title))
                    }
                    TextButton(
                        onClick = { scope.launch { repository.setOnboarded(false) } },
                        modifier = Modifier.padding(start = 0.dp),
                    ) {
                        Text(stringResource(R.string.settings_show_welcome))
                    }
                }
            }

            // Clear of the bottom of the page, so the last card is not against the bar.
            Spacer(Modifier.height(24.dp))
        }
    }

    // The one thing a restore asks. It says what goes and what stays, because a file
    // picked by mistake is the only way this can surprise you.
    pendingRestore?.let { file ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text(stringResource(R.string.backup_restore_question)) },
            text = { Text(stringResource(R.string.backup_restore_detail)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRestore = null
                        scope.launch {
                            val answer = repository.restoreSettings(file)
                            if (!answer.applied) {
                                backupProblem = when {
                                    answer.savedBy.isNotEmpty() -> context.getString(
                                        R.string.backup_other_account,
                                        answer.savedBy,
                                    )

                                    else -> context.getString(R.string.backup_empty)
                                }
                                return@launch
                            }
                            // The language is Android's own, so it is picked here, in
                            // the composition that is redrawn by it, rather than in
                            // the store.
                            answer.language?.let { tag -> Language.choose(Language.named(tag)) }
                            val from = file.from.address
                            backupDone = if (from.isNotBlank() && from != baseUrl) {
                                context.getString(
                                    R.string.backup_restored_elsewhere,
                                    from.shortName(),
                                )
                            } else {
                                context.getString(R.string.backup_restored)
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.backup_restore_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) {
                    Text(stringResource(R.string.backup_cancel))
                }
            },
        )
    }

    // Staying signed in cannot be switched on without the password, so the switch
    // asks for it once. Frigate is asked before it is kept, so a wrong password is
    // refused here rather than the next time the session runs out.
    if (stayOn) {
        AlertDialog(
            onDismissRequest = { if (!stayBusy) stayOn = false },
            title = { Text(stringResource(R.string.settings_stay_signed_in)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.settings_stay_signed_in_ask),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Field(
                        value = stayPassword,
                        onValueChange = { stayPassword = it },
                        label = stringResource(R.string.login_password),
                        icon = FrigoIcons.Lock,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        visualTransformation = if (stayShown) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailing = {
                            IconButton(
                                onClick = { stayShown = !stayShown },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    imageVector = if (stayShown) {
                                        FrigoIcons.EyeOff
                                    } else {
                                        FrigoIcons.Eye
                                    },
                                    contentDescription = stringResource(
                                        if (stayShown) {
                                            R.string.login_hide_password
                                        } else {
                                            R.string.login_show_password
                                        },
                                    ),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        },
                    )
                    stayProblem?.let { said ->
                        Text(
                            text = said,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = stayPassword.isNotBlank() && !stayBusy,
                    onClick = {
                        scope.launch {
                            stayBusy = true
                            stayProblem = null
                            runCatching { repository.setKeepSignedIn(true, stayPassword) }
                                .onSuccess {
                                    stayOn = false
                                    stayPassword = ""
                                }
                                .onFailure { stayProblem = it.friendlyMessage(context) }
                            stayBusy = false
                        }
                    },
                ) {
                    Text(stringResource(R.string.settings_stay_signed_in_keep))
                }
            },
            dismissButton = {
                TextButton(onClick = { stayOn = false }, enabled = !stayBusy) {
                    Text(stringResource(R.string.settings_stay_signed_in_cancel))
                }
            },
        )
    }
}

/** Writes the settings file into the place the phone's save screen handed back. */
private fun writeBackup(context: Context, file: ByteArray, place: Uri) {
    val out = context.contentResolver.openOutputStream(place)
        ?: throw IOException("nowhere to write it")
    out.use { it.write(file) }
}

/** The file the phone's open screen handed back, read as words. */
private fun readBackup(context: Context, place: Uri): String? =
    context.contentResolver.openInputStream(place)
        ?.use { it.readBytes().toString(Charsets.UTF_8) }

/**
 * What the phone calls the file, which is what the row says once it has been
 * saved. A place that won't say keeps the name the app suggested.
 */
private fun displayName(context: Context, place: Uri): String? =
    context.contentResolver
        .query(place, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { found ->
            val column = found.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (column < 0 || !found.moveToFirst()) {
                null
            } else {
                found.getString(column).takeIf { it.isNotBlank() }
            }
        }

/**
 * One camera on this device's list: a grip, the camera, and a switch that turns it
 * off on this phone. Nothing else sits in the row, because the row is not a way in:
 * what that camera does is on the card above.
 *
 * The name reads quieter while it is turned off, and the line under it says so. A
 * camera you have hidden is one you have decided not to think about, so the row
 * says that and nothing else about it.
 */
@Composable
private fun CameraRow(
    title: String,
    hidden: Boolean,
    dragging: Boolean,
    drag: Modifier,
    onShow: (Boolean) -> Unit,
    onMeasured: (Float) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { onMeasured(it.height.toFloat()) }
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer {
                shadowElevation = if (dragging) 8.dp.toPx() else 0f
                shape = RoundedCornerShape(12.dp)
            }
            .background(
                if (dragging) MaterialTheme.colorScheme.surfaceContainerLow else Color.Transparent,
                RoundedCornerShape(12.dp),
            )
            .then(drag),
    ) {
        Item(
            icon = FrigoIcons.Camera,
            title = title,
            supporting = if (hidden) stringResource(R.string.settings_camera_hidden) else null,
            titleColour = if (hidden) MaterialTheme.colorScheme.onSurfaceVariant else null,
            leading = {
                Icon(
                    imageVector = FrigoIcons.Grip,
                    contentDescription = stringResource(R.string.settings_camera_move, title),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            },
            trailing = {
                Switch(checked = !hidden, onCheckedChange = onShow)
            },
        )
    }
}

/**
 * The long press and drag that moves a row up or down.
 *
 * The row follows the finger on its own offset. When it passes the middle of the
 * row above or below, the two change places and the offset carries over, so it stays
 * under the finger and the rows shuffle around it. Nothing is written until the
 * finger comes up, and not even then if the row ended up where it started.
 *
 * No library: a drag detector, a graphics layer, and a swap.
 */
private fun Modifier.cameraDrag(
    camera: String,
    offset: () -> Float,
    rows: () -> List<Camera>,
    heightOf: (String) -> Float,
    onHold: (String?) -> Unit,
    onDrift: (Float) -> Unit,
    onShuffle: (List<Camera>) -> Unit,
    onAbandon: () -> Unit,
    onDrop: (String, Int) -> Unit,
): Modifier = this
    .graphicsLayer { translationY = offset() }
    .pointerInput(camera) {
        var drift = 0f
        fun carry() = onDrift(drift)
        detectDragGesturesAfterLongPress(
            onDragStart = {
                drift = 0f
                carry()
                onHold(camera)
            },
            onDrag = { change, amount ->
                change.consume()
                drift += amount.y
                carry()
                val at = rows().indexOfFirst { it.name == camera }
                val down = drift > 0
                val to = if (down) at + 1 else at - 1
                val neighbour = rows().getOrNull(to)
                val height = neighbour?.let { heightOf(it.name) } ?: 0f
                if (at >= 0 && neighbour != null && height > 0f && abs(drift) >= height / 2f) {
                    onShuffle(rows().toMutableList().also { it.add(to, it.removeAt(at)) })
                    drift -= if (down) height else -height
                    carry()
                }
            },
            onDragEnd = {
                val to = rows().indexOfFirst { it.name == camera }
                drift = 0f
                carry()
                onHold(null)
                if (to >= 0) onDrop(camera, to)
            },
            onDragCancel = {
                drift = 0f
                carry()
                onHold(null)
                // A gesture taken away mid-move leaves the rows where the phone last
                // drew them, which is nowhere the finger chose. They go back.
                onAbandon()
            },
        )
    }

/** A name and what it is set to, one over the other. */
@Composable
private fun Fact(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

/** What the chip says. */
@Composable
private fun ThemeMode.label(): String = when (this) {
    ThemeMode.System -> stringResource(R.string.settings_theme_system)
    ThemeMode.Day -> stringResource(R.string.settings_theme_day)
    ThemeMode.Night -> stringResource(R.string.settings_theme_night)
}

/** The address without the scheme, which is the part that tells two servers apart. */
private fun String.shortName(): String =
    removePrefix("https://").removePrefix("http://").trimEnd('/')
