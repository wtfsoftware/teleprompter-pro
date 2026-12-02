package com.teleprompterpro.data.webremote

import com.teleprompterpro.domain.control.RemoteCommand
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Интеграция CIO-сервера на JVM: токен проверяется на каждом эндпоинте,
 * команды долетают до sink. Подключение — к 127.0.0.1 (сервер на 0.0.0.0),
 * чтобы тест не зависел от политики сетевого экрана машины.
 */
class WebRemoteServerTest {

    private val commands = ConcurrentLinkedQueue<RemoteCommand>()

    private val sink = object : WebRemoteServer.Sink {
        override fun stateJson(): String = """{"playing":false,"wpm":130,"active":0,"labels":[]}"""
        override fun onCommand(cmd: RemoteCommand) {
            commands.add(cmd)
        }
    }

    @Test
    fun `token guards every endpoint and commands reach the sink`() = runBlocking {
        val server = WebRemoteServer()
        // hostIp = loopback: bind не зависит от наличия LAN на машине/CI (см. WebRemoteServer.start)
        val origin = checkNotNull(server.start("SECRETTOKEN", sink, hostIp = "127.0.0.1"))
            .substringBefore("?").substringBeforeLast("/")
        try {
            assertEquals(401, req("$origin/", "GET").first)
            assertEquals(401, req("$origin/?t=WRONG", "GET").first)
            assertEquals(200, req("$origin/?t=SECRETTOKEN", "GET", "ru").first)
            val panel = req("$origin/?t=SECRETTOKEN", "GET", "ru").second
            assertTrue(panel.contains("Пульт"))
            // Кнопки шага по сегментам: вёрстка панели обязана дёргать команды prev/next.
            assertTrue(panel.contains("Назад"))
            assertTrue(panel.contains("Вперёд"))
            assertTrue(panel.contains("prev"))
            assertTrue(panel.contains("next"))
            // Язык — по Accept-Language; неизвестный подтег даёт английский (values/ — дефолт).
            val panelEn = req("$origin/?t=SECRETTOKEN", "GET", "xx").second
            assertTrue(panelEn.contains("Prompter remote"))
            assertTrue(panelEn.contains("Back"))
            assertTrue(!panelEn.contains("Назад"))
            assertEquals("нужен токен", req("$origin/?t=WRONG", "GET", "ru").second)
            assertEquals(401, req("$origin/api/state?t=WRONG", "GET").first)
            assertEquals("""{"playing":false,"wpm":130,"active":0,"labels":[]}""", req("$origin/api/state?t=SECRETTOKEN", "GET").second)
            assertEquals(400, req("$origin/api/cmd?t=SECRETTOKEN&cmd=nope", "POST").first)
            assertEquals(400, req("$origin/api/cmd?t=SECRETTOKEN&cmd=jump", "POST").first)
            assertEquals(200, req("$origin/api/cmd?t=SECRETTOKEN&cmd=toggle", "POST").first)
            assertEquals(200, req("$origin/api/cmd?t=SECRETTOKEN&cmd=jump&i=3", "POST").first)
            assertEquals(200, req("$origin/api/cmd?t=SECRETTOKEN&cmd=prev", "POST").first)
            assertEquals(200, req("$origin/api/cmd?t=SECRETTOKEN&cmd=next", "POST").first)
            assertEquals(
                listOf(
                    RemoteCommand.TogglePlay,
                    RemoteCommand.Jump(3),
                    RemoteCommand.Prev,
                    RemoteCommand.Next,
                ),
                commands.toList(),
            )
        } finally {
            server.stop()
        }
    }

    @Test
    fun `panel token moves from query to cookie`() = runBlocking {
        val server = WebRemoteServer()
        val origin = checkNotNull(server.start("SECRETTOKEN", sink, hostIp = "127.0.0.1"))
            .substringBefore("?").substringBeforeLast("/")
        try {
            val (code, html, setCookie) = req("$origin/?t=SECRETTOKEN", "GET")
            assertEquals(200, code)
            assertTrue(setCookie.orEmpty().startsWith("t=SECRETTOKEN"))
            assertTrue(setCookie.orEmpty().contains("HttpOnly"))
            // Панель сама убирает ?t= из URL и больше не подставляет токен в fetch.
            assertTrue(html.contains("history.replaceState"))
            assertTrue(!html.contains("?t='+t"))
            // Cookie аутентифицирует API без query; неправильный cookie — 401.
            val (apiCode, apiBody, _) = req("$origin/api/state", "GET", cookie = "t=SECRETTOKEN")
            assertEquals(200, apiCode)
            assertTrue(apiBody.contains("\"wpm\":130"))
            assertEquals(401, req("$origin/api/state", "GET", cookie = "t=WRONG").first)
            assertEquals(200, req("$origin/api/cmd?cmd=toggle", "POST", cookie = "t=SECRETTOKEN").first)
            // Повторный визит только по cookie — HTML без нового Set-Cookie.
            val (_, _, again) = req("$origin/", "GET", cookie = "t=SECRETTOKEN")
            assertEquals(null, again)
        } finally {
            server.stop()
        }
    }

    private fun req(
        rawUrl: String,
        method: String,
        lang: String? = null,
        cookie: String? = null,
    ): Triple<Int, String, String?> {
        val u = URL(rawUrl)
        val local = URL("http", "127.0.0.1", u.port, u.file)
        val connection = local.openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 5_000
        connection.readTimeout = 5_000
        if (lang != null) connection.setRequestProperty("Accept-Language", lang)
        if (cookie != null) connection.setRequestProperty("Cookie", cookie)
        if (method == "POST") {
            connection.doOutput = true
            connection.outputStream.use { it.flush() }
        }
        val code = connection.responseCode
        val body = (if (code < 400) connection.inputStream else connection.errorStream)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        return Triple(code, body, connection.getHeaderField("Set-Cookie"))
    }
}
