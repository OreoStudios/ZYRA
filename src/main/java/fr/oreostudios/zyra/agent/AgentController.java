package fr.oreostudios.zyra.agent;

import fr.oreostudios.zyra.generation.*;
import fr.oreostudios.zyra.security.Caller;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.IOException;
import java.util.*;
import org.slf4j.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@Profile("ai")
@RequestMapping("/api/v1")
class AgentController {
    private static final Logger LOG = LoggerFactory.getLogger(AgentController.class);
    private final AgentService agent;
    private final PackStore packs;

    AgentController(AgentService agent, PackStore packs) {
        this.agent = agent;
        this.packs = packs;
    }

    record Question(@NotBlank @Size(max = 20000) String message, UUID conversationId) {}
    record Report(boolean valid, List<String> problems) {}
    record Failure(String error) {}

    @PostMapping("/agent/ask")
    AgentService.Reply ask(@RequestAttribute(Caller.ATTRIBUTE) Caller caller, @Valid @RequestBody Question question)
            throws IOException, InterruptedException {
        return agent.ask(caller.owner(), question.conversationId(), question.message());
    }

    @GetMapping("/packs/{id}")
    ResponseEntity<byte[]> download(@RequestAttribute(Caller.ATTRIBUTE) Caller caller, @PathVariable UUID id) throws IOException {
        return packs.zip(caller.owner(), id).map(zip -> ResponseEntity.ok().contentType(MediaType.valueOf("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + id + ".zip\"").body(zip))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/packs/validate")
    Report validate(@RequestParam MultipartFile file) throws IOException {
        var problems = new PackLinter().check(file.getBytes());
        return new Report(problems.isEmpty(), problems);
    }

    @ExceptionHandler(AgentService.BusyException.class)
    ResponseEntity<Failure> busy() {
        return ResponseEntity.status(503).header(HttpHeaders.RETRY_AFTER, "30").body(new Failure("ZYRA is busy, please try again in a moment"));
    }

    /** The model stopped, timed out or looped. The cause is for the operator's log, not for customers. */
    @ExceptionHandler({org.springframework.web.client.RestClientException.class, org.springframework.ai.retry.TransientAiException.class,
            org.springframework.ai.retry.NonTransientAiException.class, AgentTools.RunawayException.class})
    ResponseEntity<Failure> unavailable(RuntimeException cause) {
        LOG.error("The model could not answer", cause);
        return ResponseEntity.status(502).body(new Failure("The assistant could not answer right now"));
    }
}
