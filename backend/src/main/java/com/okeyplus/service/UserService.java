package com.okeyplus.service;

import com.okeyplus.engine.GameState;
import com.okeyplus.engine.PlayerState;
import com.okeyplus.engine.RoundSummary;
import com.okeyplus.model.Friendship;
import com.okeyplus.model.MatchHistory;
import com.okeyplus.model.UserAccount;
import com.okeyplus.repository.FriendshipRepository;
import com.okeyplus.repository.MatchHistoryRepository;
import com.okeyplus.repository.UserAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class UserService {

    private static final long[] DAILY_REWARDS = {250, 400, 600, 850, 1100, 1500, 2500};

    private final UserAccountRepository userRepo;
    private final MatchHistoryRepository historyRepo;
    private final FriendshipRepository friendRepo;

    public UserService(UserAccountRepository userRepo,
                       MatchHistoryRepository historyRepo,
                       FriendshipRepository friendRepo) {
        this.userRepo = userRepo;
        this.historyRepo = historyRepo;
        this.friendRepo = friendRepo;
    }

    @Transactional
    public UserAccount loginOrRegister(String rawUsername, String avatar) {
        String username = rawUsername == null ? "" : rawUsername.trim();
        if (username.length() < 2 || username.length() > 24) {
            throw new IllegalArgumentException("Kullanıcı adı 2 ile 24 karakter arasında olmalıdır.");
        }
        return userRepo.findByUsernameIgnoreCase(username)
                .map(existing -> {
                    if (avatar != null && !avatar.isBlank()) {
                        existing.setAvatar(avatar);
                        return userRepo.save(existing);
                    }
                    return existing;
                })
                .orElseGet(() -> userRepo.save(new UserAccount(username, avatar)));
    }

    public UserAccount getByUsername(String username) {
        return userRepo.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new IllegalArgumentException("Kullanıcı bulunamadı: " + username));
    }

    @Transactional
    public UserAccount updateSettings(String username, String avatar, String tableTheme, String tileTheme,
                                      Boolean soundEnabled, Boolean darkMode) {
        UserAccount user = getByUsername(username);
        if (avatar != null && !avatar.isBlank()) user.setAvatar(avatar);
        if (tableTheme != null && !tableTheme.isBlank()) user.setTableTheme(tableTheme);
        if (tileTheme != null && !tileTheme.isBlank()) user.setTileTheme(tileTheme);
        if (soundEnabled != null) user.setSoundEnabled(soundEnabled);
        if (darkMode != null) user.setDarkMode(darkMode);
        return userRepo.save(user);
    }

    @Transactional
    public Map<String, Object> claimDailyReward(String username) {
        UserAccount user = getByUsername(username);
        LocalDate today = LocalDate.now();
        if (today.equals(user.getLastDailyClaimDate())) {
            return Map.of(
                    "claimed", false,
                    "message", "Bugünkü ödülünüzü zaten aldınız!",
                    "streak", user.getDailyRewardStreak(),
                    "chips", user.getChips()
            );
        }

        int newStreak;
        if (user.getLastDailyClaimDate() != null && user.getLastDailyClaimDate().plusDays(1).equals(today)) {
            newStreak = (user.getDailyRewardStreak() % 7) + 1;
        } else {
            newStreak = 1;
        }

        long reward = DAILY_REWARDS[Math.min(newStreak - 1, DAILY_REWARDS.length - 1)];
        user.setDailyRewardStreak(newStreak);
        user.setLastDailyClaimDate(today);
        user.setChips(user.getChips() + reward);
        userRepo.save(user);

        return Map.of(
                "claimed", true,
                "reward", reward,
                "streak", newStreak,
                "chips", user.getChips(),
                "message", newStreak + ". gün ödülü +" + reward + " çip hesabınıza eklendi!"
        );
    }

    public List<UserAccount> getLeaderboard() {
        return userRepo.findTop20ByOrderByChipsDescWinsDesc();
    }

    public List<MatchHistory> getMatchHistory(String username) {
        return historyRepo.findTop20ByParticipantsContainingIgnoreCaseOrderByPlayedAtDesc(username);
    }

    public List<Friendship> getFriends(String username) {
        return friendRepo.findByUsernameIgnoreCaseOrderByCreatedAtDesc(username);
    }

    @Transactional
    public Friendship addFriend(String username, String friendUsername) {
        String target = friendUsername == null ? "" : friendUsername.trim();
        if (target.isEmpty() || target.equalsIgnoreCase(username)) {
            throw new IllegalArgumentException("Geçerli bir arkadaş kullanıcı adı giriniz.");
        }
        return friendRepo.findByUsernameIgnoreCaseAndFriendUsernameIgnoreCase(username, target)
                .orElseGet(() -> friendRepo.save(new Friendship(username, target)));
    }

    @Transactional
    public void removeFriend(String username, String friendUsername) {
        friendRepo.findByUsernameIgnoreCaseAndFriendUsernameIgnoreCase(username, friendUsername)
                .ifPresent(friendRepo::delete);
    }

    @Transactional
    public void recordCompletedGame(GameState state) {
        if (state.getLastRoundSummary() == null) return;

        // Overall match winner = lowest cumulative totalScore
        PlayerState matchWinner = state.getPlayers().stream()
                .min(Comparator.comparingInt(PlayerState::getTotalScore))
                .orElse(state.getPlayer(0));

        String participants = state.getPlayers().stream()
                .map(PlayerState::getUsername)
                .collect(Collectors.joining(", "));

        String scoresSummary = state.getPlayers().stream()
                .map(p -> p.getUsername() + ": " + p.getTotalScore())
                .collect(Collectors.joining(" | "));

        RoundSummary last = state.getLastRoundSummary();
        historyRepo.save(new MatchHistory(
                state.getRoomCode(),
                matchWinner.getUsername(),
                last.finishType().name(),
                state.getBetAmount(),
                participants,
                scoresSummary
        ));

        int pot = state.getBetAmount() * 3;
        for (PlayerState p : state.getPlayers()) {
            if (p.isBot()) continue;
            userRepo.findByUsernameIgnoreCase(p.getUsername()).ifPresent(account -> {
                account.setGamesPlayed(account.getGamesPlayed() + 1);
                if (p.getSeat() == matchWinner.getSeat()) {
                    account.setWins(account.getWins() + 1);
                    account.setChips(account.getChips() + pot);
                } else {
                    account.setLosses(account.getLosses() + 1);
                    account.setChips(Math.max(0, account.getChips() - state.getBetAmount()));
                }
                if (account.getGamesPlayed() == 1 || p.getTotalScore() < account.getBestScore()) {
                    account.setBestScore(p.getTotalScore());
                }
                userRepo.save(account);
            });
        }
    }
}
