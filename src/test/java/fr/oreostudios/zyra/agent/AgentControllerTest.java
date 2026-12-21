package fr.oreostudios.zyra.agent;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AgentControllerTest {
    @Test
    void answersQuestion() throws Exception {
        AgentService service = mock(AgentService.class);
        when(service.ask("Hello")).thenReturn("Hello from ZYRA");
        MockMvcBuilders.standaloneSetup(new AgentController(service)).build()
                .perform(post("/api/v1/agent/ask").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Hello\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Hello from ZYRA"));
    }

    @Test
    void rejectsBlankQuestion() throws Exception {
        AgentService service = mock(AgentService.class);
        MockMvcBuilders.standaloneSetup(new AgentController(service)).build()
                .perform(post("/api/v1/agent/ask").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\" \"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
