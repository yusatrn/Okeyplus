package com.okeyplus.controller;

import com.okeyplus.dto.PlayerGameView;
import com.okeyplus.engine.BotDifficulty;
import com.okeyplus.service.GameRoomService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    private final GameRoomService roomService;

    public RoomController(GameRoomService roomService) {
        this.roomService = roomService;
    }

    public record QuickPlayRequest(String username, String avatar, BotDifficulty difficulty, Integer betAmount, Integer maxRounds, Boolean katlamali) {}
    public record CreateRoomRequest(String username, String avatar, String roomName, Boolean privateRoom,
                                    Integer betAmount, Integer maxRounds, BotDifficulty botDifficulty, Boolean autoStartWithBots, Boolean katlamali) {}
    public record JoinRoomRequest(String username, String avatar) {}

    @GetMapping
    public List<GameRoomService.RoomSummaryDto> listRooms() {
        return roomService.listPublicRooms();
    }

    @PostMapping("/quick-play")
    public PlayerGameView quickPlay(@RequestBody QuickPlayRequest req) {
        return roomService.createQuickPlayRoom(
                req.username(),
                req.avatar(),
                req.difficulty() != null ? req.difficulty() : BotDifficulty.MEDIUM,
                req.betAmount() != null ? req.betAmount() : 250,
                req.maxRounds() != null ? req.maxRounds() : 3,
                Boolean.TRUE.equals(req.katlamali())
        );
    }

    @PostMapping("/create")
    public PlayerGameView createRoom(@RequestBody CreateRoomRequest req) {
        return roomService.createRoom(
                req.username(),
                req.avatar(),
                req.roomName(),
                Boolean.TRUE.equals(req.privateRoom()),
                req.betAmount() != null ? req.betAmount() : 250,
                req.maxRounds() != null ? req.maxRounds() : 3,
                req.botDifficulty() != null ? req.botDifficulty() : BotDifficulty.MEDIUM,
                req.autoStartWithBots() == null || req.autoStartWithBots(),
                Boolean.TRUE.equals(req.katlamali())
        );
    }

    @PostMapping("/{code}/join")
    public PlayerGameView joinRoom(@PathVariable String code, @RequestBody JoinRoomRequest req) {
        return roomService.joinRoom(code, req.username(), req.avatar());
    }

    @PostMapping("/{code}/start")
    public PlayerGameView startRoom(@PathVariable String code) {
        return roomService.startWaitingRoom(code);
    }
}
