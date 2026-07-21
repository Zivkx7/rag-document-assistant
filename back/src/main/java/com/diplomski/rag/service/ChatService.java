package com.diplomski.rag.service;

import com.diplomski.rag.domain.ChatMessage;
import com.diplomski.rag.domain.Conversation;
import com.diplomski.rag.domain.MessageRole;
import com.diplomski.rag.domain.User;
import com.diplomski.rag.dto.chat.AskRequest;
import com.diplomski.rag.dto.chat.AskResponse;
import com.diplomski.rag.dto.chat.ChatMessageResponse;
import com.diplomski.rag.dto.chat.ConversationDetailResponse;
import com.diplomski.rag.dto.chat.ConversationSummaryResponse;
import com.diplomski.rag.dto.chat.SourceReference;
import com.diplomski.rag.exception.ApiException;
import com.diplomski.rag.repository.ChatMessageRepository;
import com.diplomski.rag.repository.ConversationRepository;
import com.diplomski.rag.repository.UserRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);
    private static final int TITLE_MAX_LENGTH = 60;
    private static final int HISTORY_MESSAGE_LIMIT = 6;
    private static final int SEARCH_CONTEXT_USER_TURNS = 2;

    private static final String SYSTEM_PROMPT_TEMPLATE = """
            Ti si asistent koji odgovara na pitanja iskljucivo na osnovu prilozenog konteksta
            iz dokumenata. Ako odgovor ne mozes da nadjes u kontekstu, jasno reci da nemas
            dovoljno informacija u dokumentima. Ne izmisljaj podatke. Odgovaraj na srpskom jeziku.

            Kontekst:
            ---------------------
            %s
            ---------------------
            """;

    private final VectorStore vectorStore;
    private final ChatClient chatClient;
    private final UserRepository userRepository;
    private final ConversationRepository conversationRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ObjectMapper objectMapper;
    private final int topK;
    private final double similarityThreshold;

    public ChatService(
            VectorStore vectorStore,
            ChatModel chatModel,
            UserRepository userRepository,
            ConversationRepository conversationRepository,
            ChatMessageRepository chatMessageRepository,
            ObjectMapper objectMapper,
            @Value("${app.rag.top-k:5}") int topK,
            @Value("${app.rag.similarity-threshold:0.58}") double similarityThreshold
    ) {
        this.vectorStore = vectorStore;
        this.chatClient = ChatClient.builder(chatModel).build();
        this.userRepository = userRepository;
        this.conversationRepository = conversationRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.objectMapper = objectMapper;
        this.topK = topK;
        this.similarityThreshold = similarityThreshold;
    }

    @Transactional
    public AskResponse ask(String username, AskRequest request) {
        User user = findUser(username);
        Conversation conversation = resolveConversation(user, request.conversationId(), request.question());

        List<ChatMessage> history = chatMessageRepository
                .findByConversationIdOrderByCreatedAtAsc(conversation.getId());

        chatMessageRepository.save(newMessage(conversation, MessageRole.USER, request.question(), null));

        List<org.springframework.ai.document.Document> results = vectorStore.similaritySearch(
                SearchRequest.builder()
                        .query(buildSearchQuery(history, request.question()))
                        .topK(topK)
                        .similarityThreshold(similarityThreshold)
                        .build());

        String answer;
        List<SourceReference> sources;
        if (results.isEmpty()) {
            answer = "U bazi trenutno nema indeksiranih dokumenata koji odgovaraju na ovo pitanje.";
            sources = List.of();
        } else {
            String context = results.stream()
                    .map(org.springframework.ai.document.Document::getText)
                    .collect(Collectors.joining("\n\n"));

            answer = chatClient.prompt()
                    .system(SYSTEM_PROMPT_TEMPLATE.formatted(context))
                    .messages(toPromptMessages(history))
                    .user(request.question())
                    .call()
                    .content();

            sources = results.stream().map(this::toSourceReference).toList();
        }

        chatMessageRepository.save(newMessage(conversation, MessageRole.ASSISTANT, answer, toJson(sources)));

        conversation.touch();
        conversationRepository.save(conversation);

        return new AskResponse(conversation.getId(), answer, sources);
    }

    @Transactional(readOnly = true)
    public List<ConversationSummaryResponse> listConversations(String username) {
        User user = findUser(username);
        return conversationRepository.findByUserOrderByUpdatedAtDesc(user).stream()
                .map(ConversationSummaryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ConversationDetailResponse getConversation(String username, Long conversationId) {
        User user = findUser(username);
        Conversation conversation = findOwnedConversation(user, conversationId);

        List<ChatMessageResponse> messages = chatMessageRepository
                .findByConversationIdOrderByCreatedAtAsc(conversation.getId()).stream()
                .map(this::toMessageResponse)
                .toList();

        return new ConversationDetailResponse(conversation.getId(), conversation.getTitle(), messages);
    }

    @Transactional
    public void deleteConversation(String username, Long conversationId) {
        User user = findUser(username);
        Conversation conversation = findOwnedConversation(user, conversationId);

        chatMessageRepository.deleteByConversationId(conversation.getId());
        conversationRepository.delete(conversation);
    }

    private Conversation resolveConversation(User user, Long conversationId, String question) {
        if (conversationId != null) {
            return findOwnedConversation(user, conversationId);
        }

        Conversation conversation = new Conversation();
        conversation.setUser(user);
        conversation.setTitle(buildTitle(question));
        return conversationRepository.save(conversation);
    }

    private Conversation findOwnedConversation(User user, Long conversationId) {
        return conversationRepository.findByIdAndUser(conversationId, user)
                .orElseThrow(() -> ApiException.notFound("Razgovor nije pronadjen: " + conversationId));
    }

    private User findUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> ApiException.notFound("Korisnik nije pronadjen"));
    }

    private ChatMessage newMessage(Conversation conversation, MessageRole role, String content, String sourcesJson) {
        ChatMessage message = new ChatMessage();
        message.setConversation(conversation);
        message.setRole(role);
        message.setContent(content);
        message.setSourcesJson(sourcesJson);
        return message;
    }

    private ChatMessageResponse toMessageResponse(ChatMessage message) {
        return new ChatMessageResponse(
                message.getRole().name(),
                message.getContent(),
                fromJson(message.getSourcesJson()),
                message.getCreatedAt()
        );
    }

    /**
     * Za follow-up pitanja (npr. "a koliko za pripravnike?") sama nova poruka
     * cesto nije semanticki dovoljna da pogodi pravi chunk, pa se pretrazi
     * dodaju i poslednja 1-2 prethodna pitanja iz istog razgovora.
     */
    private String buildSearchQuery(List<ChatMessage> history, String question) {
        List<String> recentUserQuestions = history.stream()
                .filter(m -> m.getRole() == MessageRole.USER)
                .map(ChatMessage::getContent)
                .toList();

        if (recentUserQuestions.isEmpty()) {
            return question;
        }

        int from = Math.max(0, recentUserQuestions.size() - SEARCH_CONTEXT_USER_TURNS);
        String priorContext = String.join("\n", recentUserQuestions.subList(from, recentUserQuestions.size()));
        return priorContext + "\n" + question;
    }

    private List<Message> toPromptMessages(List<ChatMessage> history) {
        int from = Math.max(0, history.size() - HISTORY_MESSAGE_LIMIT);
        return history.subList(from, history.size()).stream()
                .<Message>map(m -> m.getRole() == MessageRole.USER
                        ? new UserMessage(m.getContent())
                        : new AssistantMessage(m.getContent()))
                .toList();
    }

    private String buildTitle(String question) {
        String trimmed = question.trim();
        return trimmed.length() > TITLE_MAX_LENGTH ? trimmed.substring(0, TITLE_MAX_LENGTH) + "..." : trimmed;
    }

    private String toJson(List<SourceReference> sources) {
        if (sources.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(sources);
        } catch (JsonProcessingException e) {
            log.warn("Neuspesna serijalizacija izvora: {}", e.getMessage());
            return null;
        }
    }

    private List<SourceReference> fromJson(String json) {
        if (json == null || json.isBlank()) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<SourceReference>>() {
            });
        } catch (JsonProcessingException e) {
            log.warn("Neuspesna deserijalizacija izvora: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    private SourceReference toSourceReference(org.springframework.ai.document.Document document) {
        var metadata = document.getMetadata();
        Long documentId = metadata.get("documentId") != null
                ? ((Number) metadata.get("documentId")).longValue()
                : null;
        String documentName = (String) metadata.getOrDefault("documentName", "nepoznat dokument");
        Integer chunkIndex = metadata.get("chunkIndex") != null
                ? ((Number) metadata.get("chunkIndex")).intValue()
                : null;
        String text = document.getText();
        String excerpt = text != null && text.length() > 300 ? text.substring(0, 300) + "..." : text;

        return new SourceReference(documentId, documentName, chunkIndex, excerpt);
    }
}
