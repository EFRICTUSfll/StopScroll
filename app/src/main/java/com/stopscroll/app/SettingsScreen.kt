package com.stopscroll.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(Store.getName(ctx)) }
    var hourText by remember { mutableStateOf(Store.getHourValue(ctx).toString()) }
    var diagOn by remember { mutableStateOf(Store.diagEnabled(ctx)) }
    var diagLines by remember { mutableStateOf(Store.getDiag(ctx).lines().count { it.isNotBlank() }) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Réglages ⚙️", fontSize = 30.sp, fontWeight = FontWeight.Black)

        AppCard {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    Store.setName(ctx, it)
                },
                label = { Text("Ton prénom") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = hourText,
                onValueChange = { txt ->
                    hourText = txt
                    txt.replace(',', '.').toFloatOrNull()?.let { Store.setHourValue(ctx, it) }
                },
                label = { Text("Valeur de ton heure (€)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Sert à calculer combien tu « économises » dans le dashboard.",
                color = Muted,
                fontSize = 12.sp
            )
        }

        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Mode diagnostic", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Si le blocage d'Instagram ne marche pas bien : active, ouvre Instagram " +
                            "(fil, messages, Reels), reviens ici, copie et envoie-moi le résultat.",
                        color = Muted,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = diagOn,
                    onCheckedChange = {
                        diagOn = it
                        Store.setDiagEnabled(ctx, it)
                    }
                )
            }
            Spacer(Modifier.height(10.dp))
            Text("$diagLines ligne(s) enregistrée(s)", color = Muted, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    diagLines = Store.getDiag(ctx).lines().count { it.isNotBlank() }
                }) { Text("Actualiser") }
                Button(
                    onClick = {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("diagnostic", Store.getDiag(ctx)))
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent)
                ) { Text("Copier") }
                TextButton(onClick = {
                    Store.setDiag(ctx, "")
                    diagLines = 0
                }) { Text("Effacer") }
            }
        }
    }
}
