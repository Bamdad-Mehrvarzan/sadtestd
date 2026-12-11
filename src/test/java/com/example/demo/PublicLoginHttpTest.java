package com.example.demo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import java.net.*;
import java.net.http.*;
import java.util.regex.Pattern;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"spring.datasource.url=jdbc:h2:mem:public_login_http;DB_CLOSE_DELAY=-1", "server.servlet.session.cookie.secure=false"})
class PublicLoginHttpTest {
    @LocalServerPort int port;
    @Test void longPublicPageIncludesLoginAndMapScriptsAndCanAuthenticate() throws Exception {
        var cookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);
        var client=HttpClient.newBuilder().cookieHandler(cookies).followRedirects(HttpClient.Redirect.NEVER).build();
        var base="http://localhost:"+port;
        // La homepage pubblica contiene la mappa
        var page=client.send(HttpRequest.newBuilder(URI.create(base+"/login")).GET().build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(200,page.statusCode());
        var html=page.body();
        assertTrue(html.length()>8192,"Exercise a response larger than the servlet output buffer");
        assertTrue(html.contains("/js/campania-map.js"));assertTrue(html.contains("/js/public-home.js"));
        assertTrue(html.contains("</html>"),"Rendering must reach the end of the page");
        // La pagina di login separata /accedi contiene il form di autenticazione
        var accediPage=client.send(HttpRequest.newBuilder(URI.create(base+"/accedi")).GET().build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(200,accediPage.statusCode());
        var accediHtml=accediPage.body();
        assertTrue(accediHtml.contains("name=\"username\""));assertTrue(accediHtml.contains("name=\"password\""));
        var matcher=Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(accediHtml);
        assertTrue(matcher.find());
        var body="username=banco&password=password&_csrf="+URLEncoder.encode(matcher.group(1),java.nio.charset.StandardCharsets.UTF_8);
        var login=client.send(HttpRequest.newBuilder(URI.create(base+"/login")).header("Content-Type","application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(302,login.statusCode());
        assertTrue(login.headers().firstValue("location").orElseThrow().endsWith("/requests?section=home"));
    }
}
