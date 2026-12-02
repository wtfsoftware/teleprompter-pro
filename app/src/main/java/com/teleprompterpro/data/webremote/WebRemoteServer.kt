package com.teleprompterpro.data.webremote

import com.teleprompterpro.domain.control.RemoteCommand
import com.teleprompterpro.domain.control.parseRemoteCmd
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.MessageDigest

/**
 * Веб-пульт (AGENTS.md §2): Ktor CIO в локальной сети, доступ только по токену
 * на каждом запросе. Текст сценария не отдаётся — состояние и метки сегментов
 * собирает [Sink] (см. RemoteProtocol).
 */
class WebRemoteServer {

    interface Sink {
        fun stateJson(): String
        fun onCommand(cmd: RemoteCommand)
    }

    private var server: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null

    /**
     * Пуск на произвольном свободном порту (bind всегда 0.0.0.0); null — уже поднят
     * или нет LAN-адреса для URL. hostIp — шов для JVM-теста/CI: loopback вместо
     * поиска site-local адреса, bind не зависит от наличия сети на машине.
     */
    suspend fun start(token: String, sink: Sink, hostIp: String? = lanIpv4()): String? {
        if (server != null) return null
        val ip = hostIp ?: return null
        val started = embeddedServer(CIO, host = "0.0.0.0", port = 0) {
            routing {
                get("/") {
                    val ui = panelUi(call.request.headers["Accept-Language"])
                    val fromQuery = call.request.queryParameters["t"]
                    if (!tokenOk(fromQuery ?: call.request.cookies["t"], token)) {
                        call.respondText(ui.tokenRequired, status = HttpStatusCode.Unauthorized)
                        return@get
                    }
                    if (fromQuery != null && call.request.cookies["t"] == null) {
                        // Токен из URL переезжает в cookie — панель сама уберёт ?t= из истории браузера.
                        call.response.header(HttpHeaders.SetCookie, "t=$token; Path=/; HttpOnly; SameSite=Lax")
                    }
                    call.respondText(panelHtml(ui), ContentType.Text.Html)
                }
                get("/api/state") {
                    if (!tokenOk(tokenGiven(call), token)) {
                        call.respond(HttpStatusCode.Unauthorized)
                        return@get
                    }
                    call.respondText(sink.stateJson(), ContentType.Application.Json)
                }
                post("/api/cmd") {
                    if (!tokenOk(tokenGiven(call), token)) {
                        call.respond(HttpStatusCode.Unauthorized)
                        return@post
                    }
                    val cmd = parseRemoteCmd(
                        call.request.queryParameters["cmd"].orEmpty(),
                        call.request.queryParameters["i"],
                    )
                    if (cmd == null) {
                        call.respondText(
                            panelUi(call.request.headers["Accept-Language"]).unknownCmd,
                            status = HttpStatusCode.BadRequest,
                        )
                    } else {
                        sink.onCommand(cmd)
                        call.respondText("ok")
                    }
                }
            }
        }.start(wait = false)
        server = started
        val port = started.engine.resolvedConnectors().first().port
        return "http://$ip:$port/?t=$token"
    }

    fun stop() {
        server?.stop(100, 500)
        server = null
    }
}

internal fun tokenOk(given: String?, expected: String): Boolean =
    given != null && MessageDigest.isEqual(given.toByteArray(), expected.toByteArray())

/** Cookie — основной носитель токена; query остаётся фолбэком (curl, клиенты без cookie). */
private fun tokenGiven(call: ApplicationCall): String? =
    call.request.cookies["t"] ?: call.request.queryParameters["t"]

/** IPv4 активного не-loopback интерфейса (Wi-Fi/ethernet телефона). */
internal fun lanIpv4(): String? = NetworkInterface.getNetworkInterfaces().asSequence()
    .filter { it.isUp && !it.isLoopback }
    .flatMap { it.inetAddresses.asSequence() }
    .filterIsInstance<Inet4Address>()
    .firstOrNull { it.isSiteLocalAddress }
    ?.hostAddress

/** Все подписи панели одной локали; подставляются в шаблон по Accept-Language. */
internal data class PanelUi(
    val lang: String,
    val title: String,
    val pause: String,
    val play: String,
    val prev: String,
    val next: String,
    val restart: String,
    val wpm: String,
    val error: String,
    val tokenRequired: String,
    val unknownCmd: String,
)

private val PANELS = mapOf(
    "ru" to PanelUi("ru", "Пульт суфлёра", "Пауза", "Пуск", "Назад", "Вперёд", "Заново", "сл/мин", "ошибка ", "нужен токен", "неизвестная команда"),
    "en" to PanelUi("en", "Prompter remote", "Pause", "Play", "Back", "Forward", "Restart", "wpm", "error ", "token required", "unknown command"),
    "es" to PanelUi("es", "Control del teleprompter", "Pausa", "Iniciar", "Atrás", "Adelante", "De nuevo", "ppm", "error ", "se necesita token", "comando desconocido"),
    "fr" to PanelUi("fr", "Télécommande du prompteur", "Pause", "Démarrer", "Retour", "Avancer", "Reprendre", "mpm", "erreur ", "token requis", "commande inconnue"),
    "de" to PanelUi("de", "Teleprompter-Fernbedienung", "Pause", "Start", "Zurück", "Vor", "Neu starten", "WPM", "Fehler ", "Token erforderlich", "unbekannter Befehl"),
    "zh" to PanelUi("zh", "提词器遥控器", "暂停", "开始", "上一段", "下一段", "重新开始", "词/分", "错误 ", "需要令牌", "未知命令"),
)

/** Primary subtag Accept-Language; неизвестный язык — английский (дефолт values/). */
internal fun panelUi(acceptLanguage: String?): PanelUi =
    acceptLanguage?.substringBefore(',')?.trim()?.substringBefore('-')?.lowercase()
        ?.let(PANELS::get) ?: PANELS.getValue("en")

internal fun panelHtml(ui: PanelUi): String = PANEL_TEMPLATE
    .replace("@@lang@@", ui.lang)
    .replace("@@title@@", ui.title)
    .replace("@@pause@@", ui.pause)
    .replace("@@play@@", ui.play)
    .replace("@@prev@@", ui.prev)
    .replace("@@next@@", ui.next)
    .replace("@@restart@@", ui.restart)
    .replace("@@wpm@@", ui.wpm)
    .replace("@@error@@", ui.error)

private val PANEL_TEMPLATE = """
<!doctype html><html lang=@@lang@@><head><meta charset=utf-8>
<meta name=viewport content="width=device-width,initial-scale=1">
<title>@@title@@</title><style>
body{background:#000;color:#eee;font:16px system-ui;margin:12px}
button{background:#1c1c1e;color:#eee;border:1px solid #444;border-radius:10px;padding:14px 18px;margin:4px;font-size:16px}
#seg button{display:block;width:100%;text-align:left;margin:6px 0}
.act{border-color:#66bb6a;color:#66bb6a}
</style></head><body>
<div id=bar></div><div id=seg></div>
<script>
const L={pause:'@@pause@@',play:'@@play@@',prev:'@@prev@@',next:'@@next@@',restart:'@@restart@@',wpm:'@@wpm@@',error:'@@error@@'};
if(location.search)history.replaceState(null,'',location.pathname);
async function cmd(c,i){const r=await fetch('/api/cmd?cmd='+c+(i!=null?'&i='+i:''),{method:'POST'});if(!r.ok)alert(L.error+r.status)}
function esc(s){return s.replace(/[&<>"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]))}
async function poll(){try{
const s=await (await fetch('/api/state')).json();
document.getElementById('bar').innerHTML=
'<button onclick="cmd(\'toggle\')">'+(s.playing?L.pause:L.play)+'</button>'+
'<button onclick="cmd(\'prev\')">'+L.prev+'</button><button onclick="cmd(\'next\')">'+L.next+'</button>'+
'<button onclick="cmd(\'down\')">-</button><button onclick="cmd(\'up\')">+</button>'+
'<button onclick="cmd(\'restart\')">'+L.restart+'</button><span> '+s.wpm+' '+L.wpm+'</span>';
document.getElementById('seg').innerHTML=s.labels.map((l,i)=>
'<button class="'+(i===s.active?'act':'')+'" onclick="cmd(\'jump\','+i+')">'+(i+1)+'. '+esc(l)+'</button>').join('');
}catch(e){}}
poll();setInterval(poll,1000);
</script></body></html>
""".trimIndent()
