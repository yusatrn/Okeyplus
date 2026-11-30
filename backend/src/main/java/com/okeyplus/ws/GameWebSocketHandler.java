package com.okeyplus.ws;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.okeyplus.service.GameRoomService;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Map;

@Component
public class GameWebSocketHandler extends TextWebSocketHandler {

    private final GameRoomService roomService;
    private final ObjectMapper objectMapper;

    public GameWebSocketHandler(GameRoomService roomService, ObjectMapper objectMapper) {
        this.roomService = roomService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        Map<String, Object> payload = objectMapper.readValue(
                message.getPayload(), new TypeReference<>() {});
        String type = String.valueOf(payload.get("type"));

        if ("JOIN_ROOM".equals(type) || "RECONNECT".equals(type)) {
            String roomCode = String.valueOf(payload.get("roomCode"));
            String username = String.valueOf(payload.get("username"));
            String avatar = payload.get("avatar") != null ? String.valueOf(payload.get("avatar")) : "crown";
            try {
                roomService.bindSession(session, roomCode, username, avatar);
            } catch (Exception ex) {
                String err = objectMapper.writeValueAsString(Map.of("type", "ERROR", "message", ex.getMessage()));
                session.sendMessage(new TextMessage(err));
            }
            return;
        }

        roomService.handleAction(session, payload);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        roomService.handleDisconnect(session);
    }
}
