import com.example.nova.Cmd
import com.example.nova.CommandParser

fun main() {
    val cases = listOf(
        "weather in Ranchi tomorrow" to Cmd.OnlineQuery("ranchi", "weather_tomorrow"),
        "weather in Ranchi today" to Cmd.OnlineQuery("ranchi", "weather"),
        "news about Android" to Cmd.OnlineQuery("android", "news"),
        "search Kotlin coroutines" to Cmd.OnlineQuery("kotlin coroutines", "search"),
        "read website https://example.com" to Cmd.OnlineQuery("https://example.com", "page"),
        "open Chrome" to Cmd.OpenApp("chrome")
    )
    cases.forEach { (input, expected) ->
        val actual = CommandParser.parse(input)
        check(actual == expected) { "FAIL: '$input' expected=$expected actual=$actual" }
        println("PASS: $input -> $actual")
    }
}
