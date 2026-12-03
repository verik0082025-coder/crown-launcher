
package ru.crown.launcher

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CrownTheme {
                CrownApp()
            }
        }
    }
}

data class Server(
    val name: String,
    val ip: String,
    val port: Int,
    val online: Int,
    val max: Int
)

data class News(
    val title: String,
    val text: String
)

// Единственный сервер CROWN — VERZU
val servers = listOf(
    Server("VERZU", "195.18.27.226", 2624, 0, 500)
)

val news = listOf(
    News(
        "Зимнее обновление",
        "Новая атмосфера, снег и новогодние события."
    ),
    News(
        "Силовые структуры",
        "Обновлены ранги и новые команды для организаций."
    )
)

@Composable
fun CrownApp() {
    var tab by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf(servers.first()) }

    Scaffold(
        containerColor = CrownColors.Bg,
        bottomBar = {
            NavigationBar(
                containerColor = CrownColors.Surface
            ) {
                listOf(
                    Icons.Filled.Home to "Главная",
                    Icons.Filled.Storage to "Сервер",
                    Icons.Filled.Settings to "Настройки"
                ).forEachIndexed { i, item ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = {
                            Icon(item.first, item.second)
                        },
                        label = {
                            Text(item.second)
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = CrownColors.White,
                            selectedTextColor = CrownColors.White,
                            indicatorColor = CrownColors.Purple,
                            unselectedIconColor = CrownColors.Muted,
                            unselectedTextColor = CrownColors.Muted
                        )
                    )
                }
            }
        }
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Header()

            Spacer(Modifier.height(16.dp))

            when (tab) {
                0 -> HomeScreen(selected)
                1 -> ServersScreen(selected) {
                    selected = it
                    tab = 0
                }
                else -> SettingsScreen()
            }
        }
    }
}

@Composable
fun Header() {
    Row(
        verticalAlignment = Alignment.CenterVertically
    ) {
        CrownLogo(44.dp)

        Spacer(Modifier.width(12.dp))

        Column {
            Text(
                "CROWN",
                color = CrownColors.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 4.sp
            )

            Text(
                "RUSSIA",
                color = CrownColors.PurpleLight,
                fontSize = 12.sp,
                letterSpacing = 6.sp
            )
        }
    }
}

@Composable
fun ColumnScope.HomeScreen(server: Server) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var progress by remember { mutableFloatStateOf(0f) }
    var status by remember {
        mutableStateOf("Нажмите «Играть»")
    }
    var busy by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.weight(1f, fill = false),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(news) { n ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = CrownColors.Surface
                ),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    1.dp,
                    CrownColors.Purple.copy(alpha = 0.4f)
                )
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        n.title,
                        color = CrownColors.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )

                    Spacer(Modifier.height(4.dp))

                    Text(
                        n.text,
                        color = CrownColors.Muted
                    )
                }
            }
        }
    }

    Spacer(Modifier.weight(1f))

    Text(
        "${server.name} · ${server.ip}:${server.port}",
        color = CrownColors.Muted
    )

    Spacer(Modifier.height(8.dp))

    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp)),
        color = CrownColors.Purple,
        trackColor = CrownColors.Surface
    )

    Spacer(Modifier.height(6.dp))

    Text(
        status,
        color = CrownColors.Muted,
        fontSize = 13.sp
    )

    Spacer(Modifier.height(12.dp))

    Box(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(CrownColors.Gradient)
            .clickable(enabled = !busy) {
                busy = true

                scope.launch {
                    try {
                        status = "Проверка игровых файлов..."

                        Updater.update(ctx) { p, s ->
                            progress = p
                            status = s
                        }

                        status = "Запуск VERZU..."
                        launchGame(ctx, server)

                    } catch (e: Exception) {
                        status = "Ошибка: ${e.message}"
                    } finally {
                        busy = false
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (busy) "ЗАГРУЗКА..." else "ИГРАТЬ",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            letterSpacing = 3.sp
        )
    }
}

@Composable
fun ServersScreen(
    selected: Server,
    onPick: (Server) -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(servers) { server ->
            val isSelected = server == selected

            Card(
                Modifier.clickable {
                    onPick(server)
                },
                colors = CardDefaults.cardColors(
                    containerColor = CrownColors.Surface
                ),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    if (isSelected) 2.dp else 1.dp,
                    if (isSelected) CrownColors.Purple
                    else CrownColors.Purple.copy(alpha = 0.3f)
                )
            ) {
                Row(
                    Modifier
                        .padding(16.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            server.name,
                            color = CrownColors.White,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            "${server.ip}:${server.port}",
                            color = CrownColors.Muted,
                            fontSize = 12.sp
                        )
                    }

                    Text(
                        "VERZU",
                        color = CrownColors.PurpleLight,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current

    val prefs = remember {
        ctx.getSharedPreferences("crown", Context.MODE_PRIVATE)
    }

    var nick by remember {
        mutableStateOf(prefs.getString("nick", "") ?: "")
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = nick,
            onValueChange = {
                nick = it
                prefs.edit().putString("nick", it).apply()
            },
            label = {
                Text("Ник (Имя_Фамилия)")
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CrownColors.Purple,
                unfocusedBorderColor = CrownColors.Muted,
                focusedLabelColor = CrownColors.PurpleLight
            )
        )

        Text(
            "Сервер: VERZU",
            color = CrownColors.Muted,
            fontSize = 12.sp
        )

        Text(
            "IP: 195.18.27.226:2624",
            color = CrownColors.Muted,
            fontSize = 12.sp
        )

        Text(
            "Папка игры: ${Updater.gameDir(ctx).absolutePath}",
            color = CrownColors.Muted,
            fontSize = 12.sp
        )
    }
}

// Запуск установленного игрового клиента
fun launchGame(ctx: Context, server: Server) {
    val packageName = "com.br.top"

    val gameIntent =
        ctx.packageManager.getLaunchIntentForPackage(packageName)

    if (gameIntent == null) {
        Toast.makeText(
            ctx,
            "Игровой клиент не найден. Установите Crown Mobile.",
            Toast.LENGTH_LONG
        ).show()
        return
    }

    gameIntent.putExtra("ip", server.ip)
    gameIntent.putExtra("port", server.port)
    gameIntent.putExtra("server_ip", server.ip)
    gameIntent.putExtra("server_port", server.port)

    gameIntent.addFlags(
        android.content.Intent.FLAG_ACTIVITY_NEW_TASK
    )

    ctx.startActivity(gameIntent)
}
