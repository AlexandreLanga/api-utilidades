package br.com.apiutilidades.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import br.com.apiutilidades.exception.ExternalServiceException;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class DataDragonClientTest {
    @Test
    void loadsLocalizedChampionsWithoutSendingRiotKey() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        DataDragonClient client = new DataDragonClient(builder.build());
        server.expect(requestTo("https://ddragon.leagueoflegends.com/api/versions.json"))
                .andExpect(headerDoesNotExist("X-Riot-Token"))
                .andRespond(withSuccess("[\"1.2.3\"]", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://ddragon.leagueoflegends.com/cdn/1.2.3/data/pt_BR/champion.json"))
                .andExpect(headerDoesNotExist("X-Riot-Token"))
                .andRespond(withSuccess("""
                        {"data":{"Lux":{"key":"99","name":"Lux","image":{"full":"Lux.png"}}}}
                        """, MediaType.APPLICATION_JSON));
        DataDragonClient.Catalog catalog = client.catalog();
        assertEquals("Lux", catalog.champion(99).name());
        assertEquals("https://ddragon.leagueoflegends.com/cdn/1.2.3/img/champion/Lux.png",
                catalog.championImage(catalog.champion(99)));
        assertThrows(ExternalServiceException.class, () -> catalog.champion(123));
        server.verify();
    }

    @Test
    void rejectsInvalidVersionsAndProviderFailure() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        DataDragonClient client = new DataDragonClient(builder.build());
        server.expect(requestTo("https://ddragon.leagueoflegends.com/api/versions.json"))
                .andRespond(withSuccess("[\"invalid\"]", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://ddragon.leagueoflegends.com/api/versions.json"))
                .andRespond(withServerError());
        assertThrows(ExternalServiceException.class, client::catalog);
        assertThrows(ExternalServiceException.class, client::catalog);
        server.verify();
    }
}
