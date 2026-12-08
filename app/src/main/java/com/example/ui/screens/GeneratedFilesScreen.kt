package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Visibility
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ExportFileFormat
import com.example.data.model.GeneratedFileRecord
import com.example.ui.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GeneratedFilesScreen(
  filesState: UiState<List<GeneratedFileRecord>>,
  isBusy: Boolean,
  onDownloadAndShare: (GeneratedFileRecord) -> Unit,
  onDeleteFile: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var formatFilter by remember { mutableStateOf("सर्व") }
  var previewRecord by remember { mutableStateOf<GeneratedFileRecord?>(null) }
  val files = (filesState as? UiState.Success)?.data.orEmpty()

  val filteredFiles = remember(files, formatFilter) {
    when (formatFilter) {
      "PDF" -> files.filter { it.fileFormat == ExportFileFormat.PDF.name }
      "CSV" -> files.filter { it.fileFormat == ExportFileFormat.CSV.name }
      else -> files
    }
  }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 760.dp),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Card(
          shape = MaterialTheme.shapes.medium,
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
          ),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.CloudDone,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = "निर्मित फाइल्स (मोबाईल व वेब क्लाउड सिंक)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Text(
                text = "तुम्ही तयार केलेली सर्व PDF व CSV पत्रके येथे सुरक्षित आहेत. कोणत्याही डिव्हाइसवरून किंवा वेब लॉगिनवरून पुन्हा डाउनलोड करा.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }
        }
      }

      item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf("सर्व", "PDF", "CSV").forEach { fmt ->
            FilterChip(
              selected = formatFilter == fmt,
              onClick = { formatFilter = fmt },
              label = { Text(fmt) },
            )
          }
        }
      }

      when (filesState) {
        is UiState.Loading -> {
          item {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 36.dp),
              contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator()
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
                text = filesState.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(14.dp),
              )
            }
          }
        }

        is UiState.Success -> {
          if (filteredFiles.isEmpty()) {
            item {
              Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = "अद्याप कोणतीही फाइल तयार केलेली नाही",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Text(
                    text = "'नियोजन' टॅबमधून कोणतेही पत्रक उघडून 'PDF तयार करा' किंवा 'CSV फाइल' वर क्लिक करा.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          } else {
            items(filteredFiles, key = { it.id }) { file ->
              GeneratedFileCard(
                record = file,
                isBusy = isBusy,
                onPreview = { previewRecord = file },
                onDownload = { onDownloadAndShare(file) },
                onDelete = { onDeleteFile(file.id) },
              )
            }
          }
        }
      }
    }
  }

  if (previewRecord != null) {
    val rec = previewRecord!!
    AlertDialog(
      onDismissRequest = { previewRecord = null },
      title = {
        Text(
          text = rec.title,
          style = MaterialTheme.typography.titleMedium,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      },
      text = {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "${rec.monthName} (${rec.academicYear}) • ${rec.standard} • ${rec.subject}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
          )
          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = rec.csvContent.ifBlank { "मजकूर उपलब्ध नाही." },
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.padding(10.dp),
            )
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            previewRecord = null
            onDownloadAndShare(rec)
          },
        ) {
          Text("डाउनलोड / शेअर")
        }
      },
      dismissButton = {
        TextButton(onClick = { previewRecord = null }) {
          Text("बंद करा")
        }
      },
    )
  }
}

@Composable
private fun GeneratedFileCard(
  record: GeneratedFileRecord,
  isBusy: Boolean,
  onPreview: () -> Unit,
  onDownload: () -> Unit,
  onDelete: () -> Unit,
) {
  val isPdf = record.fileFormat == ExportFileFormat.PDF.name
  val dateStr = remember(record.createdAt) {
    val date = record.createdAt?.toDate() ?: Date()
    SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(date)
  }

  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("generated_file_card_${record.id}"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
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
              .size(42.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(
                if (isPdf) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.tertiaryContainer
              ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = if (isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.TableChart,
              contentDescription = null,
              tint = if (isPdf) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = record.title,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${record.monthName} • ${record.standard} • ${record.subject}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "$dateStr • ${record.rowCount} घटक",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = CircleShape,
        ) {
          Text(
            text = record.fileFormat,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Button(
          onClick = onDownload,
          enabled = !isBusy,
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("download_file_${record.id}"),
        ) {
          Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("डाउनलोड / शेअर")
        }

        OutlinedButton(
          onClick = onPreview,
          modifier = Modifier
            .height(48.dp)
            .testTag("preview_file_${record.id}"),
        ) {
          Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("पहा")
        }

        IconButton(onClick = onDelete) {
          Icon(
            Icons.Rounded.Delete,
            contentDescription = "फाइल हटवा",
            tint = MaterialTheme.colorScheme.error,
          )
        }
      }
    }
  }
}
