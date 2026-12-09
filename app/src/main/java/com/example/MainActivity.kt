package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.PatrakRepository
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.signOutUser
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CreateOrEditPlanDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GeneratedFilesScreen
import com.example.ui.screens.PlanDetailScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.MashikNiyojanTheme
import com.example.ui.viewmodel.PatrakViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppTab(
  val title: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val tag: String,
) {
  PLANS("नियोजन", Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth, "nav_plans"),
  FILES("फाइल्स", Icons.Rounded.FolderCopy, Icons.Outlined.FolderCopy, "nav_files"),
  PROFILE("प्रोफाइल", Icons.Rounded.Person, Icons.Outlined.Person, "nav_profile"),
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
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
  val viewModel: PatrakViewModel = viewModel(
    key = user.uid,
    factory = viewModelFactory {
      initializer {
        val app = checkNotNull(this[APPLICATION_KEY]) {
          "APPLICATION_KEY missing from CreationExtras"
        }
        val databaseId = app.getString(R.string.firestore_database_id)
        val db = FirebaseFirestore.getInstance(databaseId)
        PatrakViewModel(PatrakRepository(db), user.uid)
      }
    },
  )

  LaunchedEffect(user.uid) {
    viewModel.ensureProfileInitialized(user)
  }

  val profileState by viewModel.profileState.collectAsStateWithLifecycle()
  val plansState by viewModel.plansState.collectAsStateWithLifecycle()
  val filesState by viewModel.filesState.collectAsStateWithLifecycle()
  val activePlanId by viewModel.selectedPlanId.collectAsStateWithLifecycle()
  val activeEntriesState by viewModel.activeEntriesState.collectAsStateWithLifecycle()
  val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
  val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  var selectedTab by rememberSaveable { mutableStateOf(AppTab.PLANS) }
  var showCreatePlanDialog by remember { mutableStateOf(false) }

  LaunchedEffect(actionMessage) {
    val msg = actionMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearActionMessage()
    }
  }

  val allPlans = (plansState as? UiState.Success)?.data.orEmpty()
  val activePlan = remember(allPlans, activePlanId) {
    allPlans.firstOrNull { it.id == activePlanId }
  }
  val loadedProfile = (profileState as? UiState.Success)?.data

  if (activePlan != null) {
    PlanDetailScreen(
      plan = activePlan,
      profile = loadedProfile,
      entriesState = activeEntriesState,
      isBusy = isBusy,
      snackbarHostState = snackbarHostState,
      onBack = { viewModel.closePlan() },
      onUpdatePlan = { title, monthIdx, monthName, year, std, subj, days, notes, onDone ->
        viewModel.updatePlanMetadata(
          planId = activePlan.id,
          title = title,
          monthIndex = monthIdx,
          monthName = monthName,
          academicYear = year,
          standard = std,
          subject = subj,
          workingDays = days,
          notes = notes,
          onDone = onDone,
        )
      },
      onDeletePlan = {
        viewModel.deletePlan(activePlan.id) {}
      },
      onSaveEntry = { entryId, week, unit, subUnit, outcomes, method, aids, evalMethod, hw, periods, completed, entries, onDone ->
        viewModel.saveEntry(
          planId = activePlan.id,
          entryId = entryId,
          weekLabel = week,
          unitName = unit,
          subUnit = subUnit,
          learningOutcomes = outcomes,
          teachingMethod = method,
          teachingAids = aids,
          evaluationMethod = evalMethod,
          homeworkActivity = hw,
          periodsCount = periods,
          completed = completed,
          existingEntries = entries,
          onDone = onDone,
        )
      },
      onToggleEntryCompleted = { entryId, completed, entries ->
        viewModel.toggleEntryCompleted(activePlan.id, entryId, completed, entries)
      },
      onDeleteEntry = { entryId, entries ->
        viewModel.deleteEntry(activePlan.id, entryId, entries)
      },
      onImportFile = { uri, entries ->
        viewModel.importFileIntoExistingPlan(context, uri, activePlan.id, entries)
      },
      onExportPatrak = { entries, format ->
        viewModel.exportAndSyncPatrak(context, activePlan, entries, loadedProfile, format)
      },
    )
  } else {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val useRail = maxWidth >= 700.dp

      Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
          TopAppBar(
            title = {
              Column {
                Text(
                  text = when (selectedTab) {
                    AppTab.PLANS -> "मासिक नियोजन पत्रक"
                    AppTab.FILES -> "निर्मित फाइल्स"
                    AppTab.PROFILE -> "शिक्षक प्रोफाइल"
                  },
                  style = MaterialTheme.typography.headlineSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = "रिअल-टाइम क्लाउड सिंक",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            },
            colors = TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.background,
            ),
          )
        },
        bottomBar = {
          if (!useRail) {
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
                    )
                  },
                  modifier = Modifier.testTag(tab.tag),
                )
              }
            }
          }
        },
        floatingActionButton = {
          if (selectedTab == AppTab.PLANS) {
            ExtendedFloatingActionButton(
              onClick = { showCreatePlanDialog = true },
              icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
              text = { Text("नवीन पत्रक") },
              containerColor = MaterialTheme.colorScheme.secondary,
              contentColor = MaterialTheme.colorScheme.onSecondary,
              modifier = Modifier.testTag("create_plan_fab"),
            )
          }
        },
      ) { innerPadding ->
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
        ) {
          if (useRail) {
            NavigationRail(
              modifier = Modifier.fillMaxHeight(),
              containerColor = MaterialTheme.colorScheme.surface,
            ) {
              Spacer(modifier = Modifier.weight(0.1f))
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
                  label = { Text(tab.title) },
                  modifier = Modifier.testTag(tab.tag),
                )
              }
              Spacer(modifier = Modifier.weight(1f))
            }
          }

          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Top,
          ) {
            when (selectedTab) {
              AppTab.PLANS -> DashboardScreen(
                profileState = profileState,
                plansState = plansState,
                filesState = filesState,
                isBusy = isBusy,
                onOpenPlan = { plan -> viewModel.openPlan(plan.id) },
                onCreatePlanClick = { showCreatePlanDialog = true },
                onCreatePlanFromFile = { uri, monthIdx, monthName, year, std, subj, days ->
                  viewModel.createPlanFromUploadedFile(
                    context = context,
                    uri = uri,
                    monthIndex = monthIdx,
                    monthName = monthName,
                    academicYear = year,
                    standard = std,
                    subject = subj,
                    workingDays = days,
                  )
                },
              )

              AppTab.FILES -> GeneratedFilesScreen(
                filesState = filesState,
                isBusy = isBusy,
                onDownloadAndShare = { record ->
                  viewModel.reExportCloudFile(context, record)
                },
                onDeleteFile = { fileId ->
                  viewModel.deleteCloudFile(fileId)
                },
              )

              AppTab.PROFILE -> ProfileScreen(
                profileState = profileState,
                authEmail = user.email.orEmpty(),
                authDisplayName = user.displayName.orEmpty(),
                isBusy = isBusy,
                onSaveProfile = { name, email, desig, school, udise, dist, year, classes ->
                  viewModel.updateProfile(
                    fullName = name,
                    email = email,
                    designation = desig,
                    schoolName = school,
                    udiseCode = udise,
                    talukaDistrict = dist,
                    academicYear = year,
                    defaultClasses = classes,
                  )
                },
                onSignOut = onSignOut,
              )
            }
          }
        }
      }
    }
  }

  if (showCreatePlanDialog) {
    CreateOrEditPlanDialog(
      existingPlan = null,
      defaultAcademicYear = loadedProfile?.academicYear ?: "२०२६-२७",
      isBusy = isBusy,
      onDismiss = { showCreatePlanDialog = false },
      onConfirm = { title, monthIdx, monthName, year, std, subj, days, notes ->
        viewModel.createPlan(
          title = title,
          monthIndex = monthIdx,
          monthName = monthName,
          academicYear = year,
          standard = std,
          subject = subj,
          workingDays = days,
          notes = notes,
          onCreated = {
            showCreatePlanDialog = false
          },
        )
      },
    )
  }
}
