package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AiFinancialAgent
import com.example.data.FinancialRepository
import com.example.data.configureAppCheck
import com.example.data.signOut
import com.example.i18n.AppLanguage
import com.example.i18n.LanguagePreferenceStore
import com.example.i18n.stringsFor
import com.example.model.MainTab
import com.example.model.UiState
import com.example.ui.components.SystemDataDialog
import com.example.ui.screens.AiCfoScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ForecastScreen
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.OperationsScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldMutedBg
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.FinancialOsTheme
import com.example.ui.theme.IvoryText
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyMidnight
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateTextSecondary
import com.example.viewmodel.FinancialOsViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mandatory Step 1: Configure Firebase App Check with launch intent before UI/ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            FinancialOsTheme {
                FinancialOsAppRoot()
            }
        }
    }
}

@Composable
private fun FinancialOsAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val languageStore = remember(context) { LanguagePreferenceStore(context.applicationContext) }
    val language by languageStore.languageFlow.collectAsStateWithLifecycle(initialValue = AppLanguage.VI)

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            language = language,
            onToggleLanguage = {
                scope.launch {
                    languageStore.setLanguage(if (language == AppLanguage.VI) AppLanguage.EN else AppLanguage.VI)
                }
            },
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: FinancialOsViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        FinancialOsViewModel(
                            repository = FinancialRepository(db),
                            aiAgent = AiFinancialAgent(),
                            languageStore = LanguagePreferenceStore(app),
                            currentUserId = uid
                        )
                    }
                }
            )
            FinancialOsScaffold(viewModel = viewModel)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FinancialOsScaffold(viewModel: FinancialOsViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val lang by viewModel.language.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val selectedOpsModule by viewModel.selectedOpsModule.collectAsStateWithLifecycle()
    val workspaceState by viewModel.workspaceState.collectAsStateWithLifecycle()
    val isSeeding by viewModel.isSeeding.collectAsStateWithLifecycle()
    val inboxAiState by viewModel.inboxAiState.collectAsStateWithLifecycle()
    val mutationBanner by viewModel.mutationBanner.collectAsStateWithLifecycle()
    val scenarioParams by viewModel.scenarioParams.collectAsStateWithLifecycle()
    val scenarioResult by viewModel.scenarioResult.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val isCfoThinking by viewModel.isCfoThinking.collectAsStateWithLifecycle()
    val cfoError by viewModel.cfoError.collectAsStateWithLifecycle()
    val activeGeminiModel by viewModel.activeGeminiModel.collectAsStateWithLifecycle()
    val quotaRecoveryPrompt by viewModel.quotaRecoveryPrompt.collectAsStateWithLifecycle()
    val pendingImportPreview by viewModel.pendingImportPreview.collectAsStateWithLifecycle()
    val isSystemBusy by viewModel.isSystemBusy.collectAsStateWithLifecycle()

    val strings = stringsFor(lang)
    val snackbarHostState = remember { SnackbarHostState() }
    var menuExpanded by remember { mutableStateOf(false) }
    var showSystemDialog by remember { mutableStateOf(false) }

    LaunchedEffect(mutationBanner) {
        val msg = mutationBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    if (selectedTab != MainTab.OVERVIEW) {
        BackHandler {
            viewModel.selectTab(MainTab.OVERVIEW)
        }
    }

    val pendingCount = (workspaceState as? UiState.Success)?.data?.proposals?.count { it.status == "PENDING" } ?: 0
    val companyName = (workspaceState as? UiState.Success)?.data?.metrics?.companyName ?: "Financial OS"

    val navItems = listOf(
        Triple(MainTab.OVERVIEW, strings.navOverview, Icons.Default.Dashboard),
        Triple(MainTab.INBOX, strings.navInbox, Icons.Default.Inbox),
        Triple(MainTab.OPERATIONS, strings.navOperations, Icons.Default.AccountBalance),
        Triple(MainTab.FORECAST, strings.navForecast, Icons.AutoMirrored.Filled.TrendingUp),
        Triple(MainTab.AI_CFO, strings.navAiCfo, Icons.Default.AutoAwesome),
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(NavyMidnight)) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = NavyMidnight,
            contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = NavyDeep,
                        titleContentColor = IvoryText
                    ),
                    title = {
                        Column {
                            Text(
                                text = companyName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = IvoryText,
                                maxLines = 1
                            )
                            Text(
                                text = strings.appTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldBright,
                                maxLines = 1
                            )
                        }
                    },
                    actions = {
                        OutlinedButton(
                            onClick = { viewModel.toggleLanguage() },
                            modifier = Modifier.testTag("language_toggle_button"),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, SlateBorder)
                        ) {
                            Icon(Icons.Default.Language, contentDescription = "Toggle language", tint = CyanInfo, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(lang.badge, style = MaterialTheme.typography.labelLarge, color = IvoryText)
                        }
                        IconButton(
                            onClick = { showSystemDialog = true },
                            modifier = Modifier.testTag("system_data_button")
                        ) {
                            Icon(
                                Icons.Default.Storage,
                                contentDescription = if (lang == AppLanguage.VI) "Hệ thống & Dữ liệu" else "System & Data",
                                tint = EmeraldBright
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier.testTag("workspace_menu_button")
                            ) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More options", tint = IvoryText)
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                                containerColor = SlateElevated
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (lang == AppLanguage.VI) "Hệ thống: Xóa / Khôi phục mẫu" else "System: Clear / Restore Sample",
                                            color = IvoryText
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        showSystemDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.resetWorkspace, color = IvoryText) },
                                    onClick = {
                                        menuExpanded = false
                                        viewModel.resetWorkspaceToAbc()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.signOut, color = IvoryText) },
                                    onClick = {
                                        menuExpanded = false
                                        signOut(credentialManager = credentialManager, scope = scope)
                                    }
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = NavyDeep,
                        tonalElevation = 4.dp
                    ) {
                        navItems.forEach { (tab, label, icon) ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                                icon = {
                                    if (tab == MainTab.INBOX && pendingCount > 0) {
                                        BadgedBox(badge = { Badge { Text("$pendingCount") } }) {
                                            Icon(icon, contentDescription = label)
                                        }
                                    } else {
                                        Icon(icon, contentDescription = label)
                                    }
                                },
                                label = { Text(label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = EmeraldBright,
                                    selectedTextColor = EmeraldBright,
                                    indicatorColor = EmeraldMutedBg,
                                    unselectedIconColor = SlateTextSecondary,
                                    unselectedTextColor = SlateTextSecondary,
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            val layoutDirection = LocalLayoutDirection.current
            val imeInsets = WindowInsets.ime
            val scaffoldBottomPx = with(LocalDensity.current) {
                innerPadding.calculateBottomPadding().roundToPx()
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = innerPadding.calculateStartPadding(layoutDirection),
                        top = innerPadding.calculateTopPadding(),
                        end = innerPadding.calculateEndPadding(layoutDirection),
                    )
                    .layout { measurable, constraints ->
                        val imeBottom = imeInsets.getBottom(this)
                        val bottomPad = maxOf(scaffoldBottomPx, imeBottom)
                            .coerceAtMost(constraints.maxHeight)
                        val contentHeight = (constraints.maxHeight - bottomPad).coerceAtLeast(0)
                        val placeable = measurable.measure(
                            constraints.copy(minHeight = contentHeight, maxHeight = contentHeight)
                        )
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.placeRelative(0, 0)
                        }
                    }
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = NavyDeep,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navItems.forEach { (tab, label, icon) ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    if (tab == MainTab.INBOX && pendingCount > 0) {
                                        BadgedBox(badge = { Badge { Text("$pendingCount") } }) {
                                            Icon(icon, contentDescription = label)
                                        }
                                    } else {
                                        Icon(icon, contentDescription = label)
                                    }
                                },
                                label = { Text(label, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = EmeraldBright,
                                    selectedTextColor = EmeraldBright,
                                    indicatorColor = EmeraldMutedBg,
                                    unselectedIconColor = SlateTextSecondary,
                                    unselectedTextColor = SlateTextSecondary,
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (val state = workspaceState) {
                        is UiState.Loading -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator(color = EmeraldPrimary)
                                Spacer(Modifier.size(12.dp))
                                Text(
                                    text = if (isSeeding) strings.seedingWorkspace else strings.loadingWorkspace,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SlateTextSecondary
                                )
                            }
                        }

                        is UiState.Error -> {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(state.message, style = MaterialTheme.typography.bodyMedium, color = IvoryText)
                                Spacer(Modifier.size(12.dp))
                                Button(onClick = { viewModel.initializeWorkspace() }) {
                                    Text(strings.retry)
                                }
                            }
                        }

                        is UiState.Success -> {
                            val data = state.data
                            when (selectedTab) {
                                MainTab.OVERVIEW -> OverviewScreen(
                                    data = data,
                                    lang = lang,
                                    onOpenOperations = viewModel::openOperationsModule,
                                    onOpenTab = viewModel::selectTab
                                )
                                MainTab.INBOX -> InboxScreen(
                                    data = data,
                                    lang = lang,
                                    aiState = inboxAiState,
                                    pendingImportPreview = pendingImportPreview,
                                    onProcessBitmap = viewModel::processDocumentBitmap,
                                    onProcessRawText = viewModel::processRawTextProposal,
                                    onImportDocumentUri = { uri -> viewModel.importDocumentFromUri(context, uri) },
                                    onCommitImportPreview = viewModel::commitImportPreview,
                                    onQueueImportPreview = viewModel::queueImportPreview,
                                    onDismissImportPreview = viewModel::dismissImportPreview,
                                    onSubmitQuickDraft = viewModel::submitQuickDraftProposal,
                                    onApprove = viewModel::approveProposal,
                                    onReject = viewModel::rejectProposal,
                                    onClearAiState = viewModel::clearInboxAiState
                                )
                                MainTab.OPERATIONS -> OperationsScreen(
                                    data = data,
                                    selectedModule = selectedOpsModule,
                                    lang = lang,
                                    onSelectModule = viewModel::selectOperationsModule,
                                    onToggleReconciled = viewModel::toggleTransactionReconciled,
                                    onSettleInvoiceOrBill = viewModel::settleInvoiceOrBill,
                                    onRepayLoan = viewModel::repayLoan
                                )
                                MainTab.FORECAST -> ForecastScreen(
                                    metrics = data.metrics,
                                    params = scenarioParams,
                                    result = scenarioResult,
                                    lang = lang,
                                    onUpdateParams = viewModel::updateScenarioParams,
                                    onReset = viewModel::resetScenario
                                )
                                MainTab.AI_CFO -> AiCfoScreen(
                                    metrics = data.metrics,
                                    messages = chatMessages,
                                    isThinking = isCfoThinking,
                                    errorMessage = cfoError,
                                    activeModel = activeGeminiModel,
                                    quotaRecoveryPrompt = quotaRecoveryPrompt,
                                    lang = lang,
                                    onResetDefaultModel = viewModel::resetToDefaultGeminiModel,
                                    onRetryWithLowerModel = viewModel::retryWithGeminiModel,
                                    onDismissQuotaRecovery = viewModel::dismissQuotaRecovery,
                                    onClearHistory = viewModel::clearAiCfoHistory,
                                    onSendMessage = { q -> viewModel.sendAiCfoMessage(q) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSystemDialog) {
        SystemDataDialog(
            data = (workspaceState as? UiState.Success)?.data,
            isBusy = isSystemBusy,
            lang = lang,
            onClearAllData = viewModel::clearAllWorkspaceData,
            onRestoreSampleData = viewModel::resetWorkspaceToAbc,
            onDismiss = { showSystemDialog = false }
        )
    }
}
