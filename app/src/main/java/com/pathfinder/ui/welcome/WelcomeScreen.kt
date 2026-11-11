package com.pathfinder.ui.welcome

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Primeiro uso: resumo da privacidade, maioridade e aceite dos termos (LGPD e contrato da Esri).
 * O app só segue com as duas caixas marcadas.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WelcomeScreen(onAccept: () -> Unit) {
    var adult by rememberSaveable { mutableStateOf(false) }
    var accepted by rememberSaveable { mutableStateOf(false) }
    var reading by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(topBar = { TopAppBar(title = { Text("Antes de começar") }) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Bem-vindo ao Path Finder", style = MaterialTheme.typography.headlineSmall)
            Terms.summary.forEach { Text("• $it", style = MaterialTheme.typography.bodyLarge) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { reading = TERMS }) { Text("Termos de uso") }
                TextButton(onClick = { reading = PRIVACY }) { Text("Política de privacidade") }
            }
            CheckRow(adult, { adult = it }, "Tenho 18 anos ou mais")
            CheckRow(accepted, { accepted = it }, "Li e aceito os Termos de uso e a Política de privacidade")
            if (accepted && !adult) {
                Text(
                    "O app é de uso exclusivo de maiores de 18 anos.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Button(onClick = onAccept, enabled = adult && accepted, modifier = Modifier.fillMaxWidth()) { Text("Continuar") }
        }
    }

    reading?.let { which ->
        AlertDialog(
            onDismissRequest = { reading = null },
            title = { Text(if (which == TERMS) "Termos de uso" else "Política de privacidade") },
            text = { TermsText(if (which == TERMS) Terms.termsOfUse else Terms.privacyPolicy) },
            confirmButton = { TextButton(onClick = { reading = null }) { Text("Fechar") } },
        )
    }
}

/** Texto completo dos termos ou da política (também usado em Configurações). */
@Composable
fun TermsText(paragraphs: List<String>) {
    Column(
        Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        paragraphs.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun CheckRow(checked: Boolean, onChange: (Boolean) -> Unit, label: String) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

private const val TERMS = "terms"
private const val PRIVACY = "privacy"
