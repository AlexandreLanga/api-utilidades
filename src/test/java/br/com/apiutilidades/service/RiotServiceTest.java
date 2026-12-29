package br.com.apiutilidades.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.apiutilidades.client.DataDragonClient;
import br.com.apiutilidades.client.DataDragonClient.Catalog;
import br.com.apiutilidades.client.DataDragonClient.Champion;
import br.com.apiutilidades.client.DataDragonClient.ChampionImage;
import br.com.apiutilidades.client.RiotClient;
import br.com.apiutilidades.client.RiotClient.*;
import br.com.apiutilidades.client.RiotPlatform;
import br.com.apiutilidades.exception.ExternalServiceException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RiotServiceTest {
    private final RiotClient client = mock(RiotClient.class);
    private final DataDragonClient dragon = mock(DataDragonClient.class);
    private final RiotService service = new RiotService(client, dragon);

    @BeforeEach
    void setUp() {
        when(client.findAccount("Nome", "BR1", RiotPlatform.BR1))
                .thenReturn(new Account("player", "Nome", "BR1"));
        when(dragon.catalog()).thenReturn(new Catalog("1.2.3",
                Map.of("99", new Champion("99", "Lux", new ChampionImage("Lux.png")),
                        "266", new Champion("266", "Aatrox", new ChampionImage("Aatrox.png")))));
    }

    @Test
    void enrichesProfileWithoutLosingExistingMasteryFields() {
        when(client.findProfile("Nome", "BR1", RiotPlatform.BR1)).thenReturn(
                new RiotProfile("Nome", "BR1", RiotPlatform.BR1, 123, List.of(),
                        List.of(new ChampionMastery(99L, 8, 12345L, 5L, 6L, 7L)), "player", 2));
        RiotService.Profile profile = service.profile("Nome", "BR1", RiotPlatform.BR1);
        assertEquals("player", profile.puuid());
        assertEquals("https://ddragon.leagueoflegends.com/cdn/1.2.3/img/profileicon/2.png", profile.iconeUrl());
        assertEquals("Lux", profile.maestrias().getFirst().campeao());
        assertEquals(12345L, profile.maestrias().getFirst().championPoints());
    }

    @Test
    void calculatesStatsForActualMatchesAndHandlesMissingZeroFields() {
        when(client.findMatchIds("player", RiotPlatform.BR1)).thenReturn(List.of("BR1_1", "BR1_2", "BR1_3"));
        when(client.findMatch("BR1_1", RiotPlatform.BR1)).thenReturn(match("BR1_1", 6, 2, 4, true));
        when(client.findMatch("BR1_2", RiotPlatform.BR1)).thenReturn(match("BR1_2", null, 4, 2, null));
        when(client.findMatch("BR1_3", RiotPlatform.BR1)).thenReturn(
                new Match(new MatchMetadata("BR1_3"), new MatchInfo(100L, 300L, "CLASSIC", 420,
                        List.of(new Participant("player", 266, "Aatrox", 10, 5, 6, true)))));
        RiotService.MatchHistory history = service.matches("Nome", "BR1", RiotPlatform.BR1);
        RiotService.ChampionStats stats = history.estatisticas().getFirst();
        assertEquals(3, history.partidasAnalisadas());
        assertEquals(50.0, stats.taxaVitoriaPercentual());
        assertEquals(3.0, stats.mediaAbates());
        assertEquals(3.0, stats.mediaMortes());
        assertEquals(3.0, stats.mediaAssistencias());
        assertFalse(history.partidas().get(1).vitoria());
        assertEquals(100.0, history.estatisticas().getLast().taxaVitoriaPercentual());
        assertEquals("Lux", history.partidas().getFirst().campeao());
    }

    @Test
    void emptyHistoryIsValidButIncompleteMatchesFail() {
        when(client.findMatchIds("player", RiotPlatform.BR1)).thenReturn(List.of()).thenReturn(List.of("BR1_1"));
        assertTrue(service.matches("Nome", "BR1", RiotPlatform.BR1).partidas().isEmpty());
        when(client.findMatch("BR1_1", RiotPlatform.BR1))
                .thenReturn(new Match(new MatchMetadata("BR1_1"), new MatchInfo(1L, 2L, "CLASSIC", 420, List.of())));
        assertThrows(ExternalServiceException.class, () -> service.matches("Nome", "BR1", RiotPlatform.BR1));
    }

    @Test
    void joinsChallengesWithLocalizedNamesAndRetainsTitle() {
        when(client.findChallenges("player", RiotPlatform.BR1)).thenReturn(
                new ChallengeData(new ChallengePoints("GOLD", 20L, 100L, null), Map.of(),
                        List.of(new Challenge(1L, "GOLD", 10.0, null, null),
                                new Challenge(2L, "SILVER", 5.0, null, null)),
                        new ChallengePreferences("title-id", "banner", List.of(1L))));
        when(client.findChallengeConfigs(RiotPlatform.BR1)).thenReturn(List.of(
                new ChallengeConfig(1L, Map.of("pt_BR", new ChallengeLocalization("Desafio", "Descrição")))));
        RiotService.Challenges result = service.challenges("Nome", "BR1", RiotPlatform.BR1);
        assertEquals("title-id", result.preferences().title());
        assertEquals("Desafio", result.challenges().getFirst().nome());
        assertNull(result.challenges().getLast().nome());
    }

    @Test
    void distinguishesUnavailableCurrentGameFromAvailableGameAndFailure() {
        when(client.findActiveGame("player", RiotPlatform.BR1)).thenReturn(null,
                new ActiveGame(1L, "CLASSIC", "MATCHED_GAME", 100L, 30L, 420L,
                        List.of(new ActiveParticipant("player", 99L, 100L, "Nome#BR1"))),
                new ActiveGame(1L, "CLASSIC", "MATCHED_GAME", 100L, 30L, 420L, null));
        assertFalse(service.currentGame("Nome", "BR1", RiotPlatform.BR1).disponivel());
        RiotService.CurrentGame current = service.currentGame("Nome", "BR1", RiotPlatform.BR1);
        assertTrue(current.disponivel());
        assertEquals("Lux", current.partida().participants().getFirst().campeao());
        assertThrows(ExternalServiceException.class, () -> service.currentGame("Nome", "BR1", RiotPlatform.BR1));
    }

    private Match match(String id, Integer kills, Integer deaths, Integer assists, Boolean win) {
        return new Match(new MatchMetadata(id), new MatchInfo(100L, 300L, "CLASSIC", 420,
                List.of(new Participant("player", 99, "Lux", kills, deaths, assists, win))));
    }
}
