package com.diplomski.rag.controller;

import com.diplomski.rag.dto.chat.AskRequest;
import com.diplomski.rag.dto.chat.AskResponse;
import com.diplomski.rag.dto.chat.ConversationDetailResponse;
import com.diplomski.rag.dto.chat.ConversationSummaryResponse;
import com.diplomski.rag.service.ChatService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping("/ask")
    public ResponseEntity<AskResponse> ask(@Valid @RequestBody AskRequest request, Authentication authentication) {
        return ResponseEntity.ok(chatService.ask(authentication.getName(), request));
    }

    @GetMapping("/conversations")
    public ResponseEntity<List<ConversationSummaryResponse>> listConversations(Authentication authentication) {
        return ResponseEntity.ok(chatService.listConversations(authentication.getName()));
    }

    @GetMapping("/conversations/{id}")
    public ResponseEntity<ConversationDetailResponse> getConversation(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(chatService.getConversation(authentication.getName(), id));
    }

    @DeleteMapping("/conversations/{id}")
    public ResponseEntity<Void> deleteConversation(@PathVariable Long id, Authentication authentication) {
        chatService.deleteConversation(authentication.getName(), id);
        return ResponseEntity.noContent().build();
    }
}
