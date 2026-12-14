package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.firebase.copyDebugTokenToClipboard
import com.example.data.firebase.forceRefreshAppCheckToken
import com.example.data.firebase.getAppCheckDiagnosticSummary
import com.example.data.firebase.isUsingDebugAppCheckProvider
import com.example.data.firebase.readStoredDebugToken
import com.example.data.firebase.resetToRecaptchaProvider
import com.example.data.firebase.resolveOrGenerateDebugToken
import com.example.data.firebase.saveManualDebugToken
import com.example.data.model.MarathiCurriculumDefaults
import com.example.data.model.UserProfile
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
  profileState: UiState<UserProfile?>,
  authEmail: String,
  authDisplayName: String,
  isBusy: Boolean,
  onSaveProfile: (
    fullName: String,
    email: String,
    designation: String,
    schoolName: String,
    kendra: String,
    udiseCode: String,
    talukaDistrict: String,
    academicYear: String,
    defaultClasses: String,
  ) -> Unit,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val loadedProfile = (profileState as? UiState.Success)?.data
  var diagSummary by remember { mutableStateOf(getAppCheckDiagnosticSummary(context)) }
  var manualTokenInput by remember { mutableStateOf("") }
  var diagFeedback by remember { mutableStateOf<String?>(null) }
  var fullName by remember(loadedProfile) {
    mutableStateOf(loadedProfile?.fullName?.ifBlank { authDisplayName } ?: authDisplayName)
  }
  var email by remember(loadedProfile) {
    mutableStateOf(loadedProfile?.email?.ifBlank { authEmail } ?: authEmail)
  }
  var designation by remember(loadedProfile) {
    mutableStateOf(loadedProfile?.designation?.ifBlank { "उपशिक्षक" } ?: "उपशिक्षक")
  }
  var schoolName by remember(loadedProfile) {
    mutableStateOf(loadedProfile?.schoolName.orEmpty())
  }
  var kendra by remember(loadedProfile) {
    mutableStateOf(loadedProfile?.kendra.orEmpty())
  }
  var udiseCode by remember(loadedProfile) {
    mutableStateOf(loadedProfile?.udiseCode.orEmpty())
  }
  var talukaDistrict by remember(loadedProfile) {
    mutableStateOf(loadedProfile?.talukaDistrict.orEmpty())
  }
  var academicYear by remember(loadedProfile) {
    mutableStateOf(loadedProfile?.academicYear?.ifBlank { "२०२६-२७" } ?: "२०२६-२७")
  }
  var defaultClasses by remember(loadedProfile) {
    mutableStateOf(loadedProfile?.defaultClasses.orEmpty())
  }

  LaunchedEffect(loadedProfile) {
    if (loadedProfile != null) {
      if (loadedProfile.fullName.isNotBlank()) fullName = loadedProfile.fullName
      if (loadedProfile.email.isNotBlank()) email = loadedProfile.email
      if (loadedProfile.designation.isNotBlank()) designation = loadedProfile.designation
      schoolName = loadedProfile.schoolName
      kendra = loadedProfile.kendra
      udiseCode = loadedProfile.udiseCode
      talukaDistrict = loadedProfile.talukaDistrict
      if (loadedProfile.academicYear.isNotBlank()) academicYear = loadedProfile.academicYear
      defaultClasses = loadedProfile.defaultClasses
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp, vertical = 14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 680.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Account Header Card
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(18.dp),
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier
              .size(56.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.secondary),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = fullName.trim().firstOrNull()?.uppercase() ?: "शि",
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onSecondary,
            )
          }
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = fullName.ifBlank { "शिक्षक खाते" },
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onPrimary,
            )
            Text(
              text = email.ifBlank { authEmail.ifBlank { "प्रमाणित खाते" } },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
            )
            Surface(
              color = MaterialTheme.colorScheme.tertiaryContainer,
              shape = CircleShape,
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.VerifiedUser,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onTertiaryContainer,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = "सुरक्षित क्लाउड खाते सक्रिय",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
              }
            }
          }
        }
      }

      if (profileState is UiState.Loading) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          Text("प्रोफाइल माहिती लोड होत आहे...", style = MaterialTheme.typography.bodySmall)
        }
      }

      if (profileState is UiState.Error) {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = profileState.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      // Teacher Details Form Card
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = "शिक्षक व शाळा तपशील",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "ही माहिती प्रत्येक PDF आणि CSV मासिक नियोजन पत्रकावर आपोआप छापली जाईल.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          OutlinedTextField(
            value = fullName,
            onValueChange = { if (it.length <= 100) fullName = it },
            label = { Text("शिक्षकाचे पूर्ण नाव *") },
            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("profile_name_input"),
          )

          OutlinedTextField(
            value = email,
            onValueChange = {},
            readOnly = true,
            label = { Text("नोंदणीकृत ईमेल (Google Auth)") },
            leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )

          Text(
            text = "पदनाम निवडा",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            MarathiCurriculumDefaults.designations.forEach { role ->
              FilterChip(
                selected = designation == role,
                onClick = { designation = role },
                label = { Text(role) },
                leadingIcon = if (designation == role) {
                  { Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else null,
              )
            }
          }

          OutlinedTextField(
            value = schoolName,
            onValueChange = { if (it.length <= 150) schoolName = it },
            label = { Text("शाळेचे नाव") },
            placeholder = { Text("उदा. जि.प. प्राथमिक शाळा, ...") },
            leadingIcon = { Icon(Icons.Rounded.School, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("profile_school_input"),
          )

          OutlinedTextField(
            value = kendra,
            onValueChange = { if (it.length <= 100) kendra = it },
            label = { Text("केंद्र (Kendra)") },
            placeholder = { Text("उदा. केंद्र शाळा ...") },
            leadingIcon = { Icon(Icons.Rounded.LocationOn, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("profile_kendra_input"),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedTextField(
              value = udiseCode,
              onValueChange = { if (it.length <= 30) udiseCode = it },
              label = { Text("यु-डायस (UDISE)") },
              leadingIcon = { Icon(Icons.Rounded.Badge, contentDescription = null) },
              singleLine = true,
              modifier = Modifier
                .weight(1f)
                .testTag("profile_udise_input"),
            )
            OutlinedTextField(
              value = academicYear,
              onValueChange = { if (it.length <= 30) academicYear = it },
              label = { Text("शैक्षणिक वर्ष") },
              singleLine = true,
              modifier = Modifier
                .weight(1f)
                .testTag("profile_year_input"),
            )
          }

          OutlinedTextField(
            value = talukaDistrict,
            onValueChange = { if (it.length <= 100) talukaDistrict = it },
            label = { Text("तालुका व जिल्हा") },
            leadingIcon = { Icon(Icons.Rounded.LocationOn, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("profile_district_input"),
          )

          OutlinedTextField(
            value = defaultClasses,
            onValueChange = { if (it.length <= 100) defaultClasses = it },
            label = { Text("शिकवत असलेल्या इयत्ता") },
            placeholder = { Text("उदा. इयत्ता ४ थी, ५ वी") },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("profile_classes_input"),
          )

          Button(
            onClick = {
              onSaveProfile(
                fullName,
                email,
                designation,
                schoolName,
                kendra,
                udiseCode,
                talukaDistrict,
                academicYear,
                defaultClasses,
              )
            },
            enabled = !isBusy,
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("save_profile_button"),
          ) {
            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("प्रोफाइल माहिती जतन करा", style = MaterialTheme.typography.labelLarge)
          }
        }
      }

      // Cross-device Sync & Web Companion Info Card
      Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.Rounded.CloudSync,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "क्लाउड सिंक व वेब पोर्टल प्रवेश",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
              text = "तुमची सर्व मासिक नियोजन पत्रके, आठवडावार नोंदी आणि तयार केलेल्या PDF/CSV फाइल्स सुरक्षित Firebase Firestore क्लाउडवर जतन केल्या जातात. याच खात्याने वेब अ‍ॅपवरून लॉगिन केल्यास तुमच्या सर्व फाइल्स त्वरित उपलब्ध होतील.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        }
      }

      // AI & App Check Diagnostics Card
      Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().testTag("profile_appcheck_diag_card"),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
              text = "AI व Firebase App Check निदान",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Text(
            text = diagSummary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedButton(
            onClick = {
              scope.launch {
                diagFeedback = "App Check टोकन तपासत आहे..."
                forceRefreshAppCheckToken(context).fold(
                  onSuccess = { token ->
                    val tail = token.takeLast(8)
                    diagSummary = getAppCheckDiagnosticSummary(context)
                    diagFeedback = "App Check टोकन यशस्वीरीत्या मिळाला (...$tail). आता AI नियोजन वापरण्यास तयार आहे."
                  },
                  onFailure = { err ->
                    diagSummary = getAppCheckDiagnosticSummary(context)
                    diagFeedback = "App Check टोकन मिळवण्यात अडचण: ${err.localizedMessage ?: err.message ?: "अज्ञात त्रुटी"}"
                  },
                )
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("profile_test_appcheck_button"),
          ) {
            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("App Check Token तपासा व रिफ्रेश करा")
          }
          if (BuildConfig.DEBUG) {
            if (isUsingDebugAppCheckProvider()) {
              OutlinedButton(
                onClick = {
                  val switched = resetToRecaptchaProvider(context)
                  diagSummary = getAppCheckDiagnosticSummary(context)
                  diagFeedback = if (switched) {
                    "स्वयंचलित reCAPTCHA सुरक्षा सक्रिय झाली. आता कोणत्याही उपकरणावर Debug Token ची गरज नाही."
                  } else {
                    "recaptcha_site_key उपलब्ध नाही."
                  }
                },
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .testTag("profile_reset_recaptcha_button"),
              ) {
                Text("स्वयंचलित reCAPTCHA मोडवर परत जा")
              }
            }

            Text(
              text = "खालील Debug Token पर्याय फक्त डेव्हलपर / एमुलेटर चाचणीसाठी आहेत:",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedButton(
              onClick = {
                scope.launch {
                  val token = resolveOrGenerateDebugToken(context)
                  diagSummary = getAppCheckDiagnosticSummary(context)
                  if (!token.isNullOrBlank()) {
                    copyDebugTokenToClipboard(context, token)
                    diagFeedback = "डिव्हाइस Debug Token क्लिपबोर्डवर कॉपी झाला."
                  } else {
                    diagFeedback = "स्थानिक Debug Token तयार झालेला नाही (reCAPTCHA सक्रिय आहे)."
                  }
                }
              },
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("profile_copy_debug_token_button"),
            ) {
              Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("डेव्हलपर Debug Token कॉपी करा")
            }

            OutlinedTextField(
              value = manualTokenInput,
              onValueChange = { if (it.length <= 128) manualTokenInput = it },
              label = { Text("नोंदणीकृत Debug Token पेस्ट करा (फक्त डेव्हलपर)") },
              placeholder = { Text(readStoredDebugToken(context)?.let { "सद्य: ${it.take(8)}..." } ?: "UUID Token") },
              singleLine = true,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_manual_debug_token_input"),
            )
            OutlinedButton(
              onClick = {
                saveManualDebugToken(context, manualTokenInput).fold(
                  onSuccess = {
                    manualTokenInput = ""
                    diagSummary = getAppCheckDiagnosticSummary(context)
                    diagFeedback = "डेव्हलपर Debug Token जतन झाला."
                  },
                  onFailure = { err ->
                    diagFeedback = err.localizedMessage ?: "Token जतन करता आला नाही."
                  },
                )
              },
              enabled = manualTokenInput.isNotBlank(),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("profile_save_debug_token_button"),
            ) {
              Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Debug Token जतन करा")
            }
          }
          if (!diagFeedback.isNullOrBlank()) {
            Text(
              text = diagFeedback.orEmpty(),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }

      // Sign Out Button
      OutlinedButton(
        onClick = onSignOut,
        colors = ButtonDefaults.outlinedButtonColors(
          contentColor = MaterialTheme.colorScheme.error,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp)
          .testTag("sign_out_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.Logout,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("खात्यातून लॉगआउट करा", style = MaterialTheme.typography.labelLarge)
      }

      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}
