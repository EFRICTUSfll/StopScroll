package com.stopscroll.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(Store.getName(ctx)) }
    var hourText by remember { mutableStateOf(Store.getHourValue(ctx).toString()) }
    var diagOn by remember { mutableStateOf(Store.diagEnabled(ctx)) }
    var diagLines by remember { mutableStateOf(Store.getDiag(ctx).lines().count { it.isNotBlank() }) }
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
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
        Text(
            "Réglages",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
            modifier = Modifier.staggerIn(0)
        )

        GlassCard(Modifier.fillMaxWidth().staggerIn(1)) {
            Text("Ton prénom", fontSize = 13.sp, color = TextSoft)
            Spacer(Modifier.height(8.dp))
            GlassTextField(
                value = name,
                onValueChange = {
                    name = it
                    Store.setName(ctx, it)
                },
                placeholder = "Prénom"
            )
            Spacer(Modifier.height(16.dp))
            Text("Valeur de ton heure (€)", fontSize = 13.sp, color = TextSoft)
            Spacer(Modifier.height(8.dp))
            GlassTextField(
                value = hourText,
                onValueChange = { txt ->
                    hourText = txt
                    txt.replace(',', '.').toFloatOrNull()?.let { Store.setHourValue(ctx, it) }
                },
                placeholder = "15",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Sert à calculer combien tu « gagnes » dans le dashboard.",
                fontSize = 12.sp,
                color = TextSoft
            )
        }

        GlassCard(Modifier.fillMaxWidth().staggerIn(2)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Mode diagnostic", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Si le blocage d'Instagram ne réagit pas bien : active, ouvre Instagram " +
                            "(fil, messages, Reels), reviens ici, copie et envoie le résultat.",
                        fontSize = 12.sp,
                        color = TextSoft
                    )
                }
                Spacer(Modifier.width(12.dp))
                GlassSwitch(diagOn) {
                    diagOn = it
                    Store.setDiagEnabled(ctx, it)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("$diagLines ligne(s) enregistrée(s)", fontSize = 12.sp, color = TextSoft)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton(
                    text = "Actualiser",
                    onClick = { diagLines = Store.getDiag(ctx).lines().count { it.isNotBlank() } },
                    primary = false,
                    modifier = Modifier.weight(1f)
                )
                GlassButton(
                    text = if (copied) "Copié ✓" else "Copier",
                    onClick = {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("diagnostic", Store.getDiag(ctx)))
                        copied = true
                    },
                    modifier = Modifier.weight(1f)
                )
                GlassButton(
                    text = "Effacer",
                    onClick = {
                        Store.setDiag(ctx, "")
                        diagLines = 0
                    },
                    primary = false,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
