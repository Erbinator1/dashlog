package com.dashlog.app

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

// ---------- Data ----------

data class Dash(
    val id: Long,
    val startTime: Long,
    val startMiles: Double,
    val endTime: Long? = null,
    val endMiles: Double? = null,
    val cashOut: Double? = null,
) {
    val isActive: Boolean get() = endMiles == null
    val miles: Double get() = (endMiles ?: startMiles) - startMiles
    val durationMs: Long get() = (endTime ?: startTime) - startTime
}

class DashStore(context: Context) {
    private val prefs = context.getSharedPreferences("dashlog", Context.MODE_PRIVATE)

    fun load(): List<Dash> {
        val raw = prefs.getString("dashes", "[]") ?: "[]"
        val arr = JSONArray(raw)
        val out = ArrayList<Dash>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(
                Dash(
                    id = o.getLong("id"),
                    startTime = o.getLong("startTime"),
                    startMiles = o.getDouble("startMiles"),
                    endTime = if (o.isNull("endTime")) null else o.getLong("endTime"),
                    endMiles = if (o.isNull("endMiles")) null else o.getDouble("endMiles"),
                    cashOut = if (o.isNull("cashOut")) null else o.getDouble("cashOut"),
                )
            )
        }
        return out
    }

    fun save(list: List<Dash>) {
        val arr = JSONArray()
        for (d in list) {
            val o = JSONObject()
            o.put("id", d.id)
            o.put("startTime", d.startTime)
            o.put("startMiles", d.startMiles)
            o.put("endTime", d.endTime ?: JSONObject.NULL)
            o.put("endMiles", d.endMiles ?: JSONObject.NULL)
            o.put("cashOut", d.cashOut ?: JSONObject.NULL)
            arr.put(o)
        }
        prefs.edit().putString("dashes", arr.toString()).apply()
    }
}

// ---------- Formatting ----------

private fun fmtMiles(v: Double): String =
    if (v % 1.0 == 0.0) String.format(Locale.US, "%,d", v.toLong())
    else String.format(Locale.US, "%,.1f", v)

private fun fmtMilesInput(v: Double): String =
    if (v % 1.0 == 0.0) v.toLong().toString() else String.format(Locale.US, "%.1f", v)

private fun fmtMoney(v: Double): String = String.format(Locale.US, "$%,.2f", v)

private fun fmtDate(t: Long): String =
    SimpleDateFormat("EEE MMM d, h:mm a", Locale.getDefault()).format(Date(t))

/** Live clock: h:mm:ss */
private fun fmtClock(ms: Long): String {
    val total = (if (ms < 0) 0L else ms) / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return String.format(Locale.US, "%d:%02d:%02d", h, m, s)
}

/** Compact duration: "1h 05m" or "42m" */
private fun fmtDuration(ms: Long): String {
    val totalMin = (if (ms < 0) 0L else ms) / 60000
    val h = totalMin / 60
    val m = totalMin % 60
    return if (h > 0) String.format(Locale.US, "%dh %02dm", h, m) else "${m}m"
}

private fun num(v: Double?, digits: Int): String =
    if (v == null) "" else String.format(Locale.US, "%." + digits + "f", v)

private fun buildCsv(list: List<Dash>): String {
    val dateF = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val timeF = SimpleDateFormat("HH:mm", Locale.US)
    val sb = StringBuilder()
    sb.append("Date,Start time,End time,Start miles,End miles,Miles,Hours,Cash out,Per mile,Per hour\n")
    for (d in list.sortedBy { it.startTime }) {
        val cash = d.cashOut ?: 0.0
        val hours = d.durationMs / 3_600_000.0
        val perMile: Double? = if (d.miles > 0) cash / d.miles else null
        val perHour: Double? = if (hours > 0) cash / hours else null
        val row = listOf(
            dateF.format(Date(d.startTime)),
            timeF.format(Date(d.startTime)),
            d.endTime?.let { timeF.format(Date(it)) } ?: "",
            num(d.startMiles, 1),
            num(d.endMiles, 1),
            num(d.miles, 1),
            num(hours, 2),
            num(cash, 2),
            num(perMile, 2),
            num(perHour, 2),
        )
        sb.append(row.joinToString(",")).append('\n')
    }
    return sb.toString()
}

// ---------- Activity ----------

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = DashStore(applicationContext)
        setContent {
            val red = Color(0xFFEB1700)
            val colors = if (isSystemInDarkTheme()) {
                darkColorScheme(primary = red)
            } else {
                lightColorScheme(primary = red)
            }
            MaterialTheme(colorScheme = colors) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    DashApp(store)
                }
            }
        }
    }
}

// ---------- UI ----------

@Composable
fun DashApp(store: DashStore) {
    var dashes by remember { mutableStateOf(store.load()) }
    var toDelete by remember { mutableStateOf<Dash?>(null) }

    fun commit(newList: List<Dash>) {
        dashes = newList
        store.save(newList)
    }

    val active = dashes.firstOrNull { it.isActive }
    val completed = dashes.filter { !it.isActive }.sortedByDescending { it.startTime }

    val context = LocalContext.current
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            val ok = try {
                val stream = context.contentResolver.openOutputStream(uri)
                if (stream == null) {
                    false
                } else {
                    stream.use { it.write(buildCsv(completed).toByteArray(Charsets.UTF_8)) }
                    true
                }
            } catch (e: Exception) {
                false
            }
            Toast.makeText(
                context,
                if (ok) "Exported ${completed.size} dashes" else "Export failed",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            Text("Dash Log", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        }

        item {
            if (active == null) {
                StartCard(
                    lastEndMiles = completed.firstOrNull()?.endMiles,
                    onStart = { miles ->
                        commit(
                            dashes + Dash(
                                id = System.currentTimeMillis(),
                                startTime = System.currentTimeMillis(),
                                startMiles = miles,
                            )
                        )
                    },
                )
            } else {
                ActiveCard(
                    dash = active,
                    onEnd = { endMiles, cashOut ->
                        commit(
                            dashes.map {
                                if (it.id == active.id) {
                                    it.copy(
                                        endTime = System.currentTimeMillis(),
                                        endMiles = endMiles,
                                        cashOut = cashOut,
                                    )
                                } else it
                            }
                        )
                    },
                    onDiscard = { commit(dashes.filter { it.id != active.id }) },
                )
            }
        }

        if (completed.isNotEmpty()) {
            item { TotalsCard(completed) }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("History", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = {
                        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                        exportLauncher.launch("dashlog-$stamp.csv")
                    }) { Text("Export CSV") }
                }
            }
            items(completed, key = { it.id }) { d ->
                HistoryRow(d, onDelete = { toDelete = d })
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    val pending = toDelete
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete this dash?") },
            text = { Text(fmtDate(pending.startTime)) },
            confirmButton = {
                TextButton(onClick = {
                    commit(dashes.filter { it.id != pending.id })
                    toDelete = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { toDelete = null }) { Text("Keep") }
            },
        )
    }
}

@Composable
fun StartCard(lastEndMiles: Double?, onStart: (Double) -> Unit) {
    var text by remember(lastEndMiles) {
        mutableStateOf(lastEndMiles?.let { fmtMilesInput(it) } ?: "")
    }
    val miles = text.toDoubleOrNull()

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Start a dash", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Starting mileage") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { if (miles != null) onStart(miles) },
                enabled = miles != null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Start dash") }
        }
    }
}

@Composable
fun ActiveCard(
    dash: Dash,
    onEnd: (Double, Double) -> Unit,
    onDiscard: () -> Unit,
) {
    var endText by remember(dash.id) { mutableStateOf("") }
    var cashText by remember(dash.id) { mutableStateOf("") }
    // Elapsed time is derived from the saved start time, so it keeps counting
    // correctly even if the app is closed and reopened mid-dash.
    var now by remember(dash.id) { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(dash.id) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    val endMiles = endText.toDoubleOrNull()
    val cash = cashText.toDoubleOrNull()
    val endTooLow = endMiles != null && endMiles < dash.startMiles
    val ready = endMiles != null && cash != null && !endTooLow

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Dash in progress", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(
                fmtClock(now - dash.startTime),
                fontSize = 44.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                "Started ${fmtDate(dash.startTime)} at ${fmtMiles(dash.startMiles)} mi",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = endText,
                onValueChange = { endText = it },
                label = { Text("Ending mileage") },
                singleLine = true,
                isError = endTooLow,
                supportingText = if (endTooLow) {
                    { Text("Must be at least ${fmtMiles(dash.startMiles)}") }
                } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = cashText,
                onValueChange = { cashText = it },
                label = { Text("Cash out amount ($)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { if (ready) onEnd(endMiles!!, cash!!) },
                enabled = ready,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("End dash") }
            TextButton(onClick = onDiscard, modifier = Modifier.fillMaxWidth()) {
                Text("Discard this dash")
            }
        }
    }
}

@Composable
fun TotalsCard(completed: List<Dash>) {
    val totalMiles = completed.sumOf { it.miles }
    val totalCash = completed.sumOf { it.cashOut ?: 0.0 }
    val totalMs = completed.sumOf { it.durationMs }
    val totalHours = totalMs / 3_600_000.0
    val perMile = if (totalMiles > 0) totalCash / totalMiles else null
    val perHour = if (totalHours > 0) totalCash / totalHours else null

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Totals", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            TotalLine("Dashes", completed.size.toString())
            TotalLine("Miles", fmtMiles(totalMiles))
            TotalLine("Time", fmtDuration(totalMs))
            TotalLine("Cash out", fmtMoney(totalCash))
            if (perMile != null) TotalLine("Per mile", fmtMoney(perMile))
            if (perHour != null) TotalLine("Per hour", fmtMoney(perHour))
        }
    }
}

@Composable
fun TotalLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun HistoryRow(d: Dash, onDelete: () -> Unit) {
    val cash = d.cashOut ?: 0.0
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(fmtDate(d.startTime), fontWeight = FontWeight.Medium)
                Text(
                    "${fmtMiles(d.startMiles)} → ${fmtMiles(d.endMiles ?: d.startMiles)} mi  (${fmtMiles(d.miles)} mi, ${fmtDuration(d.durationMs)})",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            Text(fmtMoney(cash), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            TextButton(onClick = onDelete) { Text("Delete") }
        }
    }
}
