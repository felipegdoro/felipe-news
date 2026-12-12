package com.felipenews.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.felipenews.app.data.GeoCityResult
import com.felipenews.app.data.UserPreferences
import com.felipenews.app.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    initialPrefs: UserPreferences,
    isEditingExisting: Boolean,
    onSearchCity: suspend (String) -> List<GeoCityResult>,
    onSave: (UserPreferences) -> Unit,
    onCancel: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()

    var team by remember { mutableStateOf(initialPrefs.favoriteTeam) }
    var city by remember { mutableStateOf(initialPrefs.city) }
    var stateCode by remember { mutableStateOf(initialPrefs.stateCode) }
    var region by remember { mutableStateOf(initialPrefs.region) }
    var latText by remember { mutableStateOf(initialPrefs.latitude.toString()) }
    var lonText by remember { mutableStateOf(initialPrefs.longitude.toString()) }
    var teamSites by remember { mutableStateOf(initialPrefs.teamSites) }
    var localSites by remember { mutableStateOf(initialPrefs.localSites) }
    var extraSites by remember { mutableStateOf(initialPrefs.extraSitesByTab) }
    var radioName by remember { mutableStateOf(initialPrefs.radioName) }
    var radioPageUrl by remember { mutableStateOf(initialPrefs.radioPageUrl) }
    var radioStreamUrl by remember { mutableStateOf(initialPrefs.radioStreamUrl) }
    var ttsVoice by remember { mutableStateOf(initialPrefs.ttsVoice) }
    var backendUrl by remember { mutableStateOf(initialPrefs.backendUrl) }

    var citySuggestions by remember { mutableStateOf<List<GeoCityResult>>(emptyList()) }
    var searchingCity by remember { mutableStateOf(false) }

    val voices = listOf(
        "pt-BR-Neural2-B" to "Masculina Natural (pt-BR-Neural2-B)",
        "pt-BR-Neural2-A" to "Feminina Natural (pt-BR-Neural2-A)",
        "pt-BR-Neural2-C" to "Feminina Jornalística (pt-BR-Neural2-C)",
        "pt-BR-Wavenet-B" to "Masculina Clássica (pt-BR-Wavenet-B)"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "FELIPE NEWS",
                    color = AccentRed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )
                Text(
                    text = if (isEditingExisting) "Suas escolhas" else "Configure seu espaço",
                    color = TextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            if (isEditingExisting && onCancel != null) {
                IconButton(onClick = onCancel) {
                    Icon(Icons.Default.Close, contentDescription = "Fechar", tint = TextSecondary)
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = "Personalize seu time do coração, sua cidade, fontes extras, rádio de notícias e voz de narração.",
            color = TextSecondary,
            fontSize = 14.sp
        )

        Spacer(Modifier.height(20.dp))

        ConfigField("Meu time do coração", team, { team = it }, "Ex.: Flamengo, Cruzeiro, Corinthians")

        // Cidade com busca automática de coordenadas
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.weight(1f)) {
                ConfigField("Minha cidade", city, { city = it }, "Ex.: Juiz de Fora")
            }
            Button(
                onClick = {
                    scope.launch {
                        searchingCity = true
                        citySuggestions = onSearchCity(city)
                        searchingCity = false
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = AccentRed),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.padding(top = 8.dp).height(52.dp)
            ) {
                if (searchingCity) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(Icons.Default.Search, contentDescription = "Buscar cidade")
                }
            }
        }

        if (citySuggestions.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
            ) {
                Column(Modifier.padding(8.dp)) {
                    Text(
                        "Selecione sua cidade (preenche UF e coordenadas do Clima):",
                        color = AccentRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(6.dp)
                    )
                    citySuggestions.forEach { res ->
                        Text(
                            text = "${res.name} (${res.admin1}) · ${"%.4f".format(res.latitude)}, ${"%.4f".format(res.longitude)}",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    city = res.name
                                    stateCode = res.admin1
                                    latText = res.latitude.toString()
                                    lonText = res.longitude.toString()
                                    citySuggestions = emptyList()
                                }
                                .padding(10.dp)
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(0.6f)) {
                ConfigField("UF", stateCode, { stateCode = it.take(2).uppercase() }, "MG")
            }
            Box(Modifier.weight(1f)) {
                ConfigField("Latitude", latText, { latText = it }, "-21.7642")
            }
            Box(Modifier.weight(1f)) {
                ConfigField("Longitude", lonText, { lonText = it }, "-43.3496")
            }
        }

        ConfigField(
            "Minha região (cidades vizinhas na aba local)",
            region,
            { region = it },
            "Ex.: Matias Barbosa, Bicas, Santos Dumont"
        )

        ConfigField(
            "Sites do meu time (opcional, separados por vírgula)",
            teamSites,
            { teamSites = it },
            "Ex.: https://colunadofla.com/, https://flaresenha.com/"
        )

        ConfigField(
            "Sites da minha cidade/região (opcional, separados por vírgula)",
            localSites,
            { localSites = it },
            "Ex.: https://tribunademinas.com.br/, https://g1.globo.com/mg/zona-da-mata/"
        )

        ConfigField(
            "Outros sites extras por aba (opcional)",
            extraSites,
            { extraSites = it },
            "Ex.: Tecnologia: https://meusite.com.br"
        )

        Spacer(Modifier.height(8.dp))
        Text("Rádio de notícias (topo do app)", color = AccentRed, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        ConfigField("Nome da rádio", radioName, { radioName = it }, "Rádio Jovem Pan 100.9 FM")
        ConfigField("Link da rádio (página)", radioPageUrl, { radioPageUrl = it }, "https://www.radios.com.br/...")
        ConfigField("URL direta do stream de áudio (opcional)", radioStreamUrl, { radioStreamUrl = it }, "https://.../stream")

        Spacer(Modifier.height(8.dp))
        Text("Voz da narração das matérias", color = AccentRed, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        voices.forEach { (id, label) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { ttsVoice = id }
                    .padding(vertical = 4.dp)
            ) {
                RadioButton(
                    selected = ttsVoice == id,
                    onClick = { ttsVoice = id },
                    colors = RadioButtonDefaults.colors(selectedColor = AccentRed)
                )
                Text(label, color = TextPrimary, fontSize = 14.sp)
            }
        }

        Spacer(Modifier.height(10.dp))
        ConfigField(
            "Servidor Backend Felipe News (URL)",
            backendUrl,
            { backendUrl = it },
            "https://seu-backend.onrender.com"
        )

        Spacer(Modifier.height(20.dp))
        Button(
            onClick = {
                onSave(
                    UserPreferences(
                        onboardingDone = true,
                        favoriteTeam = team.ifBlank { "Flamengo" },
                        city = city.ifBlank { "Juiz de Fora" },
                        stateCode = stateCode.ifBlank { "MG" },
                        region = region,
                        latitude = latText.replace(",", ".").toDoubleOrNull() ?: -21.7642,
                        longitude = lonText.replace(",", ".").toDoubleOrNull() ?: -43.3496,
                        teamSites = teamSites,
                        localSites = localSites,
                        extraSitesByTab = extraSites,
                        radioName = radioName.ifBlank { "Rádio Jovem Pan 100.9 FM" },
                        radioPageUrl = radioPageUrl,
                        radioStreamUrl = radioStreamUrl,
                        ttsVoice = ttsVoice,
                        backendUrl = backendUrl
                    )
                )
            },
            colors = ButtonDefaults.buttonColors(containerColor = AccentRed),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(54.dp)
        ) {
            Text(
                text = if (isEditingExisting) "Salvar alterações" else "Entrar no Felipe News",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun ConfigField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Text(label, color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, color = TextMuted, fontSize = 13.sp) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AccentRed,
                unfocusedBorderColor = BorderDark,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedContainerColor = SurfaceDark,
                unfocusedContainerColor = SurfaceDark,
                cursorColor = AccentRed
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
