package br.com.apiutilidades.controller;

import br.com.apiutilidades.client.RiotPlatform;
import br.com.apiutilidades.service.RiotService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/riot")
@SecurityRequirement(name = "ApiKeyAuth")
public class RiotController {
    private final RiotService riotService;

    public RiotController(RiotService riotService) {
        this.riotService = riotService;
    }

    @Operation(summary = "Consulta nível, elos e maestrias de uma conta de League of Legends")
    @GetMapping("/conta")
    public RiotService.Profile findAccount(
            @RequestParam @NotBlank @Size(max = 100) String gameName,
            @RequestParam @NotBlank @Size(max = 100) String tagLine,
            @RequestParam(defaultValue = "BR1") RiotPlatform servidor) {
        return riotService.profile(gameName, tagLine, servidor);
    }

    @Operation(summary = "Consulta até 10 partidas recentes e estatísticas por campeão")
    @GetMapping("/partidas")
    public RiotService.MatchHistory findMatches(
            @RequestParam @NotBlank @Size(max = 100) String gameName,
            @RequestParam @NotBlank @Size(max = 100) String tagLine,
            @RequestParam(defaultValue = "BR1") RiotPlatform servidor) {
        return riotService.matches(gameName, tagLine, servidor);
    }

    @Operation(summary = "Consulta desafios e título selecionado")
    @GetMapping("/desafios")
    public RiotService.Challenges findChallenges(
            @RequestParam @NotBlank @Size(max = 100) String gameName,
            @RequestParam @NotBlank @Size(max = 100) String tagLine,
            @RequestParam(defaultValue = "BR1") RiotPlatform servidor) {
        return riotService.challenges(gameName, tagLine, servidor);
    }

    @Operation(summary = "Consulta partida atual disponível para espectador")
    @GetMapping("/partida-atual")
    public RiotService.CurrentGame findCurrentGame(
            @RequestParam @NotBlank @Size(max = 100) String gameName,
            @RequestParam @NotBlank @Size(max = 100) String tagLine,
            @RequestParam(defaultValue = "BR1") RiotPlatform servidor) {
        return riotService.currentGame(gameName, tagLine, servidor);
    }
}
