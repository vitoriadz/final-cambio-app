package com.example.cambio

import android.content.res.Resources
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.net.MalformedURLException
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject
import com.example.cambio.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CurrencyConverterApp()
        }
    }
}

data class Cotacao(val moeda: String, val valor: String, val data: String)

@Composable
fun CurrencyConverterApp() {
    var cotacoes by remember { mutableStateOf<List<Cotacao>>(emptyList()) }
    var cotaçãoAtualDolar by remember { mutableStateOf(5.30) } // Valor padrão caso a API falhe


    LaunchedEffect(Unit) {
        val lista = withContext(Dispatchers.IO) { buscarCotacoes() }
        cotacoes = lista


        val apiDolar = lista.find { it.moeda == "Dólar API" }?.valor?.toDoubleOrNull()
        if (apiDolar != null) {
            cotaçãoAtualDolar = apiDolar
        }
    }

    MaterialTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Image(
                painter = painterResource(id = R.drawable.ic_money),
                contentDescription = stringResource(id = R.string.money_image_description),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            var inputValue by remember { mutableStateOf("") }
            BasicTextField(
                value = inputValue,
                onValueChange = { inputValue = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(15.dp),
                singleLine = true,
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp)
                            .background(Color.LightGray),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (inputValue.isEmpty()) Text(
                            stringResource(id = R.string.enter_value_hint),
                            color = Color.Gray
                        )
                        innerTextField()
                    }
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            val conversionOptions = listOf(
                stringResource(id = R.string.dollar_to_real),
                stringResource(id = R.string.real_to_dollar)
            )

            val locale = Resources.getSystem().configuration.locales[0].language
            val menuColor = if (locale == "pt") Color.LightGray else Color.Magenta
            var selectedConversion by remember { mutableStateOf(conversionOptions.first()) }

            DropdownMenuField(
                options = conversionOptions,
                selectedOption = selectedConversion,
                onOptionSelected = { selectedConversion = it },
                colorMenu = menuColor
            )

            Spacer(modifier = Modifier.height(16.dp))

            val valorInserido = inputValue.toDoubleOrNull() ?: 0.0
            val resultado = if (selectedConversion == stringResource(id = R.string.dollar_to_real)) {
                valorInserido * cotaçãoAtualDolar
            } else {
                if (cotaçãoAtualDolar > 0) valorInserido / cotaçãoAtualDolar else 0.0
            }

            Text(
                text = stringResource(id = R.string.result_text, String.format("%.2f", resultado)),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = stringResource(id = R.string.latest_quotes_title),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.fillMaxWidth()
            ) {
                items(cotacoes) { cotacao ->
                    Text(
                        text = "${cotacao.moeda}: R$ ${cotacao.valor} (${cotacao.data})",
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

suspend fun buscarCotacoes(): List<Cotacao> {
    //testando data local
    val dataAtual = LocalDate.now();

    val formatador = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    val dataFormatada = dataAtual.format(formatador)

    val cotacaoApi = buscarCotacaoDolar(dataFormatada)

    return listOf(
        Cotacao("Euro (Fixo)", "6.55", "09/02/2025"),
        Cotacao("Euro (Fixo)", "6.50", "07/02/2025"),
        Cotacao("Dólar (Fixo)", "6.10", "09/02/2025"),
        cotacaoApi
    )
}

// recuperando e tratando a cotação da API do Banco Central
suspend fun buscarCotacaoDolar(data: String): Cotacao {
    val partesData = data.split("/")
    val dataFormatadaBc = "${partesData[1]}-${partesData[0]}-${partesData[2]}"

    val urlString = "https://olinda.bcb.gov.br/olinda/servico/PTAX/versao/v1/odata/CotacaoDolarDia(dataCotacao=@dataCotacao)?@dataCotacao='$dataFormatadaBc'&\$top=1&\$format=json"

    var valorCotacao = "Não disponível"

    try {
        val response = mLoad(urlString)?.readText()
        Log.v("Retorno API", response ?: "Vazio")

        if (!response.isNullOrEmpty()) {
            val jsonObject = JSONObject(response)
            val valueArray = jsonObject.getJSONArray("value")

            if (valueArray.length() > 0) {
                val primeiraCotacao = valueArray.getJSONObject(0)
                val cotacaoCompra = primeiraCotacao.getDouble("cotacaoCompra")
                valorCotacao = cotacaoCompra.toString()
            } else {
                valorCotacao = "Fim de semana/Feriado"
            }
        }
    } catch (e: Exception) {
        e.printStackTrace()
        Log.e("Erro API", "Falha ao processar JSON: ${e.message}")
    }

    return Cotacao("Dólar API", valorCotacao, data)
}

suspend fun mLoad(stringUrl: String): BufferedReader? {
    val url: URL = mStringToURL(stringUrl.trim()) ?: return null
    var connection: HttpsURLConnection? = null
    try {
        connection = url.openConnection() as HttpsURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 20000
        connection.readTimeout = 20000
        connection.connect()

        if (connection.responseCode == HttpsURLConnection.HTTP_OK) {
            val inputStream: InputStream = connection.inputStream
            val bufferedInputStream = BufferedInputStream(inputStream)
            return bufferedInputStream.bufferedReader(Charsets.UTF_8)
        } else {
            Log.v("PDM", "Erro no código de resposta: ${connection.responseCode}")
        }
    } catch (e: IOException) {
        e.printStackTrace()
        Log.v("PDM", "Erro de comunicação: " + e.message)
    }
    return null
}

private fun mStringToURL(string: String): URL? {
    try {
        return URL(string)
    } catch (e: MalformedURLException) {
        e.printStackTrace()
        Log.v("PDM", "Erro de formatação da URL: " + e.message)
    }
    return null
}

@Composable
fun DropdownMenuField(
    options: List<String>,
    selectedOption: String,
    onOptionSelected: (String) -> Unit,
    colorMenu: Color
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        Button(onClick = { expanded = true }) {
            Text(text = selectedOption)
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(colorMenu)
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    onClick = {
                        onOptionSelected(option)
                        expanded = false
                    },
                    text = { Text(option) }
                )
            }
        }
    }
}