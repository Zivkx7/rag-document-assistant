package com.diplomski.rag.service;

import com.diplomski.rag.dto.chat.AskResponse;
import com.diplomski.rag.dto.chat.SourceReference;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class ChatService {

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
    private final int topK;
    private final double similarityThreshold;

    public ChatService(
            VectorStore vectorStore,
            ChatModel chatModel,
            @Value("${app.rag.top-k:5}") int topK,
            @Value("${app.rag.similarity-threshold:0.58}") double similarityThreshold
    ) {
        this.vectorStore = vectorStore;
        this.chatClient = ChatClient.builder(chatModel).build();
        this.topK = topK;
        this.similarityThreshold = similarityThreshold;
    }

    public AskResponse ask(String question) {
        List<org.springframework.ai.document.Document> results = vectorStore.similaritySearch(
                SearchRequest.builder()
                        .query(question)
                        .topK(topK)
                        .similarityThreshold(similarityThreshold)
                        .build());

        if (results.isEmpty()) {
            return new AskResponse(
                    "U bazi trenutno nema indeksiranih dokumenata koji odgovaraju na ovo pitanje.",
                    List.of());
        }

        String context = results.stream()
                .map(org.springframework.ai.document.Document::getText)
                .collect(Collectors.joining("\n\n"));

        String answer = chatClient.prompt()
                .system(SYSTEM_PROMPT_TEMPLATE.formatted(context))
                .user(question)
                .call()
                .content();

        List<SourceReference> sources = results.stream()
                .map(this::toSourceReference)
                .toList();

        return new AskResponse(answer, sources);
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
