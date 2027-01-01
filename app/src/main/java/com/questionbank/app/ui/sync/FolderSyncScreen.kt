package com.questionbank.app.ui.sync

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.domain.cqsync.SyncFolders
import com.questionbank.app.domain.cqsync.SyncNode
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.question.ImportStorageAccess
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ADD_FOLDER_HELP = "অ্যাড ফোল্ডার: অ্যাপের বিষয়, অধ্যায় ও টপিক অনুযায়ী বাকি ফোল্ডার তৈরি করে"

/** Full-screen page of "ফোল্ডার থেকে সিঙ্ক করুন". [loadTrees] gives (Type Wise, Chapter Wise). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderSyncScreen(loadTrees: suspend () -> Pair<List<SyncNode>, List<SyncNode>>, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var plan by remember { mutableStateOf<List<List<File>>?>(null) }
    var pending by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    suspend fun refresh() {
        val (type, chapter) = loadTrees()
        withContext(Dispatchers.IO) {
            val next = SyncFolders.plan(type, chapter, File(SyncFolders.DEFAULT_PATH))
            next to SyncFolders.pending(next)
        }.let { (next, count) -> plan = next; pending = count }
    }
    LaunchedEffect(Unit) { refresh() }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    fun addFolders() {
        if (busy) return
        if (!ImportStorageAccess.hasAllFilesAccess()) {
            message = "সব ফাইলের অনুমতি দিন, তারপর আবার চাপুন।"
            ImportStorageAccess.openSettings(context)
            return
        }
        busy = true
        scope.launch {
            refresh()
            val current = plan.orEmpty()
            message = when {
                current.isEmpty() -> "অ্যাপে এখনো কোনো বিষয় নেই।"
                pending == 0 -> "সমস্ত ফোল্ডার আগে থেকেই তৈরি আছে।"
                else -> {
                    val result = withContext(Dispatchers.IO) { SyncFolders.create(current) }
                    refresh()
                    if (result.failed.isEmpty()) "${result.created}টি বিষয়/অধ্যায়/টপিকের ফোল্ডার তৈরি হয়েছে।"
                    else "${result.created}টি তৈরি হয়েছে, ${result.failed.size}টি যায়নি। প্রথমটি: ${result.failed.first()}"
                }
            }
            busy = false
        }
    }

    Scaffold(
        topBar = {
            AppHeader(
                title = "ফোল্ডার থেকে সিঙ্ক",
                onBack = onBack,
                actions = {
                    Text(
                        if (pending > 0) "📁+ $pending" else "📁+",
                        color = Color.White,
                        fontSize = 18.sp,
                        modifier = Modifier
                            .semantics { contentDescription = "অ্যাড ফোল্ডার" }
                            .combinedClickable(onClick = { addFolders() }, onLongClick = { toast(ADD_FOLDER_HELP) })
                            .padding(12.dp),
                    )
                },
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier.fillMaxSize().padding(inner).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                when {
                    plan == null -> "দেখা হচ্ছে…"
                    pending > 0 -> "${pending}টি বিষয়/অধ্যায়/টপিকের ফোল্ডার যোগ করা বাকি।"
                    else -> "যোগ করার মতো নতুন ফোল্ডার নেই।"
                },
                style = MaterialTheme.typography.titleMedium,
            )
            Text("ফোল্ডারের জায়গা: ${SyncFolders.DEFAULT_PATH}")
            if (message.isNotEmpty()) Text(message)
            Button(onClick = { addFolders() }, enabled = !busy) { Text("অ্যাড ফোল্ডার") }
        }
    }
}
