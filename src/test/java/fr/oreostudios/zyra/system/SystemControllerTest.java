package fr.oreostudios.zyra.system;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SystemControllerTest {
    @Test
    void exposesFoundationStatus() throws Exception {
        MockMvcBuilders.standaloneSetup(new SystemController()).build()
                .perform(get("/api/v1/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("ZYRA"))
                .andExpect(jsonPath("$.phase").value("support-agent"));
    }
}
