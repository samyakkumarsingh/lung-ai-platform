package com.example.lungbackend.chat;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Chat explanation endpoint.
 * Takes a user question + scan context and returns a structured explanation.
 */
@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatExplainService chatExplainService;

    public ChatController(ChatExplainService chatExplainService) {
        this.chatExplainService = chatExplainService;
    }

    @PostMapping("/explain")
    public ResponseEntity<ChatExplainResponse> explain(@RequestBody ChatExplainRequest request) {
        return ResponseEntity.ok(chatExplainService.explain(request));
    }
}
