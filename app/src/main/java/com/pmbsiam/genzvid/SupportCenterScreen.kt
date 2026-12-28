package com.pmbsiam.genzvid

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val SupportInk = Color(0xFF090B12)
private val SupportPanel = Color(0xFF171B25)
private val SupportMuted = Color(0xFF9AA4B5)
private val supportCategories = listOf(
    "Feedback" to "feedback",
    "Bug report" to "bug",
    "Feature request" to "feature_request",
    "Safety" to "safety",
    "Appeal" to "appeal",
    "Deletion request" to "deletion_request"
)

@Composable
internal fun SupportCenterScreen(store: SupabaseStore, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var tickets by remember { mutableStateOf<List<SupportTicket>>(emptyList()) }
    var selected by remember { mutableStateOf<SupportTicket?>(null) }
    var replies by remember { mutableStateOf<List<SupportReply>>(emptyList()) }
    var category by remember { mutableStateOf("feedback") }
    var subject by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var replyDraft by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    fun refresh() {
        scope.launch {
            loading = true
            try {
                tickets = store.supportTickets()
                selected?.let { replies = store.supportReplies(it.id) }
                message = ""
            } catch (e: Exception) {
                message = e.message ?: "Support requests could not be loaded."
            } finally { loading = false }
        }
    }
    LaunchedEffect(Unit) { refresh() }

    Column(modifier.fillMaxSize().background(SupportInk)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { if (selected != null) { selected = null; replies = emptyList() } else onBack() }) {
                Text("‹ Back", color = Color(0xFFFF6684))
            }
            Column(Modifier.weight(1f)) {
                Text(if (selected == null) "Support Center" else "Request details",
                    color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Black)
                Text("Private requests linked to your GEN Z VID account", color = SupportMuted, fontSize = 11.sp)
            }
            TextButton(onClick = { refresh() }, enabled = !loading) { Text("Refresh", color = Color(0xFFFF6684)) }
        }

        if (message.isNotBlank()) {
            Surface(color = Color(0xFF38202B), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
                Text(message, color = Color(0xFFFFD0D8), fontSize = 12.sp, modifier = Modifier.padding(12.dp))
            }
        }

        if (selected != null) {
            val ticket = selected!!
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Surface(color = SupportPanel, shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(ticket.subject, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text("${ticket.category.replace('_',' ').uppercase()}  ·  ${ticket.status.uppercase()}",
                                color = Color(0xFFFF9BAF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(ticket.body, color = Color(0xFFD5DAE4), fontSize = 13.sp)
                            Text(ticket.createdAt, color = SupportMuted, fontSize = 10.sp)
                        }
                    }
                }
                item { Text("Replies", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                if (replies.isEmpty()) item { Text("No replies yet. The support team can respond here.", color = SupportMuted, fontSize = 12.sp) }
                items(replies, key = { it.id }) { reply ->
                    Surface(color = SupportPanel, shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Text(if (reply.authorUid == store.userId) "You" else "GEN Z VID Support",
                                color = Color(0xFFFF9BAF), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Text(reply.body, color = Color.White, fontSize = 13.sp)
                            Text(reply.createdAt, color = SupportMuted, fontSize = 10.sp)
                        }
                    }
                }
                if (ticket.status != "closed") item {
                    OutlinedTextField(
                        value = replyDraft, onValueChange = { replyDraft = it },
                        label = { Text("Write a reply") }, modifier = Modifier.fillMaxWidth(),
                        minLines = 2, maxLines = 5
                    )
                    Button(
                        onClick = {
                            val text = replyDraft.trim()
                            if (text.isNotEmpty() && !sending) scope.launch {
                                sending = true
                                try {
                                    store.replyToSupportTicket(ticket.id, text)
                                    replyDraft = ""
                                    replies = store.supportReplies(ticket.id)
                                    message = "Reply sent."
                                } catch (e: Exception) { message = e.message ?: "Reply could not be sent." }
                                finally { sending = false }
                            }
                        },
                        enabled = replyDraft.isNotBlank() && !sending,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (sending) "Sending…" else "Send reply") }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Surface(color = SupportPanel, shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Create a support request", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text("Choose the right category. Do not include passwords, login tokens or sensitive identity documents.",
                                color = SupportMuted, fontSize = 11.sp)
                            Text("Category", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            supportCategories.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    pair.forEach { (label, value) ->
                                        FilterChip(
                                            selected = category == value,
                                            onClick = { category = value },
                                            label = { Text(label, fontSize = 10.sp) }
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = subject, onValueChange = { if (it.length <= 140) subject = it },
                                label = { Text("Subject") }, modifier = Modifier.fillMaxWidth(), singleLine = true
                            )
                            OutlinedTextField(
                                value = body, onValueChange = { if (it.length <= 5000) body = it },
                                label = { Text("Describe your request") }, modifier = Modifier.fillMaxWidth(),
                                minLines = 3, maxLines = 7
                            )
                            Button(
                                onClick = {
                                    if (!sending) scope.launch {
                                        sending = true
                                        try {
                                            val created = store.createSupportTicket(category, subject, body)
                                            tickets = listOf(created) + tickets
                                            subject = ""; body = ""
                                            message = "Your request was saved. Open it below to follow replies."
                                        } catch (e: Exception) { message = e.message ?: "Request could not be sent." }
                                        finally { sending = false }
                                    }
                                },
                                enabled = subject.isNotBlank() && body.isNotBlank() && !sending,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (sending) "Sending…" else "Submit request") }
                        }
                    }
                }
                item { Text("Your requests", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                if (loading) item { CircularProgressIndicator(color = Color(0xFFFF6684)) }
                if (!loading && tickets.isEmpty()) item { Text("You have not submitted any support requests.", color = SupportMuted, fontSize = 12.sp) }
                items(tickets, key = { it.id }) { ticket ->
                    Surface(
                        color = SupportPanel, shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().clickable {
                            selected = ticket
                            scope.launch {
                                try { replies = store.supportReplies(ticket.id); message = "" }
                                catch (e: Exception) { message = e.message ?: "Replies could not be loaded." }
                            }
                        }
                    ) {
                        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(ticket.subject, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("${ticket.category.replace('_',' ')} · ${ticket.createdAt}", color = SupportMuted, fontSize = 10.sp)
                            }
                            Text(ticket.status.uppercase(), color = Color(0xFFFF9BAF), fontWeight = FontWeight.Bold, fontSize = 9.sp)
                        }
                    }
                }
            }
        }
    }
}
