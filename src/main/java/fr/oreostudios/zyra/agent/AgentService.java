package fr.oreostudios.zyra.agent;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile("ai")
class AgentService {
    private final ChatClient client;

    AgentService(ChatClient.Builder builder) {
        this.client = builder.defaultSystem(ZyraPersonality.SYSTEM).build();
    }

    String ask(String question) {
        return client.prompt().user(question).call().content();
    }
}
