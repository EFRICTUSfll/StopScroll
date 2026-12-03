package com.stopscroll.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ProjectsScreen() {
    val ctx = LocalContext.current
    var todos by remember { mutableStateOf(Store.getTodos(ctx)) }
    var input by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf(Messages.build(ctx)) }

    fun save(list: List<TodoItem>) {
        todos = list
        Store.saveTodos(ctx, list)
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Tes projets 🎯", fontSize = 30.sp, fontWeight = FontWeight.Black)
        Text(
            "Écris ce que tu veux accomplir. Tes notifications te le rappelleront.",
            color = Muted,
            fontSize = 15.sp
        )

        AppCard {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("Ton projet (à l'infinitif)") },
                placeholder = { Text("passer le permis") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    if (input.isNotBlank()) {
                        save(todos + TodoItem(input.trim(), false))
                        input = ""
                        preview = Messages.build(ctx)
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent)
            ) { Text("Ajouter") }
        }

        todos.forEachIndexed { index, item ->
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = item.done,
                        onCheckedChange = { checked ->
                            save(todos.mapIndexed { i, t -> if (i == index) t.copy(done = checked) else t })
                            preview = Messages.build(ctx)
                        }
                    )
                    Text(
                        item.text,
                        modifier = Modifier.weight(1f),
                        color = if (item.done) Muted else androidx.compose.ui.graphics.Color.White,
                        textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None
                    )
                    TextButton(onClick = {
                        save(todos.filterIndexed { i, _ -> i != index })
                        preview = Messages.build(ctx)
                    }) { Text("✕", color = Muted) }
                }
            }
        }

        AppCard {
            Text("Aperçu de ta prochaine notif", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            Text(preview, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { preview = Messages.build(ctx) }) { Text("Autre exemple") }
        }
    }
}
