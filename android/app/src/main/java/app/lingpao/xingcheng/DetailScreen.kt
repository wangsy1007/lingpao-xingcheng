package app.lingpao.xingcheng

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(vm: TripViewModel, tripId: String, onBack: () -> Unit) {
    val ui by vm.detail.collectAsState()
    LaunchedEffect(tripId) { vm.loadDetail(tripId) }

    Scaffold(
        containerColor = Bg,
        topBar = {
            TopAppBar(
                title = { Text("行程详情") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Lime)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg, titleContentColor = Ink),
            )
        },
    ) { padding ->
        when {
            ui.tripId != tripId || (ui.detail == null && ui.error == null) -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = Lime)
                }
            }
            ui.detail == null -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(ui.error ?: "没有这段行程", color = Ink)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { vm.loadDetail(tripId) }) { Text("重试") }
                }
            }
            else -> DetailBody(
                detail = ui.detail!!,
                track = ui.track,
                modifier = Modifier.padding(padding),
            )
        }
    }
}

@Composable
private fun DetailBody(detail: TripDetail, track: Track?, modifier: Modifier = Modifier) {
    val trackForThis = track?.takeIf { it.tripId == detail.id && it.points.isNotEmpty() }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(formatRange(detail.startedAt, detail.endedAt), color = Muted)
        Text(formatKm(detail.distanceKm), color = Lime, fontSize = 36.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "${formatDuration(detail.durationMin)} · ${formatKwh(detail.energyKwh)} · ${formatEfficiency(detail.efficiency)}",
            color = Ink,
        )
        if (detail.reconstructed) {
            Banner("这段是靠里程跳变补记的，没有轨迹。", Amber)
        }
        if (detail.approxTime) {
            Banner("起止时间只是两次观测之间的近似值。", Amber)
        }
        if (detail.frozen) {
            Banner("这段在车端失联后收尾。", Amber)
        }
        if (detail.hasTrack && trackForThis != null) {
            Text("最近一段行程", color = Ink, fontWeight = FontWeight.SemiBold)
            MetricGrid(
                listOf(
                    "平均速度" to formatSpeed(detail.avgSpeedKmh),
                    "轨迹点数" to (detail.pointCount?.toString() ?: trackForThis.points.size.toString()),
                    "起始电量" to formatSoc(detail.startSocPercent),
                    "结束电量" to formatSoc(detail.endSocPercent),
                ),
            )
            detail.distanceSourceLabel?.let { label ->
                Text("里程口径：$label", color = Muted, fontSize = 13.sp)
            }
            if (detail.startLat != null || detail.endLat != null) {
                Text("起点 ${formatCoord(detail.startLat, detail.startLon)}", color = Muted, fontSize = 13.sp)
                Text("终点 ${formatCoord(detail.endLat, detail.endLon)}", color = Muted, fontSize = 13.sp)
                Text("只有坐标，没有街道地址。", color = Muted, fontSize = 12.sp)
            }
            TrackMap(
                points = trackForThis.points,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
            val system = trackForThis.coordinateSystem ?: "WGS-84"
            Text(
                "轨迹 ${trackForThis.points.size} 个点，$system，底图 OpenStreetMap。底图需要联网。",
                color = Muted,
                fontSize = 12.sp,
            )
        } else {
            Banner(
                detail.trackNote ?: "只有最近一段行程带有轨迹。这段只保留行程统计列表里的字段。",
                Muted,
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun MetricGrid(items: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, value) ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .background(Card, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                    ) {
                        Text(label, color = Muted, fontSize = 12.sp)
                        Text(value, color = Ink, fontWeight = FontWeight.Medium)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Banner(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text,
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
            .padding(12.dp),
    )
}
