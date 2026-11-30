package com.okeyplus.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.okeyplus.dto.PlayerGameView;
import com.okeyplus.engine.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class GameRoomService {

    private static final String[] BOT_NAMES = {"Usta Kemal", "Zeynep AI", "Kaptan Murat", "Derya Bot", "Hakan Pro", "Selin Bot"};
    private static final String[] BOT_AVATARS = {"fox", "owl", "lion", "wolf", "cat", "crown"};
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final Map<String, RoomContext> rooms = new ConcurrentHashMap<>();
    private final Map<String, SessionBinding> sessions = new ConcurrentHashMap<>();

    private final OkeyGameEngine engine;
    private final BotAI botAI;
    private final UserService userService;
    private final ObjectMapper objectMapper;
    private final Random rng = new SecureRandom();
    private final long botDelayMs;

    public GameRoomService(
            UserService userService,
            ObjectMapper objectMapper,
            @Value("${okeyplus.turn-timeout-seconds:45}") int turnTimeoutSeconds,
            @Value("${okeyplus.bot-delay-ms:1100}") long botDelayMs
    ) {
        this.engine = new OkeyGameEngine(turnTimeoutSeconds * 1000L);
        this.botAI = new BotAI(this.engine, this.rng);
        this.userService = userService;
        this.objectMapper = objectMapper;
        this.botDelayMs = botDelayMs;
    }

    public static class RoomContext {
        final GameState state;
        final Map<Integer, WebSocketSession> seatSessions = new ConcurrentHashMap<>();
        final List<ChatMessage> chatHistory = Collections.synchronizedList(new ArrayList<>());
        volatile long nextBotActionAtMs = 0L;
        volatile boolean recordedCompletion = false;

        RoomContext(GameState state) {
            this.state = state;
        }
    }

    public record SessionBinding(String roomCode, int seat, String username) {
    }

    public record ChatMessage(String sender, String avatar, String text, long timestampMs) {
    }

    public record RoomSummaryDto(
            String roomCode,
            String roomName,
            boolean privateRoom,
            boolean katlamali,
            int betAmount,
            int maxRounds,
            int humanCount,
            TurnPhase phase
    ) {
    }

    /**
     * Lists all joinable public rooms.
     */
    public List<RoomSummaryDto> listPublicRooms() {
        return rooms.values().stream()
                .filter(ctx -> !ctx.state.isPrivateRoom() && ctx.state.getPhase() != TurnPhase.GAME_OVER)
                .map(ctx -> {
                    int humans = (int) ctx.state.getPlayers().stream().filter(p -> !p.isBot()).count();
                    return new RoomSummaryDto(
                            ctx.state.getRoomCode(),
                            ctx.state.getRoomName(),
                            ctx.state.isPrivateRoom(),
                            ctx.state.isKatlamali(),
                            ctx.state.getBetAmount(),
                            ctx.state.getMaxRounds(),
                            humans,
                            ctx.state.getPhase()
                    );
                })
                .toList();
    }

    /**
     * Quick-play: immediately creates a 4-seat room with 1 human + 3 AI bots and starts Round 1!
     */
    public PlayerGameView createQuickPlayRoom(String username, String avatar, BotDifficulty difficulty, int betAmount, int maxRounds) {
        return createQuickPlayRoom(username, avatar, difficulty, betAmount, maxRounds, false);
    }

    public PlayerGameView createQuickPlayRoom(String username, String avatar, BotDifficulty difficulty, int betAmount, int maxRounds, boolean katlamali) {
        String code = generateRoomCode();
        String roomName = username + "'in Masası";
        GameState state = new GameState(code, roomName, true, Math.max(50, betAmount), Math.max(1, Math.min(5, maxRounds)));
        state.setKatlamali(katlamali);

        state.getPlayers().add(new PlayerState(0, "U-" + username, username, avatar != null ? avatar : "crown", false, null));
        BotDifficulty diff = difficulty != null ? difficulty : BotDifficulty.MEDIUM;
        for (int seat = 1; seat < 4; seat++) {
            String bName = BOT_NAMES[(seat + rng.nextInt(BOT_NAMES.length)) % BOT_NAMES.length] + " #" + seat;
            String bAvatar = BOT_AVATARS[seat % BOT_AVATARS.length];
            state.getPlayers().add(new PlayerState(seat, "BOT-" + code + "-" + seat, bName, bAvatar, true, diff));
        }

        RoomContext ctx = new RoomContext(state);
        rooms.put(code, ctx);
        synchronized (ctx) {
            engine.startRound(state, rng);
            scheduleBotIfNeeded(ctx);
        }
        return PlayerGameView.from(state, 0);
    }

    /**
     * Creates a multiplayer room (public or private) where other players can join by code or lobby,
     * and remaining empty seats can be filled with bots on start.
     */
    public PlayerGameView createRoom(String username, String avatar, String roomName, boolean privateRoom,
                                     int betAmount, int maxRounds, BotDifficulty botDifficulty, boolean autoStartWithBots) {
        return createRoom(username, avatar, roomName, privateRoom, betAmount, maxRounds, botDifficulty, autoStartWithBots, false);
    }

    public PlayerGameView createRoom(String username, String avatar, String roomName, boolean privateRoom,
                                     int betAmount, int maxRounds, BotDifficulty botDifficulty, boolean autoStartWithBots, boolean katlamali) {
        String code = generateRoomCode();
        String safeName = (roomName != null && !roomName.isBlank()) ? roomName.trim() : (username + "'in Odası");
        GameState state = new GameState(code, safeName, privateRoom, Math.max(50, betAmount), Math.max(1, Math.min(5, maxRounds)));
        state.setKatlamali(katlamali);
        state.getPlayers().add(new PlayerState(0, "U-" + username, username, avatar != null ? avatar : "crown", false, null));

        BotDifficulty diff = botDifficulty != null ? botDifficulty : BotDifficulty.MEDIUM;
        for (int seat = 1; seat < 4; seat++) {
            String bName = BOT_NAMES[(seat + rng.nextInt(BOT_NAMES.length)) % BOT_NAMES.length] + " #" + seat;
            String bAvatar = BOT_AVATARS[seat % BOT_AVATARS.length];
            // Seat starts as bot placeholder if autoStartWithBots, or empty-bot slot that humans can take over!
            state.getPlayers().add(new PlayerState(seat, "BOT-" + code + "-" + seat, bName, bAvatar, true, diff));
        }

        RoomContext ctx = new RoomContext(state);
        rooms.put(code, ctx);

        if (autoStartWithBots) {
            synchronized (ctx) {
                engine.startRound(state, rng);
                scheduleBotIfNeeded(ctx);
            }
        }
        return PlayerGameView.from(state, 0);
    }

    /**
     * Joins an existing room by code. Supports reconnecting to an existing seat or replacing a bot seat!
     */
    public PlayerGameView joinRoom(String roomCode, String username, String avatar) {
        RoomContext ctx = requireRoom(roomCode);
        synchronized (ctx) {
            // 1. Reconnect if player already in room
            for (PlayerState p : ctx.state.getPlayers()) {
                if (p.getUsername().equalsIgnoreCase(username)) {
                    p.setBot(false);
                    p.setConnected(true);
                    if (avatar != null && !avatar.isBlank()) p.setAvatar(avatar);
                    ctx.state.addLog(username + " masaya yeniden bağlandı.");
                    broadcastState(ctx);
                    return PlayerGameView.from(ctx.state, p.getSeat());
                }
            }
            // 2. Replace any bot seat so real players can join live or waiting rooms
            for (PlayerState p : ctx.state.getPlayers()) {
                if (p.isBot()) {
                    p.setPlayerId("U-" + username);
                    p.setUsername(username);
                    p.setAvatar(avatar != null ? avatar : "crown");
                    p.setBot(false);
                    p.setConnected(true);
                    ctx.state.addLog(username + " masaya katıldı (Koltuk " + (p.getSeat() + 1) + ").");
                    broadcastState(ctx);
                    return PlayerGameView.from(ctx.state, p.getSeat());
                }
            }
            throw new IllegalStateException("Bu masa dolu (4/4 oyuncu).");
        }
    }

    public PlayerGameView startWaitingRoom(String roomCode) {
        RoomContext ctx = requireRoom(roomCode);
        synchronized (ctx) {
            if (ctx.state.getPhase() == TurnPhase.WAITING_FOR_PLAYERS) {
                engine.startRound(ctx.state, rng);
                scheduleBotIfNeeded(ctx);
                broadcastState(ctx);
            }
            return PlayerGameView.from(ctx.state, 0);
        }
    }

    public void bindSession(WebSocketSession session, String roomCode, String username, String avatar) {
        RoomContext ctx = requireRoom(roomCode);
        synchronized (ctx) {
            int seat = -1;
            for (PlayerState p : ctx.state.getPlayers()) {
                if (p.getUsername().equalsIgnoreCase(username)) {
                    seat = p.getSeat();
                    p.setConnected(true);
                    p.setBot(false);
                    break;
                }
            }
            if (seat < 0) {
                PlayerGameView joined = joinRoom(roomCode, username, avatar);
                seat = joined.viewerSeat();
            }
            ctx.seatSessions.put(seat, session);
            sessions.put(session.getId(), new SessionBinding(ctx.state.getRoomCode(), seat, username));
            broadcastState(ctx);
            sendToSession(session, Map.of("type", "CHAT_HISTORY", "messages", ctx.chatHistory));
        }
    }

    public void handleDisconnect(WebSocketSession session) {
        SessionBinding binding = sessions.remove(session.getId());
        if (binding == null) return;
        RoomContext ctx = rooms.get(binding.roomCode());
        if (ctx == null) return;

        synchronized (ctx) {
            WebSocketSession current = ctx.seatSessions.get(binding.seat());
            if (current != null && current.getId().equals(session.getId())) {
                ctx.seatSessions.remove(binding.seat());
                PlayerState p = ctx.state.getPlayer(binding.seat());
                p.setConnected(false);
                // If game is in progress and player disconnects, bot takes over smoothly until they reconnect
                if (ctx.state.getPhase() == TurnPhase.DRAW || ctx.state.getPhase() == TurnPhase.PLAY_OR_DISCARD) {
                    p.setBot(true);
                    if (p.getBotDifficulty() == null) p.setBotDifficulty(BotDifficulty.MEDIUM);
                    ctx.state.addLog(p.getUsername() + " bağlantısı koptu — yeniden bağlanana kadar bot devraldı.");
                    scheduleBotIfNeeded(ctx);
                }
                broadcastState(ctx);
            }
        }
    }

    public void handleLeaveRoom(WebSocketSession session) {
        handleDisconnect(session);
    }

    // ==================== GAME ACTIONS ====================

    public void handleAction(WebSocketSession session, Map<String, Object> payload) {
        SessionBinding binding = sessions.get(session.getId());
        if (binding == null) {
            sendError(session, "Odaya bağlı değilsiniz.");
            return;
        }
        RoomContext ctx = rooms.get(binding.roomCode());
        if (ctx == null) {
            sendError(session, "Oda bulunamadı.");
            return;
        }

        String action = String.valueOf(payload.get("type"));
        synchronized (ctx) {
            try {
                switch (action) {
                    case "DRAW_DECK" -> engine.drawFromDeck(ctx.state, binding.seat());
                    case "DRAW_DISCARD" -> engine.drawFromDiscard(ctx.state, binding.seat());
                    case "RETURN_DISCARD" -> engine.returnTakenDiscard(ctx.state, binding.seat());
                    case "OPEN_MELDS" -> {
                        List<List<Integer>> groups = parseIntGroups(payload.get("groups"));
                        engine.openMelds(ctx.state, binding.seat(), groups);
                    }
                    case "OPEN_PAIRS" -> {
                        List<List<Integer>> groups = parseIntGroups(payload.get("groups"));
                        engine.openPairs(ctx.state, binding.seat(), groups);
                    }
                    case "LAY_OFF" -> {
                        int tileId = ((Number) payload.get("tileId")).intValue();
                        String meldId = String.valueOf(payload.get("meldId"));
                        engine.layOffTile(ctx.state, binding.seat(), tileId, meldId);
                    }
                    case "SWAP_OKEY" -> {
                        int tileId = ((Number) payload.get("tileId")).intValue();
                        String meldId = String.valueOf(payload.get("meldId"));
                        engine.swapOkeyInMeld(ctx.state, binding.seat(), tileId, meldId);
                    }
                    case "DISCARD" -> {
                        int tileId = ((Number) payload.get("tileId")).intValue();
                        engine.discardTile(ctx.state, binding.seat(), tileId);
                    }
                    case "NEXT_ROUND" -> {
                        if (ctx.state.getPhase() == TurnPhase.ROUND_OVER) {
                            engine.startRound(ctx.state, rng);
                        } else if (ctx.state.getPhase() == TurnPhase.WAITING_FOR_PLAYERS) {
                            engine.startRound(ctx.state, rng);
                        }
                    }
                    case "CHAT" -> {
                        String text = String.valueOf(payload.getOrDefault("text", "")).trim();
                        if (!text.isEmpty() && text.length() <= 200) {
                            PlayerState p = ctx.state.getPlayer(binding.seat());
                            ChatMessage msg = new ChatMessage(p.getUsername(), p.getAvatar(), text, System.currentTimeMillis());
                            ctx.chatHistory.add(msg);
                            if (ctx.chatHistory.size() > 50) ctx.chatHistory.remove(0);
                            broadcastRaw(ctx, Map.of("type", "CHAT_MESSAGE", "message", msg));
                        }
                        return;
                    }
                    case "LEAVE_ROOM" -> {
                        handleLeaveRoom(session);
                        return;
                    }
                    default -> {
                        sendError(session, "Bilinmeyen işlem: " + action);
                        return;
                    }
                }

                checkGameCompletion(ctx);
                scheduleBotIfNeeded(ctx);
                broadcastState(ctx);
            } catch (Exception ex) {
                sendError(session, ex.getMessage() != null ? ex.getMessage() : "Hamle geçersiz.");
            }
        }
    }

    /**
     * Runs every 350ms to drive bot turns smoothly and enforce human turn timers.
     */
    @Scheduled(fixedRate = 350)
    public void tickRooms() {
        long now = System.currentTimeMillis();
        for (RoomContext ctx : rooms.values()) {
            synchronized (ctx) {
                TurnPhase phase = ctx.state.getPhase();
                if (phase != TurnPhase.DRAW && phase != TurnPhase.PLAY_OR_DISCARD) {
                    continue;
                }
                PlayerState current = ctx.state.getCurrentPlayer();
                if (current.isBot()) {
                    if (ctx.nextBotActionAtMs == 0L) {
                        ctx.nextBotActionAtMs = now + botDelayMs;
                    } else if (now >= ctx.nextBotActionAtMs) {
                        ctx.nextBotActionAtMs = 0L;
                        try {
                            botAI.playTurn(ctx.state);
                            checkGameCompletion(ctx);
                            scheduleBotIfNeeded(ctx);
                            broadcastState(ctx);
                        } catch (Exception ex) {
                            // Fallback safety if anything unexpected occurs
                            engine.executeTimeoutMove(ctx.state);
                            checkGameCompletion(ctx);
                            scheduleBotIfNeeded(ctx);
                            broadcastState(ctx);
                        }
                    }
                } else if (now > ctx.state.getTurnDeadlineMs()) {
                    // Human turn timer expired -> automatic timeout move!
                    engine.executeTimeoutMove(ctx.state);
                    checkGameCompletion(ctx);
                    scheduleBotIfNeeded(ctx);
                    broadcastState(ctx);
                }
            }
        }
    }

    private void scheduleBotIfNeeded(RoomContext ctx) {
        TurnPhase phase = ctx.state.getPhase();
        if ((phase == TurnPhase.DRAW || phase == TurnPhase.PLAY_OR_DISCARD) && ctx.state.getCurrentPlayer().isBot()) {
            ctx.nextBotActionAtMs = System.currentTimeMillis() + botDelayMs;
        } else {
            ctx.nextBotActionAtMs = 0L;
        }
    }

    private void checkGameCompletion(RoomContext ctx) {
        if (ctx.state.getPhase() == TurnPhase.GAME_OVER && !ctx.recordedCompletion) {
            ctx.recordedCompletion = true;
            try {
                userService.recordCompletedGame(ctx.state);
            } catch (Exception ignored) {
            }
        }
    }

    private void broadcastState(RoomContext ctx) {
        for (Map.Entry<Integer, WebSocketSession> entry : ctx.seatSessions.entrySet()) {
            WebSocketSession s = entry.getValue();
            if (s != null && s.isOpen()) {
                PlayerGameView view = PlayerGameView.from(ctx.state, entry.getKey());
                sendToSession(s, Map.of("type", "GAME_STATE", "state", view));
            }
        }
    }

    private void broadcastRaw(RoomContext ctx, Object payload) {
        for (WebSocketSession s : ctx.seatSessions.values()) {
            if (s != null && s.isOpen()) {
                sendToSession(s, payload);
            }
        }
    }

    private void sendError(WebSocketSession session, String message) {
        sendToSession(session, Map.of("type", "ERROR", "message", message));
    }

    private void sendToSession(WebSocketSession session, Object payload) {
        try {
            if (session.isOpen()) {
                String json = objectMapper.writeValueAsString(payload);
                synchronized (session) {
                    session.sendMessage(new TextMessage(json));
                }
            }
        } catch (IOException ignored) {
        }
    }

    @SuppressWarnings("unchecked")
    private List<List<Integer>> parseIntGroups(Object raw) {
        List<List<Integer>> result = new ArrayList<>();
        if (raw instanceof List<?> outer) {
            for (Object item : outer) {
                if (item instanceof List<?> inner) {
                    List<Integer> ids = new ArrayList<>();
                    for (Object n : inner) {
                        ids.add(((Number) n).intValue());
                    }
                    result.add(ids);
                }
            }
        }
        return result;
    }

    private RoomContext requireRoom(String roomCode) {
        RoomContext ctx = rooms.get(roomCode.toUpperCase(Locale.ROOT));
        if (ctx == null) {
            throw new IllegalArgumentException("Oda bulunamadı: " + roomCode);
        }
        return ctx;
    }

    private String generateRoomCode() {
        StringBuilder sb = new StringBuilder(6);
        for (int i = 0; i < 6; i++) {
            sb.append(CODE_CHARS.charAt(rng.nextInt(CODE_CHARS.length())));
        }
        String code = sb.toString();
        return rooms.containsKey(code) ? generateRoomCode() : code;
    }
}
