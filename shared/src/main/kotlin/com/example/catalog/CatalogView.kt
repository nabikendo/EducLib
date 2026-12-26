package com.example.catalog

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.print.drawModules
import com.example.print.encodeCode
import com.example.ui.theme.*
import com.google.zxing.BarcodeFormat

/** A consulta ligada: em que endereços ela responde. Vazio se o aparelho não está em nenhuma rede. */
data class OpenCatalog(val port: Int, val addresses: List<String>) {
    fun url(address: String) = "http://$address:$port"
}

/**
 * Liga e desliga a consulta pelo celular e mostra o QR code. [open] é null com ela desligada. [note] diz até quando ela
 * fica no ar, que muda do celular para o computador.
 */
@Composable
fun CatalogView(open: OpenCatalog?, busy: Boolean, problem: String?, note: String, onStart: () -> Unit, onStop: () -> Unit, onRefresh: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            "O aluno aponta a câmera do celular para o código, procura um livro e vê se ele está na biblioteca e em que estante. Não precisa instalar nada nem ter internet, só estar no Wi-Fi da escola.",
            style = MaterialTheme.typography.bodyLarge, color = LibraryMuted
        )
        if (open == null) Button(onClick = onStart, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp).testTag("ligar_consulta")) { Text(if (busy) "Ligando…" else "Ligar a consulta") }
        else {
            var picked by remember(open) { mutableStateOf(0) }
            val address = open.addresses.getOrNull(picked)
            if (address == null) Text(
                "Este aparelho não está em nenhuma rede. Conecte ao Wi-Fi da escola e toque em Atualizar.",
                style = MaterialTheme.typography.bodyLarge, color = StatusOverdueRedText, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            ) else {
                val url = open.url(address)
                val code = remember(url) { encodeCode(url, BarcodeFormat.QR_CODE) }
                // Fundo branco sempre, também no tema escuro: é o que as câmeras leem melhor.
                if (code != null) Box(Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(20.dp)).background(Color.White).padding(24.dp)) {
                    Canvas(Modifier.size(232.dp).testTag("qr_consulta").semantics { contentDescription = "Código QR da consulta: $url" }) { drawModules(code, Offset.Zero, size.width) }
                }
                Text(url, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = LibraryInk, modifier = Modifier.align(Alignment.CenterHorizontally).testTag("endereco_consulta"))
                if (open.addresses.size > 1) Column {
                    Text("Se a página não abrir no celular, tente outro endereço:", style = MaterialTheme.typography.bodyMedium, color = LibraryMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { open.addresses.forEachIndexed { i, a -> FilterChip(picked == i, { picked = i }, label = { Text(a) }) } }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onStop, modifier = Modifier.heightIn(min = 48.dp).testTag("desligar_consulta")) { Text("Desligar") }
                OutlinedButton(onClick = onRefresh, modifier = Modifier.heightIn(min = 48.dp)) { Text("Atualizar") }
            }
            Text(note, style = MaterialTheme.typography.bodyMedium, color = LibraryInk)
        }
        problem?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = StatusOverdueRedText, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        Text(
            "A página mostra só os livros. Nomes de leitores, reservas e fotos nunca aparecem nela. Algumas redes de escola não deixam um aparelho falar com o outro; aí a página não abre, e só quem cuida da rede pode liberar.",
            style = MaterialTheme.typography.bodySmall, color = LibraryMuted
        )
    }
}
