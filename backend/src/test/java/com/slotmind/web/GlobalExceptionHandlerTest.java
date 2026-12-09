package com.slotmind.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P-03 — AC-FND-04 (one error envelope for every failure) and AC-FND-05 (CORS for the dev servers).
 *
 * <p>The advice is exercised through a probe controller declared inside this test. Two annotations keep
 * this slice focused now that real controllers exist (P-09's {@code AppointmentController}): the
 * {@code controllers} filter stops the scan from dragging in their services, and the {@code @Import}
 * registers the nested probe, which component scanning can never reach.
 */
@WebMvcTest(controllers = GlobalExceptionHandlerTest.ProbeController.class)
@Import(GlobalExceptionHandlerTest.ProbeController.class)
@DisplayName("AC-FND-04 every error response uses the standard envelope")
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mvc;

    // ---------------------------------------------------------------- AC-FND-04

    @Test
    @DisplayName("AC-FND-04 an unknown path returns 404 in the standard envelope")
    void unknownPathReturnsStandardEnvelope() throws Exception {
        mvc.perform(get("/no/such/path"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.path").value("/no/such/path"))
                // exactly five fields: no Spring whitelabel "error"/"trace"/"exception" leakage
                .andExpect(jsonPath("$.length()").value(5));
    }

    @Test
    @DisplayName("AC-FND-04 an unexpected failure returns 500 INTERNAL_ERROR without leaking internals")
    void unexpectedFailureIsOpaque() throws Exception {
        mvc.perform(get("/probe/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.path").value("/probe/boom"))
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$.message").value(allOf(
                        not(containsString("IllegalStateException")),
                        not(containsString("kaboom")))));
    }

    @Test
    @DisplayName("AC-FND-04 a non-numeric parameter returns 400 VALIDATION_FAILED")
    void nonNumericParameterIsAValidationFailure() throws Exception {
        mvc.perform(get("/probe/number").param("value", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value(containsString("value")))
                .andExpect(jsonPath("$.path").value("/probe/number"))
                .andExpect(jsonPath("$.length()").value(5));
    }

    @Test
    @DisplayName("AC-FND-04 a malformed request body returns 400 VALIDATION_FAILED")
    void malformedBodyIsAValidationFailure() throws Exception {
        mvc.perform(post("/probe/consume")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.path").value("/probe/consume"));
    }

    @Test
    @DisplayName("AC-FND-04 an unsupported method returns 405 METHOD_NOT_ALLOWED")
    void unsupportedMethodUsesTheEnvelope() throws Exception {
        mvc.perform(post("/probe/echo").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
                .andExpect(jsonPath("$.path").value("/probe/echo"))
                .andExpect(jsonPath("$.length()").value(5));
    }

    // ---------------------------------------------------------------- AC-FND-05

    @Test
    @DisplayName("AC-FND-05 the vite dev server may preflight GET, POST and PATCH")
    void viteDevServerPreflightIsAllowed() throws Exception {
        mvc.perform(options("/probe/echo")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, containsString("PATCH")));
    }

    @Test
    @DisplayName("AC-FND-05 the angular dev server is allowed as well")
    void angularDevServerPreflightIsAllowed() throws Exception {
        mvc.perform(options("/probe/echo")
                        .header(HttpHeaders.ORIGIN, "http://localhost:4200")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200"));
    }

    @Test
    @DisplayName("AC-FND-05 any other origin is rejected")
    void unknownOriginIsRejected() throws Exception {
        mvc.perform(options("/probe/echo")
                        .header(HttpHeaders.ORIGIN, "http://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @RestController
    static class ProbeController {

        @GetMapping("/probe/echo")
        String echo() {
            return "ok";
        }

        @GetMapping("/probe/number")
        int number(@RequestParam int value) {
            return value;
        }

        @PostMapping("/probe/consume")
        String consume(@RequestBody ProbeBody body) {
            return body.name();
        }

        record ProbeBody(String name) {
        }

        @GetMapping("/probe/boom")
        String boom() {
            throw new IllegalStateException("kaboom: internal detail that must never reach the client");
        }
    }
}
