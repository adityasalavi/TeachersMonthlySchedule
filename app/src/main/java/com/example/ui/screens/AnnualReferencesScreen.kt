package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AnnualReference
import com.example.data.model.MarathiCurriculumDefaults
import com.example.data.model.ReferenceFileMetadata
import com.example.data.model.ReferenceFileRole
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnnualReferencesScreen(
  refsState: UiState<List<AnnualReference>>,
  referenceFilesState: UiState<List<ReferenceFileMetadata>>,
  defaultAcademicYear: String,
  isBusy: Boolean,
  onSaveRef: (
    refId: String?,
    title: String,
    standard: String,
    subject: String,
    academicYear: String,
    referenceText: String,
    fileName: String,
    onDone: () -> Unit,
  ) -> Unit,
  onDeleteRef: (String) -> Unit,
  onLoadIntoPlanner: (AnnualReference) -> Unit,
  onUploadCloudRefUri: (Uri, ReferenceFileRole) -> Unit,
  onDeleteCloudRefFile: (ReferenceFileMetadata) -> Unit,
  modifier: Modifier = Modifier,
) {
  var showCloudDocsTab by remember { mutableStateOf(false) }
  var editingRef by remember { mutableStateOf<AnnualReference?>(null) }
  var showDialog by remember { mutableStateOf(false) }
  var gradeFilter by remember { mutableStateOf("सर्व") }
  var pendingUploadRole by remember { mutableStateOf(ReferenceFileRole.ANNUAL_PLAN) }
  var showUploadRoleDialog by remember { mutableStateOf(false) }

  val refs = (refsState as? UiState.Success)?.data.orEmpty()
  val cloudDocs = (referenceFilesState as? UiState.Success)?.data.orEmpty()
  val filtered = remember(refs, gradeFilter) {
    refs.filter { gradeFilter == "सर्व" || it.standard == gradeFilter }
  }

  val cloudDocPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) {
      onUploadCloudRefUri(uri, pendingUploadRole)
    }
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 820.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          SegmentedButton(
            selected = !showCloudDocsTab,
            onClick = { showCloudDocsTab = false },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
          ) {
            Text("वार्षिक संदर्भ (${refs.size})")
          }
          SegmentedButton(
            selected = showCloudDocsTab,
            onClick = { showCloudDocsTab = true },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
          ) {
            Text("क्लाउड दस्तऐवज (${cloudDocs.size})")
          }
        }
      }

      if (!showCloudDocsTab) {
        item {
          Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text(
                text = "वार्षिक संदर्भ संग्रह (Annual References)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = "इयत्ता व विषयानुसार तुमचे वार्षिक नियोजन किंवा पाठ्यपुस्तक अनुक्रमणिका येथे जतन करा आणि कोणत्याही महिन्यात एका क्लिकवर वापरा.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Button(
                onClick = {
                  editingRef = null
                  showDialog = true
                },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_annual_ref_button"),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("नवीन वार्षिक संदर्भ जोडा")
              }
            }
          }
        }

        if (refs.isNotEmpty()) {
          item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              (listOf("सर्व") + refs.map { it.standard }.distinct()).forEach { std ->
                FilterChip(
                  selected = gradeFilter == std,
                  onClick = { gradeFilter = std },
                  label = { Text(std, style = MaterialTheme.typography.labelSmall) },
                )
              }
            }
          }
        }

        when (refsState) {
          is UiState.Loading -> item {
            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
              CircularProgressIndicator()
            }
          }
          is UiState.Error -> item {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.small) {
              Text(refsState.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(14.dp))
            }
          }
          is UiState.Success -> {
            if (filtered.isEmpty()) {
              item {
                Card(
                  shape = MaterialTheme.shapes.medium,
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                    Text("अद्याप कोणताही वार्षिक संदर्भ जतन केलेला नाही", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("वरील बटणावरून तुमचा वार्षिक अभ्यासक्रम संदर्भ जोडा.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                }
              }
            } else {
              items(filtered, key = { it.id }) { ref ->
                Card(
                  shape = MaterialTheme.shapes.medium,
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                  modifier = Modifier.fillMaxWidth().testTag("annual_ref_card_${ref.id}"),
                ) {
                  Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(ref.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text("${ref.standard} • ${ref.subject} • ${ref.academicYear}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                      }
                      Row {
                        IconButton(onClick = { editingRef = ref; showDialog = true }) {
                          Icon(Icons.Rounded.Edit, contentDescription = "संपादित करा", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onDeleteRef(ref.id) }) {
                          Icon(Icons.Rounded.Delete, contentDescription = "हटवा", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                      }
                    }
                    Text(
                      text = ref.referenceText,
                      style = MaterialTheme.typography.bodySmall,
                      maxLines = 3,
                      overflow = TextOverflow.Ellipsis,
                    )
                    OutlinedButton(
                      onClick = { onLoadIntoPlanner(ref) },
                      modifier = Modifier.fillMaxWidth().height(48.dp).testTag("use_ref_${ref.id}"),
                    ) {
                      Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("नियोजन निर्मितीमध्ये लोड करा")
                    }
                  }
                }
              }
            }
          }
        }
      } else {
        item {
          Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text(
                text = "क्लाउड संदर्भ दस्तऐवज (Firebase Storage)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = "PDF, प्रतिमा, TXT, CSV किंवा MD स्वरूपातील अधिकृत वार्षिक नियोजन फाइल्स (१० MB पर्यंत) आपल्या खात्यात सुरक्षित ठेवा.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Button(
                onClick = { showUploadRoleDialog = true },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("upload_cloud_ref_doc_button"),
              ) {
                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("नवीन संदर्भ फाइल क्लाउडवर अपलोड करा")
              }
            }
          }
        }

        when (referenceFilesState) {
          is UiState.Loading -> item {
            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
              CircularProgressIndicator()
            }
          }
          is UiState.Error -> item {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.small) {
              Text(referenceFilesState.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(14.dp))
            }
          }
          is UiState.Success -> {
            if (cloudDocs.isEmpty()) {
              item {
                Card(
                  shape = MaterialTheme.shapes.medium,
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                    Text("अद्याप कोणतीही संदर्भ फाइल क्लाउडवर जतन केलेली नाही", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("वरील बटणाद्वारे फाइल निवडा आणि सर्व डिव्हाइसवर वापरा.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                }
              }
            } else {
              items(cloudDocs, key = { it.id }) { doc ->
                Card(
                  shape = MaterialTheme.shapes.medium,
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                  modifier = Modifier.fillMaxWidth().testTag("cloud_ref_doc_card_${doc.id}"),
                ) {
                  Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Text(doc.fileName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text("${doc.roleEnum.marathiLabel} • ${(doc.sizeBytes / 1024).coerceAtLeast(1)} KB", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onDeleteCloudRefFile(doc) }, enabled = !isBusy) {
                      Icon(Icons.Rounded.Delete, contentDescription = "फाइल हटवा", tint = MaterialTheme.colorScheme.error)
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (showUploadRoleDialog) {
    AlertDialog(
      onDismissRequest = { showUploadRoleDialog = false },
      title = { Text("दस्तऐवज प्रकार निवडा") },
      text = {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          ReferenceFileRole.entries.forEach { role ->
            FilterChip(
              selected = pendingUploadRole == role,
              onClick = { pendingUploadRole = role },
              label = { Text(role.marathiLabel) },
            )
          }
        }
      },
      confirmButton = {
        Button(onClick = {
          showUploadRoleDialog = false
          cloudDocPicker.launch(
            arrayOf(
              "application/pdf",
              "image/*",
              "text/plain",
              "text/csv",
              "text/comma-separated-values",
              "text/markdown",
              "*/*",
            )
          )
        }) { Text("फाइल निवडा") }
      },
      dismissButton = {
        TextButton(onClick = { showUploadRoleDialog = false }) { Text("रद्द करा") }
      },
    )
  }

  if (showDialog) {
    EditAnnualReferenceDialog(
      existing = editingRef,
      defaultYear = defaultAcademicYear,
      isBusy = isBusy,
      onDismiss = { showDialog = false },
      onSave = { title, std, subj, year, text, fileName ->
        onSaveRef(editingRef?.id, title, std, subj, year, text, fileName) {
          showDialog = false
        }
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditAnnualReferenceDialog(
  existing: AnnualReference?,
  defaultYear: String,
  isBusy: Boolean,
  onDismiss: () -> Unit,
  onSave: (String, String, String, String, String, String) -> Unit,
) {
  val context = LocalContext.current
  val keyId = existing?.id ?: "new_ref"
  var title by remember(keyId) { mutableStateOf(existing?.title.orEmpty()) }
  var selectedGrade by remember(keyId) { mutableStateOf(existing?.standard ?: MarathiCurriculumDefaults.standards[4]) }
  var selectedSubject by remember(keyId) { mutableStateOf(existing?.subject ?: "मराठी") }
  var customSubject by remember(keyId) { mutableStateOf("") }
  var academicYear by remember(keyId) { mutableStateOf(existing?.academicYear ?: defaultYear.ifBlank { "२०२६-२७" }) }
  var refText by remember(keyId) { mutableStateOf(existing?.referenceText.orEmpty()) }
  var fileName by remember(keyId) { mutableStateOf(existing?.fileName.orEmpty()) }

  val txtPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) {
      val text = context.contentResolver.openInputStream(uri)?.use {
        it.bufferedReader(Charsets.UTF_8).readText()
      }.orEmpty().trimStart('\uFEFF')
      if (text.isNotBlank()) {
        refText = text.take(40000)
        fileName = uri.lastPathSegment?.substringAfterLast('/').orEmpty()
      }
    }
  }

  AlertDialog(
    onDismissRequest = { if (!isBusy) onDismiss() },
    title = { Text(if (existing == null) "नवीन वार्षिक संदर्भ" else "संदर्भ संपादित करा") },
    text = {
      Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { if (it.length <= 150) title = it },
          label = { Text("शीर्षक *") },
          placeholder = { Text("उदा. इयत्ता ५ वी मराठी वार्षिक नियोजन") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Text("इयत्ता", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          MarathiCurriculumDefaults.standards.forEach { std ->
            FilterChip(selected = selectedGrade == std, onClick = { selectedGrade = std }, label = { Text(std, style = MaterialTheme.typography.labelSmall) })
          }
        }
        Text("विषय", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          (MarathiCurriculumDefaults.subjectsForGrade(selectedGrade) + selectedSubject).filter { it.isNotBlank() }.distinct().forEach { subj ->
            FilterChip(selected = selectedSubject == subj, onClick = { selectedSubject = subj }, label = { Text(subj, style = MaterialTheme.typography.labelSmall) })
          }
        }
        OutlinedTextField(
          value = customSubject,
          onValueChange = { if (it.length <= 60) customSubject = it },
          label = { Text("वेगळा विषय लिहा (ऐच्छिक)") },
          trailingIcon = {
            if (customSubject.isNotBlank()) {
              TextButton(onClick = {
                selectedSubject = customSubject.trim()
                customSubject = ""
              }) { Text("निवडा") }
            }
          },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = academicYear,
          onValueChange = { if (it.length <= 30) academicYear = it },
          label = { Text("शैक्षणिक वर्ष") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
          onClick = { txtPicker.launch(arrayOf("text/plain", "text/csv", "text/markdown", "*/*")) },
          modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
          Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("TXT / CSV / MD फाइलमधून मजकूर घ्या")
        }
        OutlinedTextField(
          value = refText,
          onValueChange = { if (it.length <= 40000) refText = it },
          label = { Text("वार्षिक नियोजन / पाठ यादी मजकूर *") },
          minLines = 4,
          maxLines = 8,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(title.trim().ifBlank { "$selectedGrade $selectedSubject संदर्भ" }, selectedGrade, selectedSubject, academicYear, refText, fileName) },
        enabled = !isBusy && refText.isNotBlank(),
      ) { Text("जतन करा") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isBusy) { Text("रद्द करा") }
    },
  )
}
