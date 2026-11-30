package com.okeyplus.controller;

import com.okeyplus.model.Friendship;
import com.okeyplus.model.MatchHistory;
import com.okeyplus.model.UserAccount;
import com.okeyplus.service.UserService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class AuthProfileController {

    private final UserService userService;

    public AuthProfileController(UserService userService) {
        this.userService = userService;
    }

    public record LoginRequest(String username, String avatar) {}
    public record SettingsRequest(String avatar, String tableTheme, String tileTheme, Boolean soundEnabled, Boolean darkMode) {}
    public record FriendRequest(String friendUsername) {}

    @PostMapping("/auth/login")
    public UserAccount login(@RequestBody LoginRequest req) {
        return userService.loginOrRegister(req.username(), req.avatar());
    }

    @GetMapping("/users/{username}")
    public UserAccount getProfile(@PathVariable String username) {
        return userService.getByUsername(username);
    }

    @PutMapping("/users/{username}/settings")
    public UserAccount updateSettings(@PathVariable String username, @RequestBody SettingsRequest req) {
        return userService.updateSettings(username, req.avatar(), req.tableTheme(), req.tileTheme(),
                req.soundEnabled(), req.darkMode());
    }

    @PostMapping("/users/{username}/daily-reward")
    public Map<String, Object> claimDailyReward(@PathVariable String username) {
        return userService.claimDailyReward(username);
    }

    @GetMapping("/leaderboard")
    public List<UserAccount> leaderboard() {
        return userService.getLeaderboard();
    }

    @GetMapping("/users/{username}/history")
    public List<MatchHistory> history(@PathVariable String username) {
        return userService.getMatchHistory(username);
    }

    @GetMapping("/users/{username}/friends")
    public List<Friendship> friends(@PathVariable String username) {
        return userService.getFriends(username);
    }

    @PostMapping("/users/{username}/friends")
    public Friendship addFriend(@PathVariable String username, @RequestBody FriendRequest req) {
        return userService.addFriend(username, req.friendUsername());
    }

    @DeleteMapping("/users/{username}/friends/{friendUsername}")
    public Map<String, Object> removeFriend(@PathVariable String username, @PathVariable String friendUsername) {
        userService.removeFriend(username, friendUsername);
        return Map.of("removed", true);
    }
}
