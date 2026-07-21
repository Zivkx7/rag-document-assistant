package com.diplomski.rag.service;

import com.diplomski.rag.domain.ChatMessage;
import com.diplomski.rag.domain.Conversation;
import com.diplomski.rag.domain.MessageRole;
import com.diplomski.rag.domain.User;
import com.diplomski.rag.dto.chat.AskRequest;
import com.diplomski.rag.dto.chat.AskResponse;
import com.diplomski.rag.exception.ApiException;
import com.diplomski.rag.repository.ChatMessageRepository;
import com.diplomski.rag.repository.ConversationRepository;
import com.diplomski.rag.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    private static final double SIMILARITY_THRESHOLD = 0.58;
    private static final int TOP_K = 5;

    @Mock
    private VectorStore vectorStore;
    @Mock
    private ChatModel chatModel;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ConversationRepository conversationRepository;
    @Mock
    private ChatMessageRepository chatMessageRepository;

    private ChatService chatService;
    private User user;

    @BeforeEach
    void setUp() {
        chatService = new ChatService(
                vectorStore, chatModel, userRepository, conversationRepository, chatMessageRepository,
                new ObjectMapper(), TOP_K, SIMILARITY_THRESHOLD);

        user = new User();
        user.setUsername("admin1");
        when(userRepository.findByUsername("admin1")).thenReturn(Optional.of(user));
        lenient().when(conversationRepository.save(any(Conversation.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void ask_noRelevantResults_skipsChatModelAndReturnsDefaultMessage() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        AskResponse response = chatService.ask("admin1", new AskRequest("Koja je prestonica Francuske?", null));

        assertThat(response.answer()).contains("nema indeksiranih dokumenata");
        assertThat(response.sources()).isEmpty();
        verify(chatModel, never()).call(any(Prompt.class));
    }

    @Test
    void ask_withRelevantResults_callsChatModelAndBuildsSources() {
        Document match = new Document(
                "Svaki zaposleni ima pravo na 24 radna dana godisnjeg odmora.",
                Map.of("documentId", 5L, "documentName", "politika-odmora.pdf", "chunkIndex", 0));
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(match));
        when(chatModel.call(any(Prompt.class))).thenReturn(
                new ChatResponse(List.of(new Generation(new AssistantMessage("24 radna dana.")))));

        AskResponse response = chatService.ask("admin1", new AskRequest("Koliko dana odmora?", null));

        assertThat(response.answer()).isEqualTo("24 radna dana.");
        assertThat(response.sources()).hasSize(1);
        assertThat(response.sources().get(0).documentId()).isEqualTo(5L);
        assertThat(response.sources().get(0).documentName()).isEqualTo("politika-odmora.pdf");
        assertThat(response.sources().get(0).chunkIndex()).isEqualTo(0);
    }

    @Test
    void ask_passesConfiguredTopKAndSimilarityThresholdToVectorStore() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        chatService.ask("admin1", new AskRequest("bilo koje pitanje", null));

        ArgumentCaptor<SearchRequest> captor = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(captor.capture());
        assertThat(captor.getValue().getTopK()).isEqualTo(TOP_K);
        assertThat(captor.getValue().getSimilarityThreshold()).isEqualTo(SIMILARITY_THRESHOLD);
    }

    @Test
    void ask_withoutConversationId_createsNewConversation() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        chatService.ask("admin1", new AskRequest("Neko pitanje", null));

        // once to create the conversation, once to touch updatedAt after answering
        verify(conversationRepository, times(2)).save(any(Conversation.class));
    }

    @Test
    void ask_withPriorHistory_enrichesSearchQueryWithRecentUserTurns() {
        Conversation existing = new Conversation();
        existing.setUser(user);

        ChatMessage priorUserMessage = new ChatMessage();
        priorUserMessage.setRole(MessageRole.USER);
        priorUserMessage.setContent("Koliko dana godisnjeg odmora ima zaposleni?");
        ChatMessage priorAssistantMessage = new ChatMessage();
        priorAssistantMessage.setRole(MessageRole.ASSISTANT);
        priorAssistantMessage.setContent("24 radna dana.");

        when(conversationRepository.findByIdAndUser(7L, user)).thenReturn(Optional.of(existing));
        when(chatMessageRepository.findByConversationIdOrderByCreatedAtAsc(null))
                .thenReturn(List.of(priorUserMessage, priorAssistantMessage));
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        chatService.ask("admin1", new AskRequest("A koliko dana za pripravnike?", 7L));

        ArgumentCaptor<SearchRequest> captor = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(captor.capture());
        assertThat(captor.getValue().getQuery())
                .contains("Koliko dana godisnjeg odmora ima zaposleni?")
                .contains("A koliko dana za pripravnike?");
    }

    @Test
    void ask_withOwnedConversationId_reusesConversationWithoutCreatingNew() {
        Conversation existing = new Conversation();
        existing.setUser(user);
        when(conversationRepository.findByIdAndUser(42L, user)).thenReturn(Optional.of(existing));
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        AskResponse response = chatService.ask("admin1", new AskRequest("Nastavak razgovora", 42L));

        assertThat(response).isNotNull();
        verify(conversationRepository, times(1)).save(existing);
    }

    @Test
    void ask_withConversationIdNotOwnedByUser_throwsNotFoundAndNeverSearches() {
        when(conversationRepository.findByIdAndUser(99L, user)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> chatService.ask("admin1", new AskRequest("pitanje", 99L)))
                .isInstanceOf(ApiException.class);

        verify(vectorStore, never()).similaritySearch(any(SearchRequest.class));
    }
}
