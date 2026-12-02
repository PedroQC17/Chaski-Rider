package com.example.chaskirider.ui.navigation

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.dp

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.credentials.exceptions.GetCredentialCancellationException
import coil.compose.AsyncImage
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.createSavedStateHandle
import com.example.chaskirider.ui.screens.profile.photo.*
import com.example.chaskirider.ui.components.ChaskiDialog
import androidx.navigation.NavHostController
import androidx.navigation.compose.*
import com.example.chaskirider.R
import com.example.chaskirider.di.AppContainer
import com.example.chaskirider.domain.model.*
import com.example.chaskirider.ui.platform.GoogleSignInClient
import com.example.chaskirider.ui.screens.auth.*
import com.example.chaskirider.ui.screens.home.*
import com.example.chaskirider.ui.screens.notifications.*
import com.example.chaskirider.ui.screens.onboarding.*
import com.example.chaskirider.ui.screens.orders.OrdersRoute
import com.example.chaskirider.ui.screens.orders.OrdersViewModel
import com.example.chaskirider.ui.screens.support.SupportViewModel
import com.example.chaskirider.ui.screens.support.SupportRoute
import com.example.chaskirider.domain.support.SupportOrderContext
import com.example.chaskirider.ui.screens.earnings.EarningsRoute
import com.example.chaskirider.ui.screens.earnings.EarningsViewModel
import com.example.chaskirider.ui.screens.profile.*
import com.example.chaskirider.ui.screens.profile.documents.DocumentsViewModel
import com.example.chaskirider.ui.screens.profile.documents.DocumentPreviewHost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect

@Composable
fun AppNavigation(foodOfferRequest: Long = 0, navController: NavHostController = rememberNavController(), authViewModel: AuthViewModel = viewModel { AuthViewModel(AppContainer.textProvider, AppContainer.authRepository, AppContainer.riderSession) }) {

    val state by authViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val homeViewModel: HomeViewModel = viewModel {
        val app = context.applicationContext
        val demand = com.example.chaskirider.data.orders.DemoDemandForecast(app.assets)
        HomeViewModel(AppContainer.riderProfileRepository,
        AppContainer.locationRepository, AppContainer.textProvider, AppContainer.offerRepository,
        AppContainer.riderSession, demand::zones,
        pendingDemoZones = if (com.example.chaskirider.BuildConfig.DEBUG &&
            java.io.File(app.filesDir, "demo-pending-zones.json").isFile) demand::pendingDemoZones else null) }
    val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    val profileViewModel: RiderProfileViewModel = viewModel { RiderProfileViewModel(AppContainer.riderSession) }
    val personalViewModel: RegistrationViewModel = viewModel { RegistrationViewModel(
        AppContainer.authRepository, AppContainer.riderProfileRepository, AppContainer.riderSession, AppContainer.textProvider,
        AppContainer.registrationDraftRepository) }
    val personalState by personalViewModel.uiState.collectAsStateWithLifecycle()
    val reviewViewModel: RegistrationReviewViewModel = viewModel { RegistrationReviewViewModel(
        AppContainer.authRepository, AppContainer.riderSession, AppContainer.textProvider) }
    val reviewState by reviewViewModel.uiState.collectAsStateWithLifecycle()
    val profileState by profileViewModel.uiState.collectAsStateWithLifecycle()
    val documentsViewModel: DocumentsViewModel = viewModel { DocumentsViewModel(AppContainer.textProvider, AppContainer.documentRepository, AppContainer.riderSession, AppContainer.documentPreviewRepository,
        AppContainer.registrationDraftRepository) }
    val documentsState by documentsViewModel.uiState.collectAsStateWithLifecycle()
    val notificationsViewModel: NotificationsViewModel = viewModel { NotificationsViewModel(AppContainer.notificationsRepository) }
    val notificationsState by notificationsViewModel.uiState.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val google = remember { GoogleSignInClient() }
    var googleBusy by remember { mutableStateOf(false) }
    var recovery by remember { mutableStateOf(false) }
    var passwordDialog by remember { mutableStateOf(false) }
    var resetEmail by remember { mutableStateOf("") }
    // HU03: captura de documentos con la cámara (permiso bajo demanda + vista previa antes de subir).
    var pendingCameraType by remember { mutableStateOf<String?>(null) }
    val documentCamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture(), documentsViewModel::captured)
    fun openDocumentCamera(type: String) {
        documentsViewModel.prepareCapture(type) { uri ->
            try { documentCamera.launch(uri) }
            catch (_: android.content.ActivityNotFoundException) { documentsViewModel.discardCapture(); documentsViewModel.reportError(context.getString(R.string.profile_photo_camera_error)) }
            catch (_: SecurityException) { documentsViewModel.discardCapture(); documentsViewModel.reportError(context.getString(R.string.profile_photo_camera_error)) }
        }
    }
    val documentCameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pendingCameraType?.let(::openDocumentCamera)
        else documentsViewModel.reportError(context.getString(R.string.text_permiso_de_camara_denegado_puedes_elegir_un))
    }
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val user = state.currentUser

    if (!state.initialized) {
        SessionLoadingScreen(state, authViewModel::checkCurrentUser)
        return
    }

    val photoViewModel: ProfilePhotoViewModel = viewModel { ProfilePhotoViewModel(AppContainer.profilePhotoRepository,
        AppContainer.riderSession, AppContainer.textProvider, createSavedStateHandle()) }
    val photoState by photoViewModel.uiState.collectAsStateWithLifecycle()
    val needsPhoto = user?.status == RegistrationStatus.APPROVED && user.isEnabled && user.profilePhotoPath.isBlank()

    LaunchedEffect(state.initialized, user?.id, user?.status, user?.isEnabled, user?.profilePhotoPath, route) {
        if (needsPhoto && route != Screen.ProfilePhoto.route) {
            navController.navigate(Screen.ProfilePhoto.route) { popUpTo(navController.graph.id) { inclusive = true }; launchSingleTop = true }
        } else if (user != null && route == Screen.ProfilePhoto.route && !needsPhoto) {
            navController.navigate(destination(user)) { popUpTo(navController.graph.id) { inclusive = true }; launchSingleTop = true }
        } else if (user != null && (!user.isEnabled || user.status !in listOf(RegistrationStatus.INCOMPLETE, RegistrationStatus.NEEDS_CORRECTION)) && route?.startsWith("onboarding_") == true) {
            navController.navigate(destination(user)) { popUpTo(navController.graph.id) { inclusive = true }; launchSingleTop = true }
        } else if (user != null && (user.status != RegistrationStatus.APPROVED || !user.isEnabled) && route in listOf(
                Screen.Home.route, Screen.Orders.route, Screen.DemoOrders.route, Screen.Profile.route,
                Screen.ProfilePersonalData.route, Screen.ProfileVehicle.route, Screen.ProfileDocuments.route,
                Screen.Notifications.route, Screen.Earnings.route)) {
            navController.navigate(Screen.RegistrationStatus.route) { popUpTo(navController.graph.id) { inclusive = true }; launchSingleTop = true }
        } else if (route == Screen.Startup.route) {
            navController.navigate(user?.let(::destination) ?: Screen.Access.route) {
                popUpTo(Screen.Startup.route) { inclusive = true }; launchSingleTop = true
            }
        } else if (user != null && (route == Screen.Access.route || route == Screen.EmailLogin.route)) {
            navController.navigate(destination(user)) { popUpTo(navController.graph.id) { inclusive = true }; launchSingleTop = true }
        } else if (user == null && route != null && route !in listOf(Screen.Access.route, Screen.EmailLogin.route)) {
            navController.navigate(Screen.Access.route) { popUpTo(navController.graph.id) { inclusive = true } }
        }
    }

    val workArea = user?.status == RegistrationStatus.APPROVED && user.isEnabled && !needsPhoto
    // HU04: las ofertas (notificación de tiempo y navegación) solo existen conectado.
    val offersActive = workArea && user?.isAvailable == true
    val demoOrdersViewModel: OrdersViewModel = viewModel(key = "demo_orders") {
        OrdersViewModel(AppContainer.demoOfferRepository, AppContainer.riderSession, automaticSearch = false,
            synchronization = AppContainer.orderSyncRepository)
    }
    val foodOrdersViewModel: OrdersViewModel = viewModel(key = "food_orders") {
        OrdersViewModel(AppContainer.offerRepository, AppContainer.riderSession, automaticSearch = false)
    }
    val demoState by demoOrdersViewModel.uiState.collectAsStateWithLifecycle()
    val foodState by foodOrdersViewModel.uiState.collectAsStateWithLifecycle()
    val demoInProgress = demoState.snapshot?.let { it.offer != null || (it.batch != null && !it.isCompleted) } == true
    val foodInProgress = foodState.snapshot?.let { it.offer != null || (it.batch != null && !it.isCompleted) } == true
    val ordersState = if (foodInProgress) foodState else demoState
    val trackingOrderId = ordersState.snapshot?.batch?.stops?.singleOrNull()?.orderId
    val shouldTrack = workArea && ordersState.snapshot?.pickedUp == true && ordersState.snapshot?.isCompleted != true
    androidx.lifecycle.compose.LifecycleStartEffect(user?.id, trackingOrderId, shouldTrack) {
        if (shouldTrack && trackingOrderId != null && user != null)
            com.example.chaskirider.data.orders.OrderTrackingService.start(context, user.id, trackingOrderId)
        else com.example.chaskirider.data.orders.OrderTrackingService.stop(context)
        onStopOrDispose { }
    }
    val supportViewModel: SupportViewModel = viewModel {
        SupportViewModel(AppContainer.supportRepository, AppContainer.supportDraftStore, AppContainer.riderSession,
            AppContainer.locationRepository)
    }
    val earningsViewModel: EarningsViewModel = viewModel {
        EarningsViewModel(AppContainer.earningsRepository, AppContainer.riderSession)
    }
    fun activeSupportOrder(): SupportOrderContext? {
        val snapshot = ordersState.snapshot ?: return null
        val stop = snapshot.batch?.stops?.firstOrNull() ?: return null
        if (snapshot.isCompleted) return null
        return SupportOrderContext(stop.orderId, snapshot.merchantName.orEmpty(), snapshot.merchantAddress.orEmpty(),
            stop.address.orEmpty(), snapshot.pickedUp, snapshot.problem?.id,
            com.example.chaskirider.domain.orders.OrderRecord.from(user?.id.orEmpty(), snapshot)!!.status,
            snapshot.problem?.reason)
    }
    fun openOrderSupport() {
        val order = activeSupportOrder() ?: return
        val problem = ordersState.snapshot?.problem
        supportViewModel.openForOrder(order, problem?.reason, problem?.detail)
        navController.navigate(Screen.Support.route) { launchSingleTop = true }
    }
    fun openOrderHelp(reason: com.example.chaskirider.domain.orders.OrderProblemReason) {
        val order = activeSupportOrder() ?: return
        supportViewModel.openForOrder(order, reason, null)
        navController.navigate(Screen.Support.route) { launchSingleTop = true }
    }
    fun openSupportTicket(id: String) {
        supportViewModel.openTicket(id)
        navController.navigate(Screen.Support.route) { launchSingleTop = true }
    }
    LaunchedEffect(ordersState.snapshot) { supportViewModel.setAvailableOrder(activeSupportOrder()) }
    val orderSnapshot = ordersState.snapshot
    val showDemand = offersActive && orderSnapshot != null && orderSnapshot.offer == null &&
        (orderSnapshot.batch == null || orderSnapshot.isCompleted)
    androidx.lifecycle.compose.LifecycleStartEffect(demoOrdersViewModel, user?.id) {
        demoOrdersViewModel.setForeground(true)
        onStopOrDispose { demoOrdersViewModel.setForeground(false) }
    }
    val searchFood = com.example.chaskirider.BuildConfig.FOOD_DISPATCH_ENABLED && offersActive &&
        !demoInProgress && foodState.snapshot?.batch == null && route != Screen.DemoOrders.route
    androidx.lifecycle.compose.LifecycleStartEffect(foodOrdersViewModel, searchFood, user?.id) {
        foodOrdersViewModel.setForeground(true)
        if (searchFood) com.example.chaskirider.data.orders.OrderSearchService.start(context)
        else com.example.chaskirider.data.orders.OrderSearchService.stop(context)
        onStopOrDispose { foodOrdersViewModel.setForeground(false) }
    }
    androidx.lifecycle.compose.LifecycleStartEffect(foodOrdersViewModel, "order_updates") {
        val job = scope.launch { AppContainer.orderChanges.collect { foodOrdersViewModel.refresh() } }
        onStopOrDispose { job.cancel() }
    }
    LaunchedEffect(ordersState.snapshot?.offer?.id, ordersState.snapshot?.batch, route, workArea, offersActive) {
        val snapshot = ordersState.snapshot
        if (workArea && route == Screen.Home.route && ((snapshot?.offer != null && offersActive) || (snapshot?.batch != null && !snapshot.isCompleted))) {
            navController.navigate(if (foodInProgress) Screen.Orders.route else Screen.DemoOrders.route) { launchSingleTop = true }
        }
    }
    LaunchedEffect(route, foodState.snapshot?.batch, foodState.snapshot?.offer) {
        val snapshot = foodState.snapshot
        if (route == Screen.Orders.route && snapshot != null && snapshot.batch == null && snapshot.offer == null) {
            navController.navigate(Screen.Home.route) {
                popUpTo(Screen.Orders.route) { inclusive = true }
                launchSingleTop = true
            }
        }
    }
    LaunchedEffect(foodOfferRequest, offersActive) {
        if (foodOfferRequest > 0 && offersActive && com.example.chaskirider.BuildConfig.FOOD_DISPATCH_ENABLED) {
            navController.navigate(Screen.Orders.route) { launchSingleTop = true }
        }
    }
    LaunchedEffect(workArea) { if (!workArea) drawerState.close() }
    ModalNavigationDrawer(drawerState = drawerState, gesturesEnabled = false,
        drawerContent = {
            if (workArea) WorkSidebar(
                route = route,
                unread = notificationsState.unreadCount,
                busy = homeState.isUpdatingAvailability || state.isLoading || profileState.isLoading || documentsState.isLoading,
                onNavigate = { target -> scope.launch {
                    drawerState.close()
                    val destination = if (target == Screen.DemoOrders.route && foodInProgress) Screen.Orders.route else target
                    navController.navigate(destination) { popUpTo(Screen.Home.route); launchSingleTop = true }
                } },
                onLogout = { scope.launch { drawerState.close(); authViewModel.logout() } }
            )
        }) {
    Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0)) { padding ->
        NavHost(navController, startDestination = Screen.Startup.route, modifier = Modifier.padding(padding)) {
            composable(Screen.Startup.route) { SessionLoadingScreen(state, authViewModel::checkCurrentUser) }
            composable(Screen.Access.route) {
                AccessScreen(
                    onGoogleSignInClick = {
                        if (!googleBusy && !state.isLoading) {
                            googleBusy = true
                            authViewModel.clearError()
                            scope.launch {
                                try { authViewModel.loginWithGoogle(google.getIdToken(context)) }
                                catch (_: GetCredentialCancellationException) {  }
                                catch (e: CancellationException) { throw e }
                                catch (_: Exception) { authViewModel.reportError(context.getString(R.string.text_no_se_pudo_iniciar_sesion_con_google)) }
                                finally { googleBusy = false }
                            }
                        }
                    },
                    onEmailLoginClick = { authViewModel.clearError(); navController.navigate(Screen.EmailLogin.route) },
                    onAccountRecoveryClick = { authViewModel.clearError(); recovery = true },
                    isLoading = state.isLoading || googleBusy, errorMessage = state.errorMessage
                )
            }
            composable(Screen.EmailLogin.route) {
                EmailLoginScreen(onNavigateBack = { authViewModel.clearError(); navController.popBackStack() },
                    onLoginClick = authViewModel::loginWithEmail,
                    onPasswordResetRequest = authViewModel::sendPasswordResetEmail,
                    isLoading = state.isLoading, errorMessage = state.errorMessage,
                    successMessage = state.message)
            }
            composable(Screen.OnboardingStep1.route) {
                user?.let {
                    OnboardingStep1Screen(state = personalState,
                        onChange = personalViewModel::change, onTermsChange = personalViewModel::acceptTerms,
                        onNavigateBack = { authViewModel.logout() },
                        onRetryDraft = personalViewModel::retryDraft,
                        onContinue = { personalViewModel.savePersonal { navController.navigate(Screen.OnboardingStep2.route) } })
                }
            }
            composable(Screen.OnboardingStep2.route) {
                user?.let {
                    OnboardingStep2Screen(state = personalState,
                        onVehicleChange = personalViewModel::selectVehicle,
                        onRetryDraft = personalViewModel::retryDraft,
                        onNavigateBack = { personalViewModel.clearError(); navController.navigate(Screen.OnboardingStep1.route) { launchSingleTop = true } },
                        onContinueClick = { personalViewModel.saveVehicle { navController.navigate(Screen.OnboardingStep3.route) } })
                }
            }
            composable(Screen.OnboardingStep3.route) {
                user?.let {
                    OnboardingStep3Screen(vehicleType = it.vehicleType, state = personalState,
                        onBankChange = personalViewModel::changeBank,
                        onRetryDraft = personalViewModel::retryDraft,
                        onNavigateBack = { personalViewModel.clearError(); documentsViewModel.clearError(); navController.navigate(Screen.OnboardingStep2.route) { launchSingleTop = true } },
                        onDocumentPick = documentsViewModel::uploadDocument,
                        onDocumentCamera = { type ->
                            pendingCameraType = type
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) openDocumentCamera(type)
                            else documentCameraPermission.launch(Manifest.permission.CAMERA)
                        },
                        onDocumentView = documentsViewModel::openDocument,
                        onFinishRegistrationClick = { personalViewModel.submit {
                            navController.navigate(Screen.RegistrationStatus.route) { popUpTo(navController.graph.id) { inclusive = true }; launchSingleTop = true }
                        } },
                        documentsMap = documentsState.documentsMap, isLoading = personalState.isLoading || documentsState.isLoading,
                        errorMessage = documentsState.errorMessage ?: personalState.errorMessage)
                }
            }
            composable(Screen.RegistrationStatus.route) {
                user?.let {
                    LifecycleResumeEffect(it.id) {
                        reviewViewModel.refresh()
                        onPauseOrDispose { }
                    }
                    RegistrationStatusScreen(state = reviewState,
                        onResumeRegistrationClick = { if (reviewState.canEdit) {
                            personalViewModel.clearError(); navController.navigate(Screen.OnboardingStep1.route) { launchSingleTop = true }
                        } },
                        onGoToHomeClick = { if (it.status == RegistrationStatus.APPROVED && it.isEnabled) navController.navigate(destination(it)) },
                        onLogoutClick = { authViewModel.logout() },
                        onRefresh = reviewViewModel::refresh,
                        onSupportClick = { navController.navigate(Screen.Support.route) { launchSingleTop = true } })
                }
            }
            composable(Screen.ProfilePhoto.route) {
                if (needsPhoto) ProfilePhotoRoute(photoViewModel, onLogout = authViewModel::logout)
            }
            composable(Screen.Orders.route) {
                if (workArea)
                    OrdersRoute(
                        viewModel = foodOrdersViewModel,
                        onMenu = { scope.launch { drawerState.open() } },
                        isDemo = false,
                        onSupport = ::openOrderSupport,
                        onOrderHelp = ::openOrderHelp,
                        onTicket = ::openSupportTicket
                    )
            }
            composable(Screen.DemoOrders.route) {
                if (workArea)
                    OrdersRoute(
                        viewModel = demoOrdersViewModel,
                        onMenu = { scope.launch { drawerState.open() } },
                        isDemo = true,
                        onSupport = ::openOrderSupport,
                        onOrderHelp = ::openOrderHelp,
                        onTicket = ::openSupportTicket
                    )
            }
            composable(Screen.Home.route) {
                if (workArea) HomeRoute(homeViewModel, showDemand = showDemand, onOpenMenu = { scope.launch { drawerState.open() } })
            }
            composable(Screen.Profile.route) {
                user?.let {
                    ProfileScreen(user = it, photoUri = photoState.profileUri,
                        onOpenMenu = { scope.launch { drawerState.open() } },
                        onPersonalDataClick = { profileViewModel.clearError(); navController.navigate(Screen.ProfilePersonalData.route) },
                        onVehicleClick = { profileViewModel.clearError(); navController.navigate(Screen.ProfileVehicle.route) },
                        onDocumentsClick = { profileViewModel.clearError(); navController.navigate(Screen.ProfileDocuments.route) },
                        onSupportClick = { navController.navigate(Screen.Support.route) { launchSingleTop = true } },
                        onLogoutClick = { authViewModel.logout() })
                }
            }
            composable(Screen.ProfilePersonalData.route) {
                user?.let {
                    ProfilePersonalDataScreen(user = it,
                        onNavigateBack = { profileViewModel.clearError(); navController.popBackStack() },
                        onRequestChange = profileViewModel::showChangeNotice,
                        onConfigurePassword = { authViewModel.clearError(); passwordDialog = true })
                }
            }
            composable(Screen.ProfileVehicle.route) {
                user?.let {
                    ProfileVehicleScreen(user = it,
                        onNavigateBack = { profileViewModel.clearError(); navController.popBackStack() },
                        onRequestChange = profileViewModel::showChangeNotice)
                }
            }
            composable(Screen.ProfileDocuments.route) {
                user?.let {
                    ProfileDocumentsScreen(user = it,
                        onNavigateBack = { profileViewModel.clearError(); documentsViewModel.clearError(); navController.popBackStack() },
                        onDocumentView = documentsViewModel::openDocument,
                        onRequestChange = profileViewModel::showChangeNotice)
                }
            }
            composable(Screen.Notifications.route) {
                LaunchedEffect(Unit) { notificationsViewModel.markSeen() }
                NotificationsScreen(state = notificationsState, onOpenMenu = { scope.launch { drawerState.open() } })
            }
            composable(Screen.Support.route) {
                if (user != null) SupportRoute(supportViewModel, onBack = { navController.popBackStack() })
            }
            composable(Screen.Earnings.route) {
                if (workArea)
                    EarningsRoute(
                        viewModel = earningsViewModel,
                        onMenu = { scope.launch { drawerState.open() } }
                    )
            }

        }
    }
    }
    LaunchedEffect(state.initialized, user?.id) {
        if (user == null) {
            try { google.clear(context) } catch (e: CancellationException) { throw e } catch (_: Exception) { }
        }
    }


    documentsState.preview?.let { preview ->
        DocumentPreviewHost(preview, documentsViewModel::dismissPreview, documentsViewModel::showPage)
    }
    documentsState.captureUri?.let { capture ->
        AlertDialog(onDismissRequest = documentsViewModel::discardCapture,
            title = { Text(stringResource(R.string.document_preview)) },
            text = { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.heightIn(max = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.55f).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                AsyncImage(model = capture, contentDescription = null, modifier = Modifier.fillMaxWidth())
                if (documentsState.isLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                documentsState.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            } },
            confirmButton = { TextButton(onClick = documentsViewModel::confirmCapture, enabled = !documentsState.isLoading) { Text(stringResource(R.string.profile_photo_save)) } },
            dismissButton = { TextButton(onClick = documentsViewModel::discardCapture, enabled = !documentsState.isLoading) { Text(stringResource(R.string.text_descartar)) } })
    }
    if (profileState.changeNoticeVisible) ChaskiDialog(
        title = stringResource(R.string.profile_change_title), onDismiss = profileViewModel::dismissChangeNotice,
        content = { Text(stringResource(R.string.profile_change_body)) },
        confirm = { Button(onClick = {
            profileViewModel.dismissChangeNotice()
            navController.navigate(Screen.Support.route) { launchSingleTop = true }
        }) { Text(stringResource(R.string.profile_change_help)) } })
    if (recovery) AlertDialog(onDismissRequest = { if (!state.isLoading) recovery = false },
        title = { Text(stringResource(R.string.text_recuperar_contrasena)) },
        text = { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.heightIn(max = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.55f).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            Text(stringResource(R.string.text_ingresa_el_correo_con_el_que_configuraste))
            OutlinedTextField(resetEmail, { resetEmail = it }, label = { Text(stringResource(R.string.text_correo_electronico)) }, singleLine = true)
            state.message?.let { Text(it) }; state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        } },
        confirmButton = { TextButton(onClick = { authViewModel.sendPasswordResetEmail(resetEmail) }, enabled = !state.isLoading) { Text(stringResource(R.string.text_enviar_enlace)) } },
        dismissButton = { TextButton(onClick = { recovery = false; authViewModel.clearError() }) { Text(stringResource(R.string.text_cerrar)) } })
    if (passwordDialog && user != null) PasswordSetupDialog(
        hasPassword = user.hasPassword, isLoading = state.isLoading, error = state.errorMessage, message = state.message,
        onSave = authViewModel::linkPassword, onDismiss = { passwordDialog = false; authViewModel.clearError() })
}

private fun destination(user: RiderUser): String = if (!user.isEnabled) Screen.RegistrationStatus.route else when (user.status) {
    RegistrationStatus.INCOMPLETE -> when (RegistrationValidation.nextStep(user)) {
        1 -> Screen.OnboardingStep1.route
        2 -> Screen.OnboardingStep2.route
        else -> Screen.OnboardingStep3.route
    }
    RegistrationStatus.APPROVED -> when {
        !user.isEnabled -> Screen.RegistrationStatus.route
        user.profilePhotoPath.isBlank() -> Screen.ProfilePhoto.route
        else -> Screen.Home.route
    }
    else -> Screen.RegistrationStatus.route
}
