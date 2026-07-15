package com.voidcode.picjava;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import jakarta.servlet.http.Cookie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PicjavaApplicationTests {

    @TempDir
    static Path tempDir;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + tempDir.resolve("picgo.db"));
        registry.add("picjava.data-dir", () -> tempDir.toString());
    }

    @Autowired
    private MockMvc mvc;

    @Test
    void indexRedirectsAnonymousToLogin() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void loginPageRendersWithSecurityHeaders() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Sign In")));
    }

    @Test
    void wrongCredentialsRedirectBackToLogin() throws Exception {
        LoginForm form = fetchLoginForm();
        mvc.perform(post("/login").param("username", "admin").param("password", "wrong")
                        .param("_csrf", form.csrf()).cookie(form.cookie()))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void loginWithoutCsrfTokenIsRejected() throws Exception {
        MvcResult result = mvc.perform(
                        post("/login").param("username", "admin").param("password", "password123"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"))
                .andReturn();
        assertThat(result.getResponse().getHeaders("Set-Cookie"))
                .noneMatch(h -> h.startsWith("session="));
    }

    @Test
    void loginGrantsSessionAndDashboardAccess() throws Exception {
        LoginForm form = fetchLoginForm();
        MvcResult result = mvc.perform(
                        post("/login").param("username", "admin").param("password", "password123")
                                .param("_csrf", form.csrf()).cookie(form.cookie()))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/dashboard"))
                .andReturn();

        String setCookie = result.getResponse().getHeader("Set-Cookie");
        assertThat(setCookie).startsWith("session=").contains("HttpOnly").contains("SameSite=Lax");
        String token = setCookie.substring("session=".length(), setCookie.indexOf(';'));

        mvc.perform(get("/dashboard").cookie(new Cookie("session", token)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("The Collection")));
    }

    @Test
    void unknownPathRendersStyled404Page() throws Exception {
        mvc.perform(get("/no-such-page"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("404")));
    }

    @Test
    void unsupportedMethodStillReturns405() throws Exception {
        mvc.perform(get("/upload"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void dashboardRedirectsAnonymousToLogin() throws Exception {
        mvc.perform(get("/dashboard"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));
    }

    private record LoginForm(String csrf, Cookie cookie) {
    }

    /** Loads the login page and extracts the double-submit CSRF token it sets. */
    private LoginForm fetchLoginForm() throws Exception {
        MvcResult result = mvc.perform(get("/login")).andExpect(status().isOk()).andReturn();
        String header = result.getResponse().getHeaders("Set-Cookie").stream()
                .filter(h -> h.startsWith("login_csrf="))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no login_csrf cookie set"));
        String token = header.substring("login_csrf=".length(), header.indexOf(';'));
        return new LoginForm(token, new Cookie("login_csrf", token));
    }
}
