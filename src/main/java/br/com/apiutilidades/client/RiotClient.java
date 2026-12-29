package br.com.apiutilidades.client;

import br.com.apiutilidades.exception.ExternalServiceException;
import br.com.apiutilidades.exception.RiotAccountNotFoundException;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class RiotClient {
    private final RestClient restClient;
    private final String apiKey;

    public RiotClient(@Qualifier("riotRestClient") RestClient restClient,
            @Value("${riot.api-key:}") String apiKey) {
        this.restClient = restClient;
        this.apiKey = apiKey;
    }

    public RiotProfile findProfile(String gameName, String tagLine, RiotPlatform platform) {
        Account account = findAccount(gameName, tagLine, platform);
        String host = platform.name().toLowerCase(Locale.ROOT);
        Summoner summoner = get(uri(host, "lol", "summoner", "v4", "summoners", "by-puuid", account.puuid()),
                new ParameterizedTypeReference<>() {}, true);
        if (summoner.summonerLevel() == null) {
            throw new ExternalServiceException("A Riot Games retornou dados de invocador incompletos.");
        }
        List<LeagueEntry> leagues = get(uri(host, "lol", "league", "v4", "entries", "by-puuid", account.puuid()),
                new ParameterizedTypeReference<>() {}, false);
        List<ChampionMastery> masteries = get(uri(host, "lol", "champion-mastery", "v4", "champion-masteries",
                "by-puuid", account.puuid()), new ParameterizedTypeReference<>() {}, false);
        return new RiotProfile(account.gameName(), account.tagLine(), platform, summoner.summonerLevel(),
                leagues, masteries, account.puuid(), summoner.profileIconId());
    }

    public Account findAccount(String gameName, String tagLine, RiotPlatform platform) {
        if (apiKey.isBlank()) {
            throw new ExternalServiceException("Configure RIOT_API_KEY para consultar a Riot Games.");
        }
        Account account = get(uri(platform.region(), "riot", "account", "v1", "accounts",
                "by-riot-id", gameName, tagLine), new ParameterizedTypeReference<>() {}, true);
        if (account.puuid() == null || account.puuid().isBlank()
                || account.gameName() == null || account.tagLine() == null) {
            throw new ExternalServiceException("A Riot Games retornou dados de conta incompletos.");
        }
        return account;
    }

    public List<String> findMatchIds(String puuid, RiotPlatform platform) {
        URI uri = UriComponentsBuilder.fromUri(uri(platform.region(), "lol", "match", "v5", "matches",
                "by-puuid", puuid, "ids")).queryParam("start", 0).queryParam("count", 10).build().toUri();
        return get(uri, new ParameterizedTypeReference<>() {}, false);
    }

    public Match findMatch(String matchId, RiotPlatform platform) {
        return get(uri(platform.region(), "lol", "match", "v5", "matches", matchId),
                new ParameterizedTypeReference<>() {}, false);
    }

    public ChallengeData findChallenges(String puuid, RiotPlatform platform) {
        return get(uri(host(platform), "lol", "challenges", "v1", "player-data", puuid),
                new ParameterizedTypeReference<>() {}, false);
    }

    public List<ChallengeConfig> findChallengeConfigs(RiotPlatform platform) {
        return get(uri(host(platform), "lol", "challenges", "v1", "challenges", "config"),
                new ParameterizedTypeReference<>() {}, false);
    }

    public ActiveGame findActiveGame(String puuid, RiotPlatform platform) {
        return get(uri(host(platform), "lol", "spectator", "v5", "active-games", "by-summoner", puuid),
                new ParameterizedTypeReference<>() {}, false, true);
    }

    private String host(RiotPlatform platform) {
        return platform.name().toLowerCase(Locale.ROOT);
    }

    private URI uri(String route, String... segments) {
        return UriComponentsBuilder.fromUriString("https://" + route + ".api.riotgames.com")
                .pathSegment(segments).build().encode().toUri();
    }

    private <T> T get(URI uri, ParameterizedTypeReference<T> type, boolean accountLookup) {
        return get(uri, type, accountLookup, false);
    }

    private <T> T get(URI uri, ParameterizedTypeReference<T> type, boolean accountLookup, boolean missingIsUnavailable) {
        try {
            T response = restClient.get().uri(uri).header("X-Riot-Token", apiKey)
                    .retrieve().body(type);
            if (response == null) {
                throw new ExternalServiceException("A Riot Games retornou uma resposta vazia.");
            }
            return response;
        } catch (RestClientResponseException exception) {
            if (missingIsUnavailable && exception.getStatusCode().value() == 404) {
                return null;
            }
            if (accountLookup && exception.getStatusCode().value() == 404) {
                throw new RiotAccountNotFoundException("Conta Riot ou invocador não encontrado no servidor informado.");
            }
            throw new ExternalServiceException("Falha ao consultar a Riot Games (HTTP "
                    + exception.getStatusCode().value() + ").", exception);
        } catch (RestClientException exception) {
            throw new ExternalServiceException("Falha ao consultar a Riot Games.", exception);
        }
    }

    public record Account(String puuid, String gameName, String tagLine) {}
    public record Summoner(Long summonerLevel, Integer profileIconId) {}
    public record LeagueEntry(String queueType, String tier, String rank, Integer leaguePoints, Integer wins, Integer losses) {
        public LeagueEntry {
            leaguePoints = leaguePoints == null ? 0 : leaguePoints;
            wins = wins == null ? 0 : wins;
            losses = losses == null ? 0 : losses;
        }
    }
    public record ChampionMastery(Long championId, Integer championLevel, Long championPoints,
            Long championPointsSinceLastLevel, Long championPointsUntilNextLevel, Long lastPlayTime) {
        public ChampionMastery {
            championId = championId == null ? 0L : championId;
            championLevel = championLevel == null ? 0 : championLevel;
            championPoints = championPoints == null ? 0L : championPoints;
            championPointsSinceLastLevel = championPointsSinceLastLevel == null ? 0L : championPointsSinceLastLevel;
            championPointsUntilNextLevel = championPointsUntilNextLevel == null ? 0L : championPointsUntilNextLevel;
            lastPlayTime = lastPlayTime == null ? 0L : lastPlayTime;
        }
    }
    public record RiotProfile(String gameName, String tagLine, RiotPlatform servidor, long nivel,
            List<LeagueEntry> elos, List<ChampionMastery> maestrias, String puuid, Integer profileIconId) {}
    public record Match(MatchMetadata metadata, MatchInfo info) {}
    public record MatchMetadata(String matchId) {}
    public record MatchInfo(Long gameCreation, Long gameDuration, String gameMode, Integer queueId,
            List<Participant> participants) {}
    public record Participant(String puuid, Integer championId, String championName, Integer kills,
            Integer deaths, Integer assists, Boolean win) {}
    public record ChallengeData(ChallengePoints totalPoints, Map<String, ChallengePoints> categoryPoints,
            List<Challenge> challenges, ChallengePreferences preferences) {}
    public record ChallengePoints(String level, Long current, Long max, Double percentile) {}
    public record Challenge(Long challengeId, String level, Double value, Double percentile, Long achievedTime) {}
    public record ChallengePreferences(String title, String bannerAccent, List<Long> challengeIds) {}
    public record ChallengeConfig(Long id, Map<String, ChallengeLocalization> localizedNames) {}
    public record ChallengeLocalization(String name, String description) {}
    public record ActiveGame(Long gameId, String gameMode, String gameType, Long gameStartTime,
            Long gameLength, Long gameQueueConfigId, List<ActiveParticipant> participants) {}
    public record ActiveParticipant(String puuid, Long championId, Long teamId, String riotId) {}
}
