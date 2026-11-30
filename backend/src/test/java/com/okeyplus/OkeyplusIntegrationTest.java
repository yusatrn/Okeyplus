package com.okeyplus;

import com.okeyplus.dto.PlayerGameView;
import com.okeyplus.engine.BotDifficulty;
import com.okeyplus.engine.TurnPhase;
import com.okeyplus.model.UserAccount;
import com.okeyplus.service.GameRoomService;
import com.okeyplus.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:okeyplustest;DB_CLOSE_DELAY=-1",
        "okeyplus.bot-delay-ms=50"
})
class OkeyplusIntegrationTest {

    @Autowired
    private UserService userService;

    @Autowired
    private GameRoomService roomService;

    @Test
    void userRegistrationDailyRewardFriendsAndQuickPlayWorkEndToEnd() {
        UserAccount user = userService.loginOrRegister("TestOyuncu", "lion");
        assertEquals("TestOyuncu", user.getUsername());
        assertEquals(5000L, user.getChips());

        Map<String, Object> reward1 = userService.claimDailyReward("TestOyuncu");
        assertEquals(true, reward1.get("claimed"));
        assertEquals(5250L, ((Number) reward1.get("chips")).longValue());

        // Second claim same day must be rejected
        Map<String, Object> reward2 = userService.claimDailyReward("TestOyuncu");
        assertEquals(false, reward2.get("claimed"));

        // Friends
        userService.addFriend("TestOyuncu", "Arkadas1");
        assertEquals(1, userService.getFriends("TestOyuncu").size());

        // Quick play room starts immediately with random starter (22 tiles) and 3 others (21 tiles each)
        PlayerGameView view = roomService.createQuickPlayRoom("TestOyuncu", "lion", BotDifficulty.HARD, 500, 3);
        assertNotNull(view.roomCode());
        assertEquals(TurnPhase.PLAY_OR_DISCARD, view.phase());
        assertEquals(4, view.players().size());
        assertEquals(view.currentSeat() == 0 ? 22 : 21, view.myHand().size());
        for (int s = 0; s < 4; s++) {
            assertEquals(s == view.currentSeat() ? 22 : 21, view.players().get(s).tileCount());
        }
    }
}
