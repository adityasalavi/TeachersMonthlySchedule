package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.PatrakRepository
import com.example.data.firebase.ReferenceStorageRepository
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.observeNetworkConnectivity
import com.example.data.firebase.signOutUser
import com.example.ui.screens.AnnualReferencesScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.PlanWorkspaceScreen
import com.example.ui.screens.PlannerFormScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SavedPlansScreen
import com.example.ui.theme.MashikNiyojanTheme
import com.example.ui.viewmodel.PatrakViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class AppTab(
  val title: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val tag: String,
) {
  CREATE("नियोजन निर्मिती", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_create"),
  WORKSPACE("१० स्तंभी तक्ता", Icons.Rounded.TableChart, Icons.Outlined.TableChart, "nav_workspace"),
  SAVED("जतन नियोजने", Icons.Rounded.FolderCopy, Icons.Outlined.FolderCopy, "nav_saved"),
  REFERENCES("वार्षिक संदर्भ", Icons.Rounded.Bookmarks, Icons.Outlined.Bookmarks, "nav_references"),
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureAppCheck(this, intent)
    enableEdgeToEdge()
    setContent {
      MashikNiyojanTheme {
        AppContent()
      }
    }
  }
}

@Composable
fun AppContent(auth: FirebaseAuth = Firebase.auth) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

  LaunchedEffect(Unit) {
    attemptAutoSignIn(
      context = context,
      credentialManager = credentialManager,
      onAuthSuccess = {},
      onUnauthenticated = {},
      scope = scope,
    )
  }

  val user = currentUser
  if (user == null) {
    AuthScreen(onAuthSuccess = {})
  } else {
    key(user.uid) {
      AuthenticatedPatrakApp(
        user = user,
        onSignOut = {
          signOutUser(credentialManager = credentialManager, scope = scope)
        },
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedPatrakApp(
  user: FirebaseUser,
  onSignOut: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val viewModel: PatrakViewModel = viewModel(
    key = user.uid,
    factory = viewModelFactory {
      initializer {
        val app = checkNotNull(this[APPLICATION_KEY]) {
          "APPLICATION_KEY missing from CreationExtras"
        }
        val databaseId = app.getString(R.string.firestore_database_id)
        val db = FirebaseFirestore.getInstance(databaseId)
        PatrakViewModel(
          repository = PatrakRepository(db),
          storageRepository = ReferenceStorageRepository(db),
          currentUserId = user.uid,
        )
      }
    },
  )

  LaunchedEffect(user.uid) {
    viewModel.ensureProfileInitialized(user)
  }

  val isOnline by observeNetworkConnectivity(context).collectAsStateWithLifecycle(initialValue = true)
  val profileState by viewModel.profileState.collectAsStateWithLifecycle()
  val plansState by viewModel.plansState.collectAsStateWithLifecycle()
  val annualRefsState by viewModel.annualRefsState.collectAsStateWithLifecycle()
  val filesState by viewModel.filesState.collectAsStateWithLifecycle()
  val referenceFilesState by viewModel.referenceFilesState.collectAsStateWithLifecycle()
  val activePlanId by viewModel.selectedPlanId.collectAsStateWithLifecycle()
  val activeEntriesState by viewModel.activeEntriesState.collectAsStateWithLifecycle()
  val pendingLoadedRef by viewModel.pendingLoadedReference.collectAsStateWithLifecycle()
  val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
  val aiGenerationError by viewModel.aiGenerationError.collectAsStateWithLifecycle()
  val refiningEntryId by viewModel.refiningEntryId.collectAsStateWithLifecycle()
  val unitRefineError by viewModel.unitRefineError.collectAsStateWithLifecycle()
  val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  var selectedTab by rememberSaveable { mutableStateOf(AppTab.CREATE) }
  var showProfileScreen by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(actionMessage) {
    val msg = actionMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearActionMessage()
    }
  }

  val allPlans = (plansState as? UiState.Success)?.data.orEmpty()
  LaunchedEffect(allPlans, activePlanId) {
    if (activePlanId == null && allPlans.isNotEmpty()) {
      viewModel.selectPlan(allPlans.first().id)
    }
  }

  val activePlan = remember(allPlans, activePlanId) {
    allPlans.firstOrNull { it.id == activePlanId }
  }
  val loadedProfile = (profileState as? UiState.Success)?.data

  if (showProfileScreen) {
    BackHandler { showProfileScreen = false }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 720.dp

    Scaffold(
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      topBar = {
        TopAppBar(
          navigationIcon = {
            if (showProfileScreen) {
              IconButton(
                onClick = { showProfileScreen = false },
                modifier = Modifier.testTag("profile_back_button"),
              ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "मागे जा")
              }
            }
          },
          title = {
            Column {
              Text(
                text = if (showProfileScreen) "शिक्षक व शाळा प्रोफाइल" else "स्मार्ट मासिक नियोजन AI – २०२६-२७",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = loadedProfile?.schoolName?.ifBlank { user.email.orEmpty() }
                  ?: user.email.orEmpty().ifBlank { "क्लाउड सिंक सक्रिय" },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          },
          actions = {
            if (!showProfileScreen) {
              FilledTonalButton(
                onClick = { selectedTab = AppTab.CREATE },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.testTag("new_plan_action"),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("नवीन नियोजन", style = MaterialTheme.typography.labelMedium, maxLines = 1)
              }
              IconButton(
                onClick = { showProfileScreen = true },
                modifier = Modifier.testTag("open_profile_button"),
              ) {
                Icon(Icons.Rounded.Person, contentDescription = "शिक्षक प्रोफाइल")
              }
            }
          },
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
          ),
        )
      },
      bottomBar = {
        if (!useRail && !showProfileScreen) {
          NavigationBar(
            windowInsets = WindowInsets.navigationBars,
            containerColor = MaterialTheme.colorScheme.surface,
          ) {
            AppTab.entries.forEach { tab ->
              val isSelected = selectedTab == tab
              NavigationBarItem(
                selected = isSelected,
                onClick = { selectedTab = tab },
                icon = {
                  Icon(
                    imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.title,
                  )
                },
                label = {
                  Text(
                    text = tab.title,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                modifier = Modifier.testTag(tab.tag),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        if (useRail && !showProfileScreen) {
          NavigationRail(
            modifier = Modifier.fillMaxHeight(),
            containerColor = MaterialTheme.colorScheme.surface,
          ) {
            Spacer(modifier = Modifier.weight(0.08f))
            AppTab.entries.forEach { tab ->
              val isSelected = selectedTab == tab
              NavigationRailItem(
                selected = isSelected,
                onClick = { selectedTab = tab },
                icon = {
                  Icon(
                    imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.title,
                  )
                },
                label = { Text(tab.title, maxLines = 1) },
                modifier = Modifier.testTag(tab.tag),
              )
            }
            Spacer(modifier = Modifier.weight(1f))
          }
        }

        Column(
          modifier = Modifier
            .weight(1f)
            .fillMaxHeight(),
          verticalArrangement = Arrangement.Top,
        ) {
          AnimatedVisibility(visible = !isOnline) {
            Surface(
              color = MaterialTheme.colorScheme.errorContainer,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("offline_notice_banner"),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Rounded.CloudOff,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.error,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = "ऑफलाइन स्थिती: इंटरनेट संपर्क नाही. जतन नियोजने पाहता येतील, परंतु Gemini AI निर्मितीसाठी नेटवर्क आवश्यक आहे.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
              }
            }
          }

          if (showProfileScreen) {
            ProfileScreen(
              profileState = profileState,
              authEmail = user.email.orEmpty(),
              authDisplayName = user.displayName.orEmpty(),
              isBusy = isBusy,
              onSaveProfile = { name, email, desig, school, kendra, udise, dist, year, classes ->
                viewModel.updateProfile(
                  fullName = name,
                  email = email,
                  designation = desig,
                  schoolName = school,
                  kendra = kendra,
                  udiseCode = udise,
                  talukaDistrict = dist,
                  academicYear = year,
                  defaultClasses = classes,
                )
              },
              onSignOut = {
                showProfileScreen = false
                onSignOut()
              },
              modifier = Modifier.weight(1f),
            )
          } else {
            when (selectedTab) {
              AppTab.CREATE -> PlannerFormScreen(
                profileState = profileState,
                annualRefsState = annualRefsState,
                referenceFilesState = referenceFilesState,
                pendingLoadedRef = pendingLoadedRef,
                isBusy = isBusy,
                isOnline = isOnline,
                aiError = aiGenerationError,
                onConsumeLoadedRef = { viewModel.consumeLoadedAnnualReference() },
                onClearAiError = { viewModel.clearAiError() },
                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                onUploadRefFileToCloud = { refFile, onUpdatedPath ->
                  viewModel.uploadLocalRefFileToCloud(context, refFile, onUpdatedPath)
                },
                onAttachCloudRefFile = { meta, onReady ->
                  viewModel.attachCloudRefToPlanner(context, meta, onReady)
                },
                onGenerateWithAi = { monthIdx, workingDaysRaw, request ->
                  viewModel.generatePlanWithAi(
                    context = context,
                    monthIndex = monthIdx,
                    workingDaysRaw = workingDaysRaw,
                    request = request,
                    isOnline = isOnline,
                    onPlanReady = { selectedTab = AppTab.WORKSPACE },
                  )
                },
                onCreateManualPlan = { monthIdx, monthName, year, std, subjects, combined, school, kendra, taluka, district, workingDays, notes ->
                  viewModel.createManualPlan(
                    monthIndex = monthIdx,
                    monthName = monthName,
                    academicYear = year,
                    standard = std,
                    subjects = subjects,
                    combinedMode = combined,
                    schoolName = school,
                    kendra = kendra,
                    taluka = taluka,
                    district = district,
                    workingDays = workingDays,
                    notes = notes,
                    onPlanReady = { selectedTab = AppTab.WORKSPACE },
                  )
                },
                modifier = Modifier.weight(1f),
              )

              AppTab.WORKSPACE -> PlanWorkspaceScreen(
                plan = activePlan,
                profile = loadedProfile,
                entriesState = activeEntriesState,
                isBusy = isBusy,
                isOnline = isOnline,
                refiningEntryId = refiningEntryId,
                unitRefineError = unitRefineError,
                onGoToCreate = { selectedTab = AppTab.CREATE },
                onGoToSaved = { selectedTab = AppTab.SAVED },
                onClearUnitRefineError = { viewModel.clearUnitRefineError() },
                onUpdatePlanHeader = { title, mIdx, mName, year, std, subjects, combined, school, kendra, taluka, dist, days, notes, onDone ->
                  val planId = activePlan?.id ?: return@PlanWorkspaceScreen
                  viewModel.updatePlanHeader(
                    planId = planId,
                    title = title,
                    monthIndex = mIdx,
                    monthName = mName,
                    academicYear = year,
                    standard = std,
                    subjectsList = subjects,
                    combinedMode = combined,
                    schoolName = school,
                    kendra = kendra,
                    taluka = taluka,
                    district = dist,
                    workingDays = days,
                    notes = notes,
                    onDone = onDone,
                  )
                },
                onInlineCellUpdate = { entryId, fieldKey, value, onDone ->
                  val planId = activePlan?.id ?: return@PlanWorkspaceScreen
                  viewModel.updateCellInline(planId, entryId, fieldKey, value, onDone)
                },
                onSaveEntry = { entryId, input, existing, onDone ->
                  val planId = activePlan?.id ?: return@PlanWorkspaceScreen
                  viewModel.saveEntry(planId, entryId, input, existing, onDone)
                },
                onToggleEntryCompleted = { entryId, completed, existing ->
                  val planId = activePlan?.id ?: return@PlanWorkspaceScreen
                  viewModel.toggleEntryCompleted(planId, entryId, completed, existing)
                },
                onRefineUnitWithAi = { entry, existing, instruction, onSuccess ->
                  val currentPlan = activePlan ?: return@PlanWorkspaceScreen
                  viewModel.refineUnitWithAi(
                    plan = currentPlan,
                    entry = entry,
                    existingEntries = existing,
                    instruction = instruction,
                    isOnline = isOnline,
                    onSuccess = onSuccess,
                  )
                },
                onDeleteEntry = { entryId, existing ->
                  val planId = activePlan?.id ?: return@PlanWorkspaceScreen
                  viewModel.deleteEntry(planId, entryId, existing)
                },
                onImportCsvRows = { uri, existing ->
                  val planId = activePlan?.id ?: return@PlanWorkspaceScreen
                  viewModel.importCsvIntoExistingPlan(context, uri, planId, existing)
                },
                onExportFormat = { entries, format, subjectFilter ->
                  val currentPlan = activePlan ?: return@PlanWorkspaceScreen
                  viewModel.exportAndSyncPatrak(context, currentPlan, entries, loadedProfile, format, subjectFilter)
                },
                onCopyToClipboard = { entries, subjectFilter ->
                  val currentPlan = activePlan ?: return@PlanWorkspaceScreen
                  viewModel.copyPlanToClipboard(context, currentPlan, entries, loadedProfile, subjectFilter)
                },
                modifier = Modifier.weight(1f),
              )

              AppTab.SAVED -> SavedPlansScreen(
                plansState = plansState,
                filesState = filesState,
                isBusy = isBusy,
                onOpenPlan = { plan ->
                  viewModel.selectPlan(plan.id)
                  selectedTab = AppTab.WORKSPACE
                },
                onDeletePlan = { planId -> viewModel.deletePlan(planId) },
                onCreateNewClick = { selectedTab = AppTab.CREATE },
                onDownloadCloudFile = { record -> viewModel.reExportCloudFile(context, record) },
                onDeleteCloudFile = { fileId -> viewModel.deleteCloudFile(fileId) },
                modifier = Modifier.weight(1f),
              )

              AppTab.REFERENCES -> AnnualReferencesScreen(
                refsState = annualRefsState,
                referenceFilesState = referenceFilesState,
                defaultAcademicYear = loadedProfile?.academicYear ?: "२०२६-२७",
                isBusy = isBusy,
                onSaveRef = { refId, title, std, subj, year, text, fileName, onDone ->
                  viewModel.saveAnnualReference(refId, title, std, subj, year, text, fileName, onDone)
                },
                onDeleteRef = { refId -> viewModel.deleteAnnualReference(refId) },
                onLoadIntoPlanner = { ref ->
                  viewModel.loadAnnualReferenceIntoPlanner(ref)
                  selectedTab = AppTab.CREATE
                },
                onUploadCloudRefUri = { uri, role ->
                  viewModel.uploadUriToReferenceStorage(context, uri, role)
                },
                onDeleteCloudRefFile = { meta ->
                  viewModel.deleteCloudReferenceFile(meta)
                },
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }
    }
  }
}
