package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.GeneratedFileRecord
import com.example.data.model.MonthlyPlan
import com.example.data.model.PlanStatus
import com.example.data.model.UserProfile
import com.example.ui.viewmodel.UiState

@Composable
fun DashboardScreen(
  profileState: UiState<UserProfile?>,
  plansState: UiState<List<MonthlyPlan>>,
  filesState: UiState<List<GeneratedFileRecord>>,
  isBusy: Boolean,
  onOpenPlan: (MonthlyPlan) -> Unit,
  onCreatePlanClick: () -> Unit,
  onCreatePlanFromFile: (
    uri: Uri,
    monthIndex: Int,
    monthName: String,
    academicYear: String,
    standard: String,
    subject: String,
    workingDays: Int,
  ) -> Unit,
  modifier: Modifier = Modifier,
) {
  val profile = (profileState as? UiState.Success)?.data
  val plans = (plansState as? UiState.Success)?.data.orEmpty()
  val files = (filesState as? UiState.Success)?.data.orEmpty()

  var searchQuery by remember { mutableStateOf("") }
  var selectedStandardFilter by remember { mutableStateOf("सर्व") }
  var pendingUploadUri by remember { mutableStateOf<Uri?>(null) }

  val filePickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      pendingUploadUri = uri
    }
  }

  val launchFileUpload = {
    filePickerLauncher.launch(
      arrayOf(
        "text/csv",
        "text/comma-separated-values",
        "text/tab-separated-values",
        "text/plain",
        "application/json",
        "*/*",
      )
    )
  }

  val availableStandards = remember(plans) {
    listOf("सर्व") + plans.map { it.standard }.distinct()
  }

  val filteredPlans = remember(plans, searchQuery, selectedStandardFilter) {
    plans.filter { plan ->
      val matchesStd = selectedStandardFilter == "सर्व" || plan.standard == selectedStandardFilter
      val q = searchQuery.trim()
      val matchesQuery = q.isBlank() ||
        plan.title.contains(q, ignoreCase = true) ||
        plan.monthName.contains(q, ignoreCase = true) ||
        plan.subject.contains(q, ignoreCase = true) ||
        plan.standard.contains(q, ignoreCase = true)
      matchesStd && matchesQuery
    }
  }

  val totalCompletedEntries = plans.sumOf { it.completedEntries }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 760.dp),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 88.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Hero Welcome + KPI Strip
      item {
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.Top,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = "नमस्कार, ${profile?.fullName?.ifBlank { "शिक्षक महोदय" } ?: "शिक्षक महोदय"}",
                  style = MaterialTheme.typography.headlineSmall,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
                Text(
                  text = profile?.schoolName?.ifBlank { "प्रोफाइलमध्ये शाळेचे नाव जोडा" }
                    ?: "प्रोफाइलमध्ये शाळेचे नाव जोडा",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                )
              }
              Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = CircleShape,
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.CloudDone,
                    contentDescription = "क्लाउड सिंक सक्रिय",
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(15.dp),
                  )
                  Text(
                    text = "सिंक सक्रिय",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                  )
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              KpiChip(
                label = "मासिक पत्रके",
                value = "${plans.size}",
                modifier = Modifier.weight(1f),
              )
              KpiChip(
                label = "पूर्ण घटक",
                value = "$totalCompletedEntries",
                modifier = Modifier.weight(1f),
              )
              KpiChip(
                label = "निर्मित फाइल्स",
                value = "${files.size}",
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }

      // Quick Upload File to Generate Monthly Report Card
      item {
        Card(
          shape = MaterialTheme.shapes.medium,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.secondary),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.UploadFile,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondary,
              )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = "फाइल अपलोड करून अहवाल तयार करा",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
              Text(
                text = "CSV, TSV, TXT किंवा JSON फाइल निवडा व त्वरित मासिक अहवाल बनवा.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
              )
            }
            OutlinedButton(
              onClick = launchFileUpload,
              enabled = !isBusy,
              modifier = Modifier
                .height(48.dp)
                .testTag("upload_file_create_plan_button"),
            ) {
              Text("फाइल निवडा")
            }
          }
        }
      }

      // Search & Filter Controls
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("महिना, इयत्ता किंवा विषय शोधा...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("plans_search_input"),
          )

          if (availableStandards.size > 1) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              availableStandards.forEach { std ->
                FilterChip(
                  selected = selectedStandardFilter == std,
                  onClick = { selectedStandardFilter = std },
                  label = { Text(std) },
                )
              }
            }
          }
        }
      }

      when (plansState) {
        is UiState.Loading -> {
          item {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 40.dp),
              contentAlignment = Alignment.Center,
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                CircularProgressIndicator()
                Text("क्लाउडवरून पत्रके लोड होत आहेत...", style = MaterialTheme.typography.bodyMedium)
              }
            }
          }
        }

        is UiState.Error -> {
          item {
            Surface(
              color = MaterialTheme.colorScheme.errorContainer,
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = plansState.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(16.dp),
              )
            }
          }
        }

        is UiState.Success -> {
          if (filteredPlans.isEmpty()) {
            item {
              EmptyPlansCard(
                hasAnyPlans = plans.isNotEmpty(),
                isBusy = isBusy,
                onCreatePlanClick = onCreatePlanClick,
                onUploadFileClick = launchFileUpload,
              )
            }
          } else {
            items(filteredPlans, key = { it.id }) { plan ->
              MonthlyPlanCard(
                plan = plan,
                onClick = { onOpenPlan(plan) },
              )
            }
          }
        }
      }
    }
  }

  pendingUploadUri?.let { uri ->
    ImportFilePlanDialog(
      fileUri = uri,
      defaultAcademicYear = profile?.academicYear ?: "२०२६-२७",
      isBusy = isBusy,
      onDismiss = { pendingUploadUri = null },
      onConfirm = { monthIndex, monthName, academicYear, standard, subject, workingDays ->
        pendingUploadUri = null
        onCreatePlanFromFile(
          uri,
          monthIndex,
          monthName,
          academicYear,
          standard,
          subject,
          workingDays,
        )
      },
    )
  }
}

@Composable
private fun KpiChip(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f),
    shape = MaterialTheme.shapes.small,
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onPrimary,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.86f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun MonthlyPlanCard(
  plan: MonthlyPlan,
  onClick: () -> Unit,
) {
  val progress = if (plan.totalEntries > 0) {
    (plan.completedEntries.toFloat() / plan.totalEntries.toFloat()).coerceIn(0f, 1f)
  } else {
    0f
  }
  val status = plan.statusEnum
  val statusContainerColor = when (status) {
    PlanStatus.COMPLETED -> MaterialTheme.colorScheme.tertiaryContainer
    PlanStatus.IN_PROGRESS -> MaterialTheme.colorScheme.secondaryContainer
    PlanStatus.DRAFT -> MaterialTheme.colorScheme.primaryContainer
  }
  val statusTextColor = when (status) {
    PlanStatus.COMPLETED -> MaterialTheme.colorScheme.onTertiaryContainer
    PlanStatus.IN_PROGRESS -> MaterialTheme.colorScheme.onSecondaryContainer
    PlanStatus.DRAFT -> MaterialTheme.colorScheme.onPrimaryContainer
  }

  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .testTag("plan_card_${plan.id}"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            modifier = Modifier
              .size(44.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.CalendarMonth,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
            )
          }
          Column {
            Text(
              text = "${plan.monthName} • ${plan.academicYear}",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "${plan.standard}  |  ${plan.subject}",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }

        Surface(
          color = statusContainerColor,
          shape = CircleShape,
        ) {
          Text(
            text = status.marathiLabel,
            style = MaterialTheme.typography.labelSmall,
            color = statusTextColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      if (plan.title.isNotBlank()) {
        Text(
          text = plan.title,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "पूर्ण घटक: ${plan.completedEntries} / ${plan.totalEntries}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "कामाचे दिवस: ${plan.workingDays}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape),
          color = if (status == PlanStatus.COMPLETED) {
            MaterialTheme.colorScheme.tertiary
          } else {
            MaterialTheme.colorScheme.secondary
          },
          trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = if (plan.totalEntries > 0) Icons.Rounded.CheckCircle else Icons.Rounded.Description,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = "तपशील पहा व PDF तयार करा",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
          contentDescription = "पत्रक उघडा",
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun EmptyPlansCard(
  hasAnyPlans: Boolean,
  isBusy: Boolean,
  onCreatePlanClick: () -> Unit,
  onUploadFileClick: () -> Unit,
) {
  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Image(
        painter = painterResource(id = R.drawable.img_empty_plans_1796744106358),
        contentDescription = "रिकामे मासिक नियोजन नोंदवही चित्र",
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .fillMaxWidth()
          .height(170.dp)
          .clip(MaterialTheme.shapes.medium),
      )
      Text(
        text = if (hasAnyPlans) "शोध निकषानुसार पत्रक सापडले नाही" else "तुमचे पहिले मासिक नियोजन पत्रक तयार करा",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
      )
      Text(
        text = if (hasAnyPlans) {
          "कृपया वेगळा विषय, इयत्ता किंवा महिना निवडून पहा."
        } else {
          "माहिती स्वतः भरा किंवा CSV / TXT / JSON फाइल अपलोड करून त्वरित मासिक अहवाल (PDF / CSV) तयार करा."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (!hasAnyPlans) {
        Button(
          onClick = onCreatePlanClick,
          enabled = !isBusy,
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("empty_create_plan_button"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("नवीन नियोजन तयार करा")
        }
        OutlinedButton(
          onClick = onUploadFileClick,
          enabled = !isBusy,
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("empty_upload_file_button"),
        ) {
          Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("फाइल अपलोड करून अहवाल तयार करा")
        }
      }
    }
  }
}
