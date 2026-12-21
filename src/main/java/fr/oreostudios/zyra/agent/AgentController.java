package fr.oreostudios.zyra.agent;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("ai")
class AgentController {
    private final AgentService agent;

    AgentController(AgentService agent) {
        this.agent = agent;
    }

    @PostMapping("/api/v1/agent/ask")
    Answer ask(@Valid @RequestBody Question question) {
        return new Answer(agent.ask(question.message()));
    }

    record Question(@NotBlank @Size(max = 8000) String message) {}
    record Answer(String message) {}
}
