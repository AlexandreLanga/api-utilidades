package br.com.apiutilidades.service;

import br.com.apiutilidades.client.DataDragonClient;
import br.com.apiutilidades.client.DataDragonClient.Catalog;
import br.com.apiutilidades.client.DataDragonClient.Champion;
import br.com.apiutilidades.client.RiotClient;
import br.com.apiutilidades.client.RiotClient.Account;
import br.com.apiutilidades.client.RiotClient.ActiveGame;
import br.com.apiutilidades.client.RiotClient.Challenge;
import br.com.apiutilidades.client.RiotClient.ChallengeConfig;
import br.com.apiutilidades.client.RiotClient.ChallengeData;
import br.com.apiutilidades.client.RiotClient.ChallengeLocalization;
import br.com.apiutilidades.client.RiotClient.ChallengePoints;
import br.com.apiutilidades.client.RiotClient.ChallengePreferences;
import br.com.apiutilidades.client.RiotClient.LeagueEntry;
import br.com.apiutilidades.client.RiotClient.Match;
import br.com.apiutilidades.client.RiotClient.Participant;
import br.com.apiutilidades.client.RiotClient.RiotProfile;
import br.com.apiutilidades.client.RiotPlatform;
import br.com.apiutilidades.exception.ExternalServiceException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class RiotService {
    private final RiotClient riot;
    private final DataDragonClient dataDragon;

    public RiotService(RiotClient riot, DataDragonClient dataDragon) {
        this.riot = riot;
        this.dataDragon = dataDragon;
    }

    public Profile profile(String gameName, String tagLine, RiotPlatform platform) {
        RiotProfile profile = riot.findProfile(gameName, tagLine, platform);
        Catalog catalog = dataDragon.catalog();
        List<Mastery> masteries = profile.maestrias().stream().map(mastery -> {
            Champion champion = catalog.champion(mastery.championId());
            return new Mastery(mastery.championId(), mastery.championLevel(), mastery.championPoints(),
                    mastery.championPointsSinceLastLevel(), mastery.championPointsUntilNextLevel(),
                    mastery.lastPlayTime(), champion.name(), catalog.championImage(champion));
        }).toList();
        return new Profile(profile.gameName(), profile.tagLine(), profile.servidor(), profile.nivel(),
                profile.elos(), masteries, profile.puuid(), profile.profileIconId(),
                catalog.profileIcon(profile.profileIconId()));
    }

    public MatchHistory matches(String gameName, String tagLine, RiotPlatform platform) {
        Account account = riot.findAccount(gameName, tagLine, platform);
        List<String> ids = riot.findMatchIds(account.puuid(), platform);
        if (ids.isEmpty()) {
            return new MatchHistory(0, List.of(), List.of());
        }
        Catalog catalog = dataDragon.catalog();
        List<RecentMatch> matches = new ArrayList<>();
        for (String id : ids) {
            Match match = riot.findMatch(id, platform);
            if (match.metadata() == null || !id.equals(match.metadata().matchId())
                    || match.info() == null || match.info().participants() == null) {
                throw new ExternalServiceException("A Riot Games retornou dados de partida incompletos.");
            }
            Participant player = match.info().participants().stream()
                    .filter(participant -> participant != null && account.puuid().equals(participant.puuid())).findFirst()
                    .orElseThrow(() -> new ExternalServiceException("Jogador não encontrado na partida retornada pela Riot."));
            if (player.championId() == null) {
                throw new ExternalServiceException("A Riot Games retornou um campeão de partida inválido.");
            }
            Champion champion = catalog.champion(player.championId());
            matches.add(new RecentMatch(id, match.info().gameCreation(), match.info().gameDuration(),
                    match.info().gameMode(), match.info().queueId(), player.championId(),
                    champion.name(), catalog.championImage(champion), number(player.kills()),
                    number(player.deaths()), number(player.assists()), Boolean.TRUE.equals(player.win())));
        }
        Map<Integer, List<RecentMatch>> byChampion = matches.stream()
                .collect(Collectors.groupingBy(RecentMatch::championId, LinkedHashMap::new, Collectors.toList()));
        List<ChampionStats> stats = byChampion.values().stream().map(games -> {
            RecentMatch first = games.getFirst();
            int wins = (int) games.stream().filter(RecentMatch::vitoria).count();
            return new ChampionStats(first.championId(), first.campeao(), first.imagemCampeao(), games.size(),
                    wins, games.size() - wins, 100.0 * wins / games.size(),
                    games.stream().mapToInt(RecentMatch::abates).average().orElseThrow(),
                    games.stream().mapToInt(RecentMatch::mortes).average().orElseThrow(),
                    games.stream().mapToInt(RecentMatch::assistencias).average().orElseThrow());
        }).toList();
        return new MatchHistory(matches.size(), matches, stats);
    }

    public Challenges challenges(String gameName, String tagLine, RiotPlatform platform) {
        Account account = riot.findAccount(gameName, tagLine, platform);
        ChallengeData data = riot.findChallenges(account.puuid(), platform);
        List<ChallengeConfig> configs = riot.findChallengeConfigs(platform);
        if (configs.stream().anyMatch(config -> config == null || config.id() == null)) {
            throw new ExternalServiceException("A Riot Games retornou configurações de desafios incompletas.");
        }
        Map<Long, ChallengeConfig> byId = configs.stream()
                .collect(Collectors.toMap(ChallengeConfig::id, Function.identity(), (first, ignored) -> first));
        List<ChallengeDetail> details = (data.challenges() == null ? List.<Challenge>of() : data.challenges())
                .stream().map(challenge -> {
                    if (challenge == null || challenge.challengeId() == null) {
                        throw new ExternalServiceException("A Riot Games retornou dados de desafio incompletos.");
                    }
                    ChallengeConfig config = byId.get(challenge.challengeId());
                    ChallengeLocalization localization = config == null || config.localizedNames() == null
                            ? null : config.localizedNames().get("pt_BR");
                    return new ChallengeDetail(challenge.challengeId(),
                            localization == null ? null : localization.name(),
                            localization == null ? null : localization.description(), challenge.level(),
                            challenge.value(), challenge.percentile(), challenge.achievedTime());
                }).toList();
        return new Challenges(data.totalPoints(), data.categoryPoints(), data.preferences(), details);
    }

    public CurrentGame currentGame(String gameName, String tagLine, RiotPlatform platform) {
        Account account = riot.findAccount(gameName, tagLine, platform);
        ActiveGame game = riot.findActiveGame(account.puuid(), platform);
        if (game == null) {
            return new CurrentGame(false, null);
        }
        if (game.participants() == null) {
            throw new ExternalServiceException("A Riot Games retornou dados incompletos da partida atual.");
        }
        Catalog catalog = dataDragon.catalog();
        List<CurrentParticipant> participants = game.participants().stream().map(participant -> {
            if (participant == null || participant.championId() == null) {
                throw new ExternalServiceException("A Riot Games retornou um campeão inválido na partida atual.");
            }
            Champion champion = catalog.champion(participant.championId());
            return new CurrentParticipant(participant.riotId(), participant.teamId(), participant.championId(),
                    champion.name(), catalog.championImage(champion));
        }).toList();
        return new CurrentGame(true, new CurrentGameDetails(game.gameId(), game.gameMode(), game.gameType(),
                game.gameStartTime(), game.gameLength(), game.gameQueueConfigId(), participants));
    }

    private int number(Integer value) {
        return value == null ? 0 : value;
    }

    public record Profile(String gameName, String tagLine, RiotPlatform servidor, long nivel,
            List<LeagueEntry> elos, List<Mastery> maestrias, String puuid, Integer profileIconId, String iconeUrl) {}
    public record Mastery(Long championId, Integer championLevel, Long championPoints,
            Long championPointsSinceLastLevel, Long championPointsUntilNextLevel, Long lastPlayTime,
            String campeao, String imagemCampeao) {}
    public record RecentMatch(String matchId, Long inicio, Long duracaoSegundos, String modo, Integer fila,
            Integer championId, String campeao, String imagemCampeao, int abates, int mortes,
            int assistencias, boolean vitoria) {}
    public record ChampionStats(Integer championId, String campeao, String imagemCampeao, int partidas,
            int vitorias, int derrotas, double taxaVitoriaPercentual, double mediaAbates,
            double mediaMortes, double mediaAssistencias) {}
    public record MatchHistory(int partidasAnalisadas, List<RecentMatch> partidas, List<ChampionStats> estatisticas) {}
    public record ChallengeDetail(Long challengeId, String nome, String descricao, String level, Double value,
            Double percentile, Long achievedTime) {}
    public record Challenges(ChallengePoints totalPoints, Map<String, ChallengePoints> categoryPoints,
            ChallengePreferences preferences, List<ChallengeDetail> challenges) {}
    public record CurrentParticipant(String riotId, Long teamId, Long championId, String campeao, String imagemCampeao) {}
    public record CurrentGameDetails(Long gameId, String gameMode, String gameType, Long gameStartTime,
            Long gameLength, Long gameQueueConfigId, List<CurrentParticipant> participants) {}
    public record CurrentGame(boolean disponivel, CurrentGameDetails partida) {}
}
