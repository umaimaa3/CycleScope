package backend.config;

import backend.controller.CycleHistoryController;
import backend.service.CycleHistoryService;
import backend.service.DemoSessionService;
import backend.workspace.CurrentWorkspace;
import backend.workspace.VisitorClock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Tests the browser preflight (CORS) responses produced by CorsConfig,
// using the origin configured in the test application.properties
@WebMvcTest(CycleHistoryController.class)
class CorsConfigTest {

    private static final String ALLOWED_ORIGIN = "http://localhost:5173";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CycleHistoryService cycleHistoryService;

    @MockitoBean
    private DemoSessionService demoSessionService;

    @MockitoBean
    private CurrentWorkspace currentWorkspace;

    @MockitoBean
    private VisitorClock visitorClock;

    @Test
    void configuredOriginIsAllowed() throws Exception {

        // The cycle-history endpoints previously had no CORS configuration
        mockMvc.perform(options("/api/cycle-history/start")
                        .header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ALLOWED_ORIGIN));
    }

    @Test
    void preflightForTheSessionHeaderIsAllowedWithoutASession() throws Exception {

        mockMvc.perform(options("/api/cycle-history/start")
                        .header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "x-demo-session"))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, "x-demo-session"));

        verifyNoInteractions(demoSessionService);
    }

    @Test
    void otherOriginIsRejected() throws Exception {

        mockMvc.perform(options("/api/cycle-history/start")
                        .header(HttpHeaders.ORIGIN, "https://example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }
}
