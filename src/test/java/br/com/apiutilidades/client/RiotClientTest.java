package br.com.apiutilidades.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import br.com.apiutilidades.exception.ExternalServiceException;
import br.com.apiutilidades.exception.RiotAccountNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class RiotClientTest {
    @Test
    void retrievesProfileUsingRegionalAndPlatformRoutes() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RiotClient client = new RiotClient(builder.build(), "test-riot-key");
        server.expect(requestTo("https://americas.api.riotgames.com/riot/account/v1/accounts/by-riot-id/Nome%20%2FTeste/BR1"))
                .andExpect(header("X-Riot-Token", "test-riot-key"))
                .andRespond(json("""
                        {"puuid":"test-puuid","gameName":"Nome /Teste","tagLine":"BR1"}
                        """));
        server.expect(requestTo("https://br1.api.riotgames.com/lol/summoner/v4/summoners/by-puuid/test-puuid"))
                .andRespond(json("""
                        {"summonerLevel":123,"profileIconId":12,"revisionDate":1700000000000}
                        """));
        server.expect(requestTo("https://br1.api.riotgames.com/lol/league/v4/entries/by-puuid/test-puuid"))
                .andRespond(json("""
                        [{"queueType":"RANKED_SOLO_5x5","tier":"GOLD","rank":"II","leaguePoints":42,"wins":5,"veteran":false}]
                        """));
        server.expect(requestTo("https://br1.api.riotgames.com/lol/champion-mastery/v4/champion-masteries/by-puuid/test-puuid"))
                .andRespond(json("""
                        [{"championId":99,"championLevel":8,"championPoints":12345,"tokensEarned":0}]
                        """));

        RiotClient.RiotProfile result = client.findProfile("Nome /Teste", "BR1", RiotPlatform.BR1);

        assertEquals(123, result.nivel());
        assertEquals("GOLD", result.elos().getFirst().tier());
        assertEquals(0, result.elos().getFirst().losses());
        assertEquals(99, result.maestrias().getFirst().championId());
        assertEquals(12345, result.maestrias().getFirst().championPoints());
        assertEquals(0, result.maestrias().getFirst().championPointsSinceLastLevel());
        server.verify();
    }

    @Test
    void returnsEmptyListsForUnrankedAccount() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RiotClient client = new RiotClient(builder.build(), "key");
        server.expect(requestTo("https://europe.api.riotgames.com/riot/account/v1/accounts/by-riot-id/Player/EUW"))
                .andRespond(json("{\"puuid\":\"id\",\"gameName\":\"Player\",\"tagLine\":\"EUW\"}"));
        server.expect(requestTo("https://euw1.api.riotgames.com/lol/summoner/v4/summoners/by-puuid/id"))
                .andRespond(json("{\"summonerLevel\":1}"));
        server.expect(requestTo("https://euw1.api.riotgames.com/lol/league/v4/entries/by-puuid/id"))
                .andRespond(json("[]"));
        server.expect(requestTo("https://euw1.api.riotgames.com/lol/champion-mastery/v4/champion-masteries/by-puuid/id"))
                .andRespond(json("[]"));
        RiotClient.RiotProfile result = client.findProfile("Player", "EUW", RiotPlatform.EUW1);
        assertEquals(0, result.elos().size());
        assertEquals(0, result.maestrias().size());
        server.verify();
    }

    @Test
    void reportsMissingKeyWithoutMakingRequest() {
        RiotClient client = new RiotClient(RestClient.create(), "");
        assertThrows(ExternalServiceException.class, () -> client.findProfile("Player", "BR1", RiotPlatform.BR1));
    }

    @Test
    void mapsAccountNotFoundAndProviderErrors() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RiotClient client = new RiotClient(builder.build(), "key");
        String uri = "https://americas.api.riotgames.com/riot/account/v1/accounts/by-riot-id/Player/BR1";
        server.expect(requestTo(uri)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(uri)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThrows(RiotAccountNotFoundException.class, () -> client.findProfile("Player", "BR1", RiotPlatform.BR1));
        ExternalServiceException failure = assertThrows(ExternalServiceException.class,
                () -> client.findProfile("Player", "BR1", RiotPlatform.BR1));
        assertEquals("Falha ao consultar a Riot Games (HTTP 429).", failure.getMessage());
        server.verify();
    }

    @Test
    void rejectsIncompleteOrEmptyProviderResponse() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RiotClient client = new RiotClient(builder.build(), "key");
        String uri = "https://americas.api.riotgames.com/riot/account/v1/accounts/by-riot-id/Player/BR1";
        server.expect(requestTo(uri)).andRespond(json("{}"));
        server.expect(requestTo(uri)).andRespond(json(""));
        assertThrows(ExternalServiceException.class, () -> client.findProfile("Player", "BR1", RiotPlatform.BR1));
        assertThrows(ExternalServiceException.class, () -> client.findProfile("Player", "BR1", RiotPlatform.BR1));
        server.verify();
    }

    @Test
    void usesCorrectRoutesForMatchesChallengesAndUnavailableLiveGame() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RiotClient client = new RiotClient(builder.build(), "key");
        server.expect(requestTo("https://americas.api.riotgames.com/lol/match/v5/matches/by-puuid/id/ids?start=0&count=10"))
                .andRespond(json("[\"BR1_1\"]"));
        server.expect(requestTo("https://americas.api.riotgames.com/lol/match/v5/matches/BR1_1"))
                .andRespond(json("{\"metadata\":{\"matchId\":\"BR1_1\"},\"info\":{\"participants\":[]}}"));
        server.expect(requestTo("https://br1.api.riotgames.com/lol/challenges/v1/player-data/id"))
                .andRespond(json("{\"preferences\":{\"title\":\"title\"},\"challenges\":[]}"));
        server.expect(requestTo("https://br1.api.riotgames.com/lol/challenges/v1/challenges/config"))
                .andRespond(json("[]"));
        server.expect(requestTo("https://br1.api.riotgames.com/lol/spectator/v5/active-games/by-summoner/id"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo("https://br1.api.riotgames.com/lol/spectator/v5/active-games/by-summoner/id"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertEquals("BR1_1", client.findMatchIds("id", RiotPlatform.BR1).getFirst());
        assertEquals("BR1_1", client.findMatch("BR1_1", RiotPlatform.BR1).metadata().matchId());
        assertEquals("title", client.findChallenges("id", RiotPlatform.BR1).preferences().title());
        assertEquals(0, client.findChallengeConfigs(RiotPlatform.BR1).size());
        assertNull(client.findActiveGame("id", RiotPlatform.BR1));
        assertThrows(ExternalServiceException.class, () -> client.findActiveGame("id", RiotPlatform.BR1));
        server.verify();
    }

    private org.springframework.test.web.client.ResponseCreator json(String body) {
        return withSuccess(body, MediaType.APPLICATION_JSON);
    }
}
