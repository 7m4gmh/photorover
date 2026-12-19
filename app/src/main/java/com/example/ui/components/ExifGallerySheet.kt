package com.example.ui.components

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.CapturedPhotoRecord
import com.example.ui.theme.CineAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurfaceElevated
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ExifGalleryOverlay(
  photos: List<CapturedPhotoRecord>,
  selectedPhoto: CapturedPhotoRecord?,
  onSelectPhoto: (CapturedPhotoRecord) -> Unit,
  onBuildCsvReport: () -> String,
  onExportMessage: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  BackHandler(onBack = onDismiss)

  val context = LocalContext.current
  val csvSaveLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
      if (uri != null) {
        runCatching {
          val csv = onBuildCsvReport()
          context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(csv.toByteArray(Charsets.UTF_8))
          }
          onExportMessage("EXIFログCSVを保存しました")
        }.onFailure { err ->
          onExportMessage("保存エラー: ${err.message ?: "失敗"}")
        }
      }
    }

  Scaffold(
    containerColor = ObsidianBg,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.exif_inspector_title),
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text = "Pictures/GeoShutter · ${photos.size}枚",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (photos.isNotEmpty()) {
            OutlinedButton(
              onClick = {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                csvSaveLauncher.launch("geoshutter_exif_$stamp.csv")
              },
              modifier = Modifier.testTag("export_csv_button"),
            ) {
              Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("CSV保存", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.width(6.dp))
          }
          IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_gallery_button")) {
            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_close))
          }
        }
      }
    },
  ) { innerPadding ->
    if (photos.isEmpty()) {
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding).padding(32.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(
            Icons.Default.PhotoCamera,
            contentDescription = null,
            tint = CineAmber,
            modifier = Modifier.size(48.dp),
          )
          Text(
            text = stringResource(R.string.exif_empty_title),
            style = MaterialTheme.typography.titleMedium,
          )
          Text(
            text = stringResource(R.string.exif_empty_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      val current = selectedPhoto ?: photos.first()
      BoxWithConstraints(
        modifier = Modifier.fillMaxSize().padding(innerPadding).navigationBarsPadding(),
      ) {
        val isWide = maxWidth >= 700.dp
        if (isWide) {
          Row(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            Column(
              modifier = Modifier.weight(1f).fillMaxHeight(),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              AsyncImage(
                model = current.uri,
                contentDescription = current.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(14.dp)),
              )
              PhotoThumbnailStrip(photos, current, onSelectPhoto)
            }
            ExifDetailList(
              record = current,
              onSharePhoto = {
                val shareIntent =
                  Intent(Intent.ACTION_SEND).apply {
                    type = "image/jpeg"
                    putExtra(Intent.EXTRA_STREAM, current.uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                  }
                context.startActivity(Intent.createChooser(shareIntent, "静止画を共有"))
              },
              modifier = Modifier.weight(1f).fillMaxHeight(),
            )
          }
        } else {
          Column(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            AsyncImage(
              model = current.uri,
              contentDescription = current.displayName,
              contentScale = ContentScale.Fit,
              modifier = Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(14.dp)),
            )
            PhotoThumbnailStrip(photos, current, onSelectPhoto)
            ExifDetailList(
              record = current,
              onSharePhoto = {
                val shareIntent =
                  Intent(Intent.ACTION_SEND).apply {
                    type = "image/jpeg"
                    putExtra(Intent.EXTRA_STREAM, current.uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                  }
                context.startActivity(Intent.createChooser(shareIntent, "静止画を共有"))
              },
              modifier = Modifier.fillMaxWidth().weight(1f),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PhotoThumbnailStrip(
  photos: List<CapturedPhotoRecord>,
  selected: CapturedPhotoRecord,
  onSelect: (CapturedPhotoRecord) -> Unit,
) {
  LazyRow(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    contentPadding = PaddingValues(vertical = 4.dp),
  ) {
    items(photos, key = { it.uri.toString() }) { item ->
      val isSelected = item.uri == selected.uri
      Surface(
        shape = RoundedCornerShape(10.dp),
        border =
          if (isSelected) BorderStroke(2.dp, CineAmber)
          else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.size(64.dp).clickable { onSelect(item) },
      ) {
        AsyncImage(
          model = item.uri,
          contentDescription = item.displayName,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }
}

@Composable
private fun ExifDetailList(
  record: CapturedPhotoRecord,
  onSharePhoto: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = ObsidianSurfaceElevated,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
  ) {
    LazyColumn(
      contentPadding = PaddingValues(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = record.displayName,
            style = MaterialTheme.typography.titleMedium,
            color = CineAmber,
            modifier = Modifier.weight(1f),
          )
          IconButton(onClick = onSharePhoto, modifier = Modifier.testTag("share_photo_button")) {
            Icon(Icons.Default.Share, contentDescription = "静止画を共有", tint = CineAmber)
          }
        }
        Spacer(Modifier.height(4.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
      }
      items(record.exifSummary.allFields) { field ->
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Top,
        ) {
          Text(
            text = field.label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(136.dp),
          )
          Text(
            text = field.value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
      }
    }
  }
}
