package fr.oreostudios.zyra.agent;

import fr.oreostudios.zyra.generation.PackStore;
import fr.oreostudios.zyra.security.Caller;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AgentControllerTest {
    private final AgentService service = mock(AgentService.class);
    private final PackStore packs = mock(PackStore.class);
    private final Caller caller = new Caller("website", "42");
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AgentController(service, packs)).build();

    @Test void answersForTheAuthenticatedOwner() throws Exception {
        var conversation = UUID.randomUUID();
        when(service.ask(caller.owner(), conversation, "Hello"))
                .thenReturn(new AgentService.Reply("Hello from ZYRA", conversation, List.of("Guide"), null));
        mvc.perform(post("/api/v1/agent/ask").requestAttr(Caller.ATTRIBUTE, caller).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Hello\",\"conversationId\":\"" + conversation + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.message").value("Hello from ZYRA"))
                .andExpect(jsonPath("$.sources[0]").value("Guide"));
    }

    @Test void rejectsBlankQuestion() throws Exception {
        mvc.perform(post("/api/v1/agent/ask").requestAttr(Caller.ATTRIBUTE, caller).contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\" \"}")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test void hidesModelFailuresAndReportsBusy() throws Exception {
        var request = post("/api/v1/agent/ask").requestAttr(Caller.ATTRIBUTE, caller)
                .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"Hi\"}");
        when(service.ask(any(), any(), any())).thenThrow(new org.springframework.web.client.ResourceAccessException("http://10.0.0.5:11434"))
                .thenThrow(new AgentService.BusyException());
        mvc.perform(request).andExpect(status().isBadGateway()).andExpect(jsonPath("$.error").value("The assistant could not answer right now"));
        mvc.perform(request).andExpect(status().isServiceUnavailable()).andExpect(header().exists("Retry-After"));
    }

    @Test void downloadsOnlyTheCallersPack() throws Exception {
        var id = UUID.randomUUID();
        when(packs.zip(any(), any())).thenReturn(Optional.empty());
        when(packs.zip(caller.owner(), id)).thenReturn(Optional.of(new byte[]{1, 2}));
        mvc.perform(get("/api/v1/packs/" + id).requestAttr(Caller.ATTRIBUTE, caller)).andExpect(status().isOk()).andExpect(content().bytes(new byte[]{1, 2}));
        mvc.perform(get("/api/v1/packs/" + id).requestAttr(Caller.ATTRIBUTE, new Caller("discord", "42"))).andExpect(status().isNotFound());
    }

    @Test void validatesUploads() throws Exception {
        mvc.perform(multipart("/api/v1/packs/validate").file(new MockMultipartFile("file", "x".getBytes())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.valid").value(false));
    }
}
