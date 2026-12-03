package com.stopscroll.app

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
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
        preview = Messages.build(ctx)
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 16.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(Modifier.staggerIn(0)) {
            Text("Tes projets", fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
            Text(
                "Tes notifications te rappellent ce que tu veux accomplir.",
                color = TextSoft,
                fontSize = 15.sp
            )
        }

        GlassCard(Modifier.fillMaxWidth().staggerIn(1)) {
            GlassTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = "passer le permis"
            )
            Spacer(Modifier.height(6.dp))
            Text("Écris-le à l'infinitif : « va passer le permis ».", fontSize = 12.sp, color = TextSoft)
            Spacer(Modifier.height(12.dp))
            GlassButton(
                text = "Ajouter",
                onClick = {
                    if (input.isNotBlank()) {
                        save(todos + TodoItem(input.trim(), false))
                        input = ""
                    }
                },
                enabled = input.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Column(
            Modifier
                .fillMaxWidth()
                .animateContentSize(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (todos.isEmpty()) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(
                        "Aucun projet pour l'instant. Ajoute une action concrète : " +
                            "c'est elle qui apparaîtra dans tes notifications.",
                        color = TextSoft,
                        fontSize = 14.sp
                    )
                }
            }
            todos.forEachIndexed { index, item ->
                GlassCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlassCheck(item.done) { checked ->
                            save(todos.mapIndexed { i, t -> if (i == index) t.copy(done = checked) else t })
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(
                            item.text,
                            fontSize = 16.sp,
                            modifier = Modifier.weight(1f),
                            color = if (item.done) TextSoft else androidx.compose.ui.graphics.Color.White,
                            textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None
                        )
                        Text(
                            "✕",
                            color = TextSoft,
                            fontSize = 18.sp,
                            modifier = Modifier
                                .pressable { save(todos.filterIndexed { i, _ -> i != index }) }
                                .padding(8.dp)
                        )
                    }
                }
            }
        }

        // Aperçu façon notification
        GlassCard(Modifier.fillMaxWidth().staggerIn(2)) {
            Text("Aperçu de ta prochaine notification", fontSize = 13.sp, color = TextSoft)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Top) {
                GlassCircle(40.dp, intensity = 1.4f) { Text("🚀", fontSize = 18.sp) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row {
                        Text("StopScroll", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("maintenant", fontSize = 12.sp, color = TextSoft)
                    }
                    Text(preview, fontSize = 15.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            GlassButton(
                text = "Autre exemple",
                onClick = { preview = Messages.build(ctx) },
                primary = false,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
