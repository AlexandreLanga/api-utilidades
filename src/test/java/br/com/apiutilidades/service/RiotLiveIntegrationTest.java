package br.com.apiutilidades.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.apiutilidades.client.RiotPlatform;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@EnabledIfEnvironmentVariable(named = "RIOT_LIVE_TEST", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class RiotLiveIntegrationTest {
    @Autowired
    private RiotService service;

    @Test
    void retrievesRealProfileMatchesChallengesAndCurrentGame() {
        String name = System.getenv("RIOT_TEST_GAME_NAME");
        String tag = System.getenv("RIOT_TEST_TAG_LINE");
        assertNotNull(name, "Configure RIOT_TEST_GAME_NAME.");
        assertNotNull(tag, "Configure RIOT_TEST_TAG_LINE.");

        RiotService.Profile profile = service.profile(name, tag, RiotPlatform.BR1);
        assertFalse(profile.puuid().isBlank());
        assertTrue(profile.nivel() > 0);
        RiotService.MatchHistory history = service.matches(name, tag, RiotPlatform.BR1);
        assertEquals(history.partidas().size(), history.partidasAnalisadas());
        assertTrue(history.partidasAnalisadas() <= 10);
        assertNotNull(service.challenges(name, tag, RiotPlatform.BR1).challenges());
        assertNotNull(service.currentGame(name, tag, RiotPlatform.BR1));
    }
}
