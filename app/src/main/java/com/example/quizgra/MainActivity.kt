package com.example.quizgra

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.quizgra.ui.theme.QuizGraTheme
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import java.text.SimpleDateFormat
import java.util.*
import androidx.navigation.compose.rememberNavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.example.quizgra.data.AppDatabase
import com.example.quizgra.data.HighScoreEntity
import kotlinx.coroutines.Dispatchers
import com.example.quizgra.data.HighScoreDao

// kolor tła okien dialogowych
val PurpleBackground = Color(0xFF3700B3)

// Model odpowiedzi zwracanej przez API Open Trivia DB
// response_code status odpowiedzi, results lista pobranych pytań
data class TriviaResponse(
    val response_code: Int,
    val results: List<TriviaQuestion>
)

// pojedynczego pytania pobrane z API
// Zawiera kategorię, poziom trudności i odpowiedzi
data class TriviaQuestion(
    val category: String,
    val type: String,
    val difficulty: String,
    val question: String,
    @SerializedName("correct_answer") val correctAnswer: String,
    @SerializedName("incorrect_answers") val incorrectAnswers: List<String>
)

// Lista wszystkich kategorii dostępnych w API i model pojedynczej kategorii
data class TriviaCategoryResponse(val trivia_categories: List<TriviaCategory>)
data class TriviaCategory(val id: Int, val name: String)

data class HighScore(
    val playerName: String,
    val score: Int,
    val date: String
)

// Repozytorium pośredniczące między UI a bazą danych Room, odpowiada za zapis i odczyt najlepszych wyników
class HighScoreRepository(private val dao: HighScoreDao) {
    // Zapisuje wynik gracza wraz z aktualną datą
    suspend fun saveHighScore(playerName: String, score: Int) {
        val date = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())
        val entity = HighScoreEntity(playerName = playerName, score = score, date = date)
        dao.insert(entity)
    }

    suspend fun getTop15HighScores(): List<HighScore> {
        return dao.getTop15().map {
            HighScore(it.playerName, it.score, it.date)
        }
    }
}

// Singleton towrzy jedną instancje repozytorium, zapobiega wielokrotnemu połączeń z bazą
object HighScoreRepositoryProvider {
    private var instance: HighScoreRepository? = null

    fun get(context: Context): HighScoreRepository {
        if (instance == null) {
            val database = AppDatabase.getDatabase(context)
            instance = HighScoreRepository(database.highScoreDao())
        }
        return instance!!
    }
}


// Tworzenie klienta HTTP oraz parsera JSON, umożliwia wykonywanie zapytań do API
object TriviaApi {
    private val retrofit = Retrofit.Builder()
        .baseUrl("https://opentdb.com/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    val service: TriviaService = retrofit.create(TriviaService::class.java)
}

// Pobiera pytanie z wybraną kategorią i poziomem trudności i wszystkie dostepne kategorie
interface TriviaService {
    @GET("api.php")
    suspend fun getQuestion(
        @Query("amount") amount: Int = 1,
        @Query("category") category: Int? = null,
        @Query("difficulty") difficulty: String? = null,
        @Query("type") type: String = "multiple"
    ): TriviaResponse

    @GET("api_category.php")
    suspend fun getCategories(): TriviaCategoryResponse
}

// Zamienia encje HTML z API na normalny tekst
private fun String.decodeHtml(): String = this
    .replace("&quot;", "\"")
    .replace("&amp;", "&")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&#039;", "'")
    .replace("&nbsp;", " ")


// Główna aktywność aplikacji odpowiada za uruchomienie Compose oraz konfigurację nawigacji między ekranami
class MainActivity : ComponentActivity() {
    //ustawiamy interfejs uzytkownika i system nawigacji
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
                // Rozpoczęcie renderowania interfejsu w jetpack compose
                setContent {
                    QuizGraTheme {
                        val navController = rememberNavController()
                        //Definicje wszytskich ekranów i ścieżek nawigacji
                        NavHost(
                            navController = navController,
                            startDestination = "start"
                        ) {

                            composable("start") {

                                StartScreen(
                                    onSoloClick = {
                                        navController.navigate("players/false")
                                    },
                                    onDuoClick = {
                                        navController.navigate("players/true")
                                    },
                                    onHistoryClick = {
                                        navController.navigate("scores")
                                    }
                                )
                            }
                            //Ekran po zakończeniu gry
                            composable(
                                "end/{player1}/{score1}/{player2}/{score2}/{isDuo}"
                            ) { backStackEntry ->
                                val isDuo =
                                    backStackEntry.arguments
                                        ?.getString("isDuo")
                                        ?.toBoolean()
                                        ?: false
                                EndScreen(
                                    player1Name =
                                        backStackEntry.arguments
                                            ?.getString("player1")
                                            ?: "",
                                    player1Score =
                                        backStackEntry.arguments
                                            ?.getString("score1")
                                            ?.toIntOrNull()
                                            ?: 0,
                                    player2Name =
                                        if (isDuo)
                                            backStackEntry.arguments
                                                ?.getString("player2")
                                                ?: ""
                                        else
                                            "",
                                    player2Score =
                                        if (isDuo)
                                            backStackEntry.arguments
                                                ?.getString("score2")
                                                ?.toIntOrNull()
                                                ?: 0
                                        else
                                            0,

                                    onPlayAgain = {
                                        navController.navigate("start")
                                    },
                                    onBackToStart = {
                                        navController.navigate("start")
                                    }
                                )
                            }

                            //Ekran rozgrywki
                            composable("game") {
                                //pobranie danych z poprzedniego ekranu
                                val previous = navController.previousBackStackEntry

                                val player1 =
                                    previous?.savedStateHandle
                                        ?.get<String>("player1")
                                        ?: "Player 1"

                                val player2 =
                                    previous?.savedStateHandle
                                        ?.get<String>("player2")
                                        ?: ""

                                val isDuo =
                                    previous?.savedStateHandle
                                        ?.get<Boolean>("isDuo")
                                        ?: false
                                //uruchomienie planszy gry
                                QuizBoardScreen(
                                    isDuo = isDuo,
                                    player1Name = player1,
                                    player2Name = player2,

                                    // Po zakończeniu gry przejście do podsumowania
                                    onGameFinished = { score1, score2 ->
                                        navController.navigate(
                                            "end/" +
                                                    player1 +
                                                    "/" +
                                                    score1 +
                                                    "/" +
                                                    player2 +
                                                    "/" +
                                                    score2 +
                                                    "/" +
                                                    isDuo
                                        )
                                    },
                                    onBackToStart = {
                                        navController.navigate("start")
                                    }
                                )
                            }

                            //Ekran wpisywania nazw graczy
                            composable("players/{isDuo}") { backStackEntry ->

                                val isDuo =
                                    backStackEntry.arguments
                                        ?.getString("isDuo")
                                        ?.toBoolean()
                                        ?: false
                                // Pobranie nazw i przekazanie ich do gry
                                PlayerNamesScreen(
                                    isDuo = isDuo,
                                    onStartGame = { p1, p2 ->

                                        navController.currentBackStackEntry
                                            ?.savedStateHandle
                                            ?.set("player1", p1)

                                        navController.currentBackStackEntry
                                            ?.savedStateHandle
                                            ?.set("player2", p2)

                                        navController.currentBackStackEntry
                                            ?.savedStateHandle
                                            ?.set("isDuo", isDuo)

                                        navController.navigate("game")
                                    },
                                    onBack = {
                                        navController.popBackStack()
                                    }
                                )
                            }

                            composable("scores") {

                                HighScoresScreen(
                                    onBack = {
                                        navController.popBackStack()
                                    }
                                )
                            }
                        }
                    }
                }
    }
}

// Ekran startowy aplikacji
@Composable
fun StartScreen(
    onSoloClick: () -> Unit,
    onDuoClick: () -> Unit,
    onHistoryClick: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.vabanquebackgroundimage),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        //przyciemnienie tła
        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))

        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("QUIZ GAME", fontSize = 52.sp, fontWeight = FontWeight.Bold, color = Color.White,
                style = TextStyle(shadow = Shadow(blurRadius = 8f)))

            Spacer(Modifier.height(100.dp))

            Button(onClick = onSoloClick, modifier = Modifier.height(70.dp).width(300.dp)) {
                Text("SOLO MODE", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(20.dp))

            Button(onClick = onDuoClick, modifier = Modifier.height(70.dp).width(300.dp)) {
                Text("DUO MODE (2 Players)", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(40.dp))

            OutlinedButton(onClick = onHistoryClick, modifier = Modifier.height(60.dp).width(300.dp)) {
                Text("🏆 High Scores", fontSize = 18.sp)
            }
        }
    }
}

//ekran wpisywania nazw graczy
@Composable
fun PlayerNamesScreen(
    isDuo: Boolean,
    onStartGame: (String, String) -> Unit,
    onBack: () -> Unit
) {
    //zmienne przechowujace nazwy graczy
    var player1 by remember { mutableStateOf("Player 1") }
    var player2 by remember { mutableStateOf("Player 2") }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.vabanquebackgroundimage),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)))
        //Formularz wpisywania nazw graczy
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(if (isDuo) "Enter Players Names" else "Enter Your Name",
                fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)

            Spacer(Modifier.height(40.dp))

            OutlinedTextField(value = player1, onValueChange = { player1 = it },
                label = { Text("Player 1") }, modifier = Modifier.width(300.dp))

            if (isDuo) {
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(value = player2, onValueChange = { player2 = it },
                    label = { Text("Player 2") }, modifier = Modifier.width(300.dp))
            }

            Spacer(Modifier.height(60.dp))

            //Rozpoczecie gry i przekazanie nazw graczy
            Button(
                onClick = { onStartGame(player1.ifBlank { "Player 1" }, player2.ifBlank { "Player 2" }) },
                modifier = Modifier.height(70.dp).width(300.dp)
            ) {
                Text("START GAME", fontSize = 22.sp)
            }

            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = onBack, modifier = Modifier.height(60.dp).width(300.dp)) {
                Text("Back")
            }
        }
    }
}

// Główny ekran rozgrywki
// Odpowiada za pobieranie pytań z API, wyświetlanie planszy, liczenie punktów,
// obsługę kolejek graczy i kończenie gry
@Composable
fun QuizBoardScreen(
    isDuo: Boolean,
    player1Name: String,
    player2Name: String,
    onGameFinished: (Int, Int) -> Unit,
    onBackToStart: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var score1 by remember { mutableStateOf(0) }
    var score2 by remember { mutableStateOf(0) }
    var currentPlayer by remember { mutableStateOf(1) }
    var triviaCategories by remember { mutableStateOf<List<TriviaCategory>>(emptyList()) }
    var selectedQuestion by remember { mutableStateOf<TriviaQuestion?>(null) }
    var isLoadingQuestion by remember { mutableStateOf(false) }
    var currentCategory by remember { mutableStateOf("") }
    var currentPoints by remember { mutableStateOf(0) }
    var answeredCells by remember { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }

    // Jednorazowe pobranie kategorii po uruchomieniu ekranu
    LaunchedEffect(Unit) {
        try {
            val response = TriviaApi.service.getCategories()
            triviaCategories = response.trivia_categories
        } catch (e: Exception) {
            Toast.makeText(context, "Error loading categories", Toast.LENGTH_LONG).show()
        }
    }

    val randomCategories = remember(triviaCategories) {
        if (triviaCategories.isEmpty()) emptyList() else triviaCategories.shuffled().take(5)
    }

    // Zamiana kategorii na pary (nazwa + id)
    val displayCategories = randomCategories.map { it.name to it.id }
    val pointValues = listOf(100, 200, 300, 400, 500)

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.vabanquegamebackground),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 60.dp, start = 16.dp, end = 16.dp, bottom = 16.dp)
        ) {
            // Górny pasek sterowania
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(onClick = onBackToStart) { Text("← Back") }
                Text(
                    text =
                        if (isDuo)
                            "Turn: ${
                                if (currentPlayer == 1)
                                    player1Name
                                else
                                    player2Name
                            }"
                        else
                            "Solo Mode",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Yellow
                )

                //Zakończenie rozgrywki
                Button(
                    onClick = {
                        onGameFinished(
                            score1,
                            if (isDuo) score2 else 0
                        )
                    }
                ) {
                    Text("Finish Game")
                }
            }

            Spacer(Modifier.height(8.dp))

            // Pasek graczy
            if (isDuo) {
                Row(
                    modifier = Modifier.fillMaxWidth(),

                    horizontalArrangement =
                        Arrangement.spacedBy(8.dp)
                ) {

                    PlayerScoreCard(
                        player1Name,
                        score1,
                        currentPlayer == 1,

                        modifier =
                            Modifier.weight(1f)
                    )

                    PlayerScoreCard(
                        player2Name,
                        score2,
                        currentPlayer == 2,

                        modifier =
                            Modifier.weight(1f)
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    PlayerScoreCard(
                        name = player1Name,
                        score = score1,
                        isActive = true
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Plansza
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                displayCategories.forEach { (name, _) ->
                    CategoryHeader(title = name, modifier = Modifier.weight(1f))
                }
            }

            Spacer(Modifier.height(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                pointValues.forEach { points ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        displayCategories.forEachIndexed { catIndex, (_, catId) ->
                            val cellKey = catIndex to points
                            val isAnswered = answeredCells.contains(cellKey)

                            QuestionCell(
                                points = points,
                                isAnswered = isAnswered,
                                modifier = Modifier.weight(1f),
                                //pobierane jest pytanie dla wybranej kategorii i poziomu trudności
                                onClick = {
                                    if (isAnswered || isLoadingQuestion) return@QuestionCell

                                    currentCategory = displayCategories[catIndex].first
                                    currentPoints = points

                                    //Odnisienie punktów do poziomu trudności
                                    val difficulty = when {
                                        points <= 200 -> "easy"
                                        points <= 300 -> "medium"
                                        else -> "hard"
                                    }

                                    isLoadingQuestion = true
                                    coroutineScope.launch {
                                        try {

                                            val response =
                                                TriviaApi.service.getQuestion(
                                                    category = catId,
                                                    difficulty = difficulty
                                                )

                                            if (
                                                response.response_code == 0 &&
                                                response.results.isNotEmpty()
                                            ) {

                                                val raw = response.results[0]
                                                // Czyszczenie znaków HTML zwracanych przez API
                                                selectedQuestion =
                                                    raw.copy(
                                                        question =
                                                            raw.question.decodeHtml(),

                                                        correctAnswer =
                                                            raw.correctAnswer.decodeHtml(),

                                                        incorrectAnswers =
                                                            raw.incorrectAnswers.map {
                                                                it.decodeHtml()
                                                            }
                                                    )
                                            }

                                        } catch (e: Exception) {

                                            Toast.makeText(
                                                context,
                                                "Connection error",
                                                Toast.LENGTH_SHORT
                                            ).show()

                                        } finally {

                                            isLoadingQuestion = false
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Okno z pytaniem
    if (selectedQuestion != null) {
        val question = selectedQuestion!!
        // Losowe mieszanie odpowiedzi
        val allAnswers = remember(question) { (question.incorrectAnswers + question.correctAnswer).shuffled() }

        Dialog(onDismissRequest = { selectedQuestion = null }) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                colors = CardDefaults.cardColors(containerColor = PurpleBackground),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Question for $currentPoints pts", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    Text("Category: $currentCategory", fontSize = 14.sp, color = Color.White.copy(0.8f))

                    Spacer(Modifier.height(24.dp))

                    Text(question.question, fontSize = 18.sp, color = Color.White, textAlign = TextAlign.Center)

                    Spacer(Modifier.height(32.dp))

                    allAnswers.forEach { answer ->
                        // Obsługa wyboru odpowiedzi, sprawdzania poprawnosci, przyznanie punktow odpowiedniemu graczowi
                        Button(
                            onClick = {
                                val isCorrect = answer == question.correctAnswer
                                if (isCorrect) {
                                    if (currentPlayer == 1) score1 += currentPoints else score2 += currentPoints
                                    Toast.makeText(context, "✅ Correct! +$currentPoints", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "❌ Wrong!", Toast.LENGTH_SHORT).show()
                                }

                                answeredCells = answeredCells + (displayCategories.indexOfFirst { it.first == currentCategory } to currentPoints)
                                if (isDuo) currentPlayer = 3 - currentPlayer
                                selectedQuestion = null
                            },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White)
                        ) {
                            Text(answer, color = PurpleBackground)
                        }
                    }
                }
            }
        }
    }
}

// Kwyświetlajanie nazwy gracza i aktualny wynik, podświetlanie aktywnego gracza podczas rozgrywki
@Composable
fun PlayerScoreCard(
    name: String,
    score: Int,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {

    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor =
                if (isActive)
                    Color(0xFFFFC107)
                else
                    Color.White.copy(alpha = 0.9f)
        )
    ) {

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalAlignment =
                Alignment.CenterHorizontally
        ) {
            // Wyświetlenie nazwy gracza i wyniku
            Text(
                text = name,
                maxLines = 1,
                fontSize = 16.sp,
                textAlign = TextAlign.Center
            )

            Text(
                text = "$score pts",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

// Nagłówek pojedynczej kategorii na planszy
@Composable
fun CategoryHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(72.dp)
            .background(
                Color(0xFF1565C0),
                RoundedCornerShape(8.dp)
            )
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            lineHeight = 12.sp,
            maxLines = 3
        )
    }
}

//Pojedyncze pole planszy reprezentujące pytanie po użyciu zmienia wygląd i blokuje ponowne kliknięcie
@Composable
fun QuestionCell(
    points: Int,
    isAnswered: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    //karta pola punktowego
    Card(
        modifier =
            modifier
                .height(56.dp)
                .clickable(
                    enabled =
                        !isAnswered
                ) {
                    onClick()
                },
        colors =
            CardDefaults.cardColors(
                containerColor =
                    if (isAnswered)
                        Color.Gray
                    else
                        Color(0xFFFFA726)
            )
    ) {
        Box(
            modifier =
                Modifier.fillMaxSize(),

            contentAlignment =
                Alignment.Center
        ) {
            Text(
                text =
                    if (isAnswered)
                        "✓"
                    else
                        points.toString(),
                fontSize =
                    if (isAnswered)
                        24.sp
                    else
                        20.sp,
                maxLines = 1,
                fontWeight =
                    FontWeight.Bold,
                color =
                    Color.White
            )
        }
    }
}

// Ekran prezentujący najlepsze wyniki
@Composable
fun HighScoresScreen(onBack: () -> Unit) {
    // Dostęp do bazy oraz przechowywania stanu
    val context = LocalContext.current
    var highScores by remember { mutableStateOf<List<HighScore>>(emptyList()) }
    val coroutineScope = rememberCoroutineScope()
    // Pobranie rekordów po otwarciu ekranu
    LaunchedEffect(Unit) {
        coroutineScope.launch(Dispatchers.IO) {
            highScores = HighScoreRepositoryProvider.get(context).getTop15HighScores()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.vabanquebackgroundimage),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)))

        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp)
        ) {
            Text(
                text = "HIGH SCORES",
                modifier = Modifier.fillMaxWidth(),
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))

            if (highScores.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No scores yet. Play a game!", color = Color.White)
                }
            } else {
                // Lista rekordów przewijana pionowo
                LazyColumn(modifier = Modifier.weight(1f)) {
                    // Generowanie kart wyników
                    items(highScores) { hs ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = Color.White.copy(alpha = 0.95f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(hs.playerName, fontWeight = FontWeight.Bold)
                                    Text(hs.date, fontSize = 14.sp, color = Color.Gray)
                                }
                                Text(
                                    "${hs.score} pts",
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PurpleBackground
                                )
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.fillMaxWidth().height(60.dp)
            ) {
                Text("← Back to Menu")
            }
        }
    }
}

// Ekran kończący rozgrywkę, wyświetla rezultat oraz zapisuje zwycięzcę
@Composable
fun EndScreen(
    player1Name: String,
    player1Score: Int,
    player2Name: String,
    player2Score: Int,
    onPlayAgain: () -> Unit,
    onBackToStart: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    //Automatyczny zapis wyniku po wejściu na ekran
    LaunchedEffect(Unit) {
        val repository = HighScoreRepositoryProvider.get(context)

        coroutineScope.launch(Dispatchers.IO) {
            if (player2Name.isBlank()) {
                repository.saveHighScore(player1Name, player1Score)
            } else {
                val (winnerName, winnerScore) = if (player1Score >= player2Score) {
                    player1Name to player1Score
                } else {
                    player2Name to player2Score
                }
                repository.saveHighScore(winnerName, winnerScore)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.vabanquebackgroundimage),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)))

        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "🎉 GAME OVER",
                fontSize = 34.sp,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                color = Color.White
            )
            Spacer(Modifier.height(40.dp))

            if (player2Name.isBlank()) {

                Text(
                    "$player1Name: $player1Score pts",
                    fontSize = 24.sp,
                    color = Color.White
                )

            } else {

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = Color.White.copy(alpha = 0.9f)
                    )
                ) {

                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {

                        Text(
                            "$player1Name — $player1Score pts",
                            fontSize = 22.sp
                        )

                        Spacer(Modifier.height(10.dp))

                        Text(
                            "$player2Name — $player2Score pts",
                            fontSize = 22.sp
                        )
                    }
                }
            }
            Spacer(Modifier.height(32.dp))

            Button(onClick = onPlayAgain, modifier = Modifier.height(70.dp).width(300.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFC107))) {
                Text("PLAY AGAIN", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.Black)
            }

            Spacer(Modifier.height(16.dp))

            OutlinedButton(onClick = onBackToStart, modifier = Modifier.height(60.dp).width(300.dp)) {
                Text("Back to Menu")
            }
        }
    }
}

// Podgląd ekranu startowego
@Preview(showSystemUi = true)
@Composable
fun PreviewStart() {
    QuizGraTheme { StartScreen(onSoloClick = {}, onDuoClick = {}, onHistoryClick = {}) }
}