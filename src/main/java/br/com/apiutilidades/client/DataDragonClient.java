package br.com.apiutilidades.client;

import br.com.apiutilidades.exception.ExternalServiceException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class DataDragonClient {
    private static final String BASE = "https://ddragon.leagueoflegends.com";
    private final RestClient restClient;

    public DataDragonClient(@Qualifier("riotRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @Cacheable("riotDataDragon")
    public Catalog catalog() {
        try {
            List<String> versions = restClient.get().uri(BASE + "/api/versions.json").retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (versions == null || versions.isEmpty() || versions.getFirst() == null
                    || !versions.getFirst().matches("\\d+\\.\\d+\\.\\d+")) {
                throw new ExternalServiceException("O Data Dragon retornou uma versão inválida.");
            }
            String version = versions.getFirst();
            ChampionCatalog champions = restClient.get()
                    .uri(BASE + "/cdn/{version}/data/pt_BR/champion.json", version)
                    .retrieve().body(ChampionCatalog.class);
            if (champions == null || champions.data() == null || champions.data().isEmpty()) {
                throw new ExternalServiceException("O Data Dragon retornou campeões incompletos.");
            }
            Map<String, Champion> byId = new HashMap<>();
            for (Champion champion : champions.data().values()) {
                if (champion == null || champion.key() == null || !champion.key().matches("\\d+")
                        || champion.name() == null || champion.image() == null || champion.image().full() == null
                        || !champion.image().full().matches("[A-Za-z0-9._-]+")
                        || byId.putIfAbsent(champion.key(), champion) != null) {
                    throw new ExternalServiceException("O Data Dragon retornou campeões inválidos.");
                }
            }
            return new Catalog(version, Map.copyOf(byId));
        } catch (RestClientException exception) {
            throw new ExternalServiceException("Falha ao consultar o Data Dragon.", exception);
        }
    }

    public record ChampionImage(String full) {}
    public record Champion(String key, String name, ChampionImage image) {}
    public record ChampionCatalog(Map<String, Champion> data) {}
    public record Catalog(String version, Map<String, Champion> champions) {
        public Champion champion(long id) {
            Champion champion = champions.get(Long.toString(id));
            if (champion == null) {
                throw new ExternalServiceException("Campeão " + id + " não encontrado no Data Dragon.");
            }
            return champion;
        }

        public String championImage(Champion champion) {
            return BASE + "/cdn/" + version + "/img/champion/" + champion.image().full();
        }

        public String profileIcon(Integer id) {
            return id == null ? null : BASE + "/cdn/" + version + "/img/profileicon/" + id + ".png";
        }
    }
}
