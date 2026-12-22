package fr.oreostudios.zyra.agent;

import java.util.Map;
import org.springframework.ai.chat.prompt.ChatOptions;

/** What differs between the companies and programs that can run ZYRA's language model. */
interface ModelProvider {
    /** Options for an answer in plain text. */
    ChatOptions text(int maxTokens);

    /** Options for an answer that has to follow a JSON schema. */
    ChatOptions json(String name, Map<String, Object> schema, int maxTokens);

    /** Without tools the model cannot search again, so it is given more passages at once. */
    boolean tools();

    /** A hosted model reads more code without mixing it up. */
    default int codePassages() {
        return tools() ? 5 : 10;
    }

    default int passages() {
        return tools() ? 6 : 12;
    }
}
