package com.teleprompterpro.data.webremote

import com.teleprompterpro.domain.control.RemoteCommand
import com.teleprompterpro.domain.control.parseRemoteCmd
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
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
                    if (!tokenOk(call.request.queryParameters["t"], token)) {
                        call.respondText("нужен токен", status = HttpStatusCode.Unauthorized)
                        return@get
                    }
                    call.respondText(PANEL_HTML, ContentType.Text.Html)
                }
                get("/api/state") {
                    if (!tokenOk(call.request.queryParameters["t"], token)) {
                        call.respond(HttpStatusCode.Unauthorized)
                        return@get
                    }
                    call.respondText(sink.stateJson(), ContentType.Application.Json)
                }
                post("/api/cmd") {
                    if (!tokenOk(call.request.queryParameters["t"], token)) {
                        call.respond(HttpStatusCode.Unauthorized)
                        return@post
                    }
                    val cmd = parseRemoteCmd(
                        call.request.queryParameters["cmd"].orEmpty(),
                        call.request.queryParameters["i"],
                    )
                    if (cmd == null) {
                        call.respondText("неизвестная команда", status = HttpStatusCode.BadRequest)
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

/** IPv4 активного не-loopback интерфейса (Wi-Fi/ethernet телефона). */
internal fun lanIpv4(): String? = NetworkInterface.getNetworkInterfaces().asSequence()
    .filter { it.isUp && !it.isLoopback }
    .flatMap { it.inetAddresses.asSequence() }
    .filterIsInstance<Inet4Address>()
    .firstOrNull { it.isSiteLocalAddress }
    ?.hostAddress

private val PANEL_HTML = """
<!doctype html><html lang=ru><head><meta charset=utf-8>
<meta name=viewport content="width=device-width,initial-scale=1">
<title>Пульт суфлёра</title><style>
body{background:#000;color:#eee;font:16px system-ui;margin:12px}
button{background:#1c1c1e;color:#eee;border:1px solid #444;border-radius:10px;padding:14px 18px;margin:4px;font-size:16px}
#seg button{display:block;width:100%;text-align:left;margin:6px 0}
.act{border-color:#66bb6a;color:#66bb6a}
</style></head><body>
<div id=bar></div><div id=seg></div>
<script>
const t=new URLSearchParams(location.search).get('t')||'';
async function cmd(c,i){const r=await fetch('/api/cmd?t='+t+'&cmd='+c+(i!=null?'&i='+i:''),{method:'POST'});if(!r.ok)alert('ошибка '+r.status)}
function esc(s){return s.replace(/[&<>"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]))}
async function poll(){try{
const s=await (await fetch('/api/state?t='+t)).json();
document.getElementById('bar').innerHTML=
'<button onclick="cmd(\'toggle\')">'+(s.playing?'Пауза':'Пуск')+'</button>'+
'<button onclick="cmd(\'prev\')">Назад</button><button onclick="cmd(\'next\')">Вперёд</button>'+
'<button onclick="cmd(\'down\')">-</button><button onclick="cmd(\'up\')">+</button>'+
'<button onclick="cmd(\'restart\')">Заново</button><span> '+s.wpm+' сл/мин</span>';
document.getElementById('seg').innerHTML=s.labels.map((l,i)=>
'<button class="'+(i===s.active?'act':'')+'" onclick="cmd(\'jump\','+i+')">'+(i+1)+'. '+esc(l)+'</button>').join('');
}catch(e){}}
poll();setInterval(poll,1000);
</script></body></html>
""".trimIndent()
