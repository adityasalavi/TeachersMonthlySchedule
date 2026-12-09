package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.MonthlyPlan
import com.example.data.model.PlanEntry
import com.example.data.model.VerificationCheckItem
import com.example.ui.theme.IbmPlexMonoFontFamily

data class RegisterColumnSpec(
  val fieldKey: String,
  val label: String,
  val width: Dp,
  val getter: (PlanEntry) -> String,
)

val REGISTER_SCROLLABLE_COLUMNS = listOf(
  RegisterColumnSpec("content", "२. आशय", 150.dp) { it.displayContent },
  RegisterColumnSpec("learningOutcomes", "३. अध्ययन निष्पत्ती", 180.dp) { it.learningOutcomes },
  RegisterColumnSpec("microOutcomes", "४. सूक्ष्म निष्पत्ती", 170.dp) { it.microOutcomes },
  RegisterColumnSpec("teacherGuidedSession", "५. शिक्षक मार्गदर्शित", 180.dp) { it.teacherGuidedSession.ifBlank { it.teachingMethod } },
  RegisterColumnSpec("groupWorkSession", "६. गटकार्य कृती", 160.dp) { it.groupWorkSession },
  RegisterColumnSpec("individualPractice", "७. वैयक्तिक सराव", 165.dp) { it.displayIndividualPractice },
  RegisterColumnSpec("materialsAndPrep", "८. साहित्य व तयारी", 155.dp) { it.displayMaterials },
  RegisterColumnSpec("assessment", "९. मूल्यमापन", 155.dp) { it.displayAssessment },
  RegisterColumnSpec("parentActivities", "१०. पालक उपक्रम", 160.dp) { it.parentActivities },
)

@Composable
fun TenColumnRegisterTable(
  entries: List<PlanEntry>,
  canDeleteRow: Boolean,
  onTapCell: (entry: PlanEntry, fieldKey: String, label: String, currentValue: String) -> Unit,
  onAddRow: () -> Unit,
  onDeleteRow: (PlanEntry) -> Unit,
) {
  val horizontalScroll = rememberScrollState()
  val borderColor = MaterialTheme.colorScheme.outline
  val stickyWidth = 158.dp

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "कोणत्याही रकान्यावर टॅप करून थेट संपादन करा →",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Button(
        onClick = onAddRow,
        modifier = Modifier.height(48.dp).testTag("table_add_row_button"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("नवीन ओळ", style = MaterialTheme.typography.labelMedium)
      }
    }

    Card(
      shape = MaterialTheme.shapes.small,
      border = BorderStroke(1.dp, borderColor),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column {
        // Table Header Row (Sticky Col 1 + Scrollable Cols 2..10 + Delete Col)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(MaterialTheme.colorScheme.primary),
        ) {
          Box(
            modifier = Modifier
              .width(stickyWidth)
              .fillMaxHeight()
              .border(0.5.dp, borderColor)
              .padding(8.dp),
            contentAlignment = Alignment.CenterStart,
          ) {
            Text(
              text = "१. विषय व घटक / पाठ",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimary,
            )
          }
          Row(modifier = Modifier.horizontalScroll(horizontalScroll)) {
            REGISTER_SCROLLABLE_COLUMNS.forEach { col ->
              Box(
                modifier = Modifier
                  .width(col.width)
                  .fillMaxHeight()
                  .border(0.5.dp, borderColor)
                  .padding(8.dp),
                contentAlignment = Alignment.CenterStart,
              ) {
                Text(
                  text = col.label,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
              }
            }
            Box(
              modifier = Modifier
                .width(56.dp)
                .fillMaxHeight()
                .border(0.5.dp, borderColor)
                .padding(8.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "हटवा",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary,
              )
            }
          }
        }

        // Data Rows
        entries.forEachIndexed { idx, entry ->
          val rowBg = if (idx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .height(IntrinsicSize.Min)
              .background(rowBg),
          ) {
            // Sticky Column 1: Index + Subject + Lesson Unit
            Column(
              modifier = Modifier
                .width(stickyWidth)
                .fillMaxHeight()
                .border(0.5.dp, borderColor)
                .clickable {
                  onTapCell(entry, "lessonUnit", "१. घटक / पाठाचे नाव", entry.displayLessonUnit)
                }
                .padding(8.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = "#${idx + 1}",
                  fontFamily = IbmPlexMonoFontFamily,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
                if (entry.subjectName.isNotBlank()) {
                  Text(
                    text = entry.subjectName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              Text(
                text = entry.displayLessonUnit.ifBlank { "—" },
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
              )
            }

            // Horizontally Scrollable Columns 2..10
            Row(modifier = Modifier.horizontalScroll(horizontalScroll)) {
              REGISTER_SCROLLABLE_COLUMNS.forEach { col ->
                val value = col.getter(entry)
                Box(
                  modifier = Modifier
                    .width(col.width)
                    .fillMaxHeight()
                    .border(0.5.dp, borderColor)
                    .clickable { onTapCell(entry, col.fieldKey, col.label, value) }
                    .padding(8.dp),
                ) {
                  Text(
                    text = value.ifBlank { "—" },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (value.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              Box(
                modifier = Modifier
                  .width(56.dp)
                  .fillMaxHeight()
                  .border(0.5.dp, borderColor),
                contentAlignment = Alignment.Center,
              ) {
                IconButton(
                  onClick = { onDeleteRow(entry) },
                  enabled = canDeleteRow,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "ओळ हटवा",
                    tint = if (canDeleteRow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnitDetailCard(
  index: Int,
  entry: PlanEntry,
  canDeleteRow: Boolean,
  isRefining: Boolean,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
  onToggleCompleted: (Boolean) -> Unit,
  onRefineWithAi: () -> Unit,
) {
  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth().testTag("unit_detail_card_${entry.id}"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.weight(1f),
        ) {
          Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape) {
            Text(
              text = "#${index + 1}",
              fontFamily = IbmPlexMonoFontFamily,
              style = MaterialTheme.typography.labelSmall,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
          if (entry.subjectName.isNotBlank()) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = CircleShape) {
              Text(
                text = entry.subjectName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
          Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = CircleShape) {
            Text(
              text = "${entry.periodsCount} तासिका",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
        }
        Row {
          IconButton(onClick = onEdit) {
            Icon(Icons.Rounded.Edit, contentDescription = "संपादित करा", modifier = Modifier.size(18.dp))
          }
          IconButton(onClick = onDelete, enabled = canDeleteRow) {
            Icon(
              Icons.Rounded.Delete,
              contentDescription = "हटवा",
              tint = if (canDeleteRow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      Text(entry.displayLessonUnit, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
      DetailFieldRow("२. आशय", entry.displayContent)
      DetailFieldRow("३. अध्ययन निष्पत्ती", entry.learningOutcomes)
      DetailFieldRow("४. सूक्ष्म निष्पत्ती", entry.microOutcomes)
      DetailFieldRow("५. शिक्षक मार्गदर्शित", entry.teacherGuidedSession.ifBlank { entry.teachingMethod })
      DetailFieldRow("६. गटकार्य", entry.groupWorkSession)
      DetailFieldRow("७. वैयक्तिक सराव", entry.displayIndividualPractice)
      DetailFieldRow("८. साहित्य व तयारी", entry.displayMaterials)
      DetailFieldRow("९. मूल्यमापन", entry.displayAssessment)
      DetailFieldRow("१०. पालक उपक्रम", entry.parentActivities)

      Spacer(modifier = Modifier.height(4.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FilterChip(
          selected = entry.completed,
          onClick = { onToggleCompleted(!entry.completed) },
          leadingIcon = {
            Icon(
              imageVector = if (entry.completed) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          },
          label = { Text(if (entry.completed) "पूर्ण झाले" else "पूर्ण नोंदवा", style = MaterialTheme.typography.labelMedium) },
          modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_entry_completed_${entry.id}"),
        )

        FilledTonalButton(
          onClick = onRefineWithAi,
          enabled = !isRefining,
          modifier = Modifier.weight(1f).height(48.dp).testTag("refine_unit_button_${entry.id}"),
        ) {
          if (isRefining) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("सुधारत आहे...", maxLines = 1)
          } else {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("AI ने घटक सुधारा", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }
  }
}

@Composable
private fun DetailFieldRow(label: String, value: String) {
  if (value.isBlank()) return
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
  }
}

@Composable
fun QualityAndSourcesReportView(plan: MonthlyPlan) {
  val checklistItems = plan.resolvedChecklistItems
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Card(
      shape = MaterialTheme.shapes.medium,
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(
            imageVector = if (plan.annualPlanProvided) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
            contentDescription = null,
            tint = if (plan.annualPlanProvided) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
          )
          Text(
            text = if (plan.annualPlanProvided) "वार्षिक नियोजन संदर्भ वापरला आहे" else "वार्षिक नियोजन दिलेले नव्हते",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
        }
        if (plan.annualPlanStatus.isNotBlank()) {
          Text(plan.annualPlanStatus, style = MaterialTheme.typography.bodySmall)
        }
        if (plan.summaryNote.isNotBlank()) {
          Text("सारांश: ${plan.summaryNote}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    }

    ReportListCard("वापरलेले स्रोत व प्राधान्यक्रम", Icons.Rounded.FactCheck, plan.sourcePriorityUsed)
    ReportListCard("दस्तऐवजांमधील तफावत (Discrepancies)", Icons.Rounded.Warning, plan.discrepancies, isWarning = true)
    ReportListCard("गहाळ माहिती सूचना (Missing Info Notices)", Icons.Rounded.Info, plan.missingInfoNotices)
    StructuredVerificationChecklistCard(checklistItems)
  }
}

@Composable
private fun StructuredVerificationChecklistCard(items: List<VerificationCheckItem>) {
  if (items.isEmpty()) return
  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth().testTag("verification_checklist_card"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Rounded.FactCheck, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Text("शिक्षक पडताळणी यादी (Verification Checklist)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
      }

      items.forEach { item ->
        Surface(
          color = if (item.passed) {
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
          } else {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
          },
          shape = MaterialTheme.shapes.small,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(
                imageVector = if (item.passed) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule,
                contentDescription = if (item.passed) "पडताळलेले" else "पडताळणी बाकी",
                tint = if (item.passed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = item.criterion,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
              )
              Surface(
                color = if (item.passed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                shape = CircleShape,
              ) {
                Text(
                  text = if (item.passed) "पूर्ण" else "तपासा",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (item.passed) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSecondary,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
              }
            }
            if (item.note.isNotBlank()) {
              Text(
                text = item.note,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ReportListCard(
  title: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  items: List<String>,
  isWarning: Boolean = false,
) {
  if (items.isEmpty()) return
  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(
      containerColor = if (isWarning) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
      else MaterialTheme.colorScheme.surface,
    ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
      }
      items.forEach { item ->
        Text("• $item", style = MaterialTheme.typography.bodySmall)
      }
    }
  }
}
