package app.lingpao.xingcheng

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: TripViewModel, onOpen: (String) -> Unit, onSettings: () -> Unit) {
    val ui by vm.home.collectAsState()
    LaunchedEffect(Unit) { vm.loadHome() }

    Scaffold(
        containerColor = Bg,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("零跑行程", fontWeight = FontWeight.SemiBold)
                        Text("Leapmotor A10", color = Muted, fontSize = 12.sp)
                    }
                },
                actions = {
                    IconButton(onClick = { vm.loadHome() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "刷新", tint = Lime)
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "设置", tint = Lime)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Bg,
                    titleContentColor = Ink,
                ),
            )
        },
    ) { padding ->
        when {
            ui.summary == null && ui.loading -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = Lime)
                    Spacer(Modifier.height(12.dp))
                    Text("正在读取行程", color = Muted)
                }
            }
            ui.summary == null -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(ui.error ?: "没有行程数据", color = Ink)
                    Spacer(Modifier.height(16.dp))
                    if (ui.needsSettings) {
                        Button(onClick = onSettings) { Text("打开设置") }
                        Spacer(Modifier.height(8.dp))
                    }
                    Button(onClick = { vm.loadHome() }) { Text("重试") }
                }
            }
            else -> {
                PullToRefreshBox(
                    isRefreshing = ui.loading,
                    onRefresh = { vm.loadHome() },
                    modifier = Modifier.fillMaxSize().padding(padding),
                ) {
                    HomeList(ui, onOpen)
                }
            }
        }
    }
}

@Composable
private fun HomeList(ui: HomeUi, onOpen: (String) -> Unit) {
    val summary = ui.summary ?: return
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (ui.error != null) {
            item { NoteCard(ui.error, Danger) }
        }
        if (summary.unavailable) {
            item { NoteCard("行程统计实体当前不可用。", Amber) }
        }
        if (summary.midnightRollover) {
            item {
                NoteCard(
                    summary.rolloverNote ?: "今日里程已在零点清零，最近一段行程仍是昨天的记录。",
                    Amber,
                )
            }
        }
        item { PeriodGrid(summary.periods) }
        item {
            Column {
                Text("最近行程", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Text(
                    "最近 30 天的行程。有轨迹的可以点进去看地图。",
                    color = Muted,
                    fontSize = 12.sp,
                )
            }
        }
        if (ui.trips.isEmpty()) {
            item {
                Text(
                    "还没有可显示的行程。零点之后今日里程会变成 0，昨天的记录仍会留在这里。",
                    color = Muted,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        } else {
            items(ui.trips, key = { it.id }) { trip ->
                TripCard(trip, onClick = { onOpen(trip.id) })
            }
        }
        item { Footer(summary) }
    }
}

@Composable
private fun PeriodGrid(periods: List<Period>) {
    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = { periods.forEach { PeriodChip(it) } },
    ) { measurables, constraints ->
        if (measurables.isEmpty()) {
            layout(constraints.maxWidth, 0) {}
        } else {
            val columns = 2
            val gap = 8.dp.roundToPx()
            val rows = (measurables.size + columns - 1) / columns
            val cellWidth = (constraints.maxWidth - gap).coerceAtLeast(0) / columns
            val widthRemainder = (constraints.maxWidth - gap) - cellWidth * columns
            val probe = Constraints(
                minWidth = cellWidth,
                maxWidth = cellWidth,
                minHeight = 0,
                maxHeight = Constraints.Infinity,
            )
            val contentHeight = measurables.maxOf { it.measure(probe).height }
            val height = contentHeight * rows + gap * (rows - 1).coerceAtLeast(0)
            layout(constraints.maxWidth, height) {
                measurables.forEachIndexed { index, measurable ->
                    val column = index % columns
                    val row = index / columns
                    val width = cellWidth + if (column == 0) widthRemainder else 0
                    val placeable = measurable.measure(Constraints.fixed(width, contentHeight))
                    placeable.placeRelative(
                        column * (cellWidth + gap) + if (column > 0) widthRemainder else 0,
                        row * (contentHeight + gap),
                    )
                }
            }
        }
    }
}

@Composable
private fun PeriodChip(period: Period) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CardHigh, RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Text(period.label, color = Muted, fontSize = 12.sp, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Text(
            formatKm(period.km),
            color = Lime,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Text(periodMeta(period), color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun TripCard(trip: TripRow, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Card, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(formatDateTime(trip.startedAt), color = Ink, modifier = Modifier.weight(1f))
            Text(formatKm(trip.distanceKm), color = Lime, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "${formatDuration(trip.durationMin)} · ${formatKwh(trip.energyKwh)} · ${formatEfficiency(trip.efficiency)}",
            color = Muted,
            fontSize = 13.sp,
        )
        if (trip.reconstructed || trip.hasTrack) {
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (trip.reconstructed) Tag("补记", Amber)
                if (trip.hasTrack) Tag("有轨迹", Lime)
            }
        }
    }
}

@Composable
private fun Tag(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text,
        color = color,
        fontSize = 12.sp,
        modifier = Modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
private fun NoteCard(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text,
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
            .padding(12.dp),
    )
}

@Composable
private fun Footer(summary: Summary) {
    val older = summary.limits.olderTripsNotExposed
    val stored = summary.limits.storedTripCount
    val lines = buildList {
        add("这些行程是「零跑汽车」集成自己记录的。官方逐条行程接口没有数据，也没有街道地址。")
        if (stored != null && older != null && older > 0) {
            add("累计 $stored 段，这次列出 ${summary.limits.listedCount} 段，另有 $older 段不在这次查询里。")
        }
        summary.reconstructedCount?.takeIf { it > 0 }?.let {
            add("其中 $it 段是靠里程跳变补记的，没有轨迹。")
        }
        summary.updatedAt?.let { add("数据更新于 ${formatDateTime(it)}") }
    }
    Column(modifier = Modifier.padding(top = 4.dp, bottom = 24.dp)) {
        lines.forEach { line ->
            Text(line, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp))
        }
    }
}
