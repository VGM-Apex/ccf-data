import net.vpg.vjson.value.JSONArray
import net.vpg.vjson.value.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ScheduledThreadPoolExecutor

const val baseUrl = "http://10.1.1.5"
const val url = "$baseUrl/form/form.php?user_id="
val executor = ScheduledThreadPoolExecutor(400).also { it.allowCoreThreadTimeOut(true) }

fun main() {
    repeat(100000) { executor.execute { extract("%05d".format(it)) } }
    clean()
}

fun extract(id: String) = URI.create("$url$id")
    .toURL()
    .openStream()
    .use { String(it.readAllBytes()) }
    .takeIf { it.contains("Full Name") }
    ?.let { Jsoup.parse(it) }
    ?.also { File("data/$id.html").writeText(it.toString()) }
    ?.getElementsByTag("img")
    ?.first()
    ?.attr("src")
    ?.let { URLEncoder.encode(it, StandardCharsets.UTF_8) }
    ?.replaceFirst("..", baseUrl)
    ?.replace("%2F", "/")
    ?.replace("+", "%20")
    ?.takeIf { it.isNotBlank() }
    ?.let { URI.create(it) }
    ?.toURL()
    ?.openStream()
    ?.use { File("image/$id.jpg").writeBytes(it.readAllBytes()) }
    ?.also { println("\r$id copied") }
    ?: run { print("\r$id missed") }

fun clean() = File("data")
    .listFiles()!!
    .asSequence()
    .map { Jsoup.parse(it) }
    .map { it.getElementsByTag("tr") }
    .map { data ->
        data.subList(0, 12)
            .stream()
            .collect(
                JSONObject.collector(
                { fixKey(getVal(it, 0)) },
                { fixVal(getVal(it, 1)) }
            ))
            .put("ccfId", getVal(data[19], 1))
            .apply {
                put(
                    "img",
                    "https://raw.githubusercontent.com/VGM-Apex/ccf-data/refs/heads/master/image/${getString("id")}.jpg"
                )
            }
            .also { println("\r${it.getString("id")} cleaned") }
            .also { it.put("name", it.getString("name").proper()) }
            .remove("id")
            .makeLong("year")
            .makeLong("batch")
            .makeLong("room")
            .makeLong("phoneNo")
    }
    .sortedBy { it.getString("ccfId").substring(2, 7).toLong() }
    .toList()
    .stream()
    .collect(JSONArray.collector())
    .toPrettyString()
    .also { File("ccf.json").writeText(it) }

fun String.proper() = split(" ")
    .joinToString(" ") {
        if (it.isNotEmpty())
            it[0].uppercase() + it.substring(1).lowercase()
        else it
    }

fun getVal(element: Element, index: Int) = element.child(index).text().trim(' ')

fun fixKey(key: String) = when (key) {
    "Full Name" -> "name"
    "ID NO" -> "id"
    "College" -> "college"
    "Degree Programme" -> "degree"
    "Department" -> "department"
    "Batch" -> "batch"
    "Year of Study" -> "year"
    "Advisor Name" -> "advisor"
    "Hostel" -> "hostel"
    "Room No" -> "room"
    "Email ID" -> "email"
    "Mobile No" -> "phoneNo"
    else -> key
}

fun fixVal(s: String) = when (s) {
    "I st - Year" -> "1"
    "II nd - Year" -> "2"
    "III rd - Year" -> "3"
    "IV th - Year" -> "4"
    "College Of Agriculture" -> "COA"
    "College of Technology" -> "COT"
    "College of Home Science" -> "COCS"
    "College of Fisheries" -> "COF"
    "College of Veterinary" -> "COV"
    "College of Basic Science & Humanities" -> "CBSH"
    "College of Agribusiness Management" -> "CABM"
    "Undergraduate" -> "UG"
    "Postgraduate" -> "PG"
    "---select a Department---" -> null
    else -> s.replace("\\s*&nbsp".toRegex(), " ")
}

fun JSONObject.makeLong(key: String) = put(key, getString(key).toLongOrNull() ?: 0)