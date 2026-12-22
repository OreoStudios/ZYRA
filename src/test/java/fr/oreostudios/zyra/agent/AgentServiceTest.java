package fr.oreostudios.zyra.agent;

import fr.oreostudios.zyra.generation.*;
import fr.oreostudios.zyra.assets.UploadedModel;
import fr.oreostudios.zyra.knowledge.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.*;
import org.springframework.ai.chat.prompt.Prompt;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** A scripted model: each answer is consumed in order, first the plan, then the rest. */
class AgentServiceTest {
    private static final String ASK = "{\"build\":false,\"language\":\"French\",\"keywords\":[\"seat\",\"height\"]}";
    private static final String BUILD = "{\"build\":true,\"language\":\"English\",\"keywords\":[\"sword\"]}";

    private static final String READY = "{\"ready\":true,\"brief\":\"\",\"message\":\"\"}";

    @TempDir Path data;
    private final KnowledgeBase knowledge = mock(KnowledgeBase.class);
    private final List<String> prompts = new ArrayList<>();
    private final Deque<String> model = new ArrayDeque<>();
    private final UUID owner = UUID.randomUUID();
    private PackStore packs;
    private AgentService service;

    private static String spec(String material, int damage) {
        return "{\"id\":\"fire\",\"name\":\"Fire\",\"items\":[{\"id\":\"blade\",\"type\":\"item\",\"name\":\"Blade\",\"material\":\""
                + material + "\",\"color\":\"#ff0000\",\"damage\":" + damage + "}]}";
    }

    @BeforeEach void start() {
        when(knowledge.version()).thenReturn("TEST-1");
        when(knowledge.search(any(), any(), anyInt())).thenReturn(List.of(new Passage("guide#1", "Seats", "sit_height: {0 to 3}", null)));
        packs = new PackStore(data);
        ChatModel chat = new ChatModel() {
            @Override public ChatResponse call(Prompt prompt) {
                prompts.add(prompt.getContents());
                String answer = model.pop();
                if (answer.equals("FAIL")) throw new IllegalStateException("model hiccup");
                return new ChatResponse(List.of(new Generation(new AssistantMessage(answer))));
            }
        };
        service = new AgentService(ChatClient.builder(chat), new OllamaProvider(false), knowledge, packs, new ModelStore(data), 1);
    }

    private AgentService.Reply ask(UUID who, UUID conversation, String question, String... answers) throws Exception {
        model.addAll(List.of(answers));
        var reply = service.ask(who, conversation, question);
        assertTrue(model.isEmpty(), "unused answers: " + model);
        return reply;
    }

    @Test void groundsTheAnswerInTheUsersLanguage() throws Exception {
        var reply = ask(owner, null, "Hauteur d'un siège {x} ?", ASK, "0 à 3");
        assertEquals("0 à 3", reply.message());
        assertEquals(List.of("Seats"), reply.sources());
        assertNull(reply.pack());
        verify(knowledge).search("Hauteur d'un siège {x} ?", List.of("seat height"), 6);
        for (String part : List.of("sit_height: {0 to 3}", "siège {x}", "TEST-1", "reply in French")) assertTrue(prompts.getLast().contains(part), part);
    }

    @Test void readsTheCodeOnlyForWhatTheDocumentationLacks() throws Exception {
        String plan = "{\"build\":false,\"language\":\"English\",\"question\":\"What is the limit?\",\"keywords\":[\"limit\"]}";
        when(knowledge.hasCode()).thenReturn(true);
        when(knowledge.code("What is the limit?", List.of("What is the limit?", "limit"), 5)).thenReturn(List.of(new Passage("A.java#1", "Seats: check", "int secretField = 3;", null)));
        assertEquals("0 to 3", ask(owner, null, "limit?", plan, "0 to 3").message());
        verify(knowledge, never()).code(any(), any(), anyInt());

        prompts.clear();
        var reply = ask(owner, null, "limit? SECRETWORD", plan, "NOT_IN_DOCS.", "{\"facts\":[\"The limit is 3.\",\"It is secretField\"]}", "3");
        assertEquals("3", reply.message());
        assertEquals(List.of("Seats", "CustomiZer source code"), reply.sources());
        assertTrue(prompts.get(2).contains("secretField") && !prompts.get(2).contains("SECRETWORD"));
        assertTrue(prompts.get(3).contains("The limit is 3.") && !prompts.get(3).contains("secretField") && !prompts.get(3).contains("NOT_IN_DOCS"));
    }

    @Test void answersAChatMessageOnlyWhenItNeedsSupport() throws Exception {
        var accepted = new java.util.concurrent.atomic.AtomicInteger();
        String plan = "{\"topic\":\"%s\",\"build\":false,\"language\":\"English\",\"keywords\":[\"seat\"]}";
        model.add(plan.formatted("chat"));
        assertTrue(service.chat(owner, null, new AgentService.Incoming("thanks!"), accepted::incrementAndGet).isEmpty());
        assertEquals(0, accepted.get());
        model.addAll(List.of(plan.formatted("customizer"), "0 to 3"));
        assertEquals("0 to 3", service.chat(owner, null, new AgentService.Incoming("seat height?"), accepted::incrementAndGet).orElseThrow().message());
        model.addAll(List.of("FAIL", "fine"));
        assertTrue(service.chat(owner, null, new AgentService.Incoming("seats?"), accepted::incrementAndGet).isPresent());
        assertEquals(2, accepted.get());
    }

    @Test void refusesEverythingThatIsNotAboutCustomiZer() throws Exception {
        String plan = "{\"topic\":\"%s\",\"build\":true,\"language\":\"%s\",\"keywords\":[\"count\"]}";
        var refused = ask(owner, null, "count until 1000", plan.formatted("unrelated", "English"));
        assertEquals(AgentService.ONLY_CUSTOMIZER_ENGLISH, refused.message());
        assertNull(refused.pack());
        assertTrue(ask(owner, null, "compte jusqu'à 1000", plan.formatted("unrelated", "French")).message().startsWith("Je réponds seulement"));
        assertEquals(AgentService.ONLY_CUSTOMIZER_ENGLISH, ask(owner, null, "hello", plan.formatted("chat", "Polish")).message());
        verify(knowledge, never()).search(any(), any(), anyInt());

        prompts.clear();
        ask(owner, refused.conversationId(), "seat height?", ASK, "0 to 3");
        assertFalse(prompts.getFirst().contains("1000"));

        model.add(plan.formatted("unrelated", "English"));
        assertEquals(AgentService.ONLY_CUSTOMIZER_ENGLISH, service.chat(owner, null, new AgentService.Incoming("count until 1000"), () -> {}).orElseThrow().message());
        assertTrue(this.model.isEmpty());
    }

    @Test void answersEvenWithoutAPlan() throws Exception {
        assertEquals("fine", ask(owner, null, "seats?", "FAIL", "fine").message());
        verify(knowledge).search("seats?", List.of("seats?"), 6);
    }

    @Test void remembersOnlyWithinTheSameOwnerAndConversation() throws Exception {
        var first = ask(owner, null, "Tell me about dragons", ASK, "Sure");
        ask(owner, first.conversationId(), "more?", ASK, "ok");
        assertTrue(prompts.getLast().contains("Tell me about dragons"));
        ask(UUID.randomUUID(), first.conversationId(), "more?", ASK, "ok");
        assertFalse(prompts.getLast().contains("Tell me about dragons"));
    }

    @Test void searchesALogByItsProblemsAndMasksAddresses() throws Exception {
        ask(owner, null, "please help\n[12:00:01 INFO]: Player joined from 10.1.2.3\n[12:00:02 WARN]: [CustomiZer] Duplicate menu shop at 10.1.2.3:25565", BUILD, "ok");
        verify(knowledge).search("[CustomiZer] Duplicate menu shop at <address>", List.of("[CustomiZer] Duplicate menu shop at <address>", "sword"), 6);
        assertTrue(prompts.getLast().contains("please help"));
        assertTrue(prompts.stream().noneMatch(p -> p.contains("10.1.2.3") || p.contains("joined")));
    }

    @Test void buildsCorrectsAndChangesAPack() throws Exception {
        var first = ask(owner, null, "make a fire sword", BUILD, READY, spec("FIRE_SWORD", 9), spec("IRON_SWORD", 9), "Done!");
        assertTrue(prompts.get(3).contains("FIRE_SWORD is not a Minecraft item material"), prompts.get(3));
        assertTrue(prompts.getLast().contains("damage 9") && prompts.getLast().contains("textures/blade.png"), prompts.getLast());
        assertEquals("fire", first.pack().name());
        assertTrue(packs.zip(owner, first.pack().id()).isPresent());
        assertTrue(packs.zip(UUID.randomUUID(), first.pack().id()).isEmpty());

        var second = ask(owner, first.conversationId(), "stronger", BUILD, spec("IRON_SWORD", 20), "Done!");
        assertTrue(prompts.get(6).contains("CURRENT PACK") && prompts.get(6).contains("IRON_SWORD"), prompts.get(6));
        assertTrue(packs.spec(owner, second.pack().id()).orElseThrow().contains("20"));
    }

    @Test void neverClaimsAPackThatFailed() throws Exception {
        var reply = ask(owner, null, "make a sword", BUILD, READY, "nonsense", spec("NOPE", 1), spec("NOPE", 1), "Sorry");
        assertNull(reply.pack());
        assertTrue(prompts.getLast().contains("No pack was created"));
    }

    @Test void theSchemaTellsTheModelWhatIsRequiredAndStopsEndlessLists() {
        String schema = PackDesigner.schema().toString();
        assertEquals(schema.split("type=array", -1).length, schema.split("maxItems=16", -1).length, schema);
        for (String part : List.of("maxLength=160", "required=[id, name]", "required=[id, name, type]", "Attack damage, swords only")) assertTrue(schema.contains(part), schema);
        assertTrue(schema.indexOf("sitHeight=") < schema.indexOf("backpacks="), schema);
    }

    @Test void stopsARunawayModel() {
        var tools = new AgentTools(knowledge, new HashSet<>());
        for (int i = 0; i < 4; i++) assertTrue(tools.searchKnowledge("x").contains("Seats"));
        for (int i = 0; i < 4; i++) assertTrue(tools.searchKnowledge("x").contains("limit"));
        assertThrows(AgentTools.RunawayException.class, () -> tools.searchKnowledge("x"));
    }

    @Test void asksAboutAnUploadedModelUntilItKnowsEnough() throws Exception {
        var model = UploadedModel.read("Dragon.bbmodel", ("{\"meta\":{\"format_version\":\"5.0\"},\"elements\":[{\"from\":[0,0,0],\"to\":[1,16,1]}],"
                + "\"animations\":[{\"name\":\"idle\",\"length\":1},{\"name\":\"roar\",\"length\":1}]}").getBytes());
        UUID conversation = UUID.randomUUID();
        model("{\"topic\":\"chat\",\"build\":false,\"language\":\"English\",\"keywords\":[\"model\"]}", "{\"ready\":false,\"brief\":\"\",\"message\":\"Boss or pet?\"}");
        var question = service.chat(owner, conversation, new AgentService.Incoming("this one", List.of(model), false, null), () -> {}).orElseThrow();
        assertEquals("Boss or pet?", question.message());
        assertNull(question.pack());
        assertTrue(prompts.getLast().contains("dragon.bbmodel: 1.0 blocks tall") && prompts.getLast().contains("idle, roar"));

        // An answer to the question counts, whatever the planner makes of a single word.
        prompts.clear();
        String creature = "{\"id\":\"d\",\"name\":\"D\",\"creatures\":[{\"id\":\"dragon_boss\",\"name\":\"Dragon\",\"preset\":\"boss\",%s\"health\":100}]}";
        model("{\"topic\":\"chat\",\"build\":false,\"language\":\"English\",\"keywords\":[\"boss\"]}", "{\"ready\":true,\"brief\":\"A boss with 100 health\",\"message\":\"\"}",
                creature.formatted(""), creature.formatted("\"model\":\"dragon.bbmodel\","), "Done!");
        var reply = service.chat(owner, conversation, new AgentService.Incoming("boss", List.of(), true, "Boss or pet?"), () -> {}).orElseThrow();
        assertEquals("d", reply.pack().name());
        assertTrue(prompts.getFirst().contains("ZYRA ASKED\nBoss or pet?"));
        assertTrue(prompts.get(2).contains("A boss with 100 health"));
        assertTrue(prompts.get(3).contains("no creature uses the uploaded model"));
        assertTrue(prompts.getLast().contains("idle = idle"));
        assertTrue(this.model.isEmpty());

        // The finished pack can be changed without another interview, and the model is still there.
        var changed = ask(owner, conversation, "bigger", BUILD, creature.formatted("\"scale\":2,\"model\":\"dragon.bbmodel\","), "Bigger!");
        assertNotEquals(reply.pack().id(), changed.pack().id());
    }

    @Test void stopsAskingAfterThreeRounds() throws Exception {
        String more = "{\"ready\":false,\"brief\":\"\",\"message\":\"And?\"}";
        UUID conversation = UUID.randomUUID();
        for (int i = 0; i < 3; i++) assertEquals("And?", ask(owner, conversation, "a pack", BUILD, more).message());
        assertNotNull(ask(owner, conversation, "a pack", BUILD, more, spec("IRON_SWORD", 9), "Done!").pack());
        assertTrue(prompts.stream().anyMatch(p -> p.contains("asked often enough")));
    }

    @Test void goesOnFromARepliedMessageAfterARestart() throws Exception {
        model(ASK, "0 to 3");
        service.chat(owner, null, new AgentService.Incoming("and the maximum?", List.of(), true, "The seat height is 0.5"), () -> {});
        assertTrue(prompts.getFirst().contains("The seat height is 0.5"));
    }

    private void model(String... answers) {
        model.addAll(List.of(answers));
    }
}
